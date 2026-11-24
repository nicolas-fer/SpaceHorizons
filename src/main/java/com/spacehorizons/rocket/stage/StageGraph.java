package com.spacehorizons.rocket.stage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import com.spacehorizons.rocket.RocketAssembly;
import com.spacehorizons.rocket.RocketBlockKind;
import com.spacehorizons.rocket.RocketException;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/**
 * O grafo de estágios do foguete (docs/PLANO_ESTAGIOS.md, fase E1): dado o conjunto de blocos que a busca da montagem achou, remove os
 * desacopladores ({@link RocketBlockKind#DECOUPLER}) e parte o resto em componentes ligados por face. O componente do cockpit é o ÚLTIMO
 * estágio ({@code N-1}); os demais seguem de cima para baixo até o estágio {@code 0}, o primeiro a queimar e a ser descartado. Lógica pura
 * (sem Minecraft), testada em {@code StageGraphTest}.
 *
 * <p>Só empilhamento linear (decisão S6): a v1 recusa o que não é uma pilha de baixo para cima, com o motivo e o bloco onde aparece:
 * <ul>
 *   <li>{@link RocketException.Reason#DECOUPLER_USELESS}: um desacoplador (ou uma camada deles) que não separa dois estágios;</li>
 *   <li>{@link RocketException.Reason#STAGE_LATERAL}: o estágio de baixo não fica inteiro abaixo do de cima (booster ao lado, junta vertical);</li>
 *   <li>{@link RocketException.Reason#STAGE_AMBIGUOUS}: mais de um componente no mesmo nível (a pilha se ramifica), cockpit no meio ou laço;</li>
 *   <li>{@link RocketException.Reason#TOO_MANY_STAGES}: mais que {@link #MAX_STAGES} estágios.</li>
 * </ul>
 *
 * <p>Decisão S5: o desacoplador fica com o estágio de BAIXO (o descartado). Uma camada de desacopladores (blocos de desacoplador ligados por
 * face entre si) conta como um desacoplador só.
 */
public final class StageGraph {
    /** Teto de estágios (cabe folgado no pacote do painel e no que um foguete razoável usa). */
    public static final int MAX_STAGES = 16;

    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private StageGraph() {
    }

    /**
     * A partição: {@code count} estágios e o estágio de cada célula, na MESMA ordem da lista dada a {@link #partition}. Um foguete sem
     * desacoplador tem 1 estágio e todas as células no 0. O cockpit está sempre em {@code count - 1}.
     */
    public record Layout(int count, int[] stageOfCell) {
        public Layout {
            if (count < 1) {
                throw new IllegalArgumentException("o foguete precisa de ao menos um estágio");
            }
            stageOfCell = stageOfCell.clone();
        }

        /** Todas as {@code cells} células no único estágio. */
        public static Layout single(int cells) {
            return new Layout(1, new int[cells]);
        }

        /** Mais de um estágio. */
        public boolean multi() {
            return this.count > 1;
        }

        /** O estágio da célula {@code i}. */
        public int stageOf(int i) {
            return this.stageOfCell[i];
        }

        public int[] stageOfCell() {
            return this.stageOfCell.clone();
        }

        /** Quantas células cada estágio tem. */
        public int[] cellsPerStage() {
            int[] n = new int[this.count];
            for (int s : this.stageOfCell) {
                n[s]++;
            }
            return n;
        }
    }

    /** O resultado: a partição, ou (se {@code layout} é null) o motivo da recusa, o bloco onde aparece e os argumentos da mensagem. */
    public record Outcome(Layout layout, RocketException.Reason reason, int x, int y, int z, Object[] args) {
        public boolean ok() {
            return this.layout != null;
        }
    }

    private static Outcome ok(Layout layout) {
        return new Outcome(layout, null, 0, 0, 0, new Object[0]);
    }

    private static Outcome fail(RocketException.Reason reason, RocketAssembly.Cell at, Object... args) {
        return new Outcome(null, reason, at.x(), at.y(), at.z(), args.length == 0 ? new Object[] {at.x(), at.y(), at.z()} : args);
    }

