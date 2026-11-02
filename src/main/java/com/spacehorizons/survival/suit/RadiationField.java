package com.spacehorizons.survival.suit;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.spec.RadiationSpec;
import com.spacehorizons.rocket.FlightMachine;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.ship.deck.DeckCrew;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.flight.FlightState;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * O nível de radiação do lugar do jogador (F5 dos planetas distantes, D11; escala em {@link SuitRadiation}): o da superfície de um planeta vem
 * do {@code "radiation"} do JSON dele; no ESPAÇO vem do corpo da física de voo do foguete (ou da nave) em que o jogador está. Júpiter não tem
 * JSON (D6): o cinturão tem nível {@value #JUPITER_BELT_LEVEL} até {@value #JUPITER_BELT_RADIUS} blocos do centro e cai com o inverso do
 * quadrado da distância depois. Dentro da esfera de uma lua o nível é o da superfície dela (o cinturão é maior que qualquer esfera de lua).
 */
public final class RadiationField {
    /** Nível do cinturão de Júpiter e a distância do centro (blocos) até onde ele vale cheio. */
    public static final double JUPITER_BELT_LEVEL = 4.0;
    public static final double JUPITER_BELT_RADIUS = 1_500_000.0;

    private RadiationField() {
    }

    /** O nível de radiação da superfície de um planeta (0 onde o JSON não declara). */
    public static double surfaceLevel(PlanetDefinition planet) {
        return Planets.hasSpec(planet) ? Planets.spec(planet).radiation().map(RadiationSpec::level).orElse(0.0) : 0.0;
    }

    /** O nível a {@code distanceFromCenter} blocos do centro do corpo {@code body} (em voo). */
    public static double levelAround(SolarSystem.Body body, double distanceFromCenter) {
        if (body == SolarSystem.JUPITER) {
            double ratio = JUPITER_BELT_RADIUS / Math.max(distanceFromCenter, 1.0);
            return JUPITER_BELT_LEVEL * Math.min(1.0, ratio * ratio);
        }
        return surfaceLevel(body.planet());
    }

    /** O foguete (ou a nave) em que o jogador está: sentado nele ou em pé no convés. */
    private static @Nullable RocketEntity rocketOf(ServerPlayer player) {
        if (player.getVehicle() instanceof RocketEntity rocket) {
            return rocket;
        }
        DeckCrew.Member member = DeckCrew.member(player.getUUID());
        return member != null && player.level() instanceof ServerLevel level && level.getEntity(member.rocketUuid()) instanceof RocketEntity rocket
                ? rocket : null;
    }

    /** O nível de radiação onde o jogador está agora: a superfície do planeta da dimensão, ou o corpo do voo no espaço (0 se não se sabe). */
    public static double levelAt(ServerPlayer player) {
        Level level = player.level();
        var planet = Planets.forLevel(level);
        if (planet.isPresent()) {
            return surfaceLevel(planet.get());
        }
        if (!SpaceDimension.is(level)) {
            return 0.0;
        }
        RocketEntity rocket = rocketOf(player);
        FlightMachine.Snapshot snapshot = rocket == null ? null : rocket.flight().snapshot();
        FlightState state = snapshot == null ? null : snapshot.state();
        return state == null ? 0.0 : levelAround(state.body(), state.r().length());
    }
}
