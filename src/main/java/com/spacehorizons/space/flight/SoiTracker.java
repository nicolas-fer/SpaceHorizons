package com.spacehorizons.space.flight;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * Troca do corpo dominante da gravidade (patched conics): esferas de influência de Laplace encadeadas, com histerese de 5%.
 * <pre>
 *   Sol  ⊃  Terra  ⊃  Lua
 *   Sol  ⊃  Marte
 *   Sol  ⊃  Vênus
 *   Sol  ⊃  Mercúrio
 *   Sol  ⊃  Júpiter  ⊃  Io, Europa, Ganimedes, Calisto
 * </pre>
 * Três níveis (F3 dos planetas distantes): sol → Júpiter → lua. O estado de uma lua de Júpiter vive em J (origem no planeta, eixos paralelos
 * aos de H, sem giro), então Júpiter ↔ lua é uma troca de origem, igual a Terra ↔ Lua (sem girar eixos).
 * A árvore é LIDA dos corpos ({@link SolarSystem#childrenOf}, pelo {@link SolarSystem.Body#parent()}): o pai de cada um está
 * no próprio corpo. O estado é sempre relativo ao corpo dominante, então toda troca é EXATA em posição e velocidade absolutas
 * (só muda a origem, e, entre a Terra e o Sol, o referencial: I e H giram um em relação ao outro, ver {@link Heliocentric}).
 *
 * <h2>Dentro do sistema Terra-Lua (I)</h2>
 * A Lua anda em círculo kepleriano, a ~38 blocos/tick, e a velocidade relativa ao entrar na esfera dela é a da transferência menos
 * essa, não a da Lua em E (~120 blocos/tick):
 * <pre>
 *   Terra → Lua:  r' = r − centro_Lua(clock),  v' = v − velocidade_Lua(clock)
 *   Lua → Terra:  r' = r + centro_Lua(clock),  v' = v + velocidade_Lua(clock)
 * </pre>
 * Entra na Lua a 95% do raio da esfera (91.457 blocos) e só volta à Terra a 105% (101.085).
 *
 * <h2>Entre o sol e os planetas (H)</h2>
 * O sol é o corpo dominante do espaço interplanetário e o estado dele (e o dos planetas) vive em H, eixos que não giram:
 * <pre>
 *   Sol → Planeta:  r' = r − centro_P(clock),  v' = v − velocidade_P(clock)                    (mesmos eixos)
 *   Sol → Terra:    r' = Ry(θ_T)·(r − centro_Terra), v' = Ry(θ_T)·(v − velocidade_Terra)        (de H para I)
 *   Terra → Sol:    r' = centro_Terra + Ry(−θ_T)·r,  v' = velocidade_Terra + Ry(−θ_T)·(v + ω × r)   (de I para H)
 * </pre>
 * O termo {@code ω × r} é a rotação de I (a Terra gira em volta do sol, e I com ela): sem ele a velocidade heliocêntrica de
 * uma nave parada em I sairia errada em ~23 blocos/tick a 875.000 blocos da Terra (ver {@code SoiTrackerFrameTest}).
 * A Terra tem esfera de ~834.000 blocos (Laplace contra o sol), Marte ~521.000, Vênus ~555.500 e Mercúrio ~101.400; a da Lua cabe
 * dentro da da Terra.
 *
 * <h2>Dominância entre irmãos (D3)</h2>
 * Duas esferas de planetas podem se sobrepor (a de Vênus e a da Terra, na conjunção, se sobrepõem 281.000 blocos). Quando o
 * estado está dentro de mais de uma, o dominante é o de MENOR razão {@code r/SOI}, medida no próprio corpo: {@code ρ = |r|/SOI}.
 * Para não oscilar na fronteira, a troca entre irmãos exige {@code ρ_novo < 0,95 · ρ_atual} (5% de histerese, como a de
 * entrada e saída). Com isso, de dentro da Terra para dentro de Vênus, a troca acontece uma vez, e a volta só se a razão cair
 * 5% abaixo da de Vênus. A troca passa pelo sol (duas trocas exatas em sequência, a segunda sem re-verificar a primeira).
 */
public final class SoiTracker {
    /** Fração da razão r/SOI que um irmão precisa ficar abaixo do corpo atual para a troca (a mesma histerese de 5%). */
    private static final double SIBLING_MARGIN = 1.0 - FlightConstants.SOI_HYSTERESIS;

    private SoiTracker() {
    }

    /** {@link #update(FlightState, double, double)} com o relógio a taxa 1. */
    public static FlightState update(FlightState s, double clock) {
        return update(s, clock, 1.0);
    }

    /**
     * Troca o corpo dominante, se for o caso, no instante {@code clock} (relógio do estado, isto é, depois do passo).
     * {@code clockRate} é a taxa do relógio por tick de jogo: a velocidade de um corpo vem em blocos por tick de RELÓGIO e
     * é multiplicada por ela (0 com o relógio pausado: a Lua e os planetas ficam parados).
     */
    public static FlightState update(FlightState s, double clock, double clockRate) {
        SolarSystem.Body body = s.body();
        if (body != SolarSystem.SUN && s.r().length() > BodyPhysics.of(body).soiExitRadius()) {
            return exit(s, body, clock, clockRate);
        }
        SolarSystem.Body child = dominantChild(s.r(), body, clock);
        if (child != null) {
            return enter(s, body, child, clock, clockRate);
        }
        if (body != SolarSystem.SUN && body.parent() == SolarSystem.SUN) {
            SolarSystem.Body sibling = betterSibling(s.r(), body, clock);
            if (sibling != null) {
                return enter(exit(s, body, clock, clockRate), SolarSystem.SUN, sibling, clock, clockRate);
            }
        }
        return s;
    }

    /** Sai de {@code body} para o pai dele (um passo exato). */
    private static FlightState exit(FlightState s, SolarSystem.Body body, double clock, double clockRate) {
        if (body == SolarSystem.EARTH) {
            return earthToSun(s, clock, clockRate);
        }
        if (body == SolarSystem.MOON) {
            return s.withBody(SolarSystem.EARTH, s.r().plus(position(SolarSystem.MOON, clock)),
                    s.v().plus(velocity(SolarSystem.MOON, clock, clockRate)));
        }
        // planeta do sol (de P para H) ou lua de Júpiter (de J para o planeta): sem giro, só a origem muda
        return s.withBody(body.parent(), s.r().plus(position(body, clock)), s.v().plus(velocity(body, clock, clockRate)));
    }

    /** Entra em {@code child}, filho de {@code parent}, a partir do estado de {@code parent} (um passo exato). */
    private static FlightState enter(FlightState s, SolarSystem.Body parent, SolarSystem.Body child, double clock, double clockRate) {
        if (parent == SolarSystem.SUN) {
            if (child == SolarSystem.EARTH) {
                return sunToEarth(s, s.r().minus(earthHelioPosition(clock)), clock, clockRate);
            }
            // planeta do sol: de H para P, sem giro
            return s.withBody(child, s.r().minus(position(child, clock)), s.v().minus(velocity(child, clock, clockRate)));
        }
        // Terra → Lua
        return s.withBody(child, s.r().minus(position(child, clock)), s.v().minus(velocity(child, clock, clockRate)));
    }

    /** O filho de {@code parent} cuja esfera de entrada (95%) contém {@code r} e de menor razão r/SOI; null se nenhum. */
    private static SolarSystem.Body dominantChild(V3 r, SolarSystem.Body parent, double clock) {
        SolarSystem.Body best = null;
        double bestRatio = Double.POSITIVE_INFINITY;
        for (SolarSystem.Body child : SolarSystem.childrenOf(parent)) {
            BodyPhysics physics = BodyPhysics.of(child);
            double distance = r.minus(centerIn(parent, child, clock)).length();
            if (distance < physics.soiEnterRadius()) {
                double ratio = distance / physics.soiRadius();
                if (ratio < bestRatio) {
                    best = child;
                    bestRatio = ratio;
                }
            }
        }
        return best;
    }

    /**
     * Irmão de {@code body} (outro filho do sol) que tem o estado dentro da esfera de entrada dele e razão r/SOI menor que
     * {@code 0,95 · ρ_atual}; null se nenhum. A razão do atual conta com o estado relativo ao próprio corpo.
     */
    private static SolarSystem.Body betterSibling(V3 r, SolarSystem.Body body, double clock) {
        double current = r.length() / BodyPhysics.of(body).soiRadius();
        SolarSystem.Body best = null;
        double bestRatio = SIBLING_MARGIN * current;
        for (SolarSystem.Body sibling : SolarSystem.childrenOf(SolarSystem.SUN)) {
            if (sibling == body) {
                continue;
            }
            BodyPhysics physics = BodyPhysics.of(sibling);
            double distance = r.minus(siblingCenterIn(body, sibling, clock)).length();
            if (distance < physics.soiEnterRadius()) {
                double ratio = distance / physics.soiRadius();
                if (ratio < bestRatio) {
                    best = sibling;
                    bestRatio = ratio;
                }
            }
        }
        return best;
    }

    /** Centro de {@code child} no referencial de estado de {@code parent}: H para o sol como pai, I para a Terra como pai. */
    private static V3 centerIn(SolarSystem.Body parent, SolarSystem.Body child, double clock) {
        if (parent == SolarSystem.SUN) {
            double[] out = new double[3];
            child.heliocentricPositionAt(clock, out);
            return V3.of(out);
        }
        return position(child, clock);
    }

    /**
     * Centro do irmão {@code sibling} no referencial de {@code body} (um planeta do sol): em I se {@code body} é a Terra (o giro
     * {@code Ry(θ_T)} entra só aqui), em H para os outros.
     */
    private static V3 siblingCenterIn(SolarSystem.Body body, SolarSystem.Body sibling, double clock) {
        double[] hs = new double[3];
        double[] hb = new double[3];
        sibling.heliocentricPositionAt(clock, hs);
        body.heliocentricPositionAt(clock, hb);
        double dx = hs[0] - hb[0];
        double dy = hs[1] - hb[1];
        double dz = hs[2] - hb[2];
        if (body == SolarSystem.EARTH) {
            double[] i = new double[3];
            Heliocentric.toEarthSystem(clock, dx, dy, dz, i);
            return V3.of(i);
        }
        return new V3(dx, dy, dz);
    }

    /**
     * Terra → Sol: a posição e a velocidade relativas à Terra (em I) viram heliocêntricas (em H). A velocidade de H inclui o
     * termo {@code ω × r} da rotação de I ({@link Heliocentric#earthSystemFrameTerm}): um ponto parado em I (a nave na
     * órbita da Terra, por exemplo) tem velocidade heliocêntrica {@code v_E + ω × r}, não {@code v_E}.
     */
    private static FlightState earthToSun(FlightState s, double clock, double clockRate) {
        double[] r = new double[3];
        double[] v = new double[3];
        double[] spin = new double[3];
        Heliocentric.earthSystemFrameTerm(clock, clockRate, s.r().x(), s.r().z(), spin);
        Heliocentric.fromEarthSystem(clock, s.r().x(), s.r().y(), s.r().z(), r);
        Heliocentric.fromEarthSystem(clock, s.v().x() + spin[0], s.v().y() + spin[1], s.v().z() + spin[2], v);
        V3 absoluteR = earthHelioPosition(clock).plus(V3.of(r));
        V3 absoluteV = earthHelioVelocity(clock, clockRate).plus(V3.of(v));
        return s.withBody(SolarSystem.SUN, absoluteR, absoluteV);
    }

    /** Sol → Terra: {@code toEarth} é a posição relativa à Terra em H; o estado novo vive em I (inverso de {@link #earthToSun}). */
    private static FlightState sunToEarth(FlightState s, V3 toEarth, double clock, double clockRate) {
        V3 relativeV = s.v().minus(earthHelioVelocity(clock, clockRate));
        double[] r = new double[3];
        double[] v = new double[3];
        double[] spin = new double[3];
        Heliocentric.toEarthSystem(clock, toEarth.x(), toEarth.y(), toEarth.z(), r);
        Heliocentric.toEarthSystem(clock, relativeV.x(), relativeV.y(), relativeV.z(), v);
        Heliocentric.earthSystemFrameTerm(clock, clockRate, r[0], r[2], spin);
        return s.withBody(SolarSystem.EARTH, V3.of(r), new V3(v[0] - spin[0], v[1] - spin[1], v[2] - spin[2]));
    }

    /**
     * Corpo dominante de um ponto absoluto de I (o sistema Terra-Lua, a Terra na origem), SEM histerese (para criar um estado a partir
     * de uma posição, por exemplo ao entrar vindo da dimensão de espaço): a Lua dentro da esfera de Laplace dela; senão, entre as
     * esferas dos planetas do sol que contêm o ponto, a de menor razão r/SOI; senão o sol.
     */
    public static SolarSystem.Body dominantAt(V3 absolute, double clock) {
        SolarSystem.Body best = null;
        double bestRatio = Double.POSITIVE_INFINITY;
        for (SolarSystem.Body planet : SolarSystem.childrenOf(SolarSystem.SUN)) {
            double distance = planet == SolarSystem.EARTH ? absolute.length() : absolute.minus(inEarthCenter(planet, clock)).length();
            double soi = BodyPhysics.of(planet).soiRadius();
            if (distance < soi && distance / soi < bestRatio) {
                best = planet;
                bestRatio = distance / soi;
            }
        }
        if (best == null) {
            return SolarSystem.SUN;
        }
        if (best == SolarSystem.EARTH && absolute.minus(position(SolarSystem.MOON, clock)).length()
                < BodyPhysics.of(SolarSystem.MOON).soiRadius()) {
            return SolarSystem.MOON;
        }
        if (best != SolarSystem.EARTH) {
            // as luas de um planeta (Júpiter): o centro delas em I é o do planeta mais a posição relativa a ele (em J, paralelo a H), girada de H a I
            V3 planetCenter = inEarthCenter(best, clock);
            SolarSystem.Body bestMoon = null;
            double bestMoonRatio = Double.POSITIVE_INFINITY;
            for (SolarSystem.Body moon : SolarSystem.childrenOf(best)) {
                double[] rel = new double[3];
                moon.inertialPositionAt(clock, rel);
                double[] relI = new double[3];
                Heliocentric.toEarthSystem(clock, rel[0], rel[1], rel[2], relI);
                double distance = absolute.minus(planetCenter).minus(V3.of(relI)).length();
                double soi = BodyPhysics.of(moon).soiRadius();
                if (distance < soi && distance / soi < bestMoonRatio) {
                    bestMoon = moon;
                    bestMoonRatio = distance / soi;
                }
            }
            if (bestMoon != null) {
                return bestMoon;
            }
        }
        return best;
    }

    /** Centro de um planeta do sol no sistema Terra-Lua (I), relativo à Terra. */
    private static V3 inEarthCenter(SolarSystem.Body planet, double clock) {
        double[] out = new double[3];
        Heliocentric.inEarthSystem(planet.orbit(), clock, out);
        return V3.of(out);
    }

    /** Posição do centro do corpo no referencial de estado do PAI dele (I para a Lua, H para os planetas). */
    static V3 position(SolarSystem.Body b, double clock) {
        double[] out = new double[3];
        b.inertialPositionAt(clock, out);
        return V3.of(out);
    }

    /** Posição da Terra em H (relativa ao sol). */
    static V3 earthHelioPosition(double clock) {
        double[] out = new double[3];
        Heliocentric.earthPosition(clock, out);
        return V3.of(out);
    }

    /** Velocidade da Terra em H por tick de jogo. */
    static V3 earthHelioVelocity(double clock, double clockRate) {
        double[] out = new double[3];
        Heliocentric.earthVelocity(clock, out);
        return V3.of(out).times(clockRate);
    }

    /** Velocidade do centro por tick de jogo (a do SolarSystem é por tick de relógio). */
    static V3 velocity(SolarSystem.Body b, double clock, double clockRate) {
        double[] out = new double[3];
        b.inertialVelocityAt(clock, out);
        return V3.of(out).times(clockRate);
    }
}
