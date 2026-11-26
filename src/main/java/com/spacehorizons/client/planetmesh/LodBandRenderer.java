package com.spacehorizons.client.planetmesh;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.FrameBob;
import com.spacehorizons.client.space.SpaceSun;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

/**
 * Desenha a faixa de LOD: o terreno entre os chunks e a malha orbital. Fica no plano da dimensão e usa a mesma curva dos chunks ({@code curvature.glsl}), e altura e cor vêm de {@link
 * PlanetMeshGeometry#shadeVertex}, como na malha. Desenha depois da malha e antes dos chunks, na profundidade dela: o depth principal fica intocado, então qualquer chunk carregado cobre a faixa.
 */
final class LodBandRenderer {
    /** Até onde vai a faixa, em blocos. */
    static final double MAX_RADIUS = 8_192.0;
    /** Fração do raio do planeta que limita a faixa num corpo pequeno: longe disso o plano já não acompanha a esfera. */
    static final double MAX_RADIUS_FRACTION = 0.4;
    /** Quanto a faixa fica abaixo dos chunks, dentro do alcance deles. */
    static final float CHUNK_SINK = 6.0F;
    static final double MOVE_MIN = 16.0;
    static final double HEIGHT_FRACTION = 0.10;
    /** Mais longe que esta fração da faixa, a última montagem já não serve: melhor a malha sozinha até a próxima. */
    static final double STALE_FRACTION = 0.5;
    static final long MIN_REBUILD_NANOS = 100_000_000L;
    static final int RETIRE_FRAMES = 8;

    private static final String INFO_UNIFORM = "LodBandInfo";
    private static final int UBO_SIZE = new Std140SizeCalculator().putMat4f().putVec4().putVec4().putVec4().putVec4().putVec4().putFloat().putFloat().putFloat().putFloat().get();

