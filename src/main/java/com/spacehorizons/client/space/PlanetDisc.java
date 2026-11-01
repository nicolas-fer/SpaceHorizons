package com.spacehorizons.client.space;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.spacehorizons.space.SolarSystem;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * O disco de um planeta do sistema solar que ainda não tem esfera no céu (Vênus e Mercúrio na F1 dos planetas distantes): um disco
 * plano de frente para a câmera, com o tamanho angular real do corpo, FASE (a parte iluminada pelo sol, com terminador suave) e um
 * halo de borda que cai a zero. Desenha-se como o {@link SunDisc}: o mesmo pipeline de cor por vértice ({@link BodyPipelines#SUN_DISC}),
 * a mesma distância do céu ({@link SunDisc#SKY_RADIUS}), na direção do corpo nos eixos da câmera.
 *
 * <p><b>Arte provisória</b>: cor chapada (o {@link #rgb()} de cada planeta) e sombreado de Lambert por vértice. A arte final (textura
 * de nuvens de Vênus e de crateras de Mercúrio) é de outra etapa, pela skill {@code minecraft-entity}, como toda arte nova.
 *
 * <p>A malha é refeita a cada quadro (é pequena: {@link #VERTEX_COUNT} vértices) porque o sol muda de lado do disco com a órbita
 * do observador. O buffer é fixo e recebe a malha por {@code writeToBuffer}.
 */
public final class PlanetDisc {
    /** Segmentos do círculo: o bastante para o terminador parecer liso no tamanho que o corpo tem na tela. */
    static final int SEGMENTS = 48;
    /** Raios normalizados dos anéis (0 = centro; 1 = limbo do planeta; 1,06 = borda de halo). */
    static final double[] RING = {0.0, 0.5, 0.9, 1.0, 1.06};
    /** Opacidade de cada anel: o limbo quase opaco e o halo cai a zero. */
    static final double[] RING_ALPHA = {1.0, 1.0, 1.0, 0.9, 0.0};
    /** Fração do brilho que o lado noturno mantém (o disco continua visível como um contorno escuro). */
    static final double NIGHT = 0.035;
    /** Meia-largura do terminador (em cosseno da normal com o sol): fora dela o lado é totalmente claro ou escuro. */
    static final double TERMINATOR = 0.10;
    /** Vértices de um disco: um leque no centro e dois triângulos por segmento em cada anel seguinte. */
    static final int VERTEX_COUNT = SEGMENTS * 3 + (RING.length - 2) * SEGMENTS * 6;

    /** Cor (0xRRGGBB) de cada planeta do céu, provisória. */
    private static final Map<SolarSystem.Body, Integer> RGB = new java.util.IdentityHashMap<>();

    static {
        RGB.put(SolarSystem.VENUS, 0xF5E6B3);
        RGB.put(SolarSystem.MERCURY, 0xB8B0A2);
        // provisórias (F3): Júpiter bege-ocre e as luas de Júpiter (a arte final vem da skill minecraft-entity)
        RGB.put(SolarSystem.JUPITER, 0xC9A27A);
        RGB.put(SolarSystem.IO, 0xD8C24A);
        RGB.put(SolarSystem.EUROPA, 0xDDE6EA);
        RGB.put(SolarSystem.GANYMEDE, 0xB8B4AE);
        RGB.put(SolarSystem.CALLISTO, 0x6E6A66);
        // provisória (F4): Ceres cinza-claro
        RGB.put(SolarSystem.CERES, 0x8E8B85);
    }

    /** Só autoteste: desliga o desenho dos discos para medir o quadro com e sem eles ({@code skydiscs}). */
    private static volatile boolean enabled = true;

    public static void setEnabled(boolean on) {
        enabled = on;
    }

    public static boolean enabled() {
        return enabled;
    }

    private static final Map<SolarSystem.Body, PlanetDisc> DISCS = new java.util.IdentityHashMap<>();

    private final int rgb;
    private @Nullable GpuBuffer buffer;

    private PlanetDisc(int rgb) {
        this.rgb = rgb;
    }

    /** O disco de {@code body} (criado na primeira vez), ou null se o corpo não tem disco no céu. */
    static @Nullable PlanetDisc of(SolarSystem.Body body) {
        Integer rgb = RGB.get(body);
        if (rgb == null) {
            return null;
        }
        return DISCS.computeIfAbsent(body, b -> new PlanetDisc(rgb));
    }

    /** Libera os buffers (saída do mundo); o próximo desenho os recria. */
    public static void reset() {
        for (PlanetDisc disc : DISCS.values()) {
            if (disc.buffer != null) {
                disc.buffer.close();
                disc.buffer = null;
            }
        }
    }

    /**
     * Brilho (0 a 1) de um ponto do disco, com a normal {@code (nx, ny, nz)} (unitária, para a câmera) e a direção do sol
     * {@code (sx, sy, sz)} (unitária), nos mesmos eixos. Lambert com terminador suave; o lado noturno fica em {@link #NIGHT}.
     */
    public static double brightness(double nx, double ny, double nz, double sx, double sy, double sz) {
        double lit = nx * sx + ny * sy + nz * sz;
        double t = Math.max(0.0, Math.min(1.0, (lit + TERMINATOR) / (2.0 * TERMINATOR)));
        double smooth = t * t * (3.0 - 2.0 * t);
        return NIGHT + (1.0 - NIGHT) * smooth;
    }

    /** Cor ARGB de um vértice de anel {@code ring} no ângulo {@code azimuth}, com o sol na direção unitária {@code sun} (eixos da vista). */
    static int color(int rgb, int ring, double azimuth, double[] sun) {
        double rho = RING[ring];
        double x = rho * Math.cos(azimuth);
        double y = rho * Math.sin(azimuth);
        double z = rho <= 1.0 ? Math.sqrt(1.0 - rho * rho) : 0.0;
        double b = brightness(x, y, z, sun[0], sun[1], sun[2]);
        int r = (int) Math.round(((rgb >> 16) & 0xFF) * b);
        int g = (int) Math.round(((rgb >> 8) & 0xFF) * b);
        int bl = (int) Math.round((rgb & 0xFF) * b);
        int a = (int) Math.round(RING_ALPHA[ring] * 255.0);
        return a << 24 | r << 16 | g << 8 | bl;
    }

    /**
     * Desenha o disco de {@code body} no céu. {@code center} é a direção do corpo nos eixos da VISTA da câmera (unitária, z negativo
     * para a frente), {@code sun} a do sol vista do corpo (nos mesmos eixos), {@code angular} o raio angular (rad) e {@code fade} a
     * opacidade geral (o céu claro de dia apaga o corpo visto de dentro de uma atmosfera).
     */
    public static void draw(RenderTarget main, SolarSystem.Body body, double[] center, double[] sun, double angular, float fade) {
        PlanetDisc disc = of(body);
        if (disc == null || center[2] >= 0.0) {
            return;
        }
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(BodyPipelines.SUN_DISC);
        if (pipeline == null) {
            return;
        }
        double distance = SunDisc.SKY_RADIUS;
        double len = Math.sqrt(center[0] * center[0] + center[1] * center[1] + center[2] * center[2]);
        Matrix4f modelView = new Matrix4f().translation((float) (center[0] / len * distance), (float) (center[1] / len * distance),
                (float) (center[2] / len * distance)).scale((float) distance);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer vertices = disc.upload(encoder, angular, sun);
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1.0F, 1.0F, 1.0F, fade));
        try (RenderPass pass = encoder.createRenderPass(() -> "SpaceHorizons planet disc " + body.planet().id().getPath(),
                main.getColorTextureView(), Optional.empty())) {
            pass.pushDebugGroup(() -> "Planet disc");
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            pass.setVertexBuffer(0, vertices.slice());
            pass.draw(VERTEX_COUNT, 1, 0, 0);
            pass.popDebugGroup();
        }
    }

    /** Escreve a malha deste disco (tamanho {@code angular} e sombra {@code sun}) no buffer e o devolve. */
    private GpuBuffer upload(CommandEncoder encoder, double angular, double[] sun) {
        int size = VERTEX_COUNT * DefaultVertexFormat.POSITION_COLOR.getVertexSize();
        GpuBuffer existing = buffer;
        if (existing == null) {
            existing = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons planet disc", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
                    size);
            buffer = existing;
        }
        double t = Math.tan(angular);
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(size)) {
            BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (int j = 0; j < SEGMENTS; j++) {
                double a0 = 2.0 * Math.PI * j / SEGMENTS;
                double a1 = 2.0 * Math.PI * (j + 1) / SEGMENTS;
                vertex(builder, 0, 0.0, t, sun);
                vertex(builder, 1, a0, t, sun);
                vertex(builder, 1, a1, t, sun);
                for (int r = 1; r < RING.length - 1; r++) {
                    vertex(builder, r, a0, t, sun);
                    vertex(builder, r + 1, a0, t, sun);
                    vertex(builder, r, a1, t, sun);
                    vertex(builder, r, a1, t, sun);
                    vertex(builder, r + 1, a0, t, sun);
                    vertex(builder, r + 1, a1, t, sun);
                }
            }
            try (MeshData data = builder.buildOrThrow()) {
                ByteBuffer vertexData = data.vertexBuffer();
                encoder.writeToBuffer(existing.slice(), vertexData);
            }
        }
        return existing;
    }

    private void vertex(BufferBuilder builder, int ring, double azimuth, double tan, double[] sun) {
        double rho = RING[ring] * tan;
        builder.addVertex((float) (rho * Math.cos(azimuth)), (float) (rho * Math.sin(azimuth)), 0.0F)
                .setColor(color(rgb, ring, azimuth, sun));
    }
}
