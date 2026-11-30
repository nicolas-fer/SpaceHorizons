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
 * O disco de um corpo de {@link SolarSystem#SKY_PLANETS} tão pequeno no céu que a esfera não vale o desenho (ver
 * {@link BodyRenderer#SPHERE_MIN_ANGULAR_RADIUS}): um disco plano de frente para a câmera, com o tamanho angular real do corpo, FASE (a parte
 * iluminada pelo sol, com terminador suave) e um halo de borda que cai a zero. Desenha-se como o {@link SunDisc}: o mesmo pipeline de cor por
 * vértice ({@link BodyPipelines#SUN_DISC}), a mesma distância do céu ({@link SunDisc#SKY_RADIUS}), na direção do corpo nos eixos da câmera.
 *
 * <p>A cor é a média da superfície do próprio corpo (a esfera dele, {@link BodyMeshCache#meanColor}), para o corpo não mudar de cor quando o
 * disco vira esfera. Nesse tamanho, de poucos pixels, a superfície não precisa de textura.
 *
 * <p>A malha é refeita a cada quadro (é pequena: {@link #VERTEX_COUNT} vértices) porque o sol muda de lado do disco com a órbita
 * do observador. O buffer é fixo e recebe a malha por {@code writeToBuffer}. O disco dos anéis de Saturno não depende do sol: a malha
 * dele é montada uma única vez, em espaço unitário, e o tamanho na tela vem da matriz.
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

    /** Só autoteste: desliga o desenho dos discos (e das esferas dos mesmos corpos) para medir o quadro com e sem eles ({@code skydiscs}). */
    private static volatile boolean enabled = true;

    public static void setEnabled(boolean on) {
        enabled = on;
    }

    private static volatile boolean ringMarker;

    public static void setRingMarker(boolean on) {
        ringMarker = on;
    }

    public static boolean enabled() {
        return enabled;
    }

    private static final Map<SolarSystem.Body, PlanetDisc> DISCS = new java.util.IdentityHashMap<>();

    /** Vértices do disco dos anéis de Saturno: dois triângulos por segmento. */
    private static final int RING_VERTEX_COUNT = SEGMENTS * 6;
    /** Malha unitária (tamanho angular 1) do disco dos anéis, montada no primeiro desenho e fechada em {@link #reset()}. */
    private static @Nullable GpuBuffer ringBuffer;
    private static boolean lastRingDrawn;
    private static final float[] LAST_RING_U = new float[3];
    private static float lastRingFlatten;
    private static double lastRingOuterAngular;

    /**
     * Preenche {@code out} com {@code (ux, uy, uz, flatten, outerAngular)} do último anel de Saturno desenhado por {@link #draw},
     * ou devolve {@code false} se não foi desenhado.
     */
    public static boolean lastSaturnRingInfo(double[] out) {
        if (!lastRingDrawn) {
            return false;
        }
        lastRingDrawn = false;
        out[0] = LAST_RING_U[0];
        out[1] = LAST_RING_U[1];
        out[2] = LAST_RING_U[2];
        out[3] = lastRingFlatten;
        out[4] = lastRingOuterAngular;
        return true;
    }

    public static void clearLastSaturnRing() {
        lastRingDrawn = false;
    }

    private @Nullable GpuBuffer buffer;

    private PlanetDisc() {
    }

    /** O disco de {@code body} (criado na primeira vez), ou null se o corpo não tem disco no céu. */
    static @Nullable PlanetDisc of(SolarSystem.Body body) {
        if (!SolarSystem.SKY_PLANETS.contains(body)) {
            return null;
        }
        return DISCS.computeIfAbsent(body, b -> new PlanetDisc());
    }

    /** Libera os buffers (saída do mundo); o próximo desenho os recria. */
    public static void reset() {
        for (PlanetDisc disc : DISCS.values()) {
            if (disc.buffer != null) {
                disc.buffer.close();
                disc.buffer = null;
            }
        }
        if (ringBuffer != null) {
            ringBuffer.close();
            ringBuffer = null;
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
     * para a frente), {@code sun} a do sol vista do corpo (nos mesmos eixos), {@code angular} o raio angular (rad), {@code rgb} a cor
     * (0xRRGGBB) e {@code fade} a opacidade geral (o céu claro de dia apaga o corpo visto de dentro de uma atmosfera).
     */
    public static void draw(RenderTarget main, SolarSystem.Body body, SkyObserver observer, org.joml.Matrix4fc viewRotationMatrix,
            double[] center, double[] sun, double angular, int rgb, float fade) {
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
        GpuBuffer vertices = disc.upload(encoder, angular, sun, rgb);
        Matrix4f ringModelView = saturnRingModelView(body, observer, viewRotationMatrix, center, len, distance, angular);
        if (ringModelView != null) {
            drawSaturnRingDisc(main, pipeline, encoder, ringModelView, fade, RING_VERTEX_COUNT / 2, RING_VERTEX_COUNT / 2);
        }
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
        if (ringModelView != null) {
            drawSaturnRingDisc(main, pipeline, encoder, ringModelView, fade, 0, RING_VERTEX_COUNT / 2);
        }
    }

    private static @Nullable Matrix4f saturnRingModelView(SolarSystem.Body body, SkyObserver observer,
            org.joml.Matrix4fc viewRotationMatrix, double[] center, double len, double distance, double angular) {
        if (body != SolarSystem.SATURN || angular * RingMesh.OUTER_RATIO < 0.004) {
            return null;
        }
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) {
            return null;
        }
        double clock = SpaceSun.clock(mc.level);
        double[] normalSpace = new double[3];
        double[] normalLocal = new double[3];
        RingRenderer.normalInSpace(clock, normalSpace);
        observer.spaceToLocal(normalSpace[0], normalSpace[1], normalSpace[2], normalLocal);
        org.joml.Vector3f n = viewRotationMatrix
                .transformDirection(new org.joml.Vector3f((float) normalLocal[0], (float) normalLocal[1], (float) normalLocal[2]))
                .normalize();
        org.joml.Vector3f d = new org.joml.Vector3f((float) (center[0] / len), (float) (center[1] / len), (float) (center[2] / len));
        org.joml.Vector3f u = new org.joml.Vector3f(n).cross(d);
        if (u.lengthSquared() < 1e-10F) {
            u.set(1.0F, 0.0F, 0.0F).cross(n);
            if (u.lengthSquared() < 1e-10F) {
                u.set(0.0F, 1.0F, 0.0F).cross(n);
            }
        }
        u.normalize();
        org.joml.Vector3f v = new org.joml.Vector3f(n).cross(u).normalize();
        if (v.dot(d) > 0.0F) {
            v.negate();
        }
        if (new org.joml.Vector3f(u).cross(v).dot(d) > 0.0F) {
            u.negate();
        }
        float scale = (float) (distance * angular);
        lastRingDrawn = true;
        LAST_RING_U[0] = u.x;
        LAST_RING_U[1] = u.y;
        LAST_RING_U[2] = u.z;
        lastRingFlatten = Math.abs(n.dot(d));
        lastRingOuterAngular = angular * RingMesh.OUTER_RATIO;
        return new Matrix4f(
                u.x * scale, u.y * scale, u.z * scale, 0.0F,
                v.x * scale, v.y * scale, v.z * scale, 0.0F,
                n.x * scale, n.y * scale, n.z * scale, 0.0F,
                (float) (d.x * distance), (float) (d.y * distance), (float) (d.z * distance), 1.0F);
    }

    /** Desenha uma metade do disco dos anéis ({@code firstVertex}, {@code vertexCount}) com a matriz já orientada na vista. */
    private static void drawSaturnRingDisc(RenderTarget main, CompiledRenderPipeline pipeline, CommandEncoder encoder, Matrix4f modelView,
            float fade, int firstVertex, int vertexCount) {
        GpuBuffer vertices = ringVertices();
        Vector4f colorModulator = ringMarker ? new Vector4f(2.0F, 0.0F, 2.0F, 2.0F) : new Vector4f(1.0F, 1.0F, 1.0F, fade);
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(modelView, colorModulator);
        try (RenderPass pass = encoder.createRenderPass(() -> "SpaceHorizons saturn ring disc",
                main.getColorTextureView(), Optional.empty())) {
            pass.pushDebugGroup(() -> "Saturn ring disc");
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            pass.setVertexBuffer(0, vertices.slice());
            pass.draw(vertexCount, 1, firstVertex, 0);
            pass.popDebugGroup();
        }
    }

    /**
     * O buffer da malha unitária dos anéis no plano XY (raios em raios do planeta), criado na primeira vez:
     * primeira metade {@code 0..π} (frente, {@code y >= 0}), segunda metade {@code π..2π} (trás, {@code y <= 0}).
     */
    private static GpuBuffer ringVertices() {
        GpuBuffer existing = ringBuffer;
        if (existing != null) {
            return existing;
        }
        double inner = RingMesh.INNER_RATIO;
        double outer = RingMesh.OUTER_RATIO;
        try (ByteBufferBuilder alloc = ByteBufferBuilder.exactlySized(RING_VERTEX_COUNT * DefaultVertexFormat.POSITION_COLOR.getVertexSize())) {
            BufferBuilder vb = new BufferBuilder(alloc, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < SEGMENTS; i++) {
                double a0 = (2.0 * Math.PI * i) / SEGMENTS;
                double a1 = (2.0 * Math.PI * (i + 1)) / SEGMENTS;
                float c0 = (float) Math.cos(a0);
                float s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1);
                float s1 = (float) Math.sin(a1);
                int col = 0xAAEADBC0;
                vb.addVertex((float) (inner * c0), (float) (inner * s0), 0.0F).setColor(col);
                vb.addVertex((float) (outer * c0), (float) (outer * s0), 0.0F).setColor(col);
                vb.addVertex((float) (inner * c1), (float) (inner * s1), 0.0F).setColor(col);
                vb.addVertex((float) (inner * c1), (float) (inner * s1), 0.0F).setColor(col);
                vb.addVertex((float) (outer * c0), (float) (outer * s0), 0.0F).setColor(col);
                vb.addVertex((float) (outer * c1), (float) (outer * s1), 0.0F).setColor(col);
            }
            try (MeshData built = vb.buildOrThrow()) {
                existing = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons saturn ring disc",
                        GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.vertexBuffer());
            }
        }
        ringBuffer = existing;
        return existing;
    }

    /** Escreve a malha deste disco (tamanho {@code angular}, sombra {@code sun} e cor {@code rgb}) no buffer e o devolve. */
    private GpuBuffer upload(CommandEncoder encoder, double angular, double[] sun, int rgb) {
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
                vertex(builder, 0, 0.0, t, sun, rgb);
                vertex(builder, 1, a0, t, sun, rgb);
                vertex(builder, 1, a1, t, sun, rgb);
                for (int r = 1; r < RING.length - 1; r++) {
                    vertex(builder, r, a0, t, sun, rgb);
                    vertex(builder, r + 1, a0, t, sun, rgb);
                    vertex(builder, r, a1, t, sun, rgb);
                    vertex(builder, r, a1, t, sun, rgb);
                    vertex(builder, r + 1, a0, t, sun, rgb);
                    vertex(builder, r + 1, a1, t, sun, rgb);
                }
            }
            try (MeshData data = builder.buildOrThrow()) {
                ByteBuffer vertexData = data.vertexBuffer();
                encoder.writeToBuffer(existing.slice(), vertexData);
            }
        }
        return existing;
    }

    private static void vertex(BufferBuilder builder, int ring, double azimuth, double tan, double[] sun, int rgb) {
        double rho = RING[ring] * tan;
        builder.addVertex((float) (rho * Math.cos(azimuth)), (float) (rho * Math.sin(azimuth)), 0.0F)
                .setColor(color(rgb, ring, azimuth, sun));
    }
}
