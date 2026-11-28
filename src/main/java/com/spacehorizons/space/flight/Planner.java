package com.spacehorizons.space.flight;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * Planejador de uma viagem de um planeta do sol para outro, a partir da órbita baixa da Terra (sistema solar centrado no sol), no mesmo
 * padrão de {@link TransferPlanner} (a janela e o Δv da injeção, no painel) e de {@link LunarPlanner} (a previsão da chegada e a correção
 * de meio de curso). Um {@code Planner} é um PAR de corpos: a origem (hoje só a Terra, que é o único corpo com órbita baixa em I) e o
 * destino (Marte, Vênus, Mercúrio). As órbitas, μ, raios e esferas vêm dos corpos ({@link SolarSystem.Body#orbit()},
 * {@link BodyPhysics}), não de constantes de um planeta.
 *
 * <p>A previsão usa EXATAMENTE as esferas de influência da física ({@link SoiTracker}) e a propagação analítica de dois corpos
 * ({@link Kepler}): a Terra até sair da esfera dela (105% de Laplace), o sol dali até entrar na do destino (95%). Nunca integra passo a
 * passo: uma viagem de 100.000 ticks custa algumas centenas de resoluções da equação de Kepler. O relógio tem taxa 1 (um tick de jogo
 * por tick de relógio): o planejador não vale com o relógio pausado.
 *
 * <h2>Geometria (por que a janela não é a de Hohmann)</h2>
 * O sistema é plano (os planetas orbitam no plano do equador da Terra), então a queima de saída de uma órbita equatorial para o LESTE já
 * está no plano certo. A esfera da Terra é finita e grande (~834.000 blocos, 21% do raio da órbita dela): a saída é uma TROCA DE ORIGEM,
 * não uma assíntota. A nave sai da esfera do lado do apoastro da órbita de fuga, com a velocidade que tiver ali, e o que vale é o estado
 * heliocêntrico naquele ponto. O Δv mínimo é o de uma elipse cujo apoastro é o raio de saída (~29,6 b/t a partir de 5.600 de altitude).
 * <b>Destino externo</b> (Marte): o v∞ de saída aponta para a frente da Terra, e o arco de queima fica do lado do sol (ψ perto de 180°).
 * <b>Destino interno</b> (Vênus, Mercúrio): o v∞ sai RETRÓGRADO em relação à Terra (a nave perde velocidade heliocêntrica, a queima
 * retrógrada da saída), e o arco de queima fica do outro lado (ψ perto de 0°). A busca da fase ideal é numérica sobre a própria física
 * ({@link #neededPhase}), não a fórmula de Hohmann, então o sentido sai da conta.
 */
public final class Planner {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final BodyPhysics SUN = BodyPhysics.of(SolarSystem.SUN);
    private static final V3 POLE = new V3(0.0, -1.0, 0.0);

    /** Passo da varredura heliocêntrica longe do destino (ticks): a esfera de Marte tem 494.000 de raio de entrada. */
    private static final double SCAN_STEP = 1_000.0;
    /** Prazo padrão da previsão da chegada (ticks): a viagem leva ~90.000. */
    public static final double DEFAULT_HORIZON = 300_000.0;
    /** Margem acima do Δv mínimo (blocos/tick) que o painel sugere: a nave sai da esfera da Terra a ~11 blocos/tick relativos. */
    public static final double INJECTION_MARGIN = 1.0;
    /** Meia largura da janela de queima (graus de fase entre a origem e o destino): o que a correção de meio de curso ainda absorve. */
    public static final double WINDOW_HALF_ANGLE_DEG = 2.0;
    /** Excentricidade máxima da órbita baixa para o planejador valer. */
    public static final double MAX_ECCENTRICITY = 0.15;
    private static final double TABLE_STEP_DEG = 2.5;
    /**
     * Margem mínima (blocos/tick) da injeção de destino interno. Sem ela o v∞ de Hohmann pode pedir margem zero (Vênus): o apoastro da órbita
     * de fuga cai EXATAMENTE na borda da esfera da Terra e a nave sai ou não conforme o último dígito (buracos na tabela de fase ideal).
     */
    static final double MIN_INNER_MARGIN = 0.05;
    /** Resíduo máximo (fração do alvo) do parâmetro de impacto para uma raiz do solver valer (ver {@link #isRoot}). */
    private static final double ROOT_RESIDUAL = 0.002;
    /**
     * Tolerância do periastro da chegada que o solver da injeção devolve, como fração do raio do alvo (raio do destino mais a altitude pedida):
     * uma injeção só vale se a chegada prevista passa a menos disso do periastro pedido. O resto, a correção de meio de curso fecha.
     */
    public static final double AIM_TOLERANCE = 0.05;
    /** Quanto o tempo até a esfera do destino pode passar do voo da tabela (que é até a órbita do destino, depois da borda da esfera). */
    private static final double MAX_FLIGHT_FACTOR = 1.6;

    /**
     * Marte: arco de queima do lado do sol da Terra (ψ, em I, graus). O arco com solução medido (rodada 4, com o solver que rejeita a raiz
     * falsa) é de 130° a 272,5°: de 165° a 272,5° o solver acerta o periastro em toda a janela de ±2° (menos nos relógios em que a Lua está
     * no caminho); acima de 275° ele deixa de ter solução (277,5° a 297,5°, pontos isolados) e a tabela de fase ideal sobe depressa.
     */
    public static final Planner EARTH_TO_MARS = new Planner(SolarSystem.EARTH, SolarSystem.MARS, 165.0, 272.5, false);
    /**
     * Vênus: destino interno, com a injeção dimensionada pelo v∞ de Hohmann (a saída para dentro, retrógrada em relação à Terra, como
     * prevê o plano). Arco com solução medido na rodada 4 (margem mínima {@value #MIN_INNER_MARGIN}, solver validado): de −42,5° a 55° em toda
     * a janela de ±2°; de 58° para cima a solução some.
     */
    public static final Planner EARTH_TO_VENUS = new Planner(SolarSystem.EARTH, SolarSystem.VENUS, -42.5, 55.0, true);
    /**
     * Mercúrio: como Vênus, com a órbita mais interna. Arco medido na rodada 4: de 27,5° a 57,5° o solver acerta em toda a janela (salvo a
     * Lua no caminho). Há trechos bons também de −42,5° a 2,5°, mas com buracos isolados (ψ = −22,5°, 5° a 20°): ficam fora do arco.
     */
    public static final Planner EARTH_TO_MERCURY = new Planner(SolarSystem.EARTH, SolarSystem.MERCURY, 27.5, 57.5, true);
    /**
     * Júpiter (F3): destino externo como Marte (margem de injeção fixa), com prazo de previsão de 1.000.000 ticks (a viagem passa de 300.000).
     * O arco de queima (ψ, em I) foi medido varrendo o solver; ver {@code docs/PLANO_PLANETAS_DISTANTES.md}, "F3: resultado".
     */
    public static final Planner EARTH_TO_JUPITER = new Planner(SolarSystem.EARTH, SolarSystem.JUPITER, Planner.JUPITER_ARC_START, Planner.JUPITER_ARC_END, false,
            1_000_000.0);
    /** Altitude da órbita de captura usada na estimativa do Δv de captura (estimativa, como a órbita baixa da Terra). */
    public static final double CAPTURE_ALTITUDE = 5_000.0;
    /** Arco de queima de Júpiter (ψ em I, graus) em que o solver acerta o periastro em toda a janela. */
    static final double JUPITER_ARC_START = 255.0;
    static final double JUPITER_ARC_END = 272.5;
    /**
     * Ceres (F5 dos planetas distantes): destino externo como Marte (margem de injeção fixa), a 2,77 UA. O arco de queima (ψ, em I) foi medido
     * varrendo o solver com a fase ideal e a ±2°: de 140° a 210° há solução em quase toda a janela; o arco guardado (150° a 205°) é o que acerta o
     * periastro (3.400 de altitude, tolerância de 5%) em toda a janela de ±2°, com voo de 118.000 a 162.000 ticks e injeção de 30,64 b/t.
     */
    public static final Planner EARTH_TO_CERES = new Planner(SolarSystem.EARTH, SolarSystem.CERES, 150.0, 205.0, false, 400_000.0);

    /**
     * Saturno (S1 de {@code docs/PLANO_SATURNO.md}): destino externo como Júpiter (margem de injeção fixa), com prazo de previsão de
     * 1.100.000 ticks (o voo leva ~730.000 ticks).
     */
    public static final Planner EARTH_TO_SATURN = new Planner(SolarSystem.EARTH, SolarSystem.SATURN, 255.0, 272.5, false, 1_100_000.0);

    /**
     * Um destino do painel: o corpo final, o trecho Terra → planeta do sol ({@code first}, o que a tabela de janelas e a telemetria mostram) e, só
     * para as luas de Júpiter, o cruzeiro planeta → lua ({@code moon}). Com destino numa lua a missão ENCADEIA Terra → Júpiter → lua: o piloto voa
     * {@link #legs} em ordem.
     */
    public record Route(SolarSystem.Body target, Planner first, @Nullable Planner moon) {
        /** Os trechos da missão, em ordem: o do sol e, se o destino é uma lua, o do planeta até ela. */
        public List<Planner> legs() {
            return moon == null ? List.of(first) : List.of(first, moon);
        }

        /** O destino é uma lua de outro planeta (a missão passa por esse planeta)? */
        public boolean viaPlanet() {
            return moon != null;
        }
    }

    /**
     * As rotas do painel do foguete, na ordem em que a tecla de destino as percorre: Marte, Vênus, Mercúrio, Júpiter, Ceres e as luas de Júpiter
     * (Io, Europa, Ganimedes, Calisto).
     */
    public static final List<Route> ROUTES = List.of(
            new Route(SolarSystem.MARS, EARTH_TO_MARS, null),
            new Route(SolarSystem.VENUS, EARTH_TO_VENUS, null),
            new Route(SolarSystem.MERCURY, EARTH_TO_MERCURY, null),
            new Route(SolarSystem.JUPITER, EARTH_TO_JUPITER, null),
            new Route(SolarSystem.CERES, EARTH_TO_CERES, null),
            new Route(SolarSystem.IO, EARTH_TO_JUPITER, moonLeg(SolarSystem.IO)),
            new Route(SolarSystem.EUROPA, EARTH_TO_JUPITER, moonLeg(SolarSystem.EUROPA)),
            new Route(SolarSystem.GANYMEDE, EARTH_TO_JUPITER, moonLeg(SolarSystem.GANYMEDE)),
            new Route(SolarSystem.CALLISTO, EARTH_TO_JUPITER, moonLeg(SolarSystem.CALLISTO)),
            new Route(SolarSystem.SATURN, EARTH_TO_SATURN, null),
            new Route(SolarSystem.TITAN, EARTH_TO_SATURN, moonLeg(SolarSystem.TITAN)),
            new Route(SolarSystem.ENCELADUS, EARTH_TO_SATURN, moonLeg(SolarSystem.ENCELADUS)));
    /**
     * O primeiro trecho de cada rota do painel (o planejador da Terra ao planeta do sol): os campos {@code mars*} da telemetria são os dele. Para
     * uma lua é o de Júpiter; o destino final está em {@link #ROUTES}.
     */
    public static final List<Planner> DESTINATIONS = ROUTES.stream().map(Route::first).toList();

    /** O planejador (primeiro trecho) do destino de índice {@code index} (módulo o número de destinos, então qualquer byte vale). */
    public static Planner destinationAt(int index) {
        return DESTINATIONS.get(Math.floorMod(index, DESTINATIONS.size()));
    }

    /** A rota (corpo final e trechos) do destino de índice {@code index} (módulo o número de destinos). */
    public static Route routeAt(int index) {
        return ROUTES.get(Math.floorMod(index, ROUTES.size()));
    }

    private final SolarSystem.Body origin;
    private final SolarSystem.Body destination;
    private final BodyPhysics from;
    private final BodyPhysics to;
    private final Heliocentric.Orbit fromOrbit;
    private final Heliocentric.Orbit toOrbit;
    /** O arco de queima (graus, em I) em que a tabela tem solução. */
    private final double arcStartDeg;
    private final double arcEndDeg;
    /** Destino interno: a margem da injeção sai do v∞ de Hohmann (ver {@link #injectionMargin}); falso = margem fixa de {@link #INJECTION_MARGIN}. */
    private final boolean hohmannInjection;
    /** Prazo da previsão da chegada (ticks): {@link #DEFAULT_HORIZON} salvo nos destinos longos (Júpiter). */
    private final double horizon;
    /** Passo da varredura heliocêntrica (ticks): cresce com o tamanho da esfera do destino (a de Júpiter tem 8,26 milhões de blocos). */
    private final double scanStep;
    /** Cruzeiro planeta → lua (F3, parte 2): a origem é o pai da lua, a nave já está na esfera dele e o destino é a lua; sem sol no meio. */
    private final boolean moonLeg;
    /** O corpo central da propagação entre as esferas: o sol nas viagens entre planetas, o pai da lua no cruzeiro planeta → lua. */
    private final BodyPhysics central;
    private final Map<Long, Table> tables = new ConcurrentHashMap<>();
    private final Map<Long, Double> margins = new ConcurrentHashMap<>();

    /**
     * Um par origem → destino. A origem tem de ser a Terra: é o único corpo com órbita baixa no referencial I (a saída da esfera é a
     * de {@link #escapeSpeedGap}). {@code arcStartDeg} e {@code arcEndDeg} delimitam o arco de queima com solução (graus, em I).
     * {@code hohmannInjection} dimensiona a injeção pelo v∞ de saída da transferência de Hohmann (destino interno); falso mantém a margem
     * fixa de {@link #INJECTION_MARGIN} (Marte, como antes).
     */
    public Planner(SolarSystem.Body origin, SolarSystem.Body destination, double arcStartDeg, double arcEndDeg, boolean hohmannInjection) {
        this(origin, destination, arcStartDeg, arcEndDeg, hohmannInjection, DEFAULT_HORIZON);
    }

    /**
     * Como acima, com o prazo da previsão da chegada {@code horizon} (ticks): a viagem a Júpiter passa de 300.000 ticks. O passo da varredura
     * cresce com a esfera do destino.
     */
    public Planner(SolarSystem.Body origin, SolarSystem.Body destination, double arcStartDeg, double arcEndDeg, boolean hohmannInjection,
            double horizon) {
        if (origin != SolarSystem.EARTH) {
            throw new IllegalArgumentException("a origem do planejador é a Terra (única com órbita baixa em I)");
        }
        if (destination.orbit() == null || destination == origin) {
            throw new IllegalArgumentException("o destino precisa de órbita em volta do sol e não pode ser a origem");
        }
        this.origin = origin;
        this.destination = destination;
        this.from = BodyPhysics.of(origin);
        this.to = BodyPhysics.of(destination);
        this.fromOrbit = origin.orbit();
        this.toOrbit = destination.orbit();
        this.arcStartDeg = arcStartDeg;
        this.arcEndDeg = arcEndDeg;
        this.hohmannInjection = hohmannInjection;
        this.horizon = horizon;
        this.scanStep = SCAN_STEP * Math.max(1.0, BodyPhysics.of(destination).soiRadius() / 1_000_000.0);
        this.moonLeg = false;
        this.central = SUN;
    }

    /**
     * Um "planejador" só para o POUSO num destino que não é planeta do sol (as luas de Júpiter): o piloto de teste usa o destino para saber o
     * corpo, a atmosfera e as constantes da subida e da descida; a janela e a injeção da Terra não valem para ele (o destino não orbita o sol).
     */
    public static Planner landingOnly(SolarSystem.Body destination) {
        return new Planner(destination);
    }

    private Planner(SolarSystem.Body destination) {
        this.origin = SolarSystem.EARTH;
        this.destination = destination;
        this.from = BodyPhysics.of(SolarSystem.EARTH);
        this.to = BodyPhysics.of(destination);
        this.fromOrbit = SolarSystem.EARTH.orbit();
        this.toOrbit = destination.orbit();
        this.arcStartDeg = 0.0;
        this.arcEndDeg = 360.0;
        this.hohmannInjection = false;
        this.horizon = DEFAULT_HORIZON;
        this.scanStep = SCAN_STEP;
        this.moonLeg = false;
        this.central = SUN;
    }

    /**
     * Cruzeiro de um planeta para uma lua dele (F3, parte 2; estilo Terra → Lua de {@link TransferPlanner} e {@link LunarPlanner}): a nave
     * está numa órbita baixa e circular do pai da lua (Júpiter), queima prógrada (Hohmann até a órbita da lua, numa janela de fase), faz as
     * correções de meio de curso, entra na esfera da lua e é capturada. A mesma interface do planejador entre planetas ({@link #plan},
     * {@link #injectionDeltaV}, {@link #arrival}, {@link #correction}, {@link #estimate}), então o piloto de teste voa as duas viagens com as
     * mesmas fases. A propagação é por Kepler em torno do pai (sem sol) e a posição da lua é a de {@link SoiTracker#position}.
     */
    public static Planner moonLeg(SolarSystem.Body moon) {
        if (moon.parent() == null || moon.parent() == SolarSystem.SUN || moon.parent().parent() != SolarSystem.SUN) {
            throw new IllegalArgumentException("a lua precisa orbitar um planeta do sol");
        }
        return new Planner(moon.parent(), moon, true);
    }

    private Planner(SolarSystem.Body parent, SolarSystem.Body moon, boolean moonLeg) {
        this.origin = parent;
        this.destination = moon;
        this.from = BodyPhysics.of(parent);
        this.to = BodyPhysics.of(moon);
        this.fromOrbit = null;
        this.toOrbit = null;
        this.arcStartDeg = 0.0;
        this.arcEndDeg = 360.0;
        this.hohmannInjection = false;
        double a = SoiTracker.position(moon, 0.0).length();
        // o prazo da previsão: 1,6 vez o voo de Hohmann do raio de uma órbita baixa até a lua (a chegada tardia ainda é a mesma passagem)
        this.horizon = 1.6 * Hohmann.flightTime(from.mu(), from.radius() + CAPTURE_ALTITUDE, a) + 20_000.0;
        // passo da varredura: ~1/40 do raio da esfera da lua (a velocidade relativa de chegada é de 18 a 23 b/t), no máximo 100 ticks
        this.scanStep = Math.max(10.0, Math.min(100.0, to.soiRadius() / 40.0));
        this.moonLeg = moonLeg;
        this.central = from;
    }

    /** Este par é o cruzeiro planeta → lua (a nave parte de uma órbita do pai da lua)? */
    public boolean isMoonLeg() {
        return moonLeg;
    }

    /** O prazo da previsão da chegada deste par (ticks). */
    public double horizon() {
        return horizon;
    }

    public SolarSystem.Body origin() {
        return origin;
    }

    public SolarSystem.Body destination() {
        return destination;
    }

    /** O ponto de queima {@code psiDeg} (graus, em I) está dentro do arco de queima, a pelo menos {@code marginFraction} do comprimento do arco das duas pontas? */
    public boolean insideArc(double psiDeg, double marginFraction) {
        if (moonLeg) {
            return true; // o cruzeiro para a lua queima em qualquer ponto da órbita baixa: a janela é só de fase
        }
        double span = arcEndDeg - arcStartDeg;
        double relative = Math.toDegrees(wrap2Pi(Math.toRadians(psiDeg - arcStartDeg)));
        return relative >= marginFraction * span && relative <= (1.0 - marginFraction) * span;
    }

    /** Δv de uma injeção a partir da órbita circular de raio {@code r}: o mínimo para sair da esfera da Terra mais {@code margin}. */
    private double injectionAt(double r, double margin) {
        return Math.sqrt(from.mu() * (2.0 / r - 2.0 / (r + from.soiExitRadius()))) - from.circularSpeed(r) + margin;
    }

    /**
     * A margem acima do mínimo da injeção (blocos/tick) para a órbita de raio {@code r}. Marte: {@link #INJECTION_MARGIN}. Destino interno: a
     * margem que dá, na saída da esfera da Terra, o v∞ heliocêntrico da transferência de Hohmann (ver {@link #hohmannDepartureVinf}), achada por
     * bisseção sobre a própria física e guardada por faixa de 500 blocos.
     */
    double injectionMargin(double r) {
        if (!hohmannInjection) {
            return INJECTION_MARGIN;
        }
        long key = Math.round(r / 500.0);
        return margins.computeIfAbsent(key, k -> Math.max(MIN_INNER_MARGIN, solveMargin(k * 500.0)));
    }

    /** v∞ de saída (blocos/tick) da transferência de Hohmann da órbita da origem para a do destino: |v_Terra − v_perihélio|. */
    double hohmannDepartureVinf() {
        double rE = fromOrbit.radius();
        double rD = toOrbit.radius();
        double vTransfer = Math.sqrt(Heliocentric.MU_SUN * (2.0 / rE - 2.0 / (rE + rD)));
        return Math.abs(fromOrbit.speed() - vTransfer);
    }

    private double solveMargin(double r) {
        double target = hohmannDepartureVinf();
        double lo = 0.0;
        double hi = 3.0;
        for (int i = 0; i < 60; i++) {
            double mid = 0.5 * (lo + hi);
            double v = departureVinf(r, injectionAt(r, mid));
            if (Double.isNaN(v) || v < target) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return 0.5 * (lo + hi);
    }

    /** v∞ de saída (blocos/tick) de uma injeção {@code dv} a partir de uma órbita baixa de raio {@code r} (ponto ψ = 0), pela física. */
    private double departureVinf(double r, double dv) {
        FlightState s = new FlightState(origin, new V3(r, 0.0, 0.0), new V3(0.0, 0.0, from.circularSpeed(r) + dv), 0.0, 0.0);
        SunState ss = toSun(s, 0.0, 400_000.0, false);
        if (ss == null) {
            return Double.NaN;
        }
        double[] earthV = new double[3];
        Heliocentric.velocity(fromOrbit, ss.offset(), earthV);
        return ss.state().v().minus(V3.of(earthV)).length();
    }

    // ------------------------------------------------------------------ chegada

    /**
     * A passagem pela esfera do destino. {@code ticksToEntry} é o tempo até a entrada e {@code ticksToPeriapsis} até o periastro (a partir do
     * instante da previsão); {@code periapsisAltitude} é sobre o nível do destino. {@code relativeSpeed} é a velocidade relativa ao destino na
     * entrada, {@code bSigned} o parâmetro de impacto da hipérbole com sinal (positivo = órbita PRÓGRADA em torno dele, pelo polo de H) e
     * {@code inclinationDeg} a inclinação dela.
     */
    public record Arrival(double ticksToEntry, double ticksToPeriapsis, double periapsisAltitude, double relativeSpeed, double bSigned,
            double inclinationDeg) {
        public boolean prograde() {
            return bSigned > 0.0;
        }
    }

    /** Correção: o Δv inercial (em H, eixos do estado) a aplicar agora e a chegada prevista depois dele. */
    public record Correction(V3 deltaV, Arrival arrival, int iterations) {
    }

    /** O estado heliocêntrico de uma nave que saiu da esfera da Terra e o tempo (ticks, desde o instante da previsão) em que isso aconteceu. */
    private record SunState(FlightState state, double offset) {
    }

    /** O estado do destino (esfera dele) na entrada: relativo a ele, e quando. */
    private record Entry(double ticks, FlightState state) {
    }

    /**
     * Prevê a chegada ao destino do estado {@code s} (dominado pela Terra ou pelo sol) em {@code clock}, até {@code horizon} ticks adiante.
     * Null se a nave não entra na esfera do destino nesse prazo.
     */
    public @Nullable Arrival arrival(FlightState s, double clock, double horizon) {
        Entry entry = entry(s, clock, horizon);
        if (entry == null) {
            return null;
        }
        FlightState m = entry.state();
        Orbit o = Orbit.fromState(to.mu(), m.r(), m.v(), POLE);
        V3 h = m.r().cross(m.v());
        double vInf2 = m.v().lengthSquared() - 2.0 * to.mu() / m.r().length();
        if (vInf2 < 4.0) {
            // entra ligada ao destino (v∞ < 2 b/t): não é a chegada de uma transferência, é um encontro lento (a esfera de Júpiter é tão grande que
            // uma correção grande acha raízes assim, com o parâmetro de impacto sem sentido)
            return null;
        }
        double b = h.length() / Math.sqrt(vInf2);
        double toPeri = o.timeTo(0.0);
        return new Arrival(entry.ticks(), entry.ticks() + (Double.isNaN(toPeri) ? 0.0 : toPeri), o.periapsis() - to.radius(), m.v().length(),
                h.dot(POLE) >= 0.0 ? b : -b, Math.toDegrees(o.inclination()));
    }

    private @Nullable SunState toSun(FlightState s, double clock, double horizon) {
        return toSun(s, clock, horizon, true);
    }

    /** A nave bate na esfera de um filho da Terra (a Lua) antes de sair da da Terra? Varre a perna da Terra por Kepler (a Lua anda em círculo). */
    private boolean crossesChild(FlightState s, double clock, double exit) {
        for (SolarSystem.Body child : SolarSystem.childrenOf(origin)) {
            double enter = BodyPhysics.of(child).soiEnterRadius();
            for (double t = 0.0; t <= exit; t += 250.0) {
                Kepler.State k = Kepler.propagate(from.mu(), s.r(), s.v(), t);
                if (k.r().minus(SoiTracker.position(child, clock + t)).length() < enter) {
                    return true;
                }
            }
        }
        return false;
    }

    private @Nullable SunState toSun(FlightState s, double clock, double horizon, boolean checkChildren) {
        if (moonLeg) {
            // sem saída de esfera: a nave já está na esfera do pai da lua e o "estado de propagação" é o próprio
            return s.body() == origin ? new SunState(s, 0.0) : null;
        }
        if (s.body() == SolarSystem.SUN) {
            return new SunState(s, 0.0);
        }
        if (s.body() != origin) {
            return null;
        }
        double exit = exitTime(s);
        if (Double.isNaN(exit) || exit < 0.0 || exit > horizon) {
            return null;
        }
        if (checkChildren && crossesChild(s, clock, exit)) {
            return null; // a Lua está no caminho: esta janela não vale
        }
        Kepler.State k = Kepler.propagate(from.mu(), s.r(), s.v(), exit + 0.01);
        FlightState sun = SoiTracker.update(s.withRV(k.r(), k.v()), clock + exit + 0.01, 1.0);
        if (sun.body() != SolarSystem.SUN) {
            return null;
        }
        return new SunState(sun, exit + 0.01);
    }

    /**
     * O estado do destino na entrada da esfera (relativo a ele) e quando. Primeiro a saída da esfera da Terra (se está nela), por Kepler;
     * depois a varredura heliocêntrica até a distância ao destino cair abaixo do raio de entrada.
     */
    private @Nullable Entry entry(FlightState s, double clock, double horizon) {
        SunState ss = toSun(s, clock, horizon);
        if (ss == null) {
            return null;
        }
        FlightState sun = ss.state();
        double t0 = ss.offset();
        double enter = to.soiEnterRadius();
        if (distanceTo(sun, clock + t0, 0.0) < enter) {
            return entryAt(sun, clock + t0, t0, 0.0);
        }
        double previous = 0.0;
        double span = horizon - t0;
        double dt = scanStep;
        while (dt <= span + scanStep) {
            double d = distanceTo(sun, clock + t0, dt);
            if (d < enter) {
                double lo = previous;
                double hi = dt;
                for (int i = 0; i < 50; i++) {
                    double mid = 0.5 * (lo + hi);
                    if (distanceTo(sun, clock + t0, mid) < enter) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                return entryAt(sun, clock + t0, t0, hi);
            }
            previous = dt;
            // longe do destino o passo é grande; perto, fino (a nave e o destino andam dezenas de blocos/tick um em relação ao outro)
            dt += d > 4.0 * enter ? scanStep : 0.25 * scanStep;
        }
        return null;
    }

    /** Ticks até a nave (na Terra) sair da esfera dela, ou NaN. */
    private double exitTime(FlightState s) {
        double exitR = from.soiExitRadius();
        if (s.r().length() > exitR) {
            return 0.0;
        }
        Orbit o = Orbit.fromState(from.mu(), s.r(), s.v(), POLE);
        double nu = o.trueAnomalyAtRadius(exitR);
        if (Double.isNaN(nu)) {
            return Double.NaN;
        }
        return o.timeTo(nu);
    }

    /** Posição do destino em H no relógio {@code clock}. */
    private void targetPosition(double clock, double[] out) {
        if (moonLeg) {
            V3 p = SoiTracker.position(destination, clock);
            out[0] = p.x();
            out[1] = p.y();
            out[2] = p.z();
            return;
        }
        Heliocentric.position(toOrbit, clock, out);
    }

    /** Velocidade do destino em H (blocos por tick de relógio). */
    private void targetVelocity(double clock, double[] out) {
        if (moonLeg) {
            V3 v = SoiTracker.velocity(destination, clock, 1.0);
            out[0] = v.x();
            out[1] = v.y();
            out[2] = v.z();
            return;
        }
        Heliocentric.velocity(toOrbit, clock, out);
    }

    /** Distância (blocos) da nave em {@code dt} ticks (Kepler em torno do sol) ao centro do destino, no relógio {@code clock + dt}. */
    private double distanceTo(FlightState sun, double clock, double dt) {
        Kepler.State k = Kepler.propagate(central.mu(), sun.r(), sun.v(), dt);
        double[] target = new double[3];
        targetPosition(clock + dt, target);
        double dx = k.r().x() - target[0];
        double dy = k.r().y() - target[1];
        double dz = k.r().z() - target[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private Entry entryAt(FlightState sun, double clock, double offset, double dt) {
        Kepler.State k = Kepler.propagate(central.mu(), sun.r(), sun.v(), dt);
        double[] p = new double[3];
        double[] pv = new double[3];
        targetPosition(clock + dt, p);
        targetVelocity(clock + dt, pv);
        V3 r = k.r().minus(V3.of(p));
        V3 v = k.v().minus(V3.of(pv));
        return new Entry(offset + dt, new FlightState(destination, r, v, sun.fuel(), 0.0, 0.0));
    }

    // ------------------------------------------------------------------ erro de pontaria e correções

    /**
     * Erro de pontaria COM SINAL (blocos) do estado {@code s} em {@code clock}: o parâmetro de impacto da hipérbole de chegada se a nave
     * entra na esfera do destino, senão a menor distância da trajetória heliocêntrica ao centro dele (a nave passa por fora da esfera).
     * Positivo = passa do lado que dá órbita PRÓGRADA em torno dele. NaN se a trajetória nunca chega perto (3 esferas) no prazo.
     */
    public double signedMiss(FlightState s, double clock, double horizon) {
        Arrival a = arrival(s, clock, horizon);
        if (a != null) {
            return a.bSigned();
        }
        SunState ss = toSun(s, clock, horizon);
        if (ss == null) {
            return Double.NaN;
        }
        double best = Double.POSITIVE_INFINITY;
        double bestSign = 1.0;
        double[] target = new double[3];
        double[] targetV = new double[3];
        for (double dt = 0.0; dt <= horizon - ss.offset(); dt += scanStep * 0.5) {
            Kepler.State k = Kepler.propagate(central.mu(), ss.state().r(), ss.state().v(), dt);
            double c = clock + ss.offset() + dt;
            targetPosition(c, target);
            V3 rel = k.r().minus(V3.of(target));
            double d = rel.length();
            if (d < best) {
                targetVelocity(c, targetV);
                best = d;
                bestSign = rel.cross(k.v().minus(V3.of(targetV))).dot(POLE) >= 0.0 ? 1.0 : -1.0;
            }
        }
        return best > 3.0 * to.soiRadius() ? Double.NaN : bestSign * best;
    }

    /** O parâmetro de impacto (módulo, blocos) da hipérbole de chegada que dá o periastro {@code periapsisRadius} para a velocidade {@code vInf}. */
    double impactForPeriapsis(double periapsisRadius, double vInf) {
        return periapsisRadius * Math.sqrt(1.0 + 2.0 * to.mu() / (periapsisRadius * vInf * vInf));
    }

    /** O parâmetro de impacto com sinal que dá o periastro de altitude {@code periapsisAltitude} para uma chegada a {@code vInf}. */
    private double targetImpact(double periapsisAltitude, double vInf, boolean prograde) {
        double b = impactForPeriapsis(to.radius() + periapsisAltitude, vInf);
        return prograde ? b : -b;
    }

    /**
     * O Δv (módulo) ao longo de {@code direction} (unitária, nos eixos do estado) que leva o erro de pontaria ao {@code target} (blocos, com
     * sinal), a partir do Δv {@code from} até {@code to} em passos de {@code step}: acha o primeiro cruzamento do alvo e o refina por
     * bissecção. NaN se não há raiz na faixa.
     */
    private double solveAlong(FlightState s, double clock, V3 direction, double target, double fromDv, double toDv, double step,
            double horizon) {
        return solveAlong(s, clock, direction, target, fromDv, toDv, step, horizon, Double.POSITIVE_INFINITY);
    }

    /**
     * Como {@link #solveAlong(FlightState, double, V3, double, double, double, double, double)}, descartando a raiz cuja chegada à esfera do
     * destino leva mais de {@code maxEntryTicks} (a raiz de um encontro de uma volta adiante também acerta o alvo, mas leva o dobro ou mais).
     */
    private double solveAlong(FlightState s, double clock, V3 direction, double target, double fromDv, double toDv, double step,
            double horizon, double maxEntryTicks) {
        double previousX = fromDv;
        double previousF = miss(s, clock, direction, fromDv, target, horizon);
        for (double x = fromDv + step; x <= toDv + 1.0e-9; x += step) {
            double f = miss(s, clock, direction, x, target, horizon);
            if (!Double.isNaN(previousF) && !Double.isNaN(f) && previousF * f <= 0.0 && Math.abs(previousF) + Math.abs(f) < 4.0 * to.soiRadius()) {
                double root = bisect(s, clock, direction, target, previousX, x, previousF, horizon);
                if (isRoot(s, clock, direction, root, target, horizon, maxEntryTicks)) {
                    return root;
                }
                // raiz falsa (descontinuidade do erro de pontaria, ou a bissecção parou numa região sem previsão): segue a varredura
                previousX = x;
                previousF = f;
                continue;
            }
            previousX = x;
            previousF = f;
        }
        return Double.NaN;
    }

    /** Bissecção do erro de pontaria entre {@code lo} e {@code hi} (com {@code flo} em {@code lo}); devolve o ponto médio onde parou. */
    private double bisect(FlightState s, double clock, V3 direction, double target, double lo, double hi, double flo, double horizon) {
        for (int i = 0; i < 40; i++) {
            double mid = 0.5 * (lo + hi);
            double fm = miss(s, clock, direction, mid, target, horizon);
            if (Double.isNaN(fm)) {
                break;
            }
            if (flo * fm <= 0.0) {
                hi = mid;
            } else {
                lo = mid;
                flo = fm;
            }
            if (hi - lo < 1.0e-6) {
                break;
            }
        }
        return 0.5 * (lo + hi);
    }

    /**
     * Uma raiz de verdade do erro de pontaria: a nave ENTRA na esfera do destino com Δv {@code x} e o parâmetro de impacto bate com o alvo
     * (resíduo de até {@value #ROOT_RESIDUAL} do alvo). Descarta a raiz falsa: o salto do erro de pontaria na borda da esfera (passa de
     * "parâmetro de impacto" para "distância de passagem" e o sinal troca), ou a bissecção parada numa região sem previsão.
     */
    private boolean isRoot(FlightState s, double clock, V3 direction, double x, double target, double horizon, double maxEntryTicks) {
        if (Double.isNaN(x)) {
            return false;
        }
        Arrival a = arrival(s.withRV(s.r(), s.v().plus(direction.times(x))), clock, horizon);
        return a != null && a.ticksToEntry() <= maxEntryTicks && Math.abs(a.bSigned() - target) <= ROOT_RESIDUAL * Math.abs(target) + 50.0;
    }

    private double miss(FlightState s, double clock, V3 direction, double x, double target, double horizon) {
        return signedMiss(s.withRV(s.r(), s.v().plus(direction.times(x))), clock, horizon) - target;
    }

    /**
     * Correção de meio de curso: o Δv (prógrado ou retrógrado, ao longo da velocidade, ou radial no plano) de menor módulo que leva o periastro
     * da chegada a {@code targetPeriapsisAltitude} no sentido pedido. {@code state} é do sol (a nave já saiu da Terra). Null se nenhuma
     * correção até {@code maxDeltaV} resolve.
     */
    public @Nullable Correction correction(FlightState s, double clock, double targetPeriapsisAltitude, boolean prograde, double maxDeltaV,
            double horizon) {
        Arrival now = arrival(s, clock, horizon);
        double vInf = now != null ? Math.sqrt(Math.max(1.0, now.relativeSpeed() * now.relativeSpeed() - 2.0 * to.mu() / to.soiEnterRadius())) : 35.0;
        double target = targetImpact(targetPeriapsisAltitude, vInf, prograde);
        V3 along = s.v().unit();
        V3 radial = along.cross(POLE).unit();
        double maxEntry = maxCorrectionEntryTicks(s, clock, horizon);
        double best = Double.NaN;
        V3 bestDirection = null;
        for (V3 direction : new V3[] {along, along.negate(), radial, radial.negate()}) {
            double x = solveAlong(s, clock, direction, target, 0.0, maxDeltaV, maxDeltaV / 40.0, horizon, maxEntry);
            if (!Double.isNaN(x) && (Double.isNaN(best) || x < best)) {
                best = x;
                bestDirection = direction;
            }
        }
        if (bestDirection == null) {
            return null;
        }
        // o alvo do parâmetro de impacto depende da velocidade de chegada, que a correção muda: refaz com a velocidade nova (até 3 vezes)
        Arrival after = arrival(s.withRV(s.r(), s.v().plus(bestDirection.times(best))), clock, horizon);
        int iterations = 0;
        while (after != null && iterations < 3 && Math.abs(after.periapsisAltitude() - targetPeriapsisAltitude) > 150.0) {
            iterations++;
            double v = Math.sqrt(Math.max(1.0, after.relativeSpeed() * after.relativeSpeed() - 2.0 * to.mu() / to.soiEnterRadius()));
            double x = solveAlong(s, clock, bestDirection, targetImpact(targetPeriapsisAltitude, v, prograde), Math.max(-maxDeltaV, best - 1.0),
                    Math.min(maxDeltaV, best + 1.0), 0.02, horizon, maxEntry);
            if (Double.isNaN(x)) {
                break;
            }
            best = x;
            after = arrival(s.withRV(s.r(), s.v().plus(bestDirection.times(best))), clock, horizon);
        }
        return after == null ? null : new Correction(bestDirection.times(best), after, iterations);
    }

    /** Folga (ticks) somada ao limite da correção: perto do fim da viagem o tempo que falta até cruzar a órbita do destino é curto e o encontro cai um pouco depois. */
    private static final double CORRECTION_ENTRY_SLACK = 2_000.0;

    /**
     * O limite do tempo até a esfera do destino para a correção de meio de curso a partir de {@code s}: {@value #MAX_FLIGHT_FACTOR} vezes o
     * tempo que a órbita atual leva para cruzar a órbita do destino (o mesmo "voo" da tabela da injeção, só que do ponto atual) mais uma folga.
     * Sem ele a correção podia aceitar a raiz do encontro de uma volta adiante (voo de ~220.000 ticks contra ~85.000 em Mercúrio, partindo dos
     * relógios 20.000 e 60.000) e a nave nunca chegava. Sem cruzamento da órbita do destino no prazo, sem limite.
     */
    private double maxCorrectionEntryTicks(FlightState s, double clock, double horizon) {
        if (moonLeg) {
            return Double.POSITIVE_INFINITY;
        }
        SunState ss = toSun(s, clock, horizon, false);
        if (ss == null) {
            return Double.POSITIVE_INFINITY;
        }
        double target = toOrbit.radius();
        boolean outward = target > ss.state().r().length();
        double previousR = ss.state().r().length();
        for (double dt = 500.0; dt < horizon; dt += 500.0) {
            double rr = Kepler.propagate(SUN.mu(), ss.state().r(), ss.state().v(), dt).r().length();
            if (outward ? previousR < target && rr >= target : previousR > target && rr <= target) {
                return MAX_FLIGHT_FACTOR * (ss.offset() + dt) + CORRECTION_ENTRY_SLACK;
            }
            previousR = rr;
        }
        return Double.POSITIVE_INFINITY;
    }

    /**
     * O Δv prógrado (módulo) que, aplicado AGORA a um estado em órbita da Terra, leva a chegada ao destino ao periastro de altitude
     * {@code targetPeriapsisAltitude} no sentido pedido, com tolerância de {@value #AIM_TOLERANCE} do raio do alvo; NaN se a janela não está
     * aberta neste ponto da órbita (nenhum Δv até 8 b/t acima do mínimo acerta). Nunca devolve uma raiz falsa: o Δv devolvido tem a chegada
     * conferida (entra na esfera do destino, no sentido pedido, com o periastro dentro da tolerância); sem isso é NaN.
     */
    public double injectionDeltaV(FlightState s, double clock, double targetPeriapsisAltitude, boolean prograde) {
        double min = escapeSpeedGap(s);
        V3 along = s.v().unit();
        double maxEntry = maxEntryTicks(s);
        double firstTarget = targetImpact(targetPeriapsisAltitude, moonLeg ? 20.0 : 35.0, prograde);
        // logo acima do mínimo o parâmetro de impacto muda mais de 100.000 blocos por 0,01 b/t (destino interno: a nave passa raspando na esfera,
        // com a injeção de poucos centésimos acima do mínimo): uma varredura fina na entrada, antes da grossa
        // o passo acompanha o tamanho da esfera do destino (a de Marte e a de Vênus têm ~520.000, a de Mercúrio ~100.000: com 0,2 b/t por passo
        // o erro de pontaria de Mercúrio pula a esfera inteira entre duas amostras)
        double scale = Math.min(1.0, to.soiRadius() / 500_000.0);
        double first;
        if (moonLeg) {
            // o Δv da Hohmann até a lua é o centro; a janela de fase e a excentricidade da órbita baixa movem a raiz por poucos décimos de b/t
            first = solveAlong(s, clock, along, firstTarget, Math.max(0.0, min - 1.0), min + 1.5, 0.01, horizon);
        } else {
            first = solveAlong(s, clock, along, firstTarget, min, min + 0.15, 0.005 * scale, horizon);
            if (Double.isNaN(first)) {
                first = solveAlong(s, clock, along, firstTarget, Math.max(0.0, min - 0.05), min + 8.0, 0.2 * scale, horizon);
            }
        }
        if (Double.isNaN(first)) {
            return Double.NaN;
        }
        // refina com a velocidade de chegada real (o alvo do parâmetro de impacto depende dela); a primeira passada usa 35 b/t, o que basta
        // para Marte e fica longe para os destinos internos (chegada a 60 b/t ou mais), então refaz até a chegada cair na tolerância
        double dv = first;
        for (int pass = 0; pass < 4; pass++) {
            Arrival a = arrival(s.withRV(s.r(), s.v().plus(along.times(dv))), clock, horizon);
            if (a == null) {
                return Double.NaN;
            }
            if (pass > 0 && aimed(a, targetPeriapsisAltitude, prograde, maxEntry)
                    && RouteHazard.firstHazard(this, s.withRV(s.r(), s.v().plus(along.times(dv))), clock, a.ticksToEntry(), true) == null) {
                return dv;
            }
            double vInf = Math.sqrt(Math.max(1.0, a.relativeSpeed() * a.relativeSpeed() - 2.0 * to.mu() / to.soiEnterRadius()));
            double next = moonLeg
                    ? solveAlong(s, clock, along, targetImpact(targetPeriapsisAltitude, vInf, prograde), Math.max(0.0, dv - 0.4 - 0.2 * pass), dv + 0.4 + 0.2 * pass,
                            0.004, horizon)
                    : solveAlong(s, clock, along, targetImpact(targetPeriapsisAltitude, vInf, prograde), Math.max(0.0, dv - 1.0 - pass), dv + 1.0 + pass,
                            0.05 * scale, horizon);
            if (Double.isNaN(next)) {
                return pass == 0 && aimed(a, targetPeriapsisAltitude, prograde, maxEntry) ? dv : Double.NaN;
            }
            dv = next;
        }
        Arrival last = arrival(s.withRV(s.r(), s.v().plus(along.times(dv))), clock, horizon);
        return last != null && aimed(last, targetPeriapsisAltitude, prograde, maxEntry)
                && RouteHazard.firstHazard(this, s.withRV(s.r(), s.v().plus(along.times(dv))), clock, last.ticksToEntry(), true) == null
                        ? dv
                        : Double.NaN;
    }

    /**
     * A chegada passa a menos de {@value #AIM_TOLERANCE} do raio do alvo do periastro pedido, no sentido pedido, e na viagem prevista pela tabela
     * do ponto de queima ({@code maxEntryTicks}: acima de {@value #MAX_FLIGHT_FACTOR} vezes o tempo de voo da tabela a raiz é a de um encontro
     * da volta seguinte do destino, que também acerta mas leva o triplo).
     */
    private boolean aimed(Arrival a, double targetPeriapsisAltitude, boolean prograde, double maxEntryTicks) {
        return a.prograde() == prograde && a.ticksToEntry() <= maxEntryTicks
                && Math.abs(a.periapsisAltitude() - targetPeriapsisAltitude) <= AIM_TOLERANCE * (to.radius() + targetPeriapsisAltitude);
    }

    /** O limite do tempo até a esfera do destino para a queima no ponto de {@code s}: {@value #MAX_FLIGHT_FACTOR} vezes o voo da tabela; sem tabela, sem limite. */
    private double maxEntryTicks(FlightState s) {
        if (moonLeg) {
            return Double.POSITIVE_INFINITY;
        }
        double flight = table(s.r().length()).transferTicks(Math.atan2(s.r().z(), s.r().x()));
        return Double.isNaN(flight) ? Double.POSITIVE_INFINITY : MAX_FLIGHT_FACTOR * flight;
    }

    /**
     * Δv prógrado mínimo que leva a nave (numa órbita baixa quase circular da origem) a SAIR da esfera dela: o de uma elipse cujo apoastro é
     * o raio de saída. Menos que isso a nave fica presa à Terra.
     */
    public double escapeSpeedGap(FlightState s) {
        if (moonLeg) {
            // o mínimo para chegar à órbita da lua (Hohmann até o raio dela); menos que isso a nave não alcança a esfera
            double a = SoiTracker.position(destination, 0.0).length();
            double r1 = s.r().length();
            return Math.max(0.0, Math.sqrt(from.mu() * (2.0 / r1 - 2.0 / (r1 + a))) - s.v().length());
        }
        double r = s.r().length();
        double exit = from.soiExitRadius();
        double needed = Math.sqrt(from.mu() * (2.0 / r - 2.0 / (r + exit)));
        return Math.max(0.0, needed - s.v().length());
    }

    // ------------------------------------------------------------------ painel: janela e Δv da injeção

    /** Situação do plano. Só {@link #OK} traz números. */
    public enum Status {
        OK,
        /** O corpo dominante não é a Terra (a nave já está na Lua, no destino ou no espaço interplanetário). */
        NOT_AROUND_EARTH,
        /** Não está numa órbita baixa e razoavelmente circular da Terra (suborbital, elíptica demais, alta demais). */
        NOT_IN_ORBIT,
        /** Órbita no sentido contrário ao dos planetas (oeste): é preciso orbitar para o LESTE. */
        WRONG_DIRECTION
    }

    /**
     * Resultado do planejador (ângulos em graus, tempos em ticks, Δv em blocos/tick).
     *
     * @param prograde a órbita atual segue para o leste
     * @param currentPhaseDeg quanto o destino está à frente da origem na órbita em volta do sol (0..360) agora
     * @param idealPhaseDeg a fase ideal para queimar a partir do ponto em que a nave está agora (NaN fora da faixa de queima)
     * @param phaseErrorDeg atual menos ideal, em (−180, 180]
     * @param injectionDeltaV Δv prógrado da injeção a partir da velocidade atual (o mínimo para sair da esfera da Terra mais a margem)
     * @param transferTicks tempo de voo previsto até a esfera do destino, para a injeção no ponto de queima atual
     * @param timeToWindowTicks ticks até a próxima queima possível (a nave no ponto certo da órbita com a fase certa); 0 se é agora
     * @param burnNow estamos dentro de ±{@link #WINDOW_HALF_ANGLE_DEG} da fase ideal e dentro da faixa de queima: queime agora, para o leste
     * @param burnAngleDeg o ponto da órbita (ângulo em I) em que a queima de agora vale
     */
    public record Plan(Status status, boolean prograde, double currentPhaseDeg, double idealPhaseDeg, double phaseErrorDeg,
            double injectionDeltaV, double transferTicks, double timeToWindowTicks, boolean burnNow, double burnAngleDeg) {

        static Plan unavailable(Status status, boolean prograde) {
            double nan = Double.NaN;
            return new Plan(status, prograde, nan, nan, nan, nan, nan, nan, false, nan);
        }

        public boolean usable() {
            return status == Status.OK;
        }
    }

    private record PreBurnTransferCache(double clockBurn, double r1, double burnAngle, double transferTicks) {
    }

    private volatile PreBurnTransferCache preBurnCache;

    /** {@link #plan(FlightState, double, double)} com o relógio a taxa 1. */
    public Plan plan(FlightState s, double clock) {
        return plan(s, clock, 1.0);
    }

    /**
     * Plano da injeção para o estado {@code s} em {@code clock}. A órbita é tratada como circular no raio atual (excentricidade até
     * {@value #MAX_ECCENTRICITY}); a janela vem da tabela de fase ideal por ponto de queima ({@link #table}), que a física própria gera.
     * Com o relógio pausado ({@code clockRate} 0) o plano não vale (os planetas não andam).
     */
    public Plan plan(FlightState s, double clock, double clockRate) {
        if (s.body() != origin) {
            return Plan.unavailable(Status.NOT_AROUND_EARTH, false);
        }
        if (moonLeg) {
            return planMoon(s, clock, clockRate);
        }
        V3 r = s.r();
        V3 h = r.cross(s.v());
        boolean prograde = h.dot(POLE) > 0.0;
        double r1 = r.length();
        Orbit orbit = Orbit.fromState(from.mu(), r, s.v(), POLE);
        if (!orbit.bound() || orbit.e() > MAX_ECCENTRICITY || orbit.periapsis() <= from.radius() || r1 > 0.5 * SolarSystem.EARTH_MOON_DISTANCE
                || h.length() < 1.0e-9 || clockRate <= 0.0) {
            return Plan.unavailable(Status.NOT_IN_ORBIT, prograde);
        }
        if (!prograde) {
            return Plan.unavailable(Status.WRONG_DIRECTION, false);
        }
        Table table = table(r1);
        double dv = escapeSpeedGap(s) + injectionMargin(r1);
        double psi = Math.atan2(r.z(), r.x());
        double n = h.length() / (r1 * r1);
        double relativeRate = (fromOrbit.meanMotion() - toOrbit.meanMotion()) * clockRate;
        double phase = phaseAhead(clock);
        double ideal = table.needed(psi);
        double error = Double.isNaN(ideal) ? Double.NaN : wrapPi(phase - ideal);
        boolean burnNow = !Double.isNaN(error) && Math.abs(Math.toDegrees(error)) <= WINDOW_HALF_ANGLE_DEG
                && toSun(s.withRV(s.r(), s.v().plus(s.v().unit().times(dv))), clock, 400_000.0) != null;
        // a próxima queima: varre o tempo (a nave anda na órbita, a fase do destino muda) até a fase bater com a ideal do ponto onde a nave estiver
        double wait = burnNow ? 0.0 : Double.NaN;
        double burnAngle = burnNow ? psi : Double.NaN;
        double step = 0.02 / n;
        double horizon = 2.0 * Math.PI / Math.abs(relativeRate) * 1.05;
        for (double t = step; Double.isNaN(wait) && t < horizon; t += step) {
            double needed = table.needed(psi + n * t);
            if (!Double.isNaN(needed) && Math.abs(Math.toDegrees(wrapPi(phaseAhead(clock + clockRate * t) - needed))) <= WINDOW_HALF_ANGLE_DEG) {
                wait = t;
                burnAngle = psi + n * t;
            }
        }
        double transfer = table.transferTicks(burnNow ? psi : burnAngle);
        if (burnNow) {
            FlightState postBurn = s.withRV(s.r(), s.v().plus(s.v().unit().times(dv)));
            Arrival a = arrival(postBurn, clock, this.horizon);
            if (a != null && a.ticksToEntry() <= maxEntryTicks(s)) {
                transfer = a.ticksToEntry();
            }
        } else if (Double.isFinite(wait) && wait > 0.0) {
            double clockBurn = clock + clockRate * wait;
            PreBurnTransferCache cached = this.preBurnCache;
            if (cached != null && Math.abs(clockBurn - cached.clockBurn()) <= 200.0
                    && Math.abs(r1 - cached.r1()) <= 100.0
                    && Math.abs(wrapPi(burnAngle - cached.burnAngle())) <= 0.05) {
                transfer = cached.transferTicks();
            } else {
                Kepler.State prop = Kepler.propagate(from.mu(), s.r(), s.v(), wait);
                FlightState sBurn = s.withRV(prop.r(), prop.v());
                double burnDv = injectionDeltaV(sBurn, clockBurn, 3_400.0, true);
                if (!Double.isNaN(burnDv)) {
                    FlightState postBurn = sBurn.withRV(sBurn.r(), sBurn.v().plus(sBurn.v().unit().times(burnDv)));
                    Arrival a = arrival(postBurn, clockBurn, this.horizon);
                    if (a != null && a.ticksToEntry() <= maxEntryTicks(sBurn)) {
                        transfer = a.ticksToEntry();
                    }
                }
                this.preBurnCache = new PreBurnTransferCache(clockBurn, r1, burnAngle, transfer);
            }
        }
        return new Plan(Status.OK, true, Math.toDegrees(phase), Double.isNaN(ideal) ? Double.NaN : Math.toDegrees(ideal),
                Double.isNaN(error) ? Double.NaN : Math.toDegrees(error), dv, transfer, wait,
                burnNow, Double.isNaN(burnAngle) ? Double.NaN : Math.toDegrees(wrap2Pi(burnAngle)));
    }

    /**
     * Só a fase ideal (graus) do ponto da órbita em que {@code s} está, a mesma de {@link #plan(FlightState, double, double)} mas sem varrer a
     * próxima janela: uma consulta à tabela já montada (barata). NaN fora da faixa de queima ou fora de uma órbita baixa da origem.
     */
    public double idealPhaseDeg(FlightState s) {
        if (s.body() != origin || moonLeg) {
            return Double.NaN;
        }
        double needed = table(s.r().length()).needed(Math.atan2(s.r().z(), s.r().x()));
        return Double.isNaN(needed) ? Double.NaN : Math.toDegrees(needed);
    }

    /** Quanto o destino está à frente da origem na órbita em volta do sol (rad, em [0, 2π)) no relógio {@code clock}. */
    public double phaseAhead(double clock) {
        double a = toOrbit.angle(clock) - fromOrbit.angle(clock);
        a %= 2.0 * Math.PI;
        return a < 0.0 ? a + 2.0 * Math.PI : a;
    }

    /** Período sinódico origem-destino (ticks): de uma janela de lançamento à seguinte. */
    public double synodicPeriod() {
        return 2.0 * Math.PI / Math.abs(fromOrbit.meanMotion() - toOrbit.meanMotion());
    }

    // ------------------------------------------------------------------ tabela da fase ideal por ponto de queima

    /** A fase ideal (destino à frente da origem, rad) e o tempo de voo até a órbita do destino, para cada ponto de queima da faixa. */
    static final class Table {
        private final double[] phase;
        private final double[] flight;
        private final double start;
        private final double step;

        private Table(double[] phase, double[] flight, double start, double step) {
            this.phase = phase;
            this.flight = flight;
            this.start = start;
            this.step = step;
        }

        /** Fase ideal (rad) para queimar com a nave no ângulo {@code psi} (qualquer múltiplo de 2π); NaN fora da faixa de queima. */
        double needed(double psi) {
            return interpolate(phase, psi);
        }

        double transferTicks(double psi) {
            return interpolate(flight, psi);
        }

        private double interpolate(double[] values, double psi) {
            double a = wrap2Pi(psi - start);
            double position = a / step;
            int i = (int) Math.floor(position);
            if (i < 0 || i >= values.length) {
                return Double.NaN;
            }
            if (i == values.length - 1) {
                return values[i];
            }
            double lo = values[i];
            double hi = values[i + 1];
            if (Double.isNaN(lo) || Double.isNaN(hi)) {
                return Double.NaN;
            }
            double f = position - i;
            return lo + (hi - lo) * f;
        }
    }

    /** A tabela para uma órbita circular de raio {@code r1} (guardada por faixas de 500 blocos). */
    Table table(double r1) {
        long key = Math.round(r1 / 500.0);
        return tables.computeIfAbsent(key, k -> buildTable(k * 500.0));
    }

    private Table buildTable(double r) {
        double start = Math.toRadians(arcStartDeg);
        double step = Math.toRadians(TABLE_STEP_DEG);
        int n = (int) Math.round((arcEndDeg - arcStartDeg) / TABLE_STEP_DEG) + 1;
        double[] phase = new double[n];
        double[] flight = new double[n];

        double dv = injectionAt(r, injectionMargin(r));
        for (int i = 0; i < n; i++) {
            double psi = start + i * step;
            Crossing c = neededPhase(r, psi, dv);
            phase[i] = c == null ? Double.NaN : c.phase();
            flight[i] = c == null ? Double.NaN : c.flight();
        }
        return new Table(phase, flight, start, step);
    }

    /** O cruzamento da órbita do destino: fase ideal (rad), tempo de voo (ticks) e as velocidades de saída e de chegada (v∞, blocos/tick). */
    private record Crossing(double phase, double flight, double departureVinf, double arrivalVinf) {
    }

    /**
     * Estimativa de uma queima no ponto {@code psiDeg} (graus, em I) de uma órbita baixa de raio {@code r}, com a injeção de {@link #INJECTION_MARGIN}
     * acima do mínimo: a fase ideal, o tempo até a órbita do destino, o v∞ de saída e de chegada (heliocêntricos) e o Δv de captura numa órbita
     * de {@link #CAPTURE_ALTITUDE} de altitude. É a conta do cruzamento da órbita (sem o solver de periastro), o que vale para destino interno,
     * onde a chegada é lenta demais para uma hipérbole. Null se a trajetória não chega à órbita do destino nesse ponto.
     */
    public @Nullable Estimate estimate(double r, double psiDeg) {
        if (moonLeg) {
            return estimateMoon(r);
        }
        double dv = injectionAt(r, injectionMargin(r));
        Crossing c = neededPhase(r, Math.toRadians(psiDeg), dv);
        if (c == null) {
            return null;
        }
        double rp = to.radius() + CAPTURE_ALTITUDE;
        double vInf = c.arrivalVinf();
        double capture = Math.sqrt(vInf * vInf + 2.0 * to.mu() / rp) - Math.sqrt(to.mu() / rp);
        return new Estimate(psiDeg, Math.toDegrees(c.phase()), c.flight(), dv, c.departureVinf(), vInf, capture);
    }

    /**
     * Estimativa de uma viagem (ver {@link #estimate}).
     *
     * @param burnAngleDeg o ponto da órbita baixa (ângulo em I, graus) em que a queima é feita
     * @param idealPhaseDeg a fase ideal do destino à frente da origem nesse ponto (graus)
     * @param transferTicks tempo de voo até a órbita do destino (ticks)
     * @param injectionDeltaV Δv prógrado da injeção (o mínimo para sair da esfera da Terra mais a margem), em blocos/tick
     * @param departureVinf v∞ heliocêntrico de saída (blocos/tick): quanto a viagem muda a velocidade da Terra
     * @param arrivalVinf v∞ heliocêntrico de chegada (blocos/tick)
     * @param captureDeltaV Δv de captura numa órbita de {@link #CAPTURE_ALTITUDE} sobre o destino (blocos/tick, estimativa)
     */
    public record Estimate(double burnAngleDeg, double idealPhaseDeg, double transferTicks, double injectionDeltaV, double departureVinf,
            double arrivalVinf, double captureDeltaV) {
    }

    /**
     * A fase (destino à frente da origem, rad) com que uma queima prógrada de {@code dv} a partir da órbita circular de raio {@code r}, no ponto
     * de ângulo {@code psi} (em I), cruza a órbita do destino justamente onde ele estará, e o tempo de voo até lá. A conta é feita com a Terra
     * em θ = 0 (o referencial I é preso à linha Terra-sol, então vale para qualquer relógio). Null se a trajetória não chega à órbita do destino.
     */
    private @Nullable Crossing neededPhase(double r, double psi, double dv) {
        V3 pos = new V3(r * Math.cos(psi), 0.0, r * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        V3 vel = tangent.times(from.circularSpeed(r) + dv);
        FlightState s = new FlightState(origin, pos, vel, 0.0, 0.0);
        double clock = 0.0; // θ_T = 0
        SunState ss = toSun(s, clock, 400_000.0, false);
        if (ss == null) {
            return null;
        }
        double target = toOrbit.radius();
        boolean outward = target > ss.state().r().length();
        double previousT = 0.0;
        double previousR = ss.state().r().length();
        for (double dt = 500.0; dt < Math.max(500_000.0, horizon); dt += 500.0) {
            Kepler.State k = Kepler.propagate(SUN.mu(), ss.state().r(), ss.state().v(), dt);
            double rr = k.r().length();
            boolean crossed = outward ? previousR < target && rr >= target : previousR > target && rr <= target;
            if (crossed) {
                double lo = previousT;
                double hi = dt;
                for (int i = 0; i < 50; i++) {
                    double mid = 0.5 * (lo + hi);
                    boolean before = Kepler.propagate(SUN.mu(), ss.state().r(), ss.state().v(), mid).r().length() < target;
                    if (before == outward) {
                        lo = mid;
                    } else {
                        hi = mid;
                    }
                }
                Kepler.State c = Kepler.propagate(SUN.mu(), ss.state().r(), ss.state().v(), lo);
                double flight = ss.offset() + lo;
                double targetAtBurn = Math.atan2(c.r().z(), c.r().x()) - toOrbit.meanMotion() * flight;
                // v∞ de saída: a velocidade heliocêntrica da nave menos a da Terra no instante da saída; de chegada: menos a do destino
                double[] earthV = new double[3];
                Heliocentric.velocity(fromOrbit, ss.offset(), earthV);
                // o destino, onde a nave cruza a órbita dele: circular, tangente ao ponto do cruzamento (a velocidade pelo relógio daria o destino
                // na fase da conta, não no ponto em que a nave está, e errava o v∞ de chegada)
                double crossing = Math.atan2(c.r().z(), c.r().x());
                double[] targetV = {-toOrbit.speed() * Math.sin(crossing), 0.0, toOrbit.speed() * Math.cos(crossing)};
                double departure = ss.state().v().minus(V3.of(earthV)).length();
                double arrival = c.v().minus(V3.of(targetV)).length();
                return new Crossing(wrap2Pi(targetAtBurn), flight, departure, arrival);
            }
            previousT = dt;
            previousR = rr;
        }
        return null;
    }

    // ------------------------------------------------------------------ cruzeiro planeta → lua

    /** Raio da órbita circular da lua em torno do pai (blocos). */
    private double moonRadius() {
        return SoiTracker.position(destination, 0.0).length();
    }

    /** Ângulo da lua no plano da órbita da nave (base {@code e1}, {@code e2}). */
    private double moonAngle(double clock, V3 e1, V3 e2) {
        V3 m = SoiTracker.position(destination, clock);
        return Math.atan2(m.dot(e2), m.dot(e1));
    }

    /** Erro de chegada em (−π, π]: onde a lua estará na chegada menos onde fica o apoastro, queimando em {@code t}. */
    private double moonArrivalError(double clock, double clockRate, double t, double transfer, double n, V3 e1, V3 e2) {
        return wrapPi(moonAngle(clock + clockRate * (t + transfer), e1, e2) - n * t - Math.PI);
    }

    /**
     * O plano da queima de saída de uma órbita baixa do pai da lua, no mesmo molde de {@link TransferPlanner#moon}: a Hohmann até o raio da órbita
     * da lua leva {@code t_f} ticks e termina no apoastro, do lado oposto à queima; a lua precisa estar à frente da nave por {@code π − Δθ} (Δθ é o
     * quanto ela anda em {@code t_f}). {@code burnAngleDeg} fica NaN (o cruzeiro queima em qualquer ponto da órbita, só a fase conta).
     */
    private Plan planMoon(FlightState s, double clock, double clockRate) {
        V3 r = s.r();
        V3 v = s.v();
        V3 h = r.cross(v);
        double r1 = r.length();
        Orbit orbit = Orbit.fromState(from.mu(), r, v, POLE);
        double a = moonRadius();
        boolean prograde = h.dot(POLE) > 0.0;
        if (!orbit.bound() || orbit.e() > MAX_ECCENTRICITY || orbit.periapsis() <= from.radius() || r1 > 0.5 * a || h.length() < 1.0e-9 || clockRate <= 0.0) {
            return Plan.unavailable(Status.NOT_IN_ORBIT, prograde);
        }
        if (!prograde) {
            return Plan.unavailable(Status.WRONG_DIRECTION, false);
        }
        double transfer = Hohmann.flightTime(from.mu(), r1, a);
        double transferSpeed = Math.sqrt(from.mu() * (2.0 / r1 - 2.0 / (r1 + a)));
        double dv = Math.max(0.0, transferSpeed - v.length());
        V3 e1 = r.unit();
        V3 e2 = h.unit().cross(e1);
        double n = h.length() / (r1 * r1);
        double moonRate = wrapPi(moonAngle(clock + 50.0 * clockRate, e1, e2) - moonAngle(clock - 50.0 * clockRate, e1, e2)) / 100.0;
        double relativeRate = n - moonRate;
        if (relativeRate < 1.0e-6) {
            return Plan.unavailable(Status.NOT_IN_ORBIT, true);
        }
        double window = Math.toRadians(WINDOW_HALF_ANGLE_DEG) / relativeRate;
        double span = 2.0 * Math.PI / Math.max(n - Math.abs(moonRate), 1.0e-5);
        double t0 = -window;
        double dt = 0.05 / n;
        int steps = (int) Math.ceil(span / dt) + 1;
        double previousT = t0;
        double previousF = moonArrivalError(clock, clockRate, t0, transfer, n, e1, e2);
        double root = Double.NaN;
        for (int i = 1; i <= steps && Double.isNaN(root); i++) {
            double t = t0 + i * dt;
            double f = moonArrivalError(clock, clockRate, t, transfer, n, e1, e2);
            if (previousF > 0.0 && f <= 0.0 && Math.abs(previousF) < 2.5 && Math.abs(f) < 2.5) {
                double lo = previousT;
                double hi = t;
                for (int k = 0; k < 50; k++) {
                    double mid = 0.5 * (lo + hi);
                    if (moonArrivalError(clock, clockRate, mid, transfer, n, e1, e2) > 0.0) {
                        lo = mid;
                    } else {
                        hi = mid;
                    }
                }
                root = 0.5 * (lo + hi);
            }
            previousT = t;
            previousF = f;
        }
        if (Double.isNaN(root)) {
            return Plan.unavailable(Status.NOT_IN_ORBIT, true);
        }
        double current = wrap2Pi(moonAngle(clock, e1, e2));
        double sweep = wrapPi(moonAngle(clock + clockRate * transfer, e1, e2) - moonAngle(clock, e1, e2));
        double ideal = wrap2Pi(Math.PI - sweep);
        double error = wrapPi(current - ideal);
        boolean burnNow = Math.abs(Math.toDegrees(error)) <= WINDOW_HALF_ANGLE_DEG;
        return new Plan(Status.OK, true, Math.toDegrees(current), Math.toDegrees(ideal), Math.toDegrees(error), dv, transfer, root, burnNow,
                Double.NaN);
    }

    /**
     * A estimativa do cruzeiro para a lua pela Hohmann circular-circular: o Δv de saída, o v∞ de chegada (a diferença entre a velocidade da lua e a
     * do apoastro da elipse) e o Δv de captura numa órbita de {@link #CAPTURE_ALTITUDE} de altitude sobre a lua.
     */
    private @Nullable Estimate estimateMoon(double r) {
        double a = moonRadius();
        double mu = from.mu();
        double dv = Math.sqrt(mu * (2.0 / r - 2.0 / (r + a))) - Math.sqrt(mu / r);
        double apoapsisSpeed = Math.sqrt(mu * (2.0 / a - 2.0 / (r + a)));
        double vInf = Math.sqrt(mu / a) - apoapsisSpeed;
        double rp = to.radius() + CAPTURE_ALTITUDE;
        double capture = Math.sqrt(vInf * vInf + 2.0 * to.mu() / rp) - Math.sqrt(to.mu() / rp);
        return new Estimate(Double.NaN, Double.NaN, Hohmann.flightTime(mu, r, a), dv, dv, vInf, capture);
    }

    static double wrapPi(double a) {
        double w = a % (2.0 * Math.PI);
        if (w > Math.PI) {
            w -= 2.0 * Math.PI;
        } else if (w <= -Math.PI) {
            w += 2.0 * Math.PI;
        }
        return w;
    }

    static double wrap2Pi(double a) {
        double w = a % (2.0 * Math.PI);
        return w < 0.0 ? w + 2.0 * Math.PI : w;
    }
}
