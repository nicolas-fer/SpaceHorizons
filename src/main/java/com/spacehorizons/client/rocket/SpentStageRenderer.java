package com.spacehorizons.client.rocket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.rocket.stage.SpentStageEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public class SpentStageRenderer extends EntityRenderer<SpentStageEntity, RocketRenderState> {
    public SpentStageRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public RocketRenderState createRenderState() {
        return new RocketRenderState();
    }

    @Override
    public void extractRenderState(SpentStageEntity entity, RocketRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        RocketPortrait portrait = entity.portrait();
        state.mesh = portrait.isEmpty() ? null : RocketRenderer.MESHES.get(portrait);
        state.orientation.set(entity.attitude());
        state.pivot.set(entity.pivotLocal());
        state.highlightPos = null;
        state.highlightBoxes = null;
        state.blockEntities.clear();
    }

    @Override
    public void submit(RocketRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.mesh != null) {
            poseStack.pushPose();
            poseStack.rotate(state.orientation);
            poseStack.translate(-state.pivot.x, -state.pivot.y, -state.pivot.z);
            for (PortraitMesh.Layer layer : state.mesh.layers()) {
                collector.submitCustomGeometry(poseStack, layer.renderType(), (pose, buffer) -> layer.replay(pose, buffer, state.lightCoords));
            }
            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }
}
