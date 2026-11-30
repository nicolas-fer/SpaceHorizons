package com.spacehorizons.client.space;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.spacehorizons.client.FrameBob;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.atmosphere.AtmosphereClient;
import com.spacehorizons.planet.atmosphere.AtmosphereModel;
import com.spacehorizons.client.planetmesh.PlanetMeshProjection;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.space.SolarSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Desenha os corpos do SolarSystem como esferas reais no céu de qualquer planeta (a Lua vista da Terra, a Terra com
 * halo vista da Lua) e do espaço aberto (a Terra e a Lua, as duas, vistas de dentro da dimensão de espaço), como "fundo"
 * do frame: depois do céu e ANTES da malha orbital, do terreno e da faixa de LOD (o listener roda com prioridade alta), então o
 * chão do planeta atual cobre o que estiver atrás dele.
 *
 * Posição e orientação: os corpos se movem (a Lua orbita e gira sincronizada), então tudo é calculado no instante do
 * relógio do Overworld com a parte fracionária do frame (SpaceSun.clock), que dá movimento suave entre ticks. De onde se
 * olha (o chão de um planeta ou o espaço aberto) vem do {@link SkyObserver}: ele leva o vetor do centro do outro corpo à
 * câmera, no espaço, para os eixos locais da câmera, e dá a matriz que leva os eixos fixos de cada esfera aos locais. A
 * esfera é fixa no corpo (BodyMeshCache) e uma matriz de modelo faz o resto: rotação dos eixos do corpo para os locais da
 * câmera (inclui a orientação dos dois corpos naquele instante), escala do scaled space e translação até o centro. O
 * shader é o do terreno orbital (ver BodySky, "por que não há salto").
 *
 * Roda no render thread; a geração das esferas é assíncrona (BodyMeshCache). Qualquer falha de render desliga o
 * módulo em vez de derrubar o jogo.
 */
final class BodyRenderer {
    /** Planos próprios: os corpos estão a milhares de blocos. */
    static final float NEAR_PLANE = 16.0F;
    static final float FAR_PLANE = 1_000_000.0F;
    /** Luz ambiente do lado noturno (a mesma da malha orbital). */
    static final float NIGHT_AMBIENT = 0.07F;
    /** Disco menor que isto (em pixels de raio) não vale um draw. */
    static final double MIN_PIXEL_RADIUS = 0.35;
    /** No máximo isto de corpos por frame (um anel de buffers para cada): todos os de {@link SolarSystem#SKY_BODIES}, que são desenhados do mais longe ao mais perto. */
    static final int MAX_BODIES = 16;
    /**
     * Raio angular (rad) a partir do qual um corpo de {@link SolarSystem#SKY_PLANETS} deixa de ser o disco liso de {@link PlanetDisc} e vira a
     * esfera como os outros corpos, com a superfície real (~0,7° de raio, uns 10 pixels numa tela de 1080 linhas). Abaixo disso a esfera não é desenhada.
     */
    static final double SPHERE_MIN_ANGULAR_RADIUS = 0.012;
    /**
     * Histerese da troca: quem já é esfera só volta a disco abaixo desta fração do limite. Sem ela, um corpo que fica no limite (Vênus visto da
     * órbita de Marte, a 0,0122 rad) troca de disco para esfera e volta a cada poucos quadros.
     */
    static final double SPHERE_HYSTERESIS = 0.8;

    /** Corpos de {@link SolarSystem#SKY_PLANETS} desenhados como esfera neste momento (decidido uma vez por quadro, com histerese). */
    private final java.util.Set<SolarSystem.Body> spheres = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** Intensidade do halo de um corpo visto de fora (só o limbo; o disco fica sem véu). */
    private static final double FAR_HALO_VISIBILITY = 1.0;

    private static final int UBO_SIZE = new Std140SizeCalculator().putMat4f().putMat4f().putVec4().putVec4().get();

    static final BodyRenderer INSTANCE = new BodyRenderer();

    /** Um corpo a desenhar neste frame. */
    private record Candidate(SolarSystem.Body body, BodySky.Apparent apparent, boolean self) {
    }

    private final BodyMeshCache cache = new BodyMeshCache();
    private final BodyCap cap = new BodyCap();
    private final RingRenderer ringRenderer = new RingRenderer();
    /** Diagnóstico do autoteste: bytes das esferas na GPU no último quadro. */
    static volatile long diagSphereBytes;
    private final MappableRingBuffer[] ubos = new MappableRingBuffer[MAX_BODIES];
    private final Map<Identifier, Integer> lastSegments = new HashMap<>();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f model = new Matrix4f();
    private final Matrix4f rotation = new Matrix4f();
    private final Matrix4f mvp = new Matrix4f();
    private final double[] meshBasis = new double[9];

