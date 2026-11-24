package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.content.ModItems;
import com.spacehorizons.moonbase.machine.HeliumCollection;
import com.spacehorizons.moonbase.machine.MachineStatus;
import com.spacehorizons.moonbase.machine.MoonBlockEntity;
import com.spacehorizons.rocket.EngineChargeBlockEntity;
import com.spacehorizons.ship.ShipBuilder;
import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.survival.fuel.FuelCanisterItem;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Só em dev: as conferências do autoteste {@code -PshOnly=helium3collector} (o roteiro fica no AutoTest): D12 da F5 dos planetas distantes, o
 * coletor de hélio-3. Quatro naves de voo, cada uma com um coletor e uma bateria dentro da sala da ponte: órbita baixa de Júpiter (coleta),
 * órbita da Terra (não), Júpiter bem acima da faixa (não) e órbita baixa de Io, dentro da esfera de uma lua (não). Depois o galão e o motor de
 * fusão encostado, que recebem o hélio-3 do tanque.
 */
final class Helium3CollectorDevtest {
    private static final String TAG = "[AUTOTEST] HELIUM3COLLECTOR ";
    private static final String[] NAMES = {"jupiter_baixa", "terra", "jupiter_alta", "io_baixa"};
    private static final int BATTERY_FE = 200_000;
    private static int passed;
    private static int failed;
    private static long startTick;
    private static final List<BlockPos> COLLECTORS = new ArrayList<>();
    private static final List<BlockPos> BATTERIES = new ArrayList<>();
    private static long engineStart;