    static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "pipeline/lod_band"))
            .withVertexShader(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "planetmesh/lod_band"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "planetmesh/lod_band"))
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform(INFO_UNIFORM, UniformType.UNIFORM_BUFFER).build())
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
            .withCull(false)
            .build();

    static final LodBandRenderer INSTANCE = new LodBandRenderer();

    private record Mesh(PlanetDefinition planet, GpuBuffer vertices, int patches, double anchorX, double anchorZ, double camX, double height, double camZ) {
    }

    private record Retired(GpuBuffer buffer, long frame) {
    }

    private final LodBandBuilder builder = new LodBandBuilder();
    private final ArrayDeque<Retired> retired = new ArrayDeque<>();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f mvp = new Matrix4f();
    private final boolean[] meshDrew = new boolean[1];
    private @Nullable Mesh mesh;
    private @Nullable GpuBuffer ubo;
    private @Nullable GpuBuffer indexBuffer;
    private final LodBandGuard guard = new LodBandGuard();
    private long frame;
    private long lastBuildStart;
    private int pending;
    private int builtMap;
    private int builtDetail;

    private LodBandRenderer() {
    }

    static double radius(PlanetDefinition planet) {
        return Math.min(MAX_RADIUS, MAX_RADIUS_FRACTION * planet.radius());
    }

    void reset() {
        if (mesh != null) {
            mesh.vertices().close();
            mesh = null;
        }
        for (Retired r : retired) {
            r.buffer().close();
        }
        retired.clear();
        if (indexBuffer != null) {
            indexBuffer.close();
            indexBuffer = null;
        }
        if (ubo != null) {
            ubo.close();
            ubo = null;
        }
        guard.clear();
    }

    /** Só autoteste. */
    String stats() {
        Mesh current = mesh;
        return (current == null ? 0 : current.patches()) + " blocos na tela, " + pending + " pendentes, " + builder.stats();
    }

    void render(LevelRenderState state) {
        // desligada por erro só no mundo em que ele aconteceu: outra dimensão tenta de novo
        if (guard.blocked(Minecraft.getInstance().level)) {
            return;
        }
        try {
            renderInternal(state);
        } catch (Throwable t) {
            guard.trip();
            SpaceHorizons.LOGGER.error("Faixa de LOD desligada por erro de renderização", t);
        }
    }

    private void renderInternal(LevelRenderState state) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        Optional<PlanetDefinition> found = Planets.forLevel(level);
        if (found.isEmpty()) {
            reset();
            return;
        }
        PlanetDefinition planet = found.get();
        frame++;
        while (!retired.isEmpty() && frame - retired.peek().frame() >= RETIRE_FRAMES) {
            retired.poll().buffer().close();
        }
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        // sempre: é o que diz se a malha desenhou neste quadro
        TextureTarget depth = PlanetMeshRenderer.INSTANCE.sharedDepth(main.width, main.height, meshDrew);

        CameraRenderState camera = state.cameraRenderState;
        double camX = camera.pos.x;
        double camY = camera.pos.y;
        double camZ = camera.pos.z;
        uploadReady();
        maybeRebuild(planet, camX, camY, camZ);

        Mesh current = mesh;
        if (current == null || current.planet() != planet || current.patches() == 0) {
            return;
        }
        if (Math.hypot(camX - current.camX(), camZ - current.camZ()) > STALE_FRACTION * radius(planet)) {
            return;
        }
        draw(current, planet, camera, depth, main, camX, camY, camZ);
    }

    private void uploadReady() {
        LodBandBuilder.Built built = builder.poll();
        if (built == null) {
            return;
        }
        try {
            LodBandBuilder.Request request = built.request();
            pending = built.pending();
            if (!LodBandGuard.hasGeometry(built.patches(), built.vertices())) {
                return; // nada novo para desenhar: a montagem anterior, se houver, continua
            }
            GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons LOD band vertices", GpuBuffer.USAGE_VERTEX, built.vertices());
            if (mesh != null) {
                retired.add(new Retired(mesh.vertices(), frame));
            }
            mesh = new Mesh(request.planet(), vertices, built.patches(), Math.rint(request.camX()), Math.rint(request.camZ()), request.camX(), request.height(), request.camZ());
        } finally {
            builder.release();
        }
    }

    private void maybeRebuild(PlanetDefinition planet, double camX, double camY, double camZ) {
        if (!builder.isIdle() || System.nanoTime() - lastBuildStart < MIN_REBUILD_NANOS) {
            return;
        }
        int map = PlanetTerrains.version(planet);
        int detail = PlanetTerrains.detailVersion(planet);
        double height = Math.max(0.0, camY - PlanetTerrains.get(planet).surfaceHeight((int) Math.floor(camX), (int) Math.floor(camZ)));
        Mesh current = mesh;
        if (current != null && current.planet() == planet && pending == 0 && map == builtMap && detail == builtDetail) {
            boolean moved = Math.hypot(camX - current.camX(), camZ - current.camZ()) > MOVE_MIN;
            boolean climbed = Math.abs(height - current.height()) > Math.max(MOVE_MIN, HEIGHT_FRACTION * current.height());
            if (!moved && !climbed) {
                return;
            }
        }
        lastBuildStart = System.nanoTime();
        builtMap = map;
        builtDetail = detail;
        builder.submit(new LodBandBuilder.Request(planet, camX, height, camZ, radius(planet), PlanetMeshPalette.of(planet), map, detail));
    }

    private void draw(Mesh current, PlanetDefinition planet, CameraRenderState camera, TextureTarget depth, RenderTarget main, double camX, double camY, double camZ) {
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        GpuBufferSlice fog = RenderSystem.getShaderFog();
        float m00 = camera.projectionMatrix.m00();
        float m11 = camera.projectionMatrix.m11();
        if (pipeline == null || fog == null || m00 == 0.0F || m11 == 0.0F || main.getColorTextureView() == null) {
            return;
        }
        float fovY = 2.0F * (float) Math.atan(1.0F / m11);
        boolean zZeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
        projection.setPerspective(fovY, m11 / m00, PlanetMeshRenderer.FAR_PLANE, PlanetMeshRenderer.NEAR_PLANE, zZeroToOne);
        mvp.set(projection).mul(FrameBob.matrix()).mul(camera.viewRotationMatrix);

        float[] sun = new float[3];
        SpaceSun.localAt(Minecraft.getInstance().level, planet, camX, camZ, sun);
        float[] axes = new float[9];
        PlanetMeshProjection.Chart.of(planet, camX, camZ).shaderFrame(axes);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer uniforms = ensureUbo();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE)
                    .putMat4f(mvp)
                    .putVec4((float) (current.anchorX() - camX), (float) -camY, (float) (current.anchorZ() - camZ), 0.0F)
                    .putVec4(sun[0], sun[1], sun[2], PlanetMeshRenderer.NIGHT_AMBIENT)
                    .putVec4(axes[0], axes[1], axes[2], 0.0F)
                    .putVec4(axes[3], axes[4], axes[5], 0.0F)
                    .putVec4(axes[6], axes[7], axes[8], 0.0F)
                    .putFloat((float) planet.radius())
                    .putFloat((float) (camY - planet.seaLevel()))
                    .putFloat(Minecraft.getInstance().options.renderDistance().get() * 16.0F)
                    .putFloat(CHUNK_SINK)
                    .get();
            encoder.writeToBuffer(uniforms.slice(0L, UBO_SIZE), data);
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "SpaceHorizons LOD band", main.getColorTextureView(), Optional.empty(), depth.getDepthTextureView(),
                meshDrew[0] ? OptionalDouble.empty() : OptionalDouble.of(0.0))) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("Fog", fog);
            pass.setPipeline(pipeline);
            pass.setUniform(INFO_UNIFORM, uniforms.slice(0L, UBO_SIZE));
            pass.setVertexBuffer(0, current.vertices().slice());
            pass.setIndexBuffer(ensureIndices(), IndexType.INT);
            pass.drawIndexed(current.patches() * LodPatch.INDICES, 1, 0, 0, 0);
        }
    }

    private GpuBuffer ensureUbo() {
        GpuBuffer buffer = ubo;
        if (buffer == null) {
            buffer = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons LOD band UBO", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
            ubo = buffer;
        }
        return buffer;
    }

    /** Os índices do teto de blocos: o desenho só usa o começo. */
    private GpuBuffer ensureIndices() {
        GpuBuffer buffer = indexBuffer;
        if (buffer == null) {
            ByteBuffer bytes = ByteBuffer.allocateDirect(LodPlan.MAX_PATCHES * LodPatch.INDICES * Integer.BYTES).order(ByteOrder.nativeOrder());
            LodPatch.fillIndices(LodPlan.MAX_PATCHES, bytes);
            bytes.flip();
            buffer = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons LOD band indices", GpuBuffer.USAGE_INDEX, bytes);
            indexBuffer = buffer;
        }
        return buffer;
    }
}
