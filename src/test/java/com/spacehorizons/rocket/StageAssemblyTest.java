package com.spacehorizons.rocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.spacehorizons.rocket.RocketException.Reason;
import com.spacehorizons.rocket.stage.StageGraph;
import com.spacehorizons.rocket.stage.StagePlan;
import com.spacehorizons.space.flight.RocketStats;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Estágios (docs/PLANO_ESTAGIOS.md, fase E1): o desacoplador não bloqueia a busca, mas a montagem parte o foguete em estágios (o do cockpit é o
 * último), recusa as pilhas ambíguas e o painel de projeto soma o Δv dos estágios. Sobre uma grade de papéis, sem o jogo.
 */
class StageAssemblyTest {
    private static final RocketBlockKind ENGINE = RocketBlockKind.ENGINE;
    private static final RocketBlockKind TANK = RocketBlockKind.FUEL_TANK;
    private static final RocketBlockKind DECOUPLER = RocketBlockKind.DECOUPLER;

    /** Cada estágio: um motor e {@code TANKS} tanques; entre eles um desacoplador; no topo o cockpit e um paraquedas. Coluna central em (0, y, 0). */
    private static final int TANKS = 2;

    private static final class Stack {
        final TestWorld world = new TestWorld().fill(-1, 0, -1, 3, 1, 3, RocketBlockKind.PAD);
        int cockpitY;
        /** y do desacoplador entre o estágio {@code k} e o {@code k + 1}. */
        final int[] decouplerY;

        Stack(int stages, boolean decouplers) {
            this.decouplerY = new int[Math.max(0, stages - 1)];
            int y = 1;
            for (int s = 0; s < stages; s++) {
                this.world.put(0, y++, 0, ENGINE);
                for (int t = 0; t < TANKS; t++) {
                    this.world.put(0, y++, 0, TANK);
                }
                if (s < stages - 1) {
                    this.decouplerY[s] = y;
                    this.world.put(0, y++, 0, decouplers ? DECOUPLER : RocketBlockKind.HULL);
                }
            }
            this.cockpitY = y;
            this.world.put(0, y++, 0, RocketBlockKind.COCKPIT);
            this.world.put(0, y, 0, RocketBlockKind.PARACHUTE);
        }

        RocketAssembly.Report report() {
            return RocketAssembly.analyze(this.world, List.of(new int[] {0, this.cockpitY, 0}));
        }

        RocketAssembly.Result scan() throws RocketException {
            return RocketAssembly.scan(this.world, 0, this.cockpitY, 0);
        }
    }

    private static int stageAt(RocketAssembly.Result r, int x, int y, int z) {
        for (int i = 0; i < r.cells().size(); i++) {
            RocketAssembly.Cell c = r.cells().get(i);
            if (c.x() == x && c.y() == y && c.z() == z) {
                return r.stages().stageOf(i);
            }
        }
        throw new AssertionError("sem bloco em " + x + "," + y + "," + z);
    }

    private static Reason reasonOf(TestWorld w, int cockpitY) {
        return assertThrows(RocketException.class, () -> RocketAssembly.scan(w, 0, cockpitY, 0)).reason();
    }

    // ------------------------------------------------------------------ particionamento

    @Test
    void semDesacopladorEhUmEstagioSoEIgualAoDeHoje() throws Exception {
        Stack s = new Stack(2, false);
        RocketAssembly.Result r = s.scan();
        assertEquals(1, r.stages().count());
        assertFalse(r.stages().multi());
        assertTrue(r.cells().stream().allMatch(c -> r.stages().stageOf(r.cells().indexOf(c)) == 0));
        DesignReport report = DesignReport.of(s.report(), 0, 0, 0);
        assertTrue(report.stages().isEmpty(), "sem desacoplador o painel não ganha linhas de estágio");
        assertFalse(report.staged());
        // os números são os do cálculo de sempre sobre o censo
        RocketStats stats = RocketSpecs.statsFor(r.census());
        assertEquals(stats.deltaV(stats.fuelCapacityMb()), report.deltaV(), 1e-12);
        assertEquals(stats.thrust(), report.thrust(), 1e-12);
        assertEquals(stats.twr(stats.fuelCapacityMb(), DesignReport.EARTH_GRAVITY), report.twr(), 1e-12);
        assertEquals(stats.wetMass(stats.fuelCapacityMb()), report.wetMassT(), 1e-12);
    }

