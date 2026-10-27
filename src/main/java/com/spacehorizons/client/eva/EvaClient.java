package com.spacehorizons.client.eva;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.ship.eva.EvaJet;
import com.spacehorizons.ship.eva.EvaSetup;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import com.spacehorizons.ship.eva.EvaSetup;
import com.spacehorizons.space.flight.V3;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * O movimento do jogador na EVA (fase 2c, lado do cliente): o vanilla freia o jogador no ar a cada tick; aqui a velocidade é guardada e
 * posta de volta antes do movimento, então ela só muda pelo jato ({@link EvaJet}). Teclas: WASD no plano da câmera, espaço sobe,
 * Shift desce. Com o jato ligado, cada tick com impulso manda um {@link EvaSetup.EvaJetPayload} ao servidor (que gasta o oxigênio).
 *
 * <p>Fora da EVA, ou ao trocar de dimensão, a velocidade guardada some e o vanilla volta a valer.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID, value = Dist.CLIENT)
public final class EvaClient {
    /** A velocidade inercial atual (blocos por tick); null fora da EVA. */
    private static @Nullable V3 velocity;
    /** A dimensão em que a velocidade foi guardada: mudou, a velocidade é de outro lugar. */
    private static @Nullable ResourceKey<Level> level;

    private EvaClient() {
    }

    /** A velocidade inercial guardada (blocos por tick), ou null fora da EVA. Para o autoteste e o painel. */
    public static @Nullable V3 velocity() {
        return velocity;
    }

    /** Eixos do jogador no mundo para as teclas: frente e lado no plano da câmera, cima por espaço e Shift. */
    static V3 command(float yRot, Input in) {
        double rad = Math.toRadians(yRot);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        double rx = -Math.cos(rad);
        double rz = -Math.sin(rad);
        double forward = (in.forward() ? 1.0 : 0.0) - (in.backward() ? 1.0 : 0.0);
        double side = (in.right() ? 1.0 : 0.0) - (in.left() ? 1.0 : 0.0);
        double up = (in.jump() ? 1.0 : 0.0) - (in.shift() ? 1.0 : 0.0);
        return new V3(rx * side + fx * forward, up, rz * side + fz * forward);
    }

    /** Velocidade que o servidor mandou na última troca, ainda não aplicada (a aplicação é no próximo tick de entrada). */
    private static @Nullable V3 arrival;

    /** Recebe a velocidade da troca (mesmo padrão de {@code RocketDesignClient}). */
    @SubscribeEvent
    static void onRegisterHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(EvaSetup.EvaVelocityPayload.TYPE, (payload, context) ->
                arrival = new V3(payload.vx(), payload.vy(), payload.vz()));
    }

    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || event.getEntity() != player) {
            return;
        }
        EvaSetup.EvaState state = player.getData(EvaSetup.EVA);
        if (!state.eva()) {
            velocity = null;
            level = null;
            arrival = null;
            return;
        }
        if (arrival != null) {
            // a troca trouxe a velocidade do servidor: ela é a fonte única (o jogador chega com a da nave, não com a parada)
            velocity = arrival;
            arrival = null;
            level = player.level().dimension();
        } else if (velocity == null || level != player.level().dimension()) {
            Vec3 dm = player.getDeltaMovement();
            velocity = new V3(dm.x, dm.y, dm.z);
            level = player.level().dimension();
        }
        V3 command = command(player.getYRot(), event.getInput().keyPresses);
        boolean jet = state.jet() && EvaJet.strength(command) > 0.0;
        if (jet) {
            velocity = EvaJet.step(velocity, command);
            ClientPacketDistributor.sendToServer(EvaSetup.EvaJetPayload.INSTANCE);
        }
        player.setDeltaMovement(new Vec3(velocity.x(), velocity.y(), velocity.z()));
    }
}
