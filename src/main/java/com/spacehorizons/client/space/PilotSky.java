package com.spacehorizons.client.space;

import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.ship.deck.PoseBlend;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * O céu de quem está sentado no foguete, na MESMA linha do tempo do casco e da câmera. A câmera do piloto gira pela atitude que o servidor
 * manda; o céu (estrelas, Terra, Lua) é desenhado pelo relógio do mundo e pela posição virtual do foguete. Com o servidor atrasado pela carga o
 * relógio do mundo no cliente anda em dentes de serra (o servidor o corrige a cada segundo) e a atitude chega aos trancos, cada um num tempo
 * diferente: o céu tremia em relação ao foguete. Aqui, enquanto a linha do tempo do foguete vale ({@link RocketEntity#smoothSky}), o relógio
 * e a posição do céu saem dela, do mesmo tick do servidor da atitude mostrada, e os dois andam juntos e sem tranco. Quando a linha do tempo liga
 * ou desliga a diferença entre as duas fontes é guardada e desce a zero ({@link PoseBlend}), como a do casco, para o céu não dar um pulo.
 */
public final class PilotSky {
    /** Ticks do cliente que a mistura de uma troca de fonte do céu leva a descer a zero (a mesma do casco, {@link RocketEntity#SEAM_BLEND_TICKS}). */
    private static final double BLEND_TICKS = RocketEntity.SEAM_BLEND_TICKS;

    private static final PoseBlend CLOCK_BLEND = new PoseBlend();
    private static final PoseBlend POSITION_BLEND = new PoseBlend();
    private static int clockRocket = -1;
    private static boolean clockOn;
    private static double clockDrawn = Double.NaN;
    private static int positionRocket = -1;
    private static boolean positionOn;
    private static final Vector3d POSITION_DRAWN = new Vector3d(Double.NaN, 0.0, 0.0);

    /** Diagnóstico do autoteste ({@code pilotsky}): o relógio do mundo e o da linha do tempo (NaN sem ela) do último quadro. */
    public static volatile double diagVanilla = Double.NaN;
    public static volatile double diagSmooth = Double.NaN;

    private PilotSky() {
    }

    /** O foguete em que a câmera do jogador local está sentada, ou null. */
    private static @Nullable RocketEntity rocket() {
        Minecraft mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        return camera != null && camera == mc.player && camera.getVehicle() instanceof RocketEntity r ? r : null;
    }

    /** O relógio do céu deste quadro: o do mundo ({@code vanilla}) ou, com o piloto sentado e a linha do tempo valendo, o do tick do servidor da atitude. */
    public static double clock(double vanilla) {
        RocketEntity rocket = rocket();
        if (rocket == null) {
            clockRocket = -1;
            clockOn = false;
            clockDrawn = Double.NaN;
            return vanilla;
        }
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double tick = rocket.clientTickAt(partial);
        double[] sky = rocket.smoothSky(tick);
        boolean on = sky != null;
        double natural = on ? sky[3] : vanilla;
        diagVanilla = vanilla;
        diagSmooth = on ? sky[3] : Double.NaN;
        if (clockRocket != rocket.getId()) {
            clockRocket = rocket.getId();
            clockOn = on;
            CLOCK_BLEND.clear();
        } else if (on != clockOn) {
            clockOn = on;
            // ao ligar, o casco mistura da atitude do vanilla (a do último tick recebido) à da linha do tempo: o céu mistura do relógio dessa atitude ao
            // dela, e a estrela fica no mesmo lugar da tela durante a mistura; ao desligar, do que estava desenhado ao relógio do mundo
            double from = on && !Double.isNaN(rocket.latestPoseClock()) ? rocket.latestPoseClock() : clockDrawn;
            if (!Double.isNaN(from)) {
                CLOCK_BLEND.beginPosition(tick, BLEND_TICKS, new Vector3d(from, 0.0, 0.0), new Vector3d(natural, 0.0, 0.0));
            }
        }
        double drawn = natural;
        if (CLOCK_BLEND.positionActive(tick)) {
            drawn = CLOCK_BLEND.position(tick, new Vector3d(natural, 0.0, 0.0), new Vector3d()).x;
        }
        clockDrawn = drawn;
        return drawn;
    }

    /**
     * A posição real do foguete no espaço (em I) neste quadro: a da linha do tempo do foguete, no mesmo tick do servidor da atitude, ou a do vanilla
     * (interpolação entre ticks do cliente); null se ele não está estacionado.
     */
    public static @Nullable Vec3 virtualPosition(RocketEntity rocket, float partial) {
        Vec3 vanilla = rocket.virtualSpacePosition(partial);
        if (vanilla == null) {
            return null;
        }
        double tick = rocket.clientTickAt(partial);
        double[] sky = rocket.smoothSky(tick);
        boolean on = sky != null && !Double.isNaN(sky[0]);
        Vector3d natural = on ? new Vector3d(sky[0], sky[1], sky[2]) : new Vector3d(vanilla.x, vanilla.y, vanilla.z);
        if (positionRocket != rocket.getId()) {
            positionRocket = rocket.getId();
            positionOn = on;
            POSITION_BLEND.clear();
        } else if (on != positionOn) {
            positionOn = on;
            if (!Double.isNaN(POSITION_DRAWN.x)) {
                POSITION_BLEND.beginPosition(tick, BLEND_TICKS, POSITION_DRAWN, natural);
            }
        }
        Vector3d drawn = POSITION_BLEND.positionActive(tick) ? POSITION_BLEND.position(tick, natural, new Vector3d()) : natural;
        POSITION_DRAWN.set(drawn);
        return new Vec3(drawn.x, drawn.y, drawn.z);
    }
}
