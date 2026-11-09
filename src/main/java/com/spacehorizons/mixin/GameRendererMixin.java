package com.spacehorizons.mixin;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacehorizons.client.FrameBob;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;

/**
 * Guarda, no começo de cada {@code renderLevel}, a matriz que o vanilla multiplica à projeção (balanço, tranco de dano, náusea): ver {@link FrameBob}.
 * É a mesma conta de {@code GameRenderer.renderLevel}, chamando os mesmos {@code bobHurt}/{@code bobView}.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow
    protected abstract void bobHurt(CameraRenderState cameraState, PoseStack poseStack);

    @Shadow
    protected abstract void bobView(CameraRenderState cameraState, PoseStack poseStack);

    @Shadow
    public abstract GameRenderState gameRenderState();

    /**
     * O foguete ainda chegando ao mundo novo: sem o assento dele a câmera aponta para outro lado. O mundo não é desenhado e o alvo principal, que o vanilla
     * já limpou, recebe de volta o último mundo guardado ({@link com.spacehorizons.client.rocket.ArrivalFrame}).
     */
    @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true)
    private void spacehorizons$holdArrival(CallbackInfo ci) {
        if (com.spacehorizons.client.rocket.RocketPilot.holdFrameForArrival()) {
            com.spacehorizons.client.rocket.ArrivalFrame.restore(net.minecraft.client.Minecraft.getInstance());
            ci.cancel();
        }
    }

    /** Fim do desenho do mundo, antes do HUD: guarda o quadro para a espera da chegada. */
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void spacehorizons$saveArrivalFrame(CallbackInfo ci) {
        com.spacehorizons.client.rocket.ArrivalFrame.save(net.minecraft.client.Minecraft.getInstance());
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void spacehorizons$frameBob(CallbackInfo ci) {
        GameRenderState game = this.gameRenderState();
        CameraRenderState cameraState = game.levelRenderState.cameraRenderState;
        OptionsRenderState options = game.optionsRenderState;
        PlayerRenderState player = game.levelRenderState.playerRenderState;
        PoseStack stack = new PoseStack();
        this.bobHurt(cameraState, stack);
        if (options.bobView) {
            this.bobView(cameraState, stack);
        }
        Matrix4f extra = new Matrix4f(stack.last().pose());
        float screenEffectScale = options.screenEffectScale;
        float spinning = Math.max(player.portalEffectIntensity, player.nauseaEffectIntensity) * (screenEffectScale * screenEffectScale);
        if (spinning > 0.0F) {
            float skew = 5.0F / (spinning * spinning + 5.0F) - spinning * 0.04F;
            skew *= skew;
            Vector3f axis = new Vector3f(0.0F, Mth.SQRT_OF_TWO / 2.0F, Mth.SQRT_OF_TWO / 2.0F);
            float angle = player.spinningEffectAngle * (float) (Math.PI / 180.0);
            extra.rotate(angle, axis);
            extra.scale(1.0F / skew, 1.0F, 1.0F);
            extra.rotate(-angle, axis);
        }
        FrameBob.set(extra);
    }
}