    /**
     * Parte {@code cells} (os blocos do foguete) em estágios. Sem desacoplador, ou sem cockpit, devolve o estágio único (os outros problemas
     * são da montagem, não daqui).
     */
    public static Outcome partition(List<RocketAssembly.Cell> cells) {
        int n = cells.size();
        Long2IntOpenHashMap at = new Long2IntOpenHashMap(n * 2);
        at.defaultReturnValue(-1);
        int cockpit = -1;
        boolean anyDecoupler = false;
        for (int i = 0; i < n; i++) {
            RocketAssembly.Cell c = cells.get(i);
            at.put(key(c.x(), c.y(), c.z()), i);
            if (c.kind() == RocketBlockKind.COCKPIT && cockpit < 0) {
                cockpit = i;
            }
            anyDecoupler |= c.kind() == RocketBlockKind.DECOUPLER;
        }
        if (!anyDecoupler || cockpit < 0) {
            return ok(Layout.single(n));
        }

        // componentes sem os desacopladores, e as camadas de desacopladores (ligados por face entre si)
        int[] comp = new int[n];
        int[] layer = new int[n];
        java.util.Arrays.fill(comp, -1);
        java.util.Arrays.fill(layer, -1);
        int comps = 0;
        int layers = 0;
        for (int i = 0; i < n; i++) {
            boolean decoupler = cells.get(i).kind() == RocketBlockKind.DECOUPLER;
            int[] label = decoupler ? layer : comp;
            if (label[i] >= 0) {
                continue;
            }
            int id = decoupler ? layers++ : comps++;
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            label[i] = id;
            queue.add(i);
            while (!queue.isEmpty()) {
                RocketAssembly.Cell c = cells.get(queue.poll());
                for (int[] f : FACES) {
                    int j = at.get(key(c.x() + f[0], c.y() + f[1], c.z() + f[2]));
                    if (j >= 0 && label[j] < 0 && (cells.get(j).kind() == RocketBlockKind.DECOUPLER) == decoupler) {
                        label[j] = id;
                        queue.add(j);
                    }
                }
            }
        }

        // cada camada: os componentes que ela toca (exatamente 2: o de baixo e o de cima) e a primeira célula, onde o problema é marcado
        int[] first = new int[layers];
        java.util.Arrays.fill(first, -1);
        List<java.util.Set<Integer>> touches = new ArrayList<>();
        for (int l = 0; l < layers; l++) {
            touches.add(new java.util.TreeSet<>());
        }
        for (int i = 0; i < n; i++) {
            if (layer[i] < 0) {
                continue;
            }
            if (first[layer[i]] < 0) {
                first[layer[i]] = i;
            }
            RocketAssembly.Cell c = cells.get(i);
            for (int[] f : FACES) {
                int j = at.get(key(c.x() + f[0], c.y() + f[1], c.z() + f[2]));
                if (j >= 0 && comp[j] >= 0) {
                    touches.get(layer[i]).add(comp[j]);
                }
            }
        }
        for (int l = 0; l < layers; l++) {
            if (touches.get(l).size() < 2) {
                return fail(RocketException.Reason.DECOUPLER_USELESS, cells.get(first[l]));
            }
            if (touches.get(l).size() > 2) {
                return fail(RocketException.Reason.STAGE_AMBIGUOUS, cells.get(first[l]));
            }
        }

        // a pilha tem de ser um caminho com o cockpit numa ponta: anda do componente do cockpit para baixo
        List<List<int[]>> edges = new ArrayList<>(); // por componente: {camada, outro componente}
        for (int c = 0; c < comps; c++) {
            edges.add(new ArrayList<>());
        }
        for (int l = 0; l < layers; l++) {
            Integer[] pair = touches.get(l).toArray(new Integer[0]);
            edges.get(pair[0]).add(new int[] {l, pair[1]});
            edges.get(pair[1]).add(new int[] {l, pair[0]});
        }
        for (int c = 0; c < comps; c++) {
            if (edges.get(c).size() > 2) {
                return fail(RocketException.Reason.STAGE_AMBIGUOUS, cells.get(first[edges.get(c).get(2)[0]]));
            }
        }
        int cockpitComp = comp[cockpit];
        if (edges.get(cockpitComp).size() > 1) {
            // o cockpit no meio da pilha: há estágio acima dele (ou dois no mesmo nível)
            return fail(RocketException.Reason.STAGE_AMBIGUOUS, cells.get(first[edges.get(cockpitComp).get(1)[0]]));
        }
        int[] order = new int[comps]; // componente -> índice do estágio (o cockpit é o último)
        java.util.Arrays.fill(order, -1);
        int[] lowerLayer = new int[comps]; // camada que liga o componente ao estágio de cima (-1 no cockpit)
        java.util.Arrays.fill(lowerLayer, -1);
        List<Integer> walk = new ArrayList<>(); // do cockpit para baixo
        int cur = cockpitComp;
        int viaLayer = -1;
        while (true) {
            walk.add(cur);
            int next = -1;
            int nextLayer = -1;
            for (int[] e : edges.get(cur)) {
                if (e[0] != viaLayer) {
                    next = e[1];
                    nextLayer = e[0];
                }
            }
            if (next < 0) {
                break;
            }
            if (walk.contains(next)) {
                return fail(RocketException.Reason.STAGE_AMBIGUOUS, cells.get(first[nextLayer]));
            }
            lowerLayer[next] = nextLayer;
            viaLayer = nextLayer;
            cur = next;
        }
        if (walk.size() != comps) {
            // sobrou componente sem ligação ao cockpit por desacoplador: não é uma pilha
            for (int c = 0; c < comps; c++) {
                if (!walk.contains(c)) {
                    for (int i = 0; i < n; i++) {
                        if (comp[i] == c) {
                            return fail(RocketException.Reason.STAGE_AMBIGUOUS, cells.get(i));
                        }
                    }
                }
            }
        }
        if (walk.size() > MAX_STAGES) {
            return fail(RocketException.Reason.TOO_MANY_STAGES, cells.get(first[lowerLayer[walk.get(MAX_STAGES)]]), MAX_STAGES);
        }
        int count = walk.size();
        for (int k = 0; k < count; k++) {
            order[walk.get(k)] = count - 1 - k;
        }

        // cada estágio de baixo (com a sua camada de cima) fica inteiro abaixo do de cima: senão é lateral
        int[] maxY = new int[count];
        java.util.Arrays.fill(maxY, Integer.MIN_VALUE);
        int[] stage = new int[n];
        int[] layerFirstAbove = new int[count]; // por estágio de baixo: a primeira célula da camada que o liga ao de cima
        java.util.Arrays.fill(layerFirstAbove, -1);
        for (int k = 1; k < count; k++) {
            // o estágio k-1 (mais abaixo) é o componente walk[count-k]; a camada que o liga ao estágio k é lowerLayer dele
            layerFirstAbove[k - 1] = first[lowerLayer[walk.get(count - k)]];
        }
        int[] layerStage = new int[layers];
        for (int c = 0; c < comps; c++) {
            if (lowerLayer[c] >= 0) {
                layerStage[lowerLayer[c]] = order[c]; // a camada fica com o estágio de baixo (S5)
            }
        }
        for (int i = 0; i < n; i++) {
            stage[i] = comp[i] >= 0 ? order[comp[i]] : layerStage[layer[i]];
            RocketAssembly.Cell c = cells.get(i);
            maxY[stage[i]] = Math.max(maxY[stage[i]], c.y());
        }
        // o minY do estágio de cima deve contar só o componente dele, sem a camada que ele leva (S5 a põe no estágio, mas fica acima)
        for (int k = 0; k + 1 < count; k++) {
            int upperMin = Integer.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                if (stage[i] == k + 1 && comp[i] >= 0) {
                    upperMin = Math.min(upperMin, cells.get(i).y());
                }
            }
            if (maxY[k] >= upperMin) {
                return fail(RocketException.Reason.STAGE_LATERAL, cells.get(layerFirstAbove[k]));
            }
        }
        return ok(new Layout(count, stage));
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFF;
    }
}
