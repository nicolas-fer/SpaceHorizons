package com.spacehorizons.client.devtest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.worldgen.FaceCrossing;
import com.spacehorizons.worldgen.GhostZone;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/**
 * Só em dev: os autotestes {@code cubecross} e {@code cubecorner} do spike F1 do cubo-esfera ({@code docs/PLANO_CUBO_ESFERA.md}).
 * Um jogador de verdade (entrada de teclado simulada: W com corrida, pulo ao bater) anda na dimensão {@code spacehorizons:cubetest}
 * até a aresta, atravessa, e a cada tick o cliente registra posição, olhar e a direção na esfera; o servidor registra cada
 * travessia ({@link FaceCrossing#events()}). O roteiro fica no fim do AutoTest; as medidas e conferências, aqui.
 *
 * O que vale em cada travessia (critérios da F1): posição contínua na esfera, yaw igual ao previsto, vetor de olhar constante no
 * corpo-fixo, chunks do destino prontos antes e visíveis logo depois, sem queda, no máximo 2 ticks na zona fantasma. Os dados
 * de cada tick vão para {@code run-test/cubecross/cubetest_*.csv} e os prints para {@code screenshots/}.
 */
final class CubeDevtest {
    private static final String TAG = "[AUTOTEST] CUBE ";
    static final PlanetDefinition PLANET = Planets.CUBETEST;
    static final CubeGeometry CUBE = PlanetGeometries.cubeOf(PLANET);
    private static final PlanetTerrain TERRAIN = PlanetTerrains.analytic(PLANET);
    private static final double HALF = CUBE.faceSize() / 2.0;
    /** Ticks que o cliente tem para mostrar os chunks do destino depois da travessia (critério da F1). */
    private static final int CHUNK_DEADLINE = 40;

    private static int passed;
    private static int failed;