    private Helium3CollectorDevtest() {
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK {} {}: {}", ok ? "PASSOU" : "FALHOU", name, detail);
    }

    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    /** O bloco e as traduções estão no jogo. */
    static void checkRegistry() {
        boolean block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "helium3_collector"));
        check("bloco_registrado", block, "helium3_collector " + (block ? "existe" : "falta"));
        var language = net.minecraft.locale.Language.getInstance();
        for (String key : List.of("block.spacehorizons.helium3_collector", "message.spacehorizons.helium3_collector",
                "message.spacehorizons.helium3_collector.status.working", "message.spacehorizons.helium3_collector.status.wrong_planet",
                "jei.spacehorizons.info.helium3_collector")) {
            check("traducao_" + key, language.has(key), key);
        }
    }

    /** Põe cada nave em sua órbita e o coletor (com a bateria encostada) dentro dela. */
    static void setup(Minecraft mc) {
        ShipDevtest.onServer(mc, server -> {
            ServerLevel yard = ShipYard.level(server);
            List<ShipRecord> ships = ShipRegistry.get(server).all().stream().sorted(Comparator.comparingInt(ShipRecord::id)).toList();
            check("quatro_naves_de_voo", ships.size() == 4 && ships.stream().allMatch(ShipRecord::flies), "naves=" + ships.size());
            double clock = SpaceClock.ticks(server.overworld());
            SolarSystem.Body[] bodies = {SolarSystem.JUPITER, null, SolarSystem.JUPITER, SolarSystem.IO};
            double[] altitudes = {5_000.0, 0.0, 100_000.0, 5_000.0};
            for (int i = 0; i < ships.size() && i < 4; i++) {
                ShipRecord ship = ships.get(i);
                ShipFlightTicker.Live live = ShipFlightTicker.live(ship.id());
                if (live == null) {
                    check("voo_vivo_" + NAMES[i], false, "a nave " + ship.id() + " não tem voo vivo");
                    continue;
                }
                if (bodies[i] != null) {
                    FlightState orbit = ShipFlight.circularOrbit(bodies[i], clock, new V3(1.0, 0.0, 0.0), altitudes[i], live.state().orbit().fuelMb());
                    ShipFlightTicker.devtestSetState(ship.id(), live.state().withOrbit(orbit));
                }
                BlockPos at = ShipBuilder.flightLayout(ship.box()).hall();
                yard.setBlockAndUpdate(at, ModBlocks.HELIUM3_COLLECTOR.get().defaultBlockState());
                yard.setBlockAndUpdate(at.east(), ModBlocks.BATTERY.get().defaultBlockState());
                if (yard.getBlockEntity(at.east()) instanceof MoonBlockEntity battery) {
                    battery.setEnergy(BATTERY_FE);
                }
                COLLECTORS.add(at);
                BATTERIES.add(at.east());
                FlightState now = ShipFlightTicker.live(ship.id()).state().orbit();
                SpaceHorizons.LOGGER.info(TAG + "{}: nave {} corpo={} altitude={} faixa de coleta 0 a {}", NAMES[i], ship.id(), now.body().planet().id().getPath(),
                        Math.round(now.altitude()), Math.round(HeliumCollection.ceilingAltitude()));
            }
            startTick = yard.getGameTime();
            return null;
        });
    }

    /** Só a órbita baixa de Júpiter junta hélio-3 (a 2 mB por tick, gastando 30 FE por tick); nas outras três o tanque fica em zero. */
    static void checkCollecting(Minecraft mc) {
        ShipDevtest.onServer(mc, server -> {
            ServerLevel yard = ShipYard.level(server);
            long elapsed = yard.getGameTime() - startTick;
            check("tempo_de_coleta_suficiente", elapsed >= 150, "ticks=" + elapsed);
            for (int i = 0; i < COLLECTORS.size(); i++) {
                if (!(yard.getBlockEntity(COLLECTORS.get(i)) instanceof MoonBlockEntity be) || !(yard.getBlockEntity(BATTERIES.get(i)) instanceof MoonBlockEntity battery)) {
                    check("bloco_" + NAMES[i], false, "o coletor ou a bateria sumiu (chunk descarregado?)");
                    continue;
                }
                int spent = BATTERY_FE - battery.energy() - be.energy();      // energia que saiu do conjunto bateria + coletor
                SpaceHorizons.LOGGER.info(TAG + "{}: tanque {} mB, situação {}, energia gasta {} FE em {} ticks", NAMES[i], be.fluidMb(), be.status(), spent, elapsed);
                if (i == 0) {
                    int low = HeliumCollection.PER_TICK_MB * (int) (elapsed - 25);
                    int high = HeliumCollection.PER_TICK_MB * (int) elapsed + 4;
                    check("jupiter_baixa_coleta", be.fluidMb() >= low && be.fluidMb() <= high, "tanque " + be.fluidMb() + " mB (esperado de " + low + " a " + high + ")");
                    check("jupiter_baixa_situacao", be.status() == MachineStatus.WORKING, "situação " + be.status());
                    int minSpent = HeliumCollection.POWER_PER_TICK * (int) (elapsed - 25);
                    int maxSpent = HeliumCollection.POWER_PER_TICK * (int) (elapsed + 4);
                    check("jupiter_baixa_gasta_energia", spent >= minSpent && spent <= maxSpent, "gastou " + spent + " FE (esperado de " + minSpent + " a " + maxSpent + ")");
                } else {
                    check(NAMES[i] + "_nao_coleta", be.fluidMb() == 0, "tanque " + be.fluidMb() + " mB (esperado 0)");
                    check(NAMES[i] + "_situacao_fora_da_faixa", be.status() == MachineStatus.WRONG_PLANET, "situação " + be.status());
                    check(NAMES[i] + "_nao_gasta_energia", spent == 0, "gastou " + spent + " FE (esperado 0: a energia só passa da bateria ao buffer)");
                }
            }
            return null;
        });
    }

    /** O galão de hélio-3 recebe o tanque do coletor de Júpiter; o de hidrogênio e o coletor sem hélio-3 não dão nada. */
    static void checkCanister(Minecraft mc) {
        ShipDevtest.onServer(mc, server -> {
            ServerLevel yard = ShipYard.level(server);
            if (!(yard.getBlockEntity(COLLECTORS.get(0)) instanceof MoonBlockEntity jupiter) || !(yard.getBlockEntity(COLLECTORS.get(1)) instanceof MoonBlockEntity earth)) {
                check("galao_blocos", false, "coletor sumiu");
                return null;
            }
            ItemStack hydrogen = new ItemStack(ModItems.HYDROGEN_CANISTER.get());
            int before = jupiter.fluidMb();
            check("galao_de_hidrogenio_nao_recebe", jupiter.drainInto(hydrogen) == 0 && jupiter.fluidMb() == before, "o tanque mudou");
            ItemStack canister = new ItemStack(ModItems.HELIUM3_CANISTER.get());
            FuelCanisterItem.setFuel(canister, 0);
            int moved = jupiter.drainInto(canister);
            check("galao_recebe_o_tanque", moved > 0 && moved <= before && FuelCanisterItem.getFuel(canister) == moved && jupiter.fluidMb() <= before - moved + 2 * 4,
                    "passaram " + moved + " mB do tanque de " + before + " mB; galão com " + FuelCanisterItem.getFuel(canister));
            ItemStack another = new ItemStack(ModItems.HELIUM3_CANISTER.get());
            FuelCanisterItem.setFuel(another, 0);
            check("coletor_vazio_nao_da_nada", earth.drainInto(another) == 0 && FuelCanisterItem.getFuel(another) == 0, "o coletor da Terra deu hélio-3");
            // um motor de fusão encostado no coletor de Júpiter passa a receber o hélio-3 que sobe
            BlockPos engine = COLLECTORS.get(0).above();
            yard.setBlockAndUpdate(engine, ModBlocks.FUSION_ENGINE.get().defaultBlockState());
            engineStart = yard.getGameTime();
            return null;
        });
    }

    /** O motor de fusão encostado recebeu hélio-3 (2 mB por tick de coleta, no máximo 1.000 mB por bloco). */
    static void checkEngine(Minecraft mc) {
        ShipDevtest.onServer(mc, server -> {
            ServerLevel yard = ShipYard.level(server);
            long elapsed = yard.getGameTime() - engineStart;
            int charge = yard.getBlockEntity(COLLECTORS.get(0).above()) instanceof EngineChargeBlockEntity be ? be.chargeMb() : -1;
            int low = HeliumCollection.PER_TICK_MB * (int) (elapsed - 25);
            check("motor_de_fusao_recebe", charge >= low && charge <= HeliumCollection.PER_TICK_MB * elapsed + 8, "carga " + charge + " mB em " + elapsed
                    + " ticks (esperado de " + low + " a " + HeliumCollection.PER_TICK_MB * elapsed + ")");
            return null;
        });
    }
}