    @Test
    void doisEstagiosSeparamNoDesacopladorEODoCockpitEhOUltimo() throws Exception {
        Stack s = new Stack(2, true);
        RocketAssembly.Result r = s.scan();
        assertEquals(2, r.stages().count());
        assertEquals(1, stageAt(r, 0, s.cockpitY, 0), "o cockpit é o último estágio");
        assertEquals(1, stageAt(r, 0, s.cockpitY + 1, 0), "o paraquedas vai com o cockpit");
        assertEquals(0, stageAt(r, 0, 1, 0), "o motor de baixo é o estágio 0");
        assertEquals(0, stageAt(r, 0, s.decouplerY[0], 0), "o desacoplador fica com o estágio de baixo (S5)");
        assertEquals(1, stageAt(r, 0, s.decouplerY[0] + 1, 0), "o motor de cima é do estágio 1");
    }

    @Test
    void tresEstagiosSaoOrdenadosDeBaixoParaCima() throws Exception {
        Stack s = new Stack(3, true);
        RocketAssembly.Result r = s.scan();
        assertEquals(3, r.stages().count());
        assertEquals(0, stageAt(r, 0, 1, 0));
        assertEquals(0, stageAt(r, 0, s.decouplerY[0], 0));
        assertEquals(1, stageAt(r, 0, s.decouplerY[0] + 1, 0));
        assertEquals(1, stageAt(r, 0, s.decouplerY[1], 0));
        assertEquals(2, stageAt(r, 0, s.decouplerY[1] + 1, 0));
        assertEquals(2, stageAt(r, 0, s.cockpitY, 0));
        int[] per = r.stages().cellsPerStage();
        assertEquals(1 + TANKS + 1, per[0], "motor, tanques e desacoplador");
        assertEquals(1 + TANKS + 1, per[1]);
        assertEquals(1 + TANKS + 2, per[2], "motor, tanques, cockpit e paraquedas");
    }

    @Test
    void desacopladorNaoBloqueiaABuscaOFoguetePartidoSobeInteiro() throws Exception {
        Stack s = new Stack(3, true);
        RocketAssembly.Result r = s.scan();
        // todos os blocos entram no retrato único
        assertEquals(3 * (1 + TANKS) + 2 + 2, r.cells().size());
        assertTrue(r.cells().stream().anyMatch(c -> c.kind() == DECOUPLER));
    }

    @Test
    void placaDeDesacopladoresEntreDoisEstagiosContaComoUmSo() throws Exception {
        TestWorld w = new TestWorld().fill(-2, 0, -2, 5, 1, 5, RocketBlockKind.PAD);
        w.put(0, 1, 0, ENGINE).put(0, 2, 0, TANK).put(0, 3, 0, TANK);
        w.fill(-1, 4, -1, 3, 1, 3, DECOUPLER); // placa 3x3, só o centro toca os dois estágios
        w.put(0, 5, 0, ENGINE).put(0, 6, 0, TANK).put(0, 7, 0, RocketBlockKind.COCKPIT);
        RocketAssembly.Result r = RocketAssembly.scan(w, 0, 7, 0);
        assertEquals(2, r.stages().count());
        assertEquals(0, stageAt(r, 1, 4, 1), "a placa inteira fica com o estágio de baixo");
        assertEquals(1, stageAt(r, 0, 5, 0));
    }

    // ------------------------------------------------------------------ recusas

    @Test
    void desacopladorQueNaoSeparaERecusado() {
        Stack s = new Stack(1, false);
        // um desacoplador encostado só no tanque, de lado: não separa nada
        s.world.put(1, 2, 0, DECOUPLER);
        RocketAssembly.Report report = s.report();
        assertFalse(report.assemblable());
        RocketAssembly.Blocker b = report.blockers().get(0);
        assertEquals(Reason.DECOUPLER_USELESS, b.reason());
        assertEquals(1, b.x());
        assertEquals(2, b.y());
        assertEquals(Reason.DECOUPLER_USELESS, reasonOf(s.world, s.cockpitY));
    }

