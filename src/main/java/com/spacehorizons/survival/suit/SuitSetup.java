package com.spacehorizons.survival.suit;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.moonbase.room.PressurizedRooms;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.spec.ThermalSpec;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SunModel;
import com.spacehorizons.survival.oxygen.OxygenSetup;
import com.spacehorizons.survival.oxygen.OxygenSources;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Traje espacial (etapa 2A), lado servidor: a fonte de oxigênio do traje e o frio do vácuo.
 *
 * <ul>
 *   <li>Respirar: {@link SuitOxygenSource} entra no sistema de oxigênio como mais uma {@code OxygenSource}.</li>
 *   <li>Frio: no vácuo, sem as quatro peças, o jogador congela com o congelamento do vanilla (ver {@link SuitCold}).
 *       Vale a mesma regra do oxigênio: criativo, espectador e a regra de jogo {@code spacehorizons:vacuum_damage}
 *       desligada isentam.</li>
 * </ul>
 *
 * As peças do traje <b>não</b> entram na tag {@code minecraft:freeze_immune_wearables}: ali basta UMA peça para o
 * jogo considerar o jogador imune a congelar, o que contradiz a regra de "as quatro peças" no vácuo (e, por reduzir
 * {@code canFreeze()}, também desligaria o dano de congelar do vanilla com uma peça só).
 */
public final class SuitSetup {
    private SuitSetup() {
    }

    public static void init(IEventBus modEventBus) {
        SuitTriggers.register(modEventBus);
        // registrada depois da fonte de teste (fontes gratuitas primeiro): o traje só gasta tanque se nada mais cobre
        OxygenSources.register(new SuitOxygenSource());
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class,
                event -> SuitOxygenSource.forget(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> SuitOxygenSource.clear());
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                coldTick(player);
                heatTick(player);
                radiationTick(player);
                landingTick(player);
            }
        });
    }

    /** O dano de calor: tipo {@code spacehorizons:heat} (passa pela armadura, como o do vácuo). */
    public static final ResourceKey<DamageType> HEAT_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "heat"));

    /**
     * Temperatura do ambiente (°C) no ponto do jogador: a {@code temperature} do planeta ({@link ThermalSpec}) seguindo o sol local. NaN onde o
     * planeta não declara temperatura (Terra, Lua, Marte) ou fora de um planeta (espaço aberto, estaleiro).
     */
    public static double ambientCelsius(ServerLevel level, double x, double z) {
        PlanetDefinition planet = Planets.forLevel(level).orElse(null);
        ThermalSpec thermal = planet == null ? null : Planets.spec(planet).temperature().orElse(null);
        if (thermal == null) {
            return Double.NaN;
        }
        if (thermal.day() == thermal.night()) {
            return thermal.day();
        }
        double[] sun = new double[3];
        SunModel.localDirection(SolarSystem.skyBodyOf(planet), x, z, SpaceClock.ticks(level), sun);
        return SuitHeat.ambient(thermal.day(), thermal.night(), sun[1]);
    }

    /** Calor do planeta, depois do tick do jogador: dano a cada segundo sem o traje térmico onde faz mais de {@value SuitHeat#DANGER_CELSIUS} °C. */
    private static void heatTick(ServerPlayer player) {
        ServerLevel level = player.level();
        boolean enabled = OxygenSetup.isEnabled(level);
        boolean exempt = OxygenSetup.isExempt(player);
        if (!enabled || exempt) {
            return;
        }
        SuitPieces thermal = SuitGear.thermalPiecesOf(player);
        if (thermal.protectsFromCold()) {
            return;
        }
        double ambient = ambientCelsius(level, player.getX(), player.getZ());
        if (Double.isNaN(ambient) || ambient < SuitHeat.DANGER_CELSIUS) {
            return;
        }
        boolean sheltered = PressurizedRooms.breathableAt(level, BlockPos.containing(player.getEyePosition()));
        if (!SuitHeat.exposed(enabled, exempt, sheltered, thermal, ambient)) {
            return;
        }
        float damage = SuitHeat.damageAt(ambient, player.tickCount);
        if (damage > 0.0F) {
            player.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(HEAT_DAMAGE)), damage);
        }
    }

    /** O dano de radiação: tipo {@code spacehorizons:radiation} (passa pela armadura, como o do vácuo e o do calor). */
    public static final ResourceKey<DamageType> RADIATION_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "radiation"));

    /**
     * A radiação que SOBRA ao jogador agora (nível do lugar menos a blindagem do traje e do abrigo; ver {@link SuitRadiation}). 0 onde não há
     * radiação. Só lê o jogador: não fere (quem fere é {@link #radiationTick}).
     */
    public static double radiationEffective(ServerPlayer player) {
        double level = RadiationField.levelAt(player);
        if (level <= 0.0) {
            return 0.0;
        }
        double protection = SuitRadiation.protection(SuitGear.piecesOf(player), SuitGear.radiationPiecesOf(player));
        boolean sheltered = PressurizedRooms.breathableAt(player.level(), BlockPos.containing(player.getEyePosition()));
        return SuitRadiation.effective(level, protection, sheltered);
    }

    /** Radiação do lugar, depois do tick do jogador: um golpe a cada {@link SuitRadiation#intervalTicks} ticks conforme o nível que sobra. */
    private static void radiationTick(ServerPlayer player) {
        ServerLevel level = player.level();
        boolean enabled = OxygenSetup.isEnabled(level);
        boolean exempt = OxygenSetup.isExempt(player);
        if (!enabled || exempt) {
            return;
        }
        double effective = radiationEffective(player);
        if (!SuitRadiation.exposed(enabled, exempt, effective)) {
            return;
        }
        float damage = SuitRadiation.damageAt(effective, player.tickCount);
        if (damage > 0.0F) {
            player.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(RADIATION_DAMAGE)), damage);
        }
    }

    /** O primeiro pouso: a cada segundo, de pé na superfície de um corpo com parâmetros (não na Terra), dispara {@link SuitTriggers#BODY_LANDING}. */
    private static void landingTick(ServerPlayer player) {
        if (player.tickCount % 20 != 0 || !player.onGround()) {
            return;
        }
        PlanetDefinition planet = Planets.forLevel(player.level()).orElse(null);
        if (planet != null && !planet.id().equals(Planets.EARTH.id())) {
            SuitTriggers.BODY_LANDING.get().trigger(player, planet.id().getPath());
        }
    }

    /** Frio do vácuo, depois do tick do jogador (o vanilla já descontou o que descontou neste tick). */
    private static void coldTick(ServerPlayer player) {
        ServerLevel level = player.level();
        SuitPieces suit = SuitGear.piecesOf(player);
        boolean enabled = OxygenSetup.isEnabled(level);
        boolean exempt = OxygenSetup.isExempt(player);
        // o vácuo (mais caro) só é calculado para quem ainda pode sofrer o frio
        boolean vacuum = enabled && !exempt && !suit.protectsFromCold() && OxygenSetup.isInVacuum(player);
        if (!SuitCold.exposed(enabled, exempt, vacuum, suit)) {
            return;
        }
        int required = player.getTicksRequiredToFreeze();
        int frozen = SuitCold.nextFrozenTicks(player.getTicksFrozen(), required);
        player.setTicksFrozen(frozen);
        float damage = SuitCold.damageAt(frozen, required, player.tickCount);
        if (damage > 0.0F) {
            player.hurtServer(level, player.damageSources().freeze(), damage);
        }
    }
}
