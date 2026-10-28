package com.spacehorizons.client.eva;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.ship.eva.EvaJet;
import com.spacehorizons.ship.eva.EvaLink;
import com.spacehorizons.ship.eva.EvaSetup;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.V3;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * O movimento do jogador na EVA (fase 2c, lado do cliente; o cliente é a autoridade do movimento, como no vanilla).
 *
 * <p>Fora da nave (espaço longe da nave, ou o estaleiro fora das caixas) a velocidade absoluta é guardada e posta de volta antes do
 * movimento, então só muda pelo jato ({@link EvaJet}). Ligado à nave ({@link EvaLink}, espaço a menos de 512 blocos), o estado é a posição
 * e a velocidade RELATIVAS à nave: a cada tick integra o jato e a deriva em {@code rel}, põe o jogador em {@code pose + atitude·rel} (a pose
 * é o último pacote da nave, extrapolado ao tick atual) e manda {@code rel/relVel} ao servidor ({@link EvaSetup.EvaJetPayload}).
 * Teclas: WASD no plano da câmera, espaço sobe, Shift desce.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID, value = Dist.CLIENT)
public final class EvaClient {
    /** A velocidade absoluta atual (blocos por tick) fora da ligação; null fora da EVA. */
    private static @Nullable V3 velocity;
    /** A dimensão em que a velocidade foi guardada: mudou, a velocidade é de outro lugar. */
    private static @Nullable ResourceKey<Level> level;
    /** A pose da nave do último pacote ligado; null quando solto. */
    private static EvaLink.@Nullable Frame frame;
    /** A posição e a velocidade relativas à nave (a conta do cliente); null quando solto. */
    private static EvaLink.@Nullable Rel link;
    /** Quantos ticks se passaram desde o pacote da pose (para extrapolar a pose até o tick atual). */
    private static int age;
    /** O último pacote de ligação do servidor, à espera do nível certo ({@link EvaSetup.EvaLinkPayload#space}). */
    private static volatile EvaSetup.@Nullable EvaLinkPayload arrival;

    private EvaClient() {
    }

    /** A velocidade absoluta guardada (blocos por tick), ou null fora da EVA. Para o autoteste e o painel. */
    public static @Nullable V3 velocity() {
        return velocity;
    }

    /** A posição e a velocidade relativas à nave (eixos do estaleiro), ou null fora da ligação. Para o autoteste e o painel. */
    public static EvaLink.@Nullable Rel relative() {
        return link;
    }

    /** A pose da nave do último pacote ligado, ou null fora da ligação. Para o autoteste. */
    public static EvaLink.@Nullable Frame frame() {
        return frame;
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

    /** Recebe o estado de ligação do servidor (a aplicação é no próximo tick de entrada, no nível certo). */
    @SubscribeEvent
    static void onRegisterHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(EvaSetup.EvaLinkPayload.TYPE, (payload, context) -> arrival = payload);
    }

    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || event.getEntity() != player) {
            return;
        }
        EvaSetup.EvaState state = player.getData(EvaSetup.EVA);
        // quem voa no criativo ou é espectador não está em EVA: o voo do vanilla o move (ver EvaTransfers)
        if (!state.eva() || player.getAbilities().flying || player.isSpectator()) {
            velocity = null;
            level = null;
            arrival = null;
            frame = null;
            link = null;
            return;
        }
        ResourceKey<Level> dim = player.level().dimension();
        if (level != dim) {
            level = dim;
            velocity = null;
            frame = null;
            link = null;
        }
        EvaSetup.EvaLinkPayload in = arrival;
        if (in != null && in.space() == SpaceDimension.is(player.level())) {
            arrival = null;
            apply(in);
        }
        if (velocity == null) {
            // no estaleiro o passo de quem sai andando da caixa; no espaço, parado: quem chega por teleporte ou descendo de um foguete traz um
            // getDeltaMovement que não é velocidade de EVA (e, sem atrito, o levaria embora); a velocidade da correia vem no pacote de ligação
            Vec3 dm = SpaceDimension.is(player.level()) ? Vec3.ZERO : player.getDeltaMovement();
            velocity = new V3(dm.x, dm.y, dm.z);
        }
        V3 command = command(player.getYRot(), event.getInput().keyPresses);
        boolean jet = state.jet() && EvaJet.strength(command) > 0.0;
        if (frame != null && link != null) {
            linkedTick(player, frame, link, jet, command);
            return;
        }
        if (jet) {
            velocity = EvaJet.step(velocity, command);
            ClientPacketDistributor.sendToServer(new EvaSetup.EvaJetPayload(false, true, V3.ZERO, V3.ZERO));
        }
        player.setDeltaMovement(new Vec3(velocity.x(), velocity.y(), velocity.z()));
    }

    /**
     * Um pacote do servidor: ligado, guarda a pose (e, se é a entrada, a posição relativa dele); solto, a velocidade vem junto quando volta ao
     * estaleiro (a nave ali está parada, então é a absoluta).
     */
    private static void apply(EvaSetup.EvaLinkPayload in) {
        if (in.linked()) {
            frame = in.frame();
            age = 0;
            if (in.reset() || link == null) {
                link = in.link();
            }
            return;
        }
        if (in.reset()) {
            velocity = in.link().relVel();
        }
        frame = null;
        link = null;
    }

    /**
     * Um tick ligado: o jato e a deriva em {@code rel}, a posição do jogador na pose extrapolada mais a atitude vezes {@code rel}, e a velocidade
     * absoluta (guardada para o caso de soltar). Manda o relativo ao servidor.
     */
    private static void linkedTick(LocalPlayer player, EvaLink.Frame pose, EvaLink.Rel rel, boolean jet, V3 command) {
        EvaLink.Frame now = pose.advanced(age);
        age++;
        // o comando é do mundo (teclas pela câmera); o jato e a velocidade relativa são nos eixos do estaleiro
        V3 relVel = jet ? EvaJet.step(rel.relVel(), pose.worldToYard(rel.rel(), command)) : rel.relVel();
        V3 newRel = rel.rel().plus(relVel);
        link = new EvaLink.Rel(newRel, relVel);
        FrameBridge.Local l = now.at(newRel, relVel);
        Vec3 pos = player.position();
        player.setDeltaMovement(new Vec3(l.x() - pos.x, l.y() - pos.y, l.z() - pos.z));
        velocity = new V3(l.vx(), l.vy(), l.vz());
        ClientPacketDistributor.sendToServer(new EvaSetup.EvaJetPayload(true, jet, newRel, relVel));
    }
}