    @Test
    void desacopladorNoTopoDoCockpitERecusado() {
        Stack s = new Stack(2, true);
        s.world.put(0, s.cockpitY + 2, 0, DECOUPLER); // em cima do paraquedas: só toca o estágio do cockpit
        assertEquals(Reason.DECOUPLER_USELESS, reasonOf(s.world, s.cockpitY));
    }

    @Test
    void estagioLateralBoosterERecusado() {
        Stack s = new Stack(1, false);
        // booster ao lado da coluna, ligado só por um desacoplador na horizontal
        s.world.put(1, 3, 0, DECOUPLER);
        for (int y = 1; y <= 4; y++) {
            s.world.put(2, y, 0, y == 1 ? ENGINE : TANK);
        }
        RocketAssembly.Report report = s.report();
        assertFalse(report.assemblable());
        assertEquals(Reason.STAGE_LATERAL, report.blockers().get(0).reason());
        assertEquals(Reason.STAGE_LATERAL, reasonOf(s.world, s.cockpitY));
    }

    @Test
    void doisComponentesNoMesmoNivelSaoAmbiguos() {
        Stack s = new Stack(1, false);
        // dois boosters, um de cada lado do mesmo estágio do cockpit
        for (int side : new int[] {-1, 1}) {
            s.world.put(side, 3, 0, DECOUPLER);
            s.world.put(2 * side, 3, 0, TANK);
        }
        assertEquals(Reason.STAGE_AMBIGUOUS, reasonOf(s.world, s.cockpitY));
    }

    @Test
    void estagioAcimaDoCockpitERecusado() {
        Stack s = new Stack(1, false);
        // um estágio de carga sobre o paraquedas, depois de um desacoplador: o cockpit não é o de cima
        s.world.put(0, s.cockpitY + 2, 0, DECOUPLER);
        s.world.put(0, s.cockpitY + 3, 0, TANK);
        assertEquals(Reason.STAGE_LATERAL, reasonOf(s.world, s.cockpitY));
    }

    @Test
    void estagiosDemaisSaoRecusados() throws Exception {
        assertEquals(StageGraph.MAX_STAGES, new Stack(StageGraph.MAX_STAGES, true).scan().stages().count());
        Stack s = new Stack(StageGraph.MAX_STAGES + 1, true);
        RocketAssembly.Report report = s.report();
        assertEquals(Reason.TOO_MANY_STAGES, report.blockers().get(0).reason());
        assertEquals(StageGraph.MAX_STAGES, report.blockers().get(0).args()[0]);
    }

    @Test
    void asRecusasDeEstagioAparecemNoPainelComoProblemaQueImpedeAMontagem() {
        Stack s = new Stack(1, false);
        s.world.put(1, 2, 0, DECOUPLER);
        DesignReport report = DesignReport.of(s.report(), 0, 0, 0);
        assertFalse(report.assemblable());
        DesignReport.Problem p = report.problems().stream().filter(x -> x.type() == DesignReport.Type.DECOUPLER_USELESS).findFirst().orElseThrow();
        assertTrue(p.type().blocking());
        assertEquals(1, p.x());
        assertEquals(2, p.y());
    }

    @Test
    void aNaveIgnoraODesacoplador() throws Exception {
        // sem exigir motor (a regra da nave) o desacoplador solto não é recusado: é só mais um bloco de estrutura
        Stack s = new Stack(1, false);
        s.world.put(1, 2, 0, DECOUPLER);
        RocketAssembly.Result r = RocketAssembly.scan(s.world, 0, s.cockpitY, 0, RocketAssembly.MAX_BLOCKS, RocketAssembly.MAX_ITERATIONS,
                RocketAssembly.MAX_EXTENT_XZ, RocketAssembly.MAX_EXTENT_Y, new RocketAssembly.Rules(false, false));
        assertEquals(1, r.stages().count());
    }

