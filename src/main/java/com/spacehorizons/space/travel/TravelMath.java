package com.spacehorizons.space.travel;

import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceFrame;

/**
 * Contas puras da viagem (sem classes de render nem de rede): direção da câmera, velocidade de voo por altitude e
 * o ponto de referência de cada corpo. Tudo em double, no estilo do SpaceFrame.
 */
public final class TravelMath {
    /** Velocidade de voo padrão do criativo (Abilities.flyingSpeed). */
    public static final float BASE_FLYING_SPEED = 0.05F;
    /** Abaixo desta altitude (sobre o nível do mar) o voo é o normal do jogo. */
    public static final double BOOST_START_ALTITUDE = 800.0;
    /** Teto do multiplicador de velocidade (atingido a BOOST_MAX * BOOST_START_ALTITUDE = 320.000 blocos; a Lua está a 600.000). */
    public static final double BOOST_MAX = 400.0;
    /** Passo de quantização do multiplicador: evita um pacote de habilidades a cada tick durante a subida. */
    public static final double BOOST_STEP = 0.25;
    /**
     * Acima desta altitude o servidor deixa de aplicar o "moved too quickly" do vanilla (passos grandes por tick são
     * esperados no voo rápido e no piloto automático).
     */
    public static final double MOVEMENT_CHECK_ALTITUDE = 128.0;

    private TravelMath() {
    }

    /**
     * Multiplicador da velocidade de voo pela altitude: 1 até {@link #BOOST_START_ALTITUDE}, depois proporcional à
     * altitude, com teto. Quantizado em {@link #BOOST_STEP}.
     */
    public static double flightSpeedMultiplier(double altitude) {
        if (!(altitude > BOOST_START_ALTITUDE)) {
            return 1.0;
        }
        double raw = Math.min(BOOST_MAX, altitude / BOOST_START_ALTITUDE);
        return Math.max(1.0, Math.round(raw / BOOST_STEP) * BOOST_STEP);
    }

    /** Altitude (blocos sobre o nível do mar do corpo) até a qual uma nave no espaço aberto "pertence" ao corpo: a de saída da dimensão dele. */
    public static final double EXIT_ALTITUDE_EARTH = 5_000.0;

    /**
     * Altitude de saída da dimensão de um corpo para o espaço aberto: {@link #EXIT_ALTITUDE_EARTH} escalada pelo raio, como
     * as altitudes da malha orbital (Terra 5.000, Lua 1.250): o que importa é a altitude em relação ao raio.
     */
    public static double exitAltitude(SolarSystem.Body body) {
        return EXIT_ALTITUDE_EARTH * body.planet().radius() / SolarSystem.EARTH.planet().radius();
    }

    /**
     * Altitude (blocos) do ponto do espaço (sx, sy, sz) sobre a superfície do corpo, no instante {@code clock}: a distância
     * ao centro menos o raio (negativa dentro do corpo).
     */
    public static double altitudeOver(SolarSystem.Body body, double clock, double sx, double sy, double sz) {
        SolarSystem.Pose pose = body.poseAt(clock);
        double dx = sx - pose.x();
        double dy = sy - pose.y();
        double dz = sz - pose.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz) - body.planet().radius();
    }

    /** Corpo de superfície mais próxima do ponto do espaço (sx, sy, sz) no instante {@code clock}. */
    public static SolarSystem.Body nearestBody(double clock, double sx, double sy, double sz) {
        SolarSystem.Body best = SolarSystem.BODIES.get(0);
        double bestAltitude = Double.MAX_VALUE;
        for (SolarSystem.Body body : SolarSystem.BODIES) {
            double altitude = altitudeOver(body, clock, sx, sy, sz);
            if (altitude < bestAltitude) {
                bestAltitude = altitude;
                best = body;
            }
        }
        return best;
    }

    /** Vetor unitário de olhar (eixos do Minecraft: x=east, y=up, z=north) para yaw/pitch em graus. */
    public static void lookVector(float yRot, float xRot, double[] out) {
        double yaw = Math.toRadians(yRot);
        double pitch = Math.toRadians(xRot);
        double cosPitch = Math.cos(pitch);
        out[0] = -Math.sin(yaw) * cosPitch;
        out[1] = -Math.sin(pitch);
        out[2] = Math.cos(yaw) * cosPitch;
    }

    /** Yaw em graus (-180, 180] de um vetor com componentes horizontais (x, z). */
    public static float yawOf(double x, double z) {
        return (float) Math.toDegrees(Math.atan2(-x, z));
    }

    /** Pitch em graus de um vetor unitário com componente vertical y. */
    public static float pitchOf(double y) {
        return (float) Math.toDegrees(-Math.asin(Math.max(-1.0, Math.min(1.0, y))));
    }

    /**
     * Leva x para [-C/2, C/2): o intervalo que o wrap em X do planeta considera válido. No cubo-esfera não há costura em X: o x que
     * vem de {@code SpaceFrame.fromBodyFixed} já é canônico (dentro da face), então passa sem mudar; um ponto qualquer do plano
     * (que pode estar na zona fantasma) vai por {@link #normalizePoint}.
     */
    public static double normalizeX(SolarSystem.Body body, double x) {
        if (PlanetGeometries.isCube(body.planet())) {
            return x;
        }
        double c = body.planet().circumferenceBlocks();
        double half = c / 2.0;
        double r = (x + half) % c;
        if (r < 0) {
            r += c;
        }
        return r - half;
    }

    /**
     * Leva um ponto qualquer do plano da dimensão ao canônico da mesma direção da esfera (a emenda: no cilindro, x embrulhado; no
     * cubo, a face certa). out = {x, z}. Pode ser a mesma matriz da entrada não: passe uma separada.
     */
    public static void normalizePoint(SolarSystem.Body body, double x, double z, double[] out) {
        PlanetGeometries.of(body.planet()).normalize(x, z, out);
    }

    /**
     * Ponto (x, z) da superfície do corpo voltado para o corpo de referência dele, já em [-C/2, C/2) e no centro do bloco.
     * out = {x, z}. Uma lua se volta para o PAI (a Lua para a Terra, Io para Júpiter, Titã para Saturno), mesmo que outro corpo
     * esteja mais perto; um planeta se volta para o corpo mais próximo. O pai de um planeta (o Sol) não vale: a pose de
     * referência dele é a origem, a mesma da Terra, o vetor seria zero e, no cubo, o ponto cairia no polo norte. Independe do
     * tempo: a Lua tem rotação sincronizada (o ponto voltado para a Terra é sempre o mesmo, lon=π) e a Terra, que não gira
     * neste referencial, usa o spawn como ponto "de casa" (a configuração de referência, com a Lua no zênite dele).
     */
    public static void facingPoint(SolarSystem.Body body, double[] out) {
        SolarSystem.Body nearest = body.parent() == SolarSystem.SUN ? null : body.parent();
        if (nearest == null) {
            double best = Double.MAX_VALUE;
            for (SolarSystem.Body other : SolarSystem.BODIES) {
                if (other == body) {
                    continue;
                }
                double dx = other.x() - body.x();
                double dy = other.y() - body.y();
                double dz = other.z() - body.z();
                double d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    nearest = other;
                }
            }
        }
        double[] local = new double[3];
        if (nearest != null) {
            SpaceFrame.fromSpace(body, nearest.x(), nearest.y(), nearest.z(), local);
        }
        out[0] = Math.floor(normalizeX(body, local[0])) + 0.5;
        out[1] = Math.floor(local[2]) + 0.5;
    }
}
