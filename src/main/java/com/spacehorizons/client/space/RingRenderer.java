package com.spacehorizons.client.space;

import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.spacehorizons.client.FrameBob;
import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.InertialFrame;
import com.spacehorizons.space.SolarSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class RingRenderer {
    public static final double TILT_DEGREES = 26.7;
    private static final float TILT_RADIANS = (float) Math.toRadians(TILT_DEGREES);
    private static final int UBO_SIZE = new Std140SizeCalculator().putMat4f().putMat4f().putVec4().putVec4().get();

    private static volatile boolean enabled = true;

    /** Só para os autoteste: esconde os anéis de perto (a comparação de quadros com e sem eles). */
    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean enabled() {
        return enabled;
    }

    private static volatile boolean shadowEnabled = true;

    /** Só para os autoteste: desliga a sombra do planeta no anel (a comparação de quadros com e sem ela). */
    public static void setShadowEnabled(boolean value) {
        shadowEnabled = value;
    }

    private static volatile boolean marker;

    /** Só para os autoteste: pinta o anel de magenta opaco, para contar num único quadro os pixels em que ele é desenhado. */
    public static void setMarker(boolean value) {
        marker = value;
    }

    // o que foi usado no último quadro, para os autoteste separarem pixel a pixel o anel na frente e atrás do planeta
    private static final Matrix4f LAST_VIEW_PROJECTION = new Matrix4f();
    private static final Matrix4f LAST_RING_MODEL = new Matrix4f();
    private static float lastScaledPlanetRadius;

    /** Projeção · balanço · rotação da câmera do último anel desenhado (eixos locais → recorte). */
    public static Matrix4f lastViewProjection() {
        return new Matrix4f(LAST_VIEW_PROJECTION);
    }

    /** Malha do anel (plano XZ, em blocos do planeta) → eixos locais relativos à câmera, já na escala do desenho. */
    public static Matrix4f lastRingModel() {
        return new Matrix4f(LAST_RING_MODEL);
    }

    /** Raio do planeta na mesma escala de {@link #lastRingModel}. */
    public static float lastScaledPlanetRadius() {
        return lastScaledPlanetRadius;
    }

    /** O ângulo (em torno de Y) dos eixos fixos de H vistos nos eixos do espaço no instante {@code clock}. */
    private static double fixedFrameAngle(double clock) {
        return InertialFrame.angle(clock) + Heliocentric.earthAngle(clock);
    }

    /** Normal do plano dos anéis nos eixos do espaço: inclinada {@link #TILT_DEGREES} e fixa em H (não gira com o dia de Saturno). */
    public static void normalInSpace(double clock, double[] out) {
        double frame = fixedFrameAngle(clock);
        double tilt = Math.toRadians(TILT_DEGREES);
        out[0] = Math.sin(frame) * Math.sin(tilt);
        out[1] = Math.cos(tilt);
        out[2] = Math.cos(frame) * Math.sin(tilt);
    }

    private @Nullable RingMesh mesh;
    private double meshPlanetRadius = -1.0;
    private @Nullable MappableRingBuffer ubo;
    private final Matrix4f ringModel = new Matrix4f();
    private final Matrix4f ringMvp = new Matrix4f();
    private final double[] normalSpace = new double[3];
    private final double[] normalLocal = new double[3];
    private final org.joml.Quaternionf ringRot = new org.joml.Quaternionf();

    public void draw(RenderTarget main, TextureTarget depth, Matrix4fc projection, Matrix4fc viewRotationMatrix,
            Matrix4fc bodyModel, SkyObserver observer, double planetRadius, double scale, float sunX, float sunY, float sunZ,
            float nightAmbient, float fade) {
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(BodyPipelines.RING);
        Minecraft minecraft = Minecraft.getInstance();
        if (pipeline == null || minecraft.level == null) {
            return;
        }
        double clock = SpaceSun.clock(minecraft.level);
        normalInSpace(clock, normalSpace);
        observer.spaceToLocal(normalSpace[0], normalSpace[1], normalSpace[2], normalLocal);
        ringRot.rotationTo(0.0F, 1.0F, 0.0F, (float) normalLocal[0], (float) normalLocal[1], (float) normalLocal[2]);
        ringModel.translation(bodyModel.m30(), bodyModel.m31(), bodyModel.m32())
                .scale((float) scale)
                .rotate(ringRot);
        ringMvp.set(projection).mul(FrameBob.matrix()).mul(viewRotationMatrix).mul(ringModel);
        float scaledPlanetR = (float) (planetRadius * scale);
        LAST_VIEW_PROJECTION.set(projection).mul(FrameBob.matrix()).mul(viewRotationMatrix);
        LAST_RING_MODEL.set(ringModel);
        lastScaledPlanetRadius = scaledPlanetR;
        PlanetDisc.clearLastSaturnRing();
        if (!enabled) {
            return;
        }
        if (mesh == null || meshPlanetRadius != planetRadius) {
            if (mesh != null) {
                mesh.close();
            }
            mesh = RingMesh.create(planetRadius);
            meshPlanetRadius = planetRadius;
        }
        if (ubo == null) {
            ubo = new MappableRingBuffer(() -> "SpaceHorizons ring UBO",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, UBO_SIZE);
        }

        float innerR = (float) (planetRadius * RingMesh.INNER_RATIO);
        float outerR = (float) (planetRadius * RingMesh.OUTER_RATIO);

        try (GpuBufferSlice.MappedView view = ubo.currentBuffer().map(false, true)) {
            Std140Builder.intoBuffer(view.data())
                    .putMat4f(ringMvp)
                    .putMat4f(ringModel)
                    .putVec4(sunX, sunY, sunZ, shadowEnabled ? nightAmbient : 1.0F)
                    .putVec4(marker ? -1.0F : fade, innerR, outerR, scaledPlanetR);
        }

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "SpaceHorizons saturn rings", main.getColorTextureView(), Optional.empty(),
                depth.getDepthTextureView(), OptionalDouble.empty())) {
            pass.pushDebugGroup(() -> "SpaceHorizons saturn rings");
            pass.setPipeline(pipeline);
            pass.setUniform(BodyPipelines.INFO_UNIFORM, ubo.currentBuffer());
            pass.setVertexBuffer(0, mesh.vertices().slice());
            pass.setIndexBuffer(mesh.indices(), IndexType.INT);
            pass.drawIndexed(mesh.indexCount(), 1, 0, 0, 0);
            pass.popDebugGroup();
        }
        ubo.rotate();
    }

    public void reset() {
        if (mesh != null) {
            mesh.close();
            mesh = null;
            meshPlanetRadius = -1.0;
        }
        if (ubo != null) {
            ubo.close();
            ubo = null;
        }
    }
}