    /**
     * Diagnóstico do autoteste (pisca de corpos): quadros desenhados, mudanças do conjunto de corpos desenhados de um quadro para o seguinte e a
     * máscara do último quadro (um bit por corpo de {@code SolarSystem.BODIES}).
     */
    public static volatile long diagFrames;
    public static volatile long diagFlips;
    public static volatile int diagMask;
    private static boolean diagHasPrevious;
    /** Diagnóstico: por que cada corpo (índice de {@code SKY_BODIES}) não foi desenhado neste quadro: "ok", "perto" (o próprio planeta), "dentro", "pequeno", "disco", "frustum", "esfera" ou "vaga". */
    private static final String[] diagWhy = new String[32];

    /**
     * Diagnóstico do autoteste do céu da nave (shipsky3p): a matriz de vista (ordem de linhas) e a escala da projeção deste quadro e o centro
     * da Terra desenhada em NDC, ou null se ela não foi desenhada.
     */
    static volatile double @Nullable [] diagView;
    /** Diagnóstico: a vista do estágio do quadro (a do vanilla, com o balanço de andar), a que o halo e o céu usam; {@link #diagView} é a dos corpos. */
    static volatile double @Nullable [] diagStageView;
    /** Diagnóstico: o maior desvio (elemento da matriz, ~radianos) entre a vista dos corpos e a do estágio desde o último zero, medido a CADA quadro. */
    static volatile double diagMaxLayerDiff;
    /** Diagnóstico: o relógio do céu usado no quadro (o esperado do autoteste precisa do mesmo instante, não o do tick). */
    static volatile double diagClock;
    static volatile double diagM00;
    static volatile double diagM11;
    static volatile double @Nullable [] diagEarthNdc;

