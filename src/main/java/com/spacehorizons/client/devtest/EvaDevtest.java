package com.spacehorizons.client.devtest;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.eva.EvaClient;
import com.spacehorizons.content.ModItems;
import com.spacehorizons.ship.ShipBuilder;
import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.ship.block.ShipAirlockBlock;
import com.spacehorizons.ship.eva.EvaJet;
import com.spacehorizons.ship.eva.EvaLink;
import com.spacehorizons.ship.eva.EvaSetup;
import com.spacehorizons.ship.eva.EvaTransfers;
import com.spacehorizons.ship.eva.EvaZones;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.survival.oxygen.OxygenMath;
import com.spacehorizons.survival.oxygen.OxygenSetup;
import com.spacehorizons.survival.oxygen.OxygenStorage;
import com.spacehorizons.survival.suit.SuitGear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Conferências da EVA (fase 2c, {@code docs/PLANO_NAVES.md} 3.5): {@code -PshOnly=shipeva}. Lê o estado do servidor (gravidade, oxigênio,
 * estado de EVA, vida, posição), dirige o jogador com as teclas do cliente (um controlador de velocidade que aponta a tecla para o erro entre
 * a velocidade desejada e a atual) e mede a deriva (inércia) e a correia entre o estaleiro e o espaço. As verificações vão para
 * {@link ShipDevtest#check}.
 */
final class EvaDevtest {
    private static final String TAG = "[AUTOTEST] ";
    /** Velocidade máxima que o controlador pede (blocos por tick). */
    private static final double CRUISE = 0.25;
    /** Erro de velocidade abaixo do qual o controlador solta as teclas (o jato não dá meio impulso). */
    private static final double DEAD = 0.0004;

    /**
     * Um retrato do jogador no servidor (uma leitura, no mesmo tick). {@code reserve} é a reserva do jogador (o que o vácuo gasta); {@code tanks}
     * é o oxigênio dos tanques do traje (o que o jato gasta).
     */
    record Snap(double gravity, int reserve, int tanks, boolean eva, boolean jet, double health, Vec3 pos, boolean space, boolean yard,
            double yardGap) {
    }

    /** Marco de medição: posição, tempo de jogo e velocidade no instante, com a reserva e os tanques. */
    private static Vec3 markPos;
    private static long markTime;
    private static double markSpeed;
    /** Posição e velocidade relativas à nave no marco (a deriva no espaço é medida nelas). */
    private static V3 markRel;
    private static V3 markRelVel;
    private static int markReserve;
    private static int markTanks;
    /** Último ponto no estaleiro e no espaço, para comparar com a volta. */
    private static double lastYardCenterDistance = Double.NaN;
    private static double lastSpaceCenterDistance = Double.NaN;
    private static double lastYardRelativeSpeed = Double.NaN;
    private static double lastSpaceRelativeSpeed = Double.NaN;
    /** Início da conferência de EVA ligada longa (ver {@link #markLinked}): âncora, relativo de partida, entidade, tempo e nave. */
    private static EvaLink.Anchor linkAnchor;
    private static V3 linkRel0 = V3.ZERO;
    private static long linkTime;
    private static double[] linkShip;

    private EvaDevtest() {
    }

    static ShipYard.Box box(Minecraft mc) {
        return ShipDevtest.onServer(mc, server -> ShipRegistry.get(server).byId(1).box());
    }

    /** Dentro da nave, junto à eclusa externa (a 1,5 bloco da parede de bombordo). */
    static Vec3 insideSpot(ShipYard.Box b) {
        return new Vec3(b.maxX() - 1.5, b.minY() + 1.0, b.minZ() + ShipBuilder.FLIGHT_OUTER_AIRLOCK_Z + 0.5);
    }

    /** Fora da eclusa, a {@code gap} blocos da face da nave (o centro da eclusa). */
    static Vec3 outsideSpot(ShipYard.Box b, double gap) {
        return new Vec3(b.maxX() + 1.5 + gap, b.minY() + 1.0, b.minZ() + ShipBuilder.FLIGHT_OUTER_AIRLOCK_Z + 0.5);
    }

    /** Traje completo e um tanque pequeno cheio na barra de atalho (o mesmo kit da base lunar). */
    static void dressUp(Minecraft mc) {
        ShipDevtest.onServer(mc, server -> {
            ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.SPACE_HELMET.get()));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.SPACE_CHESTPLATE.get()));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.SPACE_LEGGINGS.get()));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.SPACE_BOOTS.get()));
            ItemStack tank = new ItemStack(ModItems.OXYGEN_TANK_SMALL.get());
            OxygenStorage.set(tank, OxygenStorage.capacity(tank));
            player.getInventory().setItem(0, tank);
            return Boolean.TRUE;
        });
    }

    /** Tira o capacete e o peitoral (sem eles não há jato, e o vácuo mata). */
    static void undress(Minecraft mc) {
        ShipDevtest.onServer(mc, server -> {
            ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            return Boolean.TRUE;
        });
    }

    /** Abre ou fecha as duas eclusas externas (a parede de bombordo, 2 de altura). */
    static void setAirlock(Minecraft mc, boolean open) {
        ShipYard.Box b = box(mc);
        ShipDevtest.onServer(mc, server -> {
            ServerLevel yard = ShipYard.level(server);
            for (int dy = 1; dy <= 2; dy++) {
                for (int dz = 0; dz < 2; dz++) {
                    BlockPos pos = new BlockPos(b.maxX(), b.minY() + dy, b.minZ() + ShipBuilder.FLIGHT_OUTER_AIRLOCK_Z + dz);
                    BlockState state = yard.getBlockState(pos);
                    if (state.hasProperty(ShipAirlockBlock.OPEN)) {
                        yard.setBlock(pos, state.setValue(ShipAirlockBlock.OPEN, open), 3);
                    }
                }
            }
            return Boolean.TRUE;
        });
        SpaceHorizons.LOGGER.info(TAG + "EVA eclusa externa {}", open ? "aberta" : "fechada");
    }

    static Snap snap(Minecraft mc) {
        return ShipDevtest.onServer(mc, server -> {
            ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
            EvaSetup.EvaState st = p.getData(EvaSetup.EVA);
            double base = p.getAttribute(Attributes.GRAVITY).getBaseValue();
            double gravity = p.getAttributeValue(Attributes.GRAVITY) / base;
            boolean yard = ShipYard.is(p.level());
            double gap = yard ? EvaZones.distanceToBox(ShipRegistry.get(server).byId(1).box(), p.getX(), p.getY(), p.getZ()) : Double.NaN;
            return new Snap(gravity, p.getData(OxygenSetup.OXYGEN).reserve(), SuitGear.totalOxygen(p), st.eva(), st.jet(), p.getHealth(), p.position(),
                    SpaceDimension.is(p.level()), yard, gap);
        });
    }

    /**
     * A posição do jogador e o centro da nave 1 no MESMO tick do servidor: {x, y, z} do jogador, depois {x, y, z} e a velocidade do centro. A nave
     * anda ~80 b/t, então duas leituras separadas (uma para o jogador, outra para a nave) dão erros de dezenas de blocos. Ligado à nave, o jogador
     * é a posição VIRTUAL dele (a entidade fica na âncora e não anda com a nave).
     */
    static double[] spaceReading(Minecraft mc) {
        return ShipDevtest.onServer(mc, server -> {
            ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
            ShipFlightTicker.Live live = ShipFlightTicker.live(1);
            ShipFlight.State s = live.state();
            FrameBridge.Local l = FrameBridge.toSpaceDimension(s.orbit().body(), live.clockAfterStep(), live.rate(), s.orbit().r(), s.orbit().v());
            V3 virtual = EvaTransfers.virtualPosition(server, p);
            // sem ligação no servidor neste tick (a entidade está na âncora, longe da nave): a leitura não vale, e NaN deixa isso claro
            double px = virtual == null ? Double.NaN : virtual.x();
            double py = virtual == null ? Double.NaN : virtual.y();
            double pz = virtual == null ? Double.NaN : virtual.z();
            return new double[] {px, py, pz, l.x(), l.y(), l.z(), l.vx(), l.vy(), l.vz()};
        });
    }

    /** Início da EVA ligada longa: a âncora, o relativo, a entidade, a nave e o tempo de jogo, para a conferência depois. */
    static void markLinked(Minecraft mc) {
        linkAnchor = EvaClient.anchor();
        EvaLink.Rel r = EvaClient.relative();
        linkRel0 = r == null ? V3.ZERO : r.rel();
        linkTime = mc.level.getGameTime();
        linkShip = shipSpace(mc);
    }

    /** Ticks desde {@link #markLinked}. */
    static long linkedElapsed(Minecraft mc) {
        return mc.level.getGameTime() - linkTime;
    }

    /**
     * EVA ligada longa (espaço, sobrevivência, nave voando): depois de {@code ticks} desde o início, a ENTIDADE do jogador fica a menos de
     * {@code maxMoved} blocos da âncora (ela não viaja com a nave, que anda milhares de blocos na dimensão); a entidade bate com a âncora do
     * relativo atual; e a posição VIRTUAL dele está à distância |rel| do centro da nave.
     */
    static void checkLinked(Minecraft mc, String label, double maxMoved) {
        Snap s = snap(mc);
        EvaLink.Rel r = EvaClient.relative();
        EvaLink.Anchor a = EvaClient.anchor();
        if (r == null || a == null || linkAnchor == null) {
            ShipDevtest.check(label, false, "sem ligação à nave");
            return;
        }
        double[] ship = shipSpace(mc);
        double shipMoved = Math.sqrt(Math.pow(ship[0] - linkShip[0], 2) + Math.pow(ship[1] - linkShip[1], 2) + Math.pow(ship[2] - linkShip[2], 2));
        double moved = s.pos().distanceTo(vec(linkAnchor.entity(linkRel0)));
        double consistency = s.pos().distanceTo(vec(a.entity(r.rel())));
        double[] reading = spaceReading(mc);
        double virtualDist = Math.sqrt(Math.pow(reading[0] - reading[3], 2) + Math.pow(reading[1] - reading[4], 2) + Math.pow(reading[2] - reading[5], 2));
        double errRel = Math.abs(virtualDist - r.rel().length());
        ShipDevtest.check(label, linkedElapsed(mc) >= 600 && s.space() && !mc.player.isCreative() && moved < maxMoved && consistency < 0.5
                && errRel <= 0.5 && shipMoved > 1000.0,
                String.format(java.util.Locale.ROOT,
                        "%d ticks: entidade a %.2f da âncora (limite %.0f), %.2f do ponto esperado pelo relativo, nave andou %.0f na dimensão, distância virtual %.3f (|rel| %.3f, erro %.3f)",
                        linkedElapsed(mc), moved, maxMoved, consistency, shipMoved, virtualDist, r.rel().length(), errRel));
    }

    private static Vec3 vec(V3 v) {
        return new Vec3(v.x(), v.y(), v.z());
    }

    /** Distância do jogador ao centro da nave 1 no espaço, na mesma leitura (ver {@link #spaceReading}). */
    static double spaceCenterDistance(Minecraft mc) {
        double[] r = spaceReading(mc);
        return Math.sqrt(Math.pow(r[0] - r[3], 2) + Math.pow(r[1] - r[4], 2) + Math.pow(r[2] - r[5], 2));
    }

    /** Guarda a distância ao centro da nave no último tick no espaço (a referência da volta). */
    static void recordSpace(Minecraft mc) {
        double d = spaceCenterDistance(mc);
        if (!Double.isNaN(d)) {
            lastSpaceCenterDistance = d;
        }
    }

    /** O estado de voo da nave 1 no espaço: {x, y, z, vx, vy, vz} do centro de massa, na dimensão de espaço. */
    static double[] shipSpace(Minecraft mc) {
        return ShipDevtest.onServer(mc, server -> {
            ShipFlightTicker.Live live = ShipFlightTicker.live(1);
            ShipFlight.State s = live.state();
            FrameBridge.Local l = FrameBridge.toSpaceDimension(s.orbit().body(), live.clockAfterStep(), live.rate(), s.orbit().r(), s.orbit().v());
            return new double[] {l.x(), l.y(), l.z(), l.vx(), l.vy(), l.vz()};
        });
    }

    /** Distância do centro de massa da nave 1 ao jogador, medida no estaleiro (eixos da caixa, que não giram). */
    static double yardCenterDistance(Minecraft mc, Vec3 p) {
        ShipYard.Box b = box(mc);
        double cx = b.minX() + b.sizeX() / 2.0;
        double cy = b.minY() + b.sizeY() / 2.0;
        double cz = b.minZ() + b.sizeZ() / 2.0;
        return Math.sqrt(Math.pow(p.x - cx, 2) + Math.pow(p.y - cy, 2) + Math.pow(p.z - cz, 2));
    }

    /** Uma passada do controlador: leva o jogador ao {@code target} (a velocidade inercial é a guardada pelo cliente). Devolve true ao chegar parado. */
    static boolean drive(Minecraft mc, Vec3 target) {
        LocalPlayer p = mc.player;
        V3 v = EvaClient.velocity();
        if (v == null) {
            v = V3.ZERO;
        }
        Vec3 pos = p.position();
        if (SpaceDimension.is(p.level())) {
            lastSpaceRelativeSpeed = v.length();
        } else if (ShipYard.is(p.level())) {
            lastYardCenterDistance = yardCenterDistance(mc, pos);
            lastYardRelativeSpeed = v.length();
        }
        V3 d = new V3(target.x - pos.x, target.y - pos.y, target.z - pos.z);
        if (d.length() < 1.0 && v.length() < 0.03) {
            release(mc);
            return true;
        }
        // velocidade desejada: a que ainda dá para frear até o alvo (EvaJet.approachSpeed), na direção do alvo
        double len = d.length();
        V3 want = len > 0.0 ? d.times(EvaJet.approachSpeed(len, CRUISE) / len) : V3.ZERO;
        V3 e = want.minus(v);
        if (e.length() < DEAD) {
            release(mc);
            return false;
        }
        double horizontal = Math.sqrt(e.x() * e.x() + e.z() * e.z());
        if (horizontal > DEAD) {
            p.setYRot((float) Math.toDegrees(Math.atan2(-e.x(), e.z())));
            p.setXRot(0.0F);
        }
        mc.options.keyUp.setDown(horizontal > DEAD);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(e.y() > DEAD);
        mc.options.keyShift.setDown(e.y() < -DEAD);
        return false;
    }

    /**
     * O mesmo controlador, ligado à nave: o alvo e a velocidade são RELATIVOS à nave (eixos do estaleiro), o erro é convertido para os eixos do
     * espaço ({@link EvaLink.Frame#yardToWorld}) para escolher as teclas. Sem ligação, não faz nada e devolve false.
     */
    static boolean driveRel(Minecraft mc, V3 relTarget) {
        LocalPlayer p = mc.player;
        EvaLink.Rel r = EvaClient.relative();
        EvaLink.Frame f = EvaClient.frame();
        if (r == null || f == null) {
            return false;
        }
        V3 d = relTarget.minus(r.rel());
        double len = d.length();
        V3 want = len > 0.0 ? d.times(EvaJet.approachSpeed(len, CRUISE) / len) : V3.ZERO;
        V3 e = f.yardToWorld(r.rel(), want.minus(r.relVel()));
        if (e.length() < DEAD) {
            release(mc);
            return false;
        }
        double horizontal = Math.sqrt(e.x() * e.x() + e.z() * e.z());
        if (horizontal > DEAD) {
            p.setYRot((float) Math.toDegrees(Math.atan2(-e.x(), e.z())));
            p.setXRot(0.0F);
        }
        mc.options.keyUp.setDown(horizontal > DEAD);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(e.y() > DEAD);
        mc.options.keyShift.setDown(e.y() < -DEAD);
        return false;
    }

    static void release(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    /** Marco: guarda posição, tempo e velocidade. A deriva é medida a partir dele. */
    static void mark(Minecraft mc) {
        Snap s = snap(mc);
        markPos = s.pos();
        markReserve = s.reserve();
        markTanks = s.tanks();
        markTime = mc.level.getGameTime();
        V3 v = EvaClient.velocity();
        markSpeed = v == null ? 0.0 : v.length();
        EvaLink.Rel r = EvaClient.relative();
        markRel = r == null ? V3.ZERO : r.rel();
        markRelVel = r == null ? V3.ZERO : r.relVel();
    }

    /**
     * Deriva relativa à nave (no espaço, ligado): depois de {@code elapsed} ticks sem jato, o relativo andou {@code relVel·elapsed} e a
     * velocidade relativa não mudou. É a conferência da semântica nova (o absoluto é o da nave mais o relativo).
     */
    static void checkRelDrift(Minecraft mc, String label) {
        EvaLink.Rel r = EvaClient.relative();
        long elapsed = mc.level.getGameTime() - markTime;
        if (r == null) {
            ShipDevtest.check(label, false, "sem ligação à nave");
            return;
        }
        double moved = r.rel().minus(markRel).minus(markRelVel.times(elapsed)).length();
        double velChange = r.relVel().minus(markRelVel).length();
        ShipDevtest.check(label, moved <= 0.05 && velChange <= 0.001,
                String.format(java.util.Locale.ROOT, "%d ticks: erro de posição relativa %.4f bloco, variação da velocidade relativa %.5f b/t", elapsed,
                        moved, velChange));
    }

    /** Deriva: depois de {@code ticks}, o jogador andou o que a velocidade guardada manda (sem atrito do ar). */
    static void checkDrift(Minecraft mc, String label, int ticks) {
        Snap s = snap(mc);
        long elapsed = mc.level.getGameTime() - markTime;
        double moved = s.pos().distanceTo(markPos);
        double expected = markSpeed * elapsed;
        double error = Math.abs(moved - expected);
        ShipDevtest.check(label, markSpeed > 0.005 && error <= Math.max(0.02 * expected, 0.05),
                String.format(java.util.Locale.ROOT, "velocidade=%.4f b/t, %d ticks: andou %.3f, esperado %.3f", markSpeed, elapsed, moved, expected));
    }

    /** Chegou ao espaço: guarda a distância do centro da nave e a velocidade relativa da última leitura no estaleiro (para a conferência). */
    static void checkInSpace(Minecraft mc, String label) {
        Snap s = snap(mc);
        double[] r = spaceReading(mc);
        double dist = Math.sqrt(Math.pow(r[0] - r[3], 2) + Math.pow(r[1] - r[4], 2) + Math.pow(r[2] - r[5], 2));
        lastSpaceCenterDistance = dist;
        EvaLink.Rel rel = EvaClient.relative();
        double relDist = rel == null ? Double.NaN : rel.rel().length();
        double errRel = Math.abs(dist - relDist);
        ShipDevtest.check(label, s.space() && rel != null && errRel <= 0.5 && !Double.isNaN(lastYardCenterDistance),
                String.format(java.util.Locale.ROOT, "no espaço a %.2f blocos do centro da nave, |rel| %.2f (erro %.3f), estaleiro: %.2f", dist, relDist,
                        errRel, lastYardCenterDistance));
    }

    /**
     * O erro da correia na ida: a distância ao centro da nave no espaço contra a da última leitura no estaleiro, e a velocidade relativa à
     * nave (espaço menos a da nave, nos eixos da dimensão) contra a relativa que o jogador tinha no estaleiro.
     */
    static void checkBridge(Minecraft mc, String label, double tolerance) {
        Snap s = snap(mc);
        double[] r = spaceReading(mc);
        double dist = Math.sqrt(Math.pow(r[0] - r[3], 2) + Math.pow(r[1] - r[4], 2) + Math.pow(r[2] - r[5], 2));
        // a velocidade relativa é a do cliente (eixos do estaleiro, a mesma da leitura no estaleiro)
        EvaLink.Rel rel = EvaClient.relative();
        double relSpeed = rel == null ? Double.NaN : rel.relVel().length();
        double errDist = Math.abs(dist - lastYardCenterDistance);
        double errSpeed = Math.abs(relSpeed - lastYardRelativeSpeed);
        ShipDevtest.check(label, s.space() && errDist <= tolerance && errSpeed <= 0.05,
                String.format(java.util.Locale.ROOT, "distância ao centro: estaleiro %.3f, espaço %.3f (erro %.3f); velocidade relativa: estaleiro %.4f, espaço %.4f",
                        lastYardCenterDistance, dist, errDist, lastYardRelativeSpeed, relSpeed));
    }

    /** O comando do servidor que leva o jogador a {@code v} (a survival, sem a tela de carregamento). */
    static String tp(Vec3 v) {
        return String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f", v.x, v.y, v.z);
    }

    /** A gravidade do jogador (fator sobre o valor base) é {@code expected}, medida agora. */
    static void checkGravity(Minecraft mc, String label, double expected) {
        Snap s = snap(mc);
        ShipDevtest.check(label, Math.abs(s.gravity() - expected) < 1e-6, "gravidade=" + fmt(s.gravity()) + " (esperado " + fmt(expected) + ")");
    }

    /** A reserva do jogador mudou desde o marco: caiu se {@code drains} (o vácuo come a reserva), ou ficou igual (ar respirável). */
    static void checkOxygen(Minecraft mc, String label, boolean drains) {
        Snap s = snap(mc);
        int used = markReserve - s.reserve();
        ShipDevtest.check(label, drains ? used > 0 : used == 0, "reserva: " + markReserve + " → " + s.reserve() + " (consumo " + used + ")");
    }

    /** O oxigênio dos tanques do traje caiu desde o marco (o jato gasta dos tanques). */
    static void checkTanks(Minecraft mc, String label) {
        Snap s = snap(mc);
        int used = markTanks - s.tanks();
        ShipDevtest.check(label, used > 0, "tanques: " + markTanks + " → " + s.tanks() + " (consumo " + used + ")");
    }

    /** Erro da correia na volta: a distância ao centro da nave no estaleiro contra a do espaço, na última passada no espaço. */
    static void checkReturn(Minecraft mc, String label, double tolerance) {
        Snap s = snap(mc);
        double dist = yardCenterDistance(mc, s.pos());
        double errDist = Math.abs(dist - lastSpaceCenterDistance);
        ShipDevtest.check(label, s.yard() && errDist <= tolerance,
                String.format(java.util.Locale.ROOT, "distância ao centro: espaço %.3f, estaleiro %.3f (erro %.3f)", lastSpaceCenterDistance, dist, errDist));
    }

    /** Lembra a distância do centro e a velocidade relativa do último tick no estaleiro (antes da saída, para a correia). */
    static double lastYardCenterDistance() {
        return lastYardCenterDistance;
    }

    /** Um ponto da EVA a {@code distancia} do jogador, na direção de {@code dir}. */
    static Vec3 along(Vec3 from, Vec3 dir, double distancia) {
        double len = Math.sqrt(dir.x * dir.x + dir.y * dir.y + dir.z * dir.z);
        return new Vec3(from.x + dir.x / len * distancia, from.y + dir.y / len * distancia, from.z + dir.z / len * distancia);
    }

    static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }

    static int maxReserve() {
        return OxygenMath.MAX_RESERVE;
    }
}