    // ------------------------------------------------------------------ Δv e painel

    @Test
    void deltaVDoRelatorioEhASomaDosEstagiosEBateComOPlano() throws Exception {
        Stack s = new Stack(2, true);
        RocketAssembly.Result r = s.scan();
        StagePlan plan = r.stagePlan();
        assertEquals(2, plan.count());
        DesignReport report = DesignReport.of(s.report(), 0, 0, 0);
        assertTrue(report.staged());
        assertEquals(2, report.stages().size());
        double sum = 0.0;
        for (int i = 0; i < 2; i++) {
            DesignReport.Stage st = report.stages().get(i);
            assertEquals(i, st.index());
            assertEquals(plan.deltaV(i), st.deltaV(), 1e-12);
            assertEquals(plan.twr(i, DesignReport.EARTH_GRAVITY), st.twr(), 1e-12);
            assertEquals(plan.initialMassT(i) - (i == 0 ? plan.initialMassT(1) : 0.0), st.wetMassT(), 1e-9);
            assertTrue(st.deltaV() > 0.0, "os dois estágios têm motor e combustível");
            sum += st.deltaV();
        }
        assertEquals(sum, report.deltaV(), 1e-12, "o Δv do relatório é o total dos estágios");
        assertEquals(plan.totalDeltaV(), report.deltaV(), 1e-12);
        assertEquals(report.stages().get(0).twr(), report.twr(), 1e-12, "o TWR do relatório é o da decolagem");
        assertEquals(plan.initialMassT(0), report.wetMassT(), 1e-9);
    }

    @Test
    void doisEstagiosChegamMaisLongeQueOsMesmosBlocosEmUmSo() {
        double staged = DesignReport.of(new Stack(2, true).report(), 0, 0, 0).deltaV();
        // o mesmo foguete com o casco no lugar do desacoplador: um estágio só
        double single = DesignReport.of(new Stack(2, false).report(), 0, 0, 0).deltaV();
        assertTrue(staged > single, "descartar o estágio vazio rende Δv: " + staged + " vs " + single);
    }

    @Test
    void aSomaDosEstagiosEhEncadeadaComTsiolkovskyEOMissionBudgetRecebeOTotal() throws Exception {
        Stack s = new Stack(3, true);
        RocketAssembly.Result r = s.scan();
        StagePlan plan = r.stagePlan();
        double chained = 0.0;
        for (int i = 0; i < plan.count(); i++) {
            double ve = plan.stages().get(i).exhaustVelocity();
            chained += ve * Math.log(plan.initialMassT(i) / plan.finalMassT(i));
        }
        DesignReport report = DesignReport.of(s.report(), 0, 0, 0);
        assertEquals(chained, report.deltaV(), 1e-9);
        assertEquals(MissionBudget.reachable(report.deltaV(), report.twr(), r.census().parachutes() > 0), report.destinationValue());
    }

    @Test
    void asMassasDosEstagiosSomamAMassaDoFoguete() throws Exception {
        Stack s = new Stack(3, true);
        RocketAssembly.Result r = s.scan();
        StagePlan plan = r.stagePlan();
        double dry = plan.stages().stream().mapToDouble(x -> x.dryMassT()).sum();
        assertEquals(RocketSpecs.statsFor(r.census()).dryMassT(), dry, 1e-9);
    }

    @Test
    void ORelatorioComEstagiosViajaPelaRede() {
        DesignReport report = DesignReport.of(new Stack(3, true).report(), 4, 5, 6);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        report.write(buf);
        DesignReport back = DesignReport.read(buf);
        assertEquals(3, back.stages().size());
        assertEquals(report.stages(), back.stages());
        assertEquals(report.deltaV(), back.deltaV());
        assertEquals(report, back);
    }

    @Test
    void ORelatorioSemEstagiosViajaPelaRedeIgualAntes() {
        DesignReport report = DesignReport.of(new Stack(2, false).report(), 0, 0, 0);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        report.write(buf);
        assertEquals(report, DesignReport.read(buf));
        assertTrue(DesignReport.nothing(0, 0, 0).stages().isEmpty());
    }
}