    /** Rotação 3x3 de uma vista, em ordem de linhas. */
    private static double[] rotationRows(Matrix4fc m) {
        double[] r = new double[9];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                r[i * 3 + j] = m.get(j, i);
            }
        }
        return r;
    }

    private static void diagRecord(int mask, double camY, SolarSystem.@Nullable Body home) {
        diagFrames++;
        if (diagHasPrevious && mask != diagMask) {
            diagFlips++;
            if (diagFlips <= 60) {
                StringBuilder why = new StringBuilder();
                for (int i = 0; i < SolarSystem.SKY_BODIES.size() && i < diagWhy.length; i++) {
                    if (((mask ^ diagMask) >> i & 1) != 0) {
                        why.append(' ').append(SolarSystem.SKY_BODIES.get(i).planet().id().getPath()).append('=').append(diagWhy[i]);
                    }
                }
                SpaceHorizons.LOGGER.info("[AUTOTEST] PISCA quadro {}: corpos desenhados {} -> {} (camera y={}, planeta do observador={}; motivo:{})", diagFrames,
                        Integer.toBinaryString(diagMask), Integer.toBinaryString(mask), String.format(java.util.Locale.ROOT, "%.1f", camY),
                        home == null ? "espaco" : home.planet().id().getPath(), why);
            }
        }
        diagHasPrevious = true;
        diagMask = mask;
    }

    private @Nullable TextureTarget depthTarget;
    private boolean disabled;
    private boolean warnedPipeline;

    private BodyRenderer() {
    }

    /** Sai do mundo: libera tudo (o cache de esferas e o alvo de profundidade). */
    void reset() {
        ShipView.reset();
        cache.reset();
        cap.reset();
        spheres.clear();
        PlanetDisc.reset();
        ringRenderer.reset();
        lastSegments.clear();
        if (depthTarget != null) {
            depthTarget.destroyBuffers();
            depthTarget = null;
        }
        for (int i = 0; i < ubos.length; i++) {
            if (ubos[i] != null) {
                ubos[i].close();
                ubos[i] = null;
            }
        }
    }

    void render(LevelRenderState state, Matrix4fc viewMatrix) {
        if (disabled) {
            return;
        }
        try {
            renderInternal(state, viewMatrix);
        } catch (Throwable t) {
            disabled = true;
            SpaceHorizons.LOGGER.error("Corpos no céu desligados por erro de renderização", t);
        }
    }

    private void renderInternal(LevelRenderState state, Matrix4fc viewMatrix) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        CameraRenderState camera = state.cameraRenderState;
        float m00 = camera.projectionMatrix.m00();
        float m11 = camera.projectionMatrix.m11();
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        if (m00 == 0.0F || m11 == 0.0F || main.getColorTextureView() == null) {
            return;
        }
        double camX = camera.pos.x;
        double camY = camera.pos.y;
        double camZ = camera.pos.z;
        double pixelAngle = 2.0 / m11 / Math.max(1, main.height);

        // os corpos se movem: tudo neste frame é do mesmo instante (relógio do Overworld + parcial do frame)
        double clock = SpaceSun.clock(level);
        diagClock = clock;
        // de onde se olha: o chão/altitude de um planeta do mod ou o espaço aberto; nos outros mundos não há o que desenhar
        SkyObserver observer = SkyObserver.of(level, camX, camY, camZ, clock).orElse(null);
        if (observer == null) {
            return;
        }
        if (observer.home() != null) {
            ShipView.notePlanetFlight(observer.home(), clock, camX, camY, camZ);
        }
        cache.uploadReady();
        prefetch(observer, pixelAngle);
        chooseSpheres(observer);
        cap.update(observer, pixelAngle);
        diagSphereBytes = cache.gpuBytes();

        Vector3f forward = camera.viewRotationMatrix.getRow(2, new Vector3f()).negate();
        if (BodyClient.diagOn) {
            diagView = rotationRows(camera.viewRotationMatrix);
            diagStageView = rotationRows(viewMatrix);
            diagM00 = m00;
            diagM11 = m11;
            diagEarthNdc = null;
            double worst = 0.0;
            for (int i = 0; i < 9; i++) {
                worst = Math.max(worst, Math.abs(diagView[i] - diagStageView[i]));
            }
            diagMaxLayerDiff = Math.max(diagMaxLayerDiff, worst);
        }
        double halfDiagonal = Math.atan(Math.hypot(1.0 / m00, 1.0 / m11));
        List<Candidate> visible = new ArrayList<>();
        SolarSystem.Body home = observer.home();
        java.util.Arrays.fill(diagWhy, "ok");
        for (SolarSystem.Body body : SolarSystem.SKY_BODIES) {
            int why = SolarSystem.SKY_BODIES.indexOf(body);
            // o próprio planeta só entra de longe: no primeiro quadro depois de uma troca de dimensão a malha orbital
            // do nível novo ainda está sendo construída, e a esfera (mesma geometria, cor e luz) cobre esse vão.
            // No espaço aberto (home == null) todos os corpos são "outros" e entram sempre
            if (body == home && camY - home.planet().seaLevel() < PlanetMeshProjection.altitudeStart(home.planet().radius())) {
                diagWhy[why] = "perto";
                continue;
            }
            BodySky.Apparent apparent = observer.apparent(body);
            if (apparent.distance() <= body.planet().radius()) {
                diagWhy[why] = "dentro";
                continue; // câmera dentro do corpo
            }
            if (apparent.angularRadius() < MIN_PIXEL_RADIUS * pixelAngle) {
                diagWhy[why] = "pequeno";
                continue;
            }
            if (isDiscPlanet(body) && body != home && (!PlanetDisc.enabled() || !spheres.contains(body))) {
                diagWhy[why] = "disco";
                continue; // de longe, são o disco de drawPlanetDiscs
            }
            if (!BodySky.inFrustum(apparent.x(), apparent.y(), apparent.z(), forward.x, forward.y, forward.z,
                    halfDiagonal, apparent.angularRadius())) {
                diagWhy[why] = "frustum";
                continue;
            }
            visible.add(new Candidate(body, apparent, body == home));
        }
        // corpos pequenos no céu: discos com fase, antes do retorno de "nenhum corpo", para aparecer sozinhos
        drawPlanetDiscs(observer, home, camera, main, forward, halfDiagonal, pixelAngle, camY);
        if (visible.isEmpty()) {
            diagRecord(0, camY, home);
            return;
        }
        // de longe para perto: o mais próximo fica por cima
        visible.sort(Comparator.comparingDouble((Candidate c) -> c.apparent().distance()).reversed());

        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(BodyPipelines.BODY);
        if (pipeline == null) {
            if (!warnedPipeline) {
                warnedPipeline = true;
                SpaceHorizons.LOGGER.warn("Pipeline dos corpos no céu não compilou; eles não serão desenhados");
            }
            return;
        }

        // projeção com o mesmo FOV e proporção do vanilla, mas near/far próprios; invertida como a do vanilla
        float fovY = 2.0F * (float) Math.atan(1.0F / m11);
        boolean zZeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
        projection.setPerspective(fovY, m11 / m00, FAR_PLANE, NEAR_PLANE, zZeroToOne);

        // o sol do ponto da câmera, nos eixos do mundo: a mesma direção do disco, do céu e da luz do chão (a que apaga os corpos de dia)
        double[] sun = new double[3];
        observer.sun(sun);
        float sunY = (float) sun[1];
        // o céu claro de dia apaga os corpos vistos de dentro de uma atmosfera; no espaço aberto não há céu a apagar
        double fade = 1.0;
        if (home != null) {
            fade = BodySky.daylightFade(AtmosphereModel.of(home.planet()).skyBrightness(camY - home.planet().seaLevel()), sunY);
        }
        Matrix4f invView = new Matrix4f(viewMatrix).invert();
        TextureTarget depth = ensureDepthTarget(main.width, main.height);

        int slot = 0;
        int drawn = 0;
        for (Candidate candidate : visible) {
            if (slot >= MAX_BODIES) {
                diagWhy[SolarSystem.SKY_BODIES.indexOf(candidate.body())] = "vaga";
                continue;
            }
            // cada esfera é iluminada pelo sol a partir do centro dela (a direção verdadeira em Marte; a de sempre na Terra e na Lua)
            double[] lit = new double[3];
            observer.sunFor(candidate.body(), lit);
            if (draw(candidate, slot, pipeline, main, depth, camera, invView, (float) lit[0], (float) lit[1], (float) lit[2], (float) fade, pixelAngle,
                    observer)) {
                slot++;
                drawn |= 1 << SolarSystem.SKY_BODIES.indexOf(candidate.body());
            } else {
                diagWhy[SolarSystem.SKY_BODIES.indexOf(candidate.body())] = "esfera";
            }
        }
        diagRecord(drawn, camY, home);
    }

    /**
     * Decide, para cada corpo de {@link SolarSystem#SKY_PLANETS}, se ele é esfera ou disco neste quadro: vira esfera a partir de
     * {@link #SPHERE_MIN_ANGULAR_RADIUS} (e só com a primeira esfera já na GPU, pedida aqui) e volta a disco abaixo de
     * {@link #SPHERE_HYSTERESIS} vezes esse limite.
     */
    private void chooseSpheres(SkyObserver observer) {
        for (SolarSystem.Body body : SolarSystem.SKY_PLANETS) {
            cache.ensure(body.planet(), BodyMeshCache.FIRST_SEGMENTS);
            double angular = observer.apparent(body).angularRadius();
            boolean ready = cache.best(body.planet(), BodyMeshCache.FIRST_SEGMENTS) != null;
            if (!ready || angular < SPHERE_MIN_ANGULAR_RADIUS * SPHERE_HYSTERESIS) {
                spheres.remove(body);
            } else if (angular >= SPHERE_MIN_ANGULAR_RADIUS) {
                spheres.add(body);
            }
        }
    }

    private static boolean isDiscPlanet(SolarSystem.Body body) {
        return SolarSystem.SKY_PLANETS.contains(body);
    }

    /**
     * Desenha os discos dos corpos de {@link SolarSystem#SKY_PLANETS}: a direção e a luz vêm do observador como as das esferas (eixos locais da
     * câmera, levados à vista com a rotação da câmera), e o tamanho é o raio angular real, com no mínimo 1,5 pixel para o corpo distante aparecer
     * como uma estrela. O céu claro de dia apaga o disco como apaga as esferas. A primeira esfera de cada corpo é pedida em {@link #chooseSpheres}: ela dá a cor do
     * disco e está pronta quando o corpo crescer; até ela chegar, o disco segue valendo mesmo acima do limite da esfera.
     */
    private void drawPlanetDiscs(SkyObserver observer, SolarSystem.@Nullable Body home, CameraRenderState camera, RenderTarget main,
            Vector3f forward, double halfDiagonal, double pixelAngle, double camY) {
        if (!PlanetDisc.enabled()) {
            return;
        }
        double[] sun = new double[3];
        observer.sun(sun);
        double fade = home == null ? 1.0
                : BodySky.daylightFade(AtmosphereModel.of(home.planet()).skyBrightness(camY - home.planet().seaLevel()), sun[1]);
        for (SolarSystem.Body planet : SolarSystem.SKY_PLANETS) {
            if (planet == home) {
                continue;
            }
            BodySky.Apparent a = observer.apparent(planet);
            if (a.distance() <= planet.planet().radius()) {
                continue;
            }
            if (spheres.contains(planet)) {
                continue; // perto, a esfera de render() assume
            }
            double angular = Math.max(a.angularRadius(), 1.5 * pixelAngle);
            if (!BodySky.inFrustum(a.x(), a.y(), a.z(), forward.x, forward.y, forward.z, halfDiagonal, angular)) {
                continue;
            }
            Vector3f center = camera.viewRotationMatrix.transformDirection(new Vector3f((float) a.x(), (float) a.y(), (float) a.z()));
            double[] lit = new double[3];
            observer.sunFor(planet, lit);
            Vector3f litView = camera.viewRotationMatrix.transformDirection(new Vector3f((float) lit[0], (float) lit[1], (float) lit[2]));
            PlanetDisc.draw(main, planet, observer, camera.viewRotationMatrix,
                    new double[] {center.x, center.y, center.z}, new double[] {litView.x, litView.y, litView.z}, angular,
                    cache.meanColor(planet.planet()), (float) fade);
        }
    }

    /**
     * Antecipa as esferas para a próxima troca de dimensão.
     * <ul>
     *   <li>Num planeta: a esfera do corpo ATUAL. Quando o jogador trocar de dimensão, o planeta de onde veio passa a ser
     *       "outro corpo" e a esfera dele precisa estar pronta no mesmo frame. A resolução é a que ele terá visto do
     *       corpo mais próximo.</li>
     *   <li>No espaço aberto: a de todos os corpos, na resolução da distância real a cada um. Quem olha para o outro lado
     *       encontra a esfera pronta ao virar, e a Terra e a Lua já estão na GPU na volta a um planeta.</li>
     * </ul>
     */
    private void prefetch(SkyObserver observer, double pixelAngle) {
        SolarSystem.Body home = observer.home();
        // perto da saída para o espaço, o céu de lá já se prepara: na troca, tudo é desenhado no primeiro quadro
        if (home == null || observer.apparent(home).distance() - home.planet().radius() >= BodyCap.prepareAltitude(home.planet())) {
            for (SolarSystem.Body body : SolarSystem.SKY_BODIES) {
                double required = BodySky.requiredSegments(body.planet().radius(), observer.apparent(body).distance(), pixelAngle);
                cache.ensure(body.planet(), BodySky.chooseSegments(lastSegments.getOrDefault(body.planet().id(), 0), required));
            }
            return;
        }
        double nearest = Double.MAX_VALUE;
        SolarSystem.Pose here = home.poseAt(observer.clock());
        for (SolarSystem.Body other : SolarSystem.SKY_BODIES) {
            if (other != home) {
                SolarSystem.Pose there = other.poseAt(observer.clock());
                nearest = Math.min(nearest, Math.hypot(Math.hypot(there.x() - here.x(), there.y() - here.y()), there.z() - here.z()));
            }
        }
        if (nearest == Double.MAX_VALUE) {
            return;
        }
        double required = BodySky.requiredSegments(home.planet().radius(), nearest, pixelAngle);
        cache.ensure(home.planet(), BodySky.chooseSegments(0, required));
    }

    private boolean draw(Candidate candidate, int slot, CompiledRenderPipeline pipeline, RenderTarget main, TextureTarget depth,
            CameraRenderState camera, Matrix4fc invView, float sunX, float sunY, float sunZ, float fade, double pixelAngle,
            SkyObserver observer) {
        PlanetDefinition planet = candidate.body().planet();
        BodySky.Apparent a = candidate.apparent();

        double required = BodySky.requiredSegments(planet.radius(), a.distance(), pixelAngle);
        int segments = BodySky.chooseSegments(lastSegments.getOrDefault(planet.id(), 0), required);
        lastSegments.put(planet.id(), segments);
        cache.ensure(planet, segments);
        BodyMeshCache.Mesh mesh = cache.best(planet, segments);
        if (mesh == null) {
            return false;
        }

        // scaled space: além de SCALED_SPACE_DISTANCE desenha-se a essa distância, com o raio escalado igual
        double scale = BodySky.scaleFactor(a.distance(), BodySky.SCALED_SPACE_DISTANCE);
        double centerX = a.x() * a.distance() * scale;
        double centerY = a.y() * a.distance() * scale;
        double centerZ = a.z() * a.distance() * scale;
        // eixos do corpo (a malha é desenhada nos eixos fixos no corpo) -> eixos locais da câmera, no instante do frame
        observer.meshToLocal(candidate.body(), meshBasis);
        rotation.set((float) meshBasis[0], (float) meshBasis[3], (float) meshBasis[6], 0.0F,
                (float) meshBasis[1], (float) meshBasis[4], (float) meshBasis[7], 0.0F,
                (float) meshBasis[2], (float) meshBasis[5], (float) meshBasis[8], 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F);
        model.translation((float) centerX, (float) centerY, (float) centerZ).scale((float) scale).mul(rotation);
        mvp.set(projection).mul(FrameBob.matrix()).mul(camera.viewRotationMatrix).mul(model);
        if (BodyClient.diagOn && candidate.body() == SolarSystem.EARTH) {
            Vector3f ndc = mvp.transformProject(0.0F, 0.0F, 0.0F, new Vector3f());
            diagEarthNdc = new double[] {ndc.x, ndc.y};
        }

        MappableRingBuffer ubo = ubos[slot];
        if (ubo == null) {
            ubo = new MappableRingBuffer(() -> "SpaceHorizons body UBO " + slot, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, UBO_SIZE);
            ubos[slot] = ubo;
        }
        try (GpuBufferSlice.MappedView view = ubo.currentBuffer().map(false, true)) {
            Std140Builder.intoBuffer(view.data())
                    .putMat4f(mvp)
                    .putMat4f(model)
                    .putVec4(sunX, sunY, sunZ, NIGHT_AMBIENT)
                    .putVec4(fade, 0.0F, 0.0F, 0.0F);
        }

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "SpaceHorizons body " + planet.id(), main.getColorTextureView(), Optional.empty(),
                depth.getDepthTextureView(), OptionalDouble.of(0.0))) {
            pass.pushDebugGroup(() -> "SpaceHorizons body");
            pass.setPipeline(pipeline);
            pass.setUniform(BodyPipelines.INFO_UNIFORM, ubo.currentBuffer());
            pass.setVertexBuffer(0, mesh.vertices().slice());
            pass.setIndexBuffer(mesh.indices(), IndexType.INT);
            pass.drawIndexed(mesh.indexCount(), 1, 0, 0, 0);
            pass.popDebugGroup();
        }
        // a calota de detalhe, por cima da esfera (profundidade limpa de novo: a casca é a mesma, em outra grade, e as duas brigariam); ver BodyCap
        BodyCap.Mesh detail = candidate.self() ? null : cap.meshFor(planet);
        if (detail != null) {
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "SpaceHorizons body cap " + planet.id(), main.getColorTextureView(), Optional.empty(),
                    depth.getDepthTextureView(), OptionalDouble.of(0.0))) {
                pass.pushDebugGroup(() -> "SpaceHorizons body cap");
                pass.setPipeline(pipeline);
                pass.setUniform(BodyPipelines.INFO_UNIFORM, ubo.currentBuffer());
                pass.setVertexBuffer(0, detail.vertices().slice());
                pass.setIndexBuffer(detail.indices(), IndexType.INT);
                pass.drawIndexed(detail.indexCount(), 1, 0, 0, 0);
                pass.popDebugGroup();
            }
        }
        ubo.rotate();

        if (candidate.body() == SolarSystem.SATURN) {
            ringRenderer.draw(main, depth, projection, camera.viewRotationMatrix, model, observer,
                    planet.radius(), scale, sunX, sunY, sunZ, NIGHT_AMBIENT, fade);
        }

        // halo de atmosfera visto de fora: o mesmo shader do limbo, com centro, raio e espessura na escala do desenho
        AtmosphereModel atmosphere = AtmosphereModel.of(planet);
        if (atmosphere.present() && slot < AtmosphereClient.MAX_HALOS && !candidate.self()) {
            AtmosphereClient.drawHalo(slot, invView, centerX, centerY, centerZ, planet.radius() * scale,
                    atmosphere.thickness() * scale, atmosphere.baseAltitude() * scale, atmosphere, sunX, sunY, sunZ,
                    FAR_HALO_VISIBILITY);
        }
        return true;
    }

    private TextureTarget ensureDepthTarget(int width, int height) {
        TextureTarget target = depthTarget;
        if (target == null) {
            target = new TextureTarget("SpaceHorizons bodies", width, height, null, GpuFormat.D32_FLOAT);
            depthTarget = target;
        } else if (target.width != width || target.height != height) {
            target.resize(width, height);
        }
        return target;
    }
}
