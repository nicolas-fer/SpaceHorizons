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

    private @Nullable RingMesh mesh;
    private double meshPlanetRadius = -1.0;
    private @Nullable MappableRingBuffer ubo;
    private final Matrix4f ringModel = new Matrix4f();
    private final Matrix4f ringMvp = new Matrix4f();

    public void draw(RenderTarget main, TextureTarget depth, Matrix4fc projection, Matrix4fc viewRotationMatrix,
            Matrix4fc bodyModel, double planetRadius, double scale, float sunX, float sunY, float sunZ,
            float nightAmbient, float fade) {
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(BodyPipelines.RING);
        if (!enabled || pipeline == null) {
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

        ringModel.set(bodyModel).rotateX(TILT_RADIANS);
        ringMvp.set(projection).mul(FrameBob.matrix()).mul(viewRotationMatrix).mul(ringModel);

        float innerR = (float) (planetRadius * RingMesh.INNER_RATIO);
        float outerR = (float) (planetRadius * RingMesh.OUTER_RATIO);
        float scaledPlanetR = (float) (planetRadius * scale);

        try (GpuBufferSlice.MappedView view = ubo.currentBuffer().map(false, true)) {
            Std140Builder.intoBuffer(view.data())
                    .putMat4f(ringMvp)
                    .putMat4f(ringModel)
                    .putVec4(sunX, sunY, sunZ, nightAmbient)
                    .putVec4(fade, innerR, outerR, scaledPlanetR);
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