    private CubeDevtest() {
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

    static <T> T onServer(Minecraft mc, Function<MinecraftServer, T> body) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("sem servidor integrado");
        }
        try {
            return server.submit(() -> body.apply(server)).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("falha ao consultar o servidor", e);
        }
    }

    static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------------------------------------ roteiro

    /** Um percurso de teste: onde começa (na carta da face), para onde olha e que travessias se esperam. */
    record Case(String name, int face, double u, double v, float yaw, int[][] expected) {
        double startX() {
            return CUBE.centerX(face) + u;
        }

        double startZ() {
            return CUBE.centerZ(face) + v;
        }
    }

    /** Distância (blocos) do ponto de partida até a aresta: curta o bastante para o teste durar, longa o bastante para a pré-carga agir. */
    private static final double RUN_IN = 100.0;

    static List<Case> crossCases() {
        List<Case> cases = new ArrayList<>();
        // as três posições da aresta entre as faces 0 (centro do plano) e 1, seguindo para o leste
        cases.add(new Case("meio", 0, HALF - RUN_IN, 0.0, -90f, new int[][] {{0, 1}}));
        cases.add(new Case("50pct", 0, HALF - RUN_IN, 0.5 * HALF, -90f, new int[][] {{0, 1}}));
        cases.add(new Case("95pct", 0, HALF - RUN_IN, 0.95 * HALF, -90f, new int[][] {{0, 1}}));
        // do cinturão ao polo norte pela face 1, no meio da aresta: o plano gira 90° (a face 4 fica no alto do plano, a face 1 à direita)
        cases.add(new Case("polo", 1, 0.0, HALF - RUN_IN, 0f, new int[][] {{1, 4}}));
        // na diagonal rumo ao canto da face 0 (leste e norte), passando a 25 blocos dele (a 3 blocos o caminho corre sobre a aresta 1/4 e cruza dezenas de vezes)
        cases.add(new Case("canto", 0, HALF - 100.0, HALF - 125.0, -45f, new int[][] {{0, 1}}));
        return cases;
    }

    // -------------------------------------------------------------------------------------------- chegada

    static void arrival(Minecraft mc) {
        boolean inDimension = mc.level != null && Planets.forLevel(mc.level).filter(PLANET::equals).isPresent();
        check("dimensao", inDimension, "dim=" + mc.level.dimension().identifier());
        check("geometria_cubo", CUBE != null && CUBE.faceCount() == 6, "faces=" + (CUBE == null ? 0 : CUBE.faceCount()));
        double gravity = mc.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
        check("gravidade", Math.abs(gravity - 0.08 * PLANET.surfaceGravity()) < 1e-6, "atributo=" + gravity);
        int x = mc.player.getBlockX();
        int z = mc.player.getBlockZ();
        int ground = TERRAIN.surfaceHeight(x, z);
        check("pe_no_chao", mc.player.getY() >= ground && mc.player.getY() < ground + 60.0, "y=" + f(mc.player.getY()) + " chão=" + ground);
        check("chegada_na_face_0", CUBE.faceOf(mc.player.getX(), mc.player.getZ()) == 0 && !CUBE.isGhost(mc.player.getX(), mc.player.getZ()),
                "(" + f(mc.player.getX()) + ", " + f(mc.player.getZ()) + ")");
        FaceCrossing.reset();
    }

    /** A pré-carga a 800 blocos sem andar 800: o ponto de partida do teste de pré-carga (790 blocos da aresta leste da face 0, no meio). */
    static String preloadFarCommand() {
        double x = HALF - 790.0;
        int y = TERRAIN.surfaceHeight((int) Math.floor(x), 0) + 2;
        return String.format(Locale.ROOT, "tp @s %.2f %d 0.00 -90.0 6", x, y);
    }

    private static boolean destinationLoaded;

    /** Antes de teleportar para 790 blocos: o chunk do destino (face 1, perto da aresta) ainda não está carregado no servidor. */
    static void preloadBefore(Minecraft mc) {
        destinationLoaded = destinationChunkLoaded(mc);
        SpaceHorizons.LOGGER.info(TAG + "pré-carga: destino carregado antes de chegar a 790 blocos: {}", destinationLoaded);
    }

    /** Depois de ~100 ticks a 790 blocos: o servidor pediu e carregou o destino sem o jogador ter andado até lá. */
    static void preloadAfter(Minecraft mc) {
        boolean now = destinationChunkLoaded(mc);
        check("pre_carga_800", now, "destino (face 1, x≈4096) carregado a 790 blocos da aresta: " + now + " (antes: " + destinationLoaded + ")");
    }

    private static boolean destinationChunkLoaded(Minecraft mc) {
        double x = CUBE.centerX(1) - HALF + 0.5;
        return onServer(mc, server -> {
            for (ServerLevel l : server.getAllLevels()) {
                if (Planets.forLevel(l).filter(PLANET::equals).isPresent()) {
                    return l.getChunkSource().getChunkNow((int) Math.floor(x) >> 4, 0) != null;
                }
            }
            return false;
        });
    }

    /** Comando de teletransporte ao ponto de partida do caso (sobre o chão, olhando na direção do percurso). */
    static String teleportCommand(Case c) {
        int y = TERRAIN.surfaceHeight((int) Math.floor(c.startX()), (int) Math.floor(c.startZ())) + 2;
        return String.format(Locale.ROOT, "tp @s %.2f %d %.2f %.1f 6", c.startX(), y, c.startZ(), c.yaw());
    }

    // ------------------------------------------------------------------------------------------ andar

    /** Teclado simulado: W com corrida e, quando bate numa parede, pulo. */
    static final class Walker extends ClientInput {
        boolean jump;

        @Override
        public void tick() {
            this.keyPresses = new Input(true, false, false, false, this.jump, false, true);
            this.moveVector = new Vec2(0.0F, 1.0F);
        }
    }

    private static ClientInput savedInput;
    private static final Walker WALKER = new Walker();

    static void takeControl(Minecraft mc) {
        if (!(mc.player.input instanceof Walker)) {
            savedInput = mc.player.input;
        }
        mc.player.input = WALKER;
        mc.player.getAbilities().flying = false;
        mc.player.onUpdateAbilities();
    }

    static void releaseControl(Minecraft mc) {
        if (savedInput != null) {
            mc.player.input = savedInput;
        }
        WALKER.jump = false;
    }

    // ----------------------------------------------------------------------------------------- um percurso

    private record Sample(int tick, double x, double y, double z, float yaw, float pitch, int face, double edge, double[] dir) {
    }

    private static Case current;
    private static final List<Sample> SAMPLES = new ArrayList<>();
    private static final List<int[]> JUMPS = new ArrayList<>(); // índices (nas amostras) do primeiro tick depois de cada travessia
    private static int tickInRun;
    private static int lastJumpTick;
    private static int stuck;
    private static boolean shotBefore;
    private static boolean ghostGroundChecked;
    private static final List<Integer> CHUNKS_READY = new ArrayList<>();
    private static final List<Integer> CHUNKS_READY_WIDE = new ArrayList<>();

    static void begin(Minecraft mc, Case c) {
        current = c;
        SAMPLES.clear();
        JUMPS.clear();
        CHUNKS_READY.clear();
        CHUNKS_READY_WIDE.clear();
        tickInRun = 0;
        lastJumpTick = -1;
        stuck = 0;
        shotBefore = false;
        ghostGroundChecked = false;
        FaceCrossing.reset();
        takeControl(mc);
        SpaceHorizons.LOGGER.info(TAG + "percurso '{}' começa em face {} ({}, {}), yaw {}", c.name(), c.face(), f(c.startX()), f(c.startZ()), c.yaw());
    }

    /** Um tick do percurso (chamado a cada tick do cliente); devolve true quando acabou. */
    static boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || current == null) {
            return true;
        }
        tickInRun++;
        double[] dir = new double[3];
        CUBE.toDirection(p.getX(), p.getZ(), dir);
        Sample s = new Sample(tickInRun, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), CUBE.faceOf(p.getX(), p.getZ()),
                CUBE.edgeDistance(p.getX(), p.getZ()), dir);
        Sample previous = SAMPLES.isEmpty() ? null : SAMPLES.get(SAMPLES.size() - 1);
        SAMPLES.add(s);
        if (previous != null) {
            double step = Math.hypot(s.x() - previous.x(), s.z() - previous.z());
            if (step > 50.0) {
                // o servidor trouxe o jogador para a face vizinha
                JUMPS.add(new int[] {SAMPLES.size() - 1});
                lastJumpTick = tickInRun;
                shot(mc, "b_cruzou" + JUMPS.size());
            } else {
                stuck = step < 0.02 ? stuck + 1 : 0;
            }
        }
        // sem mouse o jogador não muda o olhar: segura o rumo do percurso até a primeira travessia (depois o servidor é quem gira)
        if (JUMPS.isEmpty()) {
            p.setYRot(current.yaw());
            p.setXRot(6f);
        }
        // pula quando bate numa parede
        WALKER.jump = p.horizontalCollision || stuck > 10;
        // antes de cruzar: um print a ~25 blocos da aresta e a conferência de que o chão da zona fantasma é o da face vizinha
        if (JUMPS.isEmpty() && s.edge() < 25.0 && !shotBefore) {
            shotBefore = true;
            shot(mc, "a_antes");
        }
        if (JUMPS.isEmpty() && s.edge() < 60.0 && !ghostGroundChecked) {
            ghostGroundChecked = true;
            checkGhostGround(mc, s);
        }
        if (!JUMPS.isEmpty()) {
            int since = tickInRun - lastJumpTick;
            if (CHUNKS_READY.size() < JUMPS.size() && chunksReady(mc, 1)) {
                CHUNKS_READY.add(since);
            }
            if (CHUNKS_READY_WIDE.size() < JUMPS.size() && chunksReady(mc, 4)) {
                CHUNKS_READY_WIDE.add(since);
            }
            if (since == CHUNK_DEADLINE) {
                shot(mc, "c_depois" + JUMPS.size());
            }
            int goal = current.expected().length;
            if (since >= 70 && JUMPS.size() >= goal) {
                return true;
            }
        }
        if (tickInRun > 4_000) {
            SpaceHorizons.LOGGER.warn(TAG + "percurso '{}' passou de 4.000 ticks sem terminar", current.name());
            return true;
        }
        return false;
    }

    /** O chão da zona fantasma (cliente) é o da face vizinha (função da esfera): 30 blocos além da aresta. */
    private static void checkGhostGround(Minecraft mc, Sample s) {
        int face = s.face();
        double u = s.x() - CUBE.centerX(face);
        double v = s.z() - CUBE.centerZ(face);
        // anda ao longo da direção do jogador até a zona fantasma
        double hx = -Math.sin(Math.toRadians(s.yaw()));
        double hz = Math.cos(Math.toRadians(s.yaw()));
        double dist = 0;
        double x = s.x();
        double z = s.z();
        while (!CUBE.isGhost(x, z) && dist < 200) {
            x += hx;
            z += hz;
            dist++;
        }
        x += hx * 30;
        z += hz * 30;
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        if (!mc.level.hasChunk(bx >> 4, bz >> 4)) {
            SpaceHorizons.LOGGER.info(TAG + "chão da zona fantasma: chunk de ({}, {}) ainda não chegou ao cliente", bx, bz);
            ghostGroundChecked = false;
            return;
        }
        int client = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
        int analytic = TERRAIN.surfaceHeight(bx, bz);
        // o ponto equivalente na carta da face vizinha: mesma direção da esfera
        double[] dir = new double[3];
        double[] real = new double[3];
        CUBE.toDirection(bx + 0.5, bz + 0.5, dir);
        CUBE.fromDirection(dir[0], dir[1], dir[2], real);
        int neighbor = TERRAIN.surfaceHeight((int) Math.floor(real[1]), (int) Math.floor(real[2]));
        check("chao_fantasma_" + current.name(), client == analytic && Math.abs(analytic - neighbor) <= 4,
                "zona fantasma (" + bx + ", " + bz + ") cliente=" + client + " analítico=" + analytic + "; mesmo ponto na face "
                        + (int) real[0] + " = " + neighbor + " (u=" + f(u) + ", v=" + f(v) + ")");
    }

    private static boolean chunksReady(Minecraft mc, int radius) {
        int cx = (int) Math.floor(mc.player.getX()) >> 4;
        int cz = (int) Math.floor(mc.player.getZ()) >> 4;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!mc.level.hasChunk(cx + dx, cz + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void shot(Minecraft mc, String what) {
        String name = "cubecross_" + current.name() + "_" + what;
        Screenshot.grab(mc.gameDirectory, "autotest_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                msg -> SpaceHorizons.LOGGER.info(TAG + "print salvo: {}", msg.getString()));
        SpaceHorizons.LOGGER.info(TAG + "print {} na posição ({}, {}) yaw {}", name, f(mc.player.getX()), f(mc.player.getZ()), f(mc.player.getYRot()));
    }

    // ---------------------------------------------------------------------------------------- conferências

    static void finish(Minecraft mc) {
        releaseControl(mc);
        Case c = current;
        List<FaceCrossing.Event> events = FaceCrossing.events();
        writeCsv(mc, c.name());
        String name = c.name();
        // 1. as travessias esperadas, pela ordem
        boolean sequence = events.size() == c.expected().length;
        for (int i = 0; sequence && i < events.size(); i++) {
            sequence = events.get(i).fromFace() == c.expected()[i][0] && events.get(i).toFace() == c.expected()[i][1];
        }
        StringBuilder seen = new StringBuilder();
        for (FaceCrossing.Event e : events) {
            seen.append("face ").append(e.fromFace()).append(" → ").append(e.toFace()).append("; ");
        }
        check("travessias_" + name, sequence, "esperado " + describe(c.expected()) + ", servidor: " + seen);
        check("cruzamento_no_log_" + name, !events.isEmpty(), events.size() + " linhas CRUZAMENTO face a → b");
        // 2. por travessia
        double speed = 0;
        for (int i = 1; i < SAMPLES.size(); i++) {
            Sample a = SAMPLES.get(i - 1);
            Sample b = SAMPLES.get(i);
            double step = Math.hypot(b.x() - a.x(), b.z() - a.z());
            if (step < 50.0) {
                speed = Math.max(speed, step);
            }
        }
        for (int j = 0; j < JUMPS.size() && j < events.size(); j++) {
            int index = JUMPS.get(j)[0];
            Sample pre = SAMPLES.get(index - 1);
            Sample post = SAMPLES.get(index);
            FaceCrossing.Event e = events.get(j);
            String tag = name + "_" + (j + 1);
            // posição contínua na esfera
            double arc = Math.acos(Math.max(-1, Math.min(1, dot(pre.dir(), post.dir())))) * CUBE.radius();
            double serverArc = serverArc(e);
            check("posicao_continua_" + tag, arc <= speed * 1.05 + 0.5 + serverTolerance(speed),
                    "arco entre os dois ticks " + f(arc) + " blocos (velocidade " + f(speed) + "/tick; servidor: do ponto fantasma ao destino " + f(serverArc) + ")");
            // yaw previsto, pelo quadro numérico (independente do analítico)
            double expectedYaw = predictedYaw(pre, post);
            double yawError = Math.abs(angleDifference(post.yaw(), expectedYaw));
            check("yaw_previsto_" + tag, yawError <= 1.0,
                    "yaw " + f(pre.yaw()) + " → " + f(post.yaw()) + ", previsto " + f(expectedYaw) + ", servidor " + f(e.yawBefore()) + " → "
                            + f(e.yawAfter()) + " (giro " + f(e.turnDegrees()) + "°)");
            // vetor de olhar no corpo-fixo
            double lookDelta = lookDeltaDegrees(pre, post);
            check("olhar_constante_" + tag, lookDelta <= 0.3, "o vetor de olhar no corpo-fixo muda " + f(lookDelta) + "°");
            // chunks
            check("chunks_prontos_antes_" + tag, e.destinationLoaded(), "chunk do destino carregado no servidor no tick do cruzamento: " + e.destinationLoaded());
            int ready = j < CHUNKS_READY.size() ? CHUNKS_READY.get(j) : 9_999;
            int wide = j < CHUNKS_READY_WIDE.size() ? CHUNKS_READY_WIDE.get(j) : 9_999;
            check("chunks_visiveis_" + tag, ready <= CHUNK_DEADLINE, "3x3 chunks no cliente " + ready + " ticks depois (9x9: " + wide + ")");
            // zona fantasma
            check("zona_fantasma_" + tag, e.ghostTicks() <= 2, e.ghostTicks() + " tick(s) na zona fantasma antes de cruzar");
            // sem queda: 5 ticks depois do salto o jogador está no chão (ou acima)
            double worst = Double.MAX_VALUE;
            for (int k = index + 5; k < Math.min(SAMPLES.size(), index + 40); k++) {
                Sample q = SAMPLES.get(k);
                if (!CUBE.isGhost(q.x(), q.z())) {
                    int ground = TERRAIN.surfaceHeight((int) Math.floor(q.x()), (int) Math.floor(q.z()));
                    worst = Math.min(worst, q.y() - (ground + 1));
                }
            }
            check("sem_queda_" + tag, worst >= -1.0, "menor altura sobre o chão nos 35 ticks seguintes: " + f(worst));
        }
        check("zona_fantasma_maximo_" + name, FaceCrossing.maxGhostTicks() <= 2, "no máximo " + FaceCrossing.maxGhostTicks() + " ticks seguidos");
        current = null;
    }

    /** A tolerância extra da posição por causa da latência do cliente: o servidor ainda ia 1 tick à frente do que o cliente mostrava. */
    private static double serverTolerance(double speed) {
        return speed * 1.0;
    }

    private static double serverArc(FaceCrossing.Event e) {
        double[] a = new double[3];
        double[] b = new double[3];
        // os dois pontos são da mesma direção da esfera (±MIN_INSET): o arco entre a carta fantasma e o destino
        CUBE.toDirection(e.fromX(), e.fromZ(), a);
        CUBE.toDirection(e.toX(), e.toZ(), b);
        return Math.acos(Math.max(-1, Math.min(1, dot(a, b)))) * CUBE.radius();
    }

    private static String describe(int[][] expected) {
        StringBuilder sb = new StringBuilder();
        for (int[] e : expected) {
            sb.append("face ").append(e[0]).append(" → ").append(e[1]).append("; ");
        }
        return sb.toString();
    }

    private static void writeCsv(Minecraft mc, String name) {
        StringBuilder sb = new StringBuilder("tick,x,y,z,yaw,pitch,face,edge,dx,dy,dz\n");
        for (Sample s : SAMPLES) {
            sb.append(s.tick()).append(',').append(f(s.x())).append(',').append(f(s.y())).append(',').append(f(s.z())).append(',')
                    .append(f(s.yaw())).append(',').append(f(s.pitch())).append(',').append(s.face()).append(',').append(f(s.edge()))
                    .append(',').append(String.format(Locale.ROOT, "%.6f,%.6f,%.6f", s.dir()[0], s.dir()[1], s.dir()[2])).append('\n');
        }
        try {
            Path dir = mc.gameDirectory.toPath().resolve("cubetest_logs");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("cubetest_" + name + ".csv"), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            SpaceHorizons.LOGGER.warn(TAG + "não consegui gravar o CSV de {}", name, e);
        }
    }

    // --------------------------------------------------------------------------- quadro numérico (independente)

    /**
     * Quadro leste/cima/norte por diferenças finitas da direção (±1 bloco) e fatoração polar por autovalores: não usa o Jacobiano
     * analítico nem a fórmula fechada de {@link CubeGeometry#frame}, então confere a matemática por outro caminho.
     */
    static double[] numericFrame(double x, double z) {
        double[] a = new double[3];
        double[] b = new double[3];
        double[] c = new double[3];
        double[] d = new double[3];
        CUBE.toDirection(x + 1.0, z, a);
        CUBE.toDirection(x - 1.0, z, b);
        CUBE.toDirection(x, z + 1.0, c);
        CUBE.toDirection(x, z - 1.0, d);
        double[] j0 = new double[3];
        double[] j1 = new double[3];
        for (int i = 0; i < 3; i++) {
            j0[i] = (a[i] - b[i]) / 2.0;
            j1[i] = (c[i] - d[i]) / 2.0;
        }
        double m11 = dot(j0, j0);
        double m22 = dot(j1, j1);
        double m12 = dot(j0, j1);
        // M = V diag(l1, l2) Vᵀ
        double theta = 0.5 * Math.atan2(2 * m12, m11 - m22);
        double cs = Math.cos(theta);
        double sn = Math.sin(theta);
        double l1 = m11 * cs * cs + 2 * m12 * cs * sn + m22 * sn * sn;
        double l2 = m11 * sn * sn - 2 * m12 * cs * sn + m22 * cs * cs;
        double i1 = 1.0 / Math.sqrt(l1);
        double i2 = 1.0 / Math.sqrt(l2);
        // M^(−1/2) = V diag(i1, i2) Vᵀ com V = [[cs, −sn], [sn, cs]]
        double n11 = cs * cs * i1 + sn * sn * i2;
        double n22 = sn * sn * i1 + cs * cs * i2;
        double n12 = cs * sn * (i1 - i2);
        double[] frame = new double[9];
        double[] dir = new double[3];
        CUBE.toDirection(x, z, dir);
        for (int i = 0; i < 3; i++) {
            frame[i] = j0[i] * n11 + j1[i] * n12;
            frame[3 + i] = dir[i];
            frame[6 + i] = j0[i] * n12 + j1[i] * n22;
        }
        return frame;
    }

    /** Vetor de olhar no corpo-fixo para (yaw, pitch) do Minecraft no quadro dado. */
    private static double[] look(double[] frame, float yaw, float pitch) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        double hx = -Math.sin(y) * Math.cos(p);
        double hz = Math.cos(y) * Math.cos(p);
        double up = -Math.sin(p);
        double[] out = new double[3];
        for (int i = 0; i < 3; i++) {
            out[i] = hx * frame[i] + up * frame[3 + i] + hz * frame[6 + i];
        }
        return out;
    }

    private static double lookDeltaDegrees(Sample pre, Sample post) {
        double[] a = look(numericFrame(pre.x(), pre.z()), pre.yaw(), pre.pitch());
        double[] b = look(numericFrame(post.x(), post.z()), post.yaw(), post.pitch());
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot(a, b)))));
    }

    /** Yaw do depois que mantém o olhar horizontal do antes no corpo-fixo (quadros numéricos nos dois pontos). */
    private static double predictedYaw(Sample pre, Sample post) {
        double[] fa = numericFrame(pre.x(), pre.z());
        double[] fb = numericFrame(post.x(), post.z());
        double y = Math.toRadians(pre.yaw());
        double hx = -Math.sin(y);
        double hz = Math.cos(y);
        double[] t = new double[3];
        for (int i = 0; i < 3; i++) {
            t[i] = hx * fa[i] + hz * fa[6 + i];
        }
        double east = dot(t, new double[] {fb[0], fb[1], fb[2]});
        double north = dot(t, new double[] {fb[6], fb[7], fb[8]});
        return Math.toDegrees(Math.atan2(-east, north));
    }

    static double angleDifference(double a, double b) {
        double d = (a - b) % 360.0;
        if (d > 180) {
            d -= 360;
        } else if (d < -180) {
            d += 360;
        }
        return d;
    }

    static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static double norm(double[] a) {
        return Math.sqrt(dot(a, a));
    }

    // ----------------------------------------------------------------------------------- zona fantasma (D12)

    /**
     * Quebrar, colocar e nascer são recusados na zona fantasma e aceitos no resto: dispara os eventos do jogo no servidor com um
     * ponto fantasma (além da aresta da face 0) e um ponto interior.
     */
    static void ghostRules(Minecraft mc) {
        boolean[] result = onServer(mc, server -> {
            ServerLevel level = null;
            for (ServerLevel l : server.getAllLevels()) {
                if (Planets.forLevel(l).filter(PLANET::equals).isPresent()) {
                    level = l;
                }
            }
            if (level == null || server.getPlayerList().getPlayers().isEmpty()) {
                return new boolean[] {false, false, false, false, false, false};
            }
            var player = server.getPlayerList().getPlayers().get(0);
            net.minecraft.core.BlockPos ghost = new net.minecraft.core.BlockPos((int) HALF + 100, 80, 0);
            net.minecraft.core.BlockPos inside = new net.minecraft.core.BlockPos(100, 80, 0);
            var state = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            boolean breakGhost = fireBreak(level, ghost, state, player);
            boolean breakInside = fireBreak(level, inside, state, player);
            boolean placeGhost = firePlace(level, ghost, state, player);
            boolean placeInside = firePlace(level, inside, state, player);
            boolean spawnGhost = fireSpawn(level, ghost);
            boolean spawnInside = fireSpawn(level, inside);
            return new boolean[] {breakGhost, breakInside, placeGhost, placeInside, spawnGhost, spawnInside};
        });
        check("fantasma_quebrar", result[0] && !result[1], "recusado na zona fantasma: " + result[0] + "; recusado dentro da face: " + result[1]);
        check("fantasma_colocar", result[2] && !result[3], "recusado na zona fantasma: " + result[2] + "; recusado dentro da face: " + result[3]);
        check("fantasma_nascer", result[4] && !result[5], "recusado na zona fantasma: " + result[4] + "; recusado dentro da face: " + result[5]);
        check("fantasma_predicado", GhostZone.blocks(mc.level, HALF + 100, 0) && !GhostZone.blocks(mc.level, 100, 0),
                "no cliente também (o cliente nem mostra o bloco sumindo)");
    }

    private static boolean fireBreak(ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.server.level.ServerPlayer player) {
        var event = new net.neoforged.neoforge.event.level.block.BreakBlockEvent(level, pos, state, player);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    private static boolean firePlace(ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.server.level.ServerPlayer player) {
        var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), level, pos);
        var event = new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(snapshot, state, player);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    private static boolean fireSpawn(ServerLevel level, net.minecraft.core.BlockPos pos) {
        var pig = net.minecraft.world.entity.EntityTypes.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (pig == null) {
            SpaceHorizons.LOGGER.warn(TAG + "não consegui criar o porco do teste de nascimento");
            return false;
        }
        pig.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        // o caminho do jogo: EventHooks dispara o FinalizeSpawnEvent com a posição do mob
        net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(pig, level, level.getCurrentDifficultyAt(pos),
                net.minecraft.world.entity.EntitySpawnReason.COMMAND, null);
        return pig.isSpawnCancelled();
    }

    // ----------------------------------------------------------------------------------- cubecorner

    /** O percurso fechado em volta do canto (1, 1, 1): faces 0, 4 e 1. */
    static final double LOOP_RADIUS = 30.0;
    private static final double[] CORNER = {1 / Math.sqrt(3), 1 / Math.sqrt(3), 1 / Math.sqrt(3)};
    private static double loopAzimuth;
    private static double loopPreviousAzimuth;
    private static double[] loopBasis1;
    private static double[] loopBasis2;
    private static double loopStartX;
    private static double loopStartZ;
    private static double[] loopStartLook;
    private static int loopTicks;
    private static final List<double[]> LOOP_JUMPS = new ArrayList<>(); // {yaw do servidor, yaw da condução no destino}
    private static double loopMaxRadialError;
    private static double loopLastX;
    private static double loopLastZ;
    private static boolean loopDone;

    /** Ponto de partida do círculo: o canto empurrado LOOP_RADIUS/R em direção ao centro da face 0. Devolve {x, z}. */
    static double[] loopStart() {
        double[] away = {1 - CORNER[0] * CORNER[0], -CORNER[0] * CORNER[1], -CORNER[0] * CORNER[2]};
        double an = norm(away);
        double[] b1 = {away[0] / an, away[1] / an, away[2] / an};
        double angle = LOOP_RADIUS / CUBE.radius();
        double[] start = new double[3];
        for (int i = 0; i < 3; i++) {
            start[i] = CORNER[i] * Math.cos(angle) + b1[i] * Math.sin(angle);
        }
        loopBasis1 = b1;
        loopBasis2 = cross(CORNER, b1);
        double[] plane = new double[3];
        CUBE.fromDirection(start[0], start[1], start[2], plane);
        return new double[] {plane[1], plane[2]};
    }

    static String loopTeleportCommand() {
        double[] start = loopStart();
        int y = TERRAIN.surfaceHeight((int) Math.floor(start[0]), (int) Math.floor(start[1])) + 2;
        return String.format(Locale.ROOT, "tp @s %.2f %d %.2f", start[0], y, start[1]);
    }

    static void beginLoop(Minecraft mc) {
        FaceCrossing.reset();
        SAMPLES.clear();
        LOOP_JUMPS.clear();
        loopAzimuth = 0;
        loopPreviousAzimuth = azimuthOf(mc.player.getX(), mc.player.getZ());
        loopStartX = mc.player.getX();
        loopStartZ = mc.player.getZ();
        loopStartLook = steer(mc.player.getX(), mc.player.getZ(), new double[2], new double[9]);
        loopTicks = 0;
        loopMaxRadialError = 0;
        loopLastX = loopStartX;
        loopLastZ = loopStartZ;
        loopDone = false;
        current = new Case("laco", 0, 0, 0, 0f, new int[][] {{0, 4}, {4, 1}, {1, 0}});
        takeControl(mc);
        SpaceHorizons.LOGGER.info(TAG + "laço em volta do canto (1,1,1) começa em ({}, {}), raio {} blocos", f(loopStartX), f(loopStartZ), f(LOOP_RADIUS));
    }

    private static double azimuthOf(double x, double z) {
        double[] s = new double[3];
        CUBE.toDirection(x, z, s);
        return Math.atan2(dot(s, loopBasis2), dot(s, loopBasis1));
    }

    /**
     * Para onde o andarilho olha em (x, z): tangente ao círculo em volta do canto, corrigida para ficar a LOOP_RADIUS dele.
     * Devolve o vetor no corpo-fixo; em {@code h} o passo unitário no plano (pelo Jacobiano) e em {@code q} o quadro.
     */
    private static double[] steer(double x, double z, double[] h, double[] q) {
        double[] s = new double[3];
        CUBE.toDirection(x, z, s);
        double cs = dot(s, CORNER);
        double[] t = cross(CORNER, s);
        double tn = norm(t);
        double arc = Math.acos(Math.max(-1, Math.min(1, cs))) * CUBE.radius();
        double[] away = new double[3];
        for (int i = 0; i < 3; i++) {
            away[i] = s[i] * cs - CORNER[i];
        }
        double an = norm(away);
        double[] want = new double[3];
        for (int i = 0; i < 3; i++) {
            want[i] = t[i] / tn - (arc - LOOP_RADIUS) / 40.0 * away[i] / an;
        }
        double wn = norm(want);
        for (int i = 0; i < 3; i++) {
            want[i] /= wn;
        }
        double[] j = new double[6];
        CUBE.jacobian(x, z, j);
        double m11 = j[0] * j[0] + j[1] * j[1] + j[2] * j[2];
        double m22 = j[3] * j[3] + j[4] * j[4] + j[5] * j[5];
        double m12 = j[0] * j[3] + j[1] * j[4] + j[2] * j[5];
        double r1 = j[0] * want[0] + j[1] * want[1] + j[2] * want[2];
        double r2 = j[3] * want[0] + j[4] * want[1] + j[5] * want[2];
        double det = m11 * m22 - m12 * m12;
        double hx = (m22 * r1 - m12 * r2) / det;
        double hz = (m11 * r2 - m12 * r1) / det;
        double hn = Math.hypot(hx, hz);
        h[0] = hx / hn;
        h[1] = hz / hn;
        CUBE.frame(x, z, q);
        double[] look = new double[3];
        for (int i = 0; i < 3; i++) {
            look[i] = h[0] * q[i] + h[1] * q[6 + i];
        }
        return look;
    }

    /** Um tick do laço: conduz o olhar, anda e conta as voltas. Devolve true quando volta ao início (azimute de 360°). */
    static boolean loopTick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || loopDone) {
            return true;
        }
        loopTicks++;
        double x = p.getX();
        double z = p.getZ();
        double step = Math.hypot(x - loopLastX, z - loopLastZ);
        double[] h = new double[2];
        double[] q = new double[9];
        // onde o olhar do jogador está agora (antes de a condução corrigir): se o servidor acabou de girar, é o yaw do servidor
        if (step > 50.0) {
            double[] hs = new double[2];
            double[] qs = new double[9];
            steer(x, z, hs, qs);
            double steerYaw = Math.toDegrees(Math.atan2(-hs[0], hs[1]));
            LOOP_JUMPS.add(new double[] {p.getYRot(), steerYaw});
            shotLoop(mc, "b_cruzou" + LOOP_JUMPS.size());
        }
        loopLastX = x;
        loopLastZ = z;
        double[] s = new double[3];
        CUBE.toDirection(x, z, s);
        double arc = Math.acos(Math.max(-1, Math.min(1, dot(s, CORNER)))) * CUBE.radius();
        loopMaxRadialError = loopTicks > 40 ? Math.max(loopMaxRadialError, Math.abs(arc - LOOP_RADIUS)) : loopMaxRadialError;
        steer(x, z, h, q);
        p.setYRot((float) Math.toDegrees(Math.atan2(-h[0], h[1])));
        p.setXRot(6f);
        WALKER.jump = p.horizontalCollision;
        double az = azimuthOf(x, z);
        double delta = az - loopPreviousAzimuth;
        if (delta > Math.PI) {
            delta -= 2 * Math.PI;
        } else if (delta < -Math.PI) {
            delta += 2 * Math.PI;
        }
        loopAzimuth += delta;
        loopPreviousAzimuth = az;
        if (loopTicks == 120) {
            shotLoop(mc, "a_inicio");
        }
        if (Math.abs(loopAzimuth) >= 2 * Math.PI) {
            loopDone = true;
            return true;
        }
        if (loopTicks > 6_000) {
            SpaceHorizons.LOGGER.warn(TAG + "o laço passou de 6.000 ticks sem fechar (azimute {} graus)", f(Math.toDegrees(loopAzimuth)));
            loopDone = true;
            return true;
        }
        return false;
    }

    private static void shotLoop(Minecraft mc, String what) {
        String name = "cubecorner_" + what;
        Screenshot.grab(mc.gameDirectory, "autotest_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                msg -> SpaceHorizons.LOGGER.info(TAG + "print salvo: {}", msg.getString()));
        SpaceHorizons.LOGGER.info(TAG + "print {} na posição ({}, {}) yaw {}", name, f(mc.player.getX()), f(mc.player.getZ()), f(mc.player.getYRot()));
    }

    static void finishLoop(Minecraft mc) {
        releaseControl(mc);
        List<FaceCrossing.Event> events = FaceCrossing.events();
        StringBuilder seen = new StringBuilder();
        for (FaceCrossing.Event e : events) {
            seen.append("face ").append(e.fromFace()).append(" → ").append(e.toFace()).append("; ");
        }
        check("laco_fechou", Math.abs(loopAzimuth) >= 2 * Math.PI - 1e-9, "azimute em volta do canto " + f(Math.toDegrees(loopAzimuth)) + "° em " + loopTicks + " ticks");
        check("laco_tres_travessias", events.size() == 3, events.size() + " travessias: " + seen);
        boolean order = events.size() == 3 && events.get(0).toFace() == events.get(1).fromFace() && events.get(1).toFace() == events.get(2).fromFace()
                && events.get(2).toFace() == events.get(0).fromFace();
        check("laco_a_b_c_a", order, "A→B→C→A: " + seen);
        // volta ao início
        double[] a = new double[3];
        double[] b = new double[3];
        CUBE.toDirection(loopStartX, loopStartZ, a);
        CUBE.toDirection(mc.player.getX(), mc.player.getZ(), b);
        double arc = Math.acos(Math.max(-1, Math.min(1, dot(a, b)))) * CUBE.radius();
        check("laco_volta_ao_inicio", arc <= 3.0, "a " + f(arc) + " blocos do ponto de partida na esfera (início (" + f(loopStartX) + ", " + f(loopStartZ)
                + "), fim (" + f(mc.player.getX()) + ", " + f(mc.player.getZ()) + "))");
        double[] endLook = steer(mc.player.getX(), mc.player.getZ(), new double[2], new double[9]);
        double lookDelta = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot(loopStartLook, endLook)))));
        check("laco_olhar_volta_igual", lookDelta <= 10.0, "o olhar no corpo-fixo no fim difere " + f(lookDelta) + "° do início");
        double worstYaw = 0;
        for (double[] jump : LOOP_JUMPS) {
            worstYaw = Math.max(worstYaw, Math.abs(angleDifference(jump[0], jump[1])));
        }
        check("laco_yaw_do_servidor_segue_a_trajetoria", LOOP_JUMPS.size() == events.size() && worstYaw <= 30.0,
                "yaw girado pelo servidor (olhar contínuo, D3) contra o rumo da grade no destino: pior diferença " + f(worstYaw) + "° em " + LOOP_JUMPS.size() + " travessias");
        check("laco_raio", loopMaxRadialError <= 4.0, "o andarilho ficou a no máximo " + f(loopMaxRadialError) + " blocos do raio de " + f(LOOP_RADIUS));
        check("laco_zona_fantasma", FaceCrossing.maxGhostTicks() <= 2, "no máximo " + FaceCrossing.maxGhostTicks() + " ticks seguidos na zona fantasma");
        boolean loaded = true;
        for (FaceCrossing.Event e : events) {
            loaded &= e.destinationLoaded();
        }
        check("laco_chunks_prontos_antes", loaded, "chunk do destino carregado no tick de cada travessia");
        current = null;
    }
}
