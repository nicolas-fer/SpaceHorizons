package com.spacehorizons.planet.geometry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;

/**
 * Qual geometria cada planeta usa. Os planetas de TESTE do cubo ({@code cubetest}, {@code cubetest_earth}) são sempre cubo; os
 * corpos de verdade (Terra, Lua, Marte, Vênus, Mercúrio) seguem a {@link WorldShape} do mundo: cilindro (legado) ou cubo-esfera
 * (F4 do plano). {@link #of(PlanetDefinition)} usa a forma da sessão ({@link WorldShape#current()}); as variantes com a forma
 * explícita são para quem a conhece por outro caminho (os geradores de chunks, que carregam a forma no JSON).
 */
public final class PlanetGeometries {
    /** Caminho (no namespace do mod) do planeta de teste do cubo-esfera: S = 4.096, R ≈ 2.608, zona fantasma de 1.024. */
    public static final String CUBE_TEST_PATH = "cubetest";

    /** A Terra de teste do cubo (F2): gerador vanilla numa face de 8.192 blocos. */
    public static final String CUBE_TEST_EARTH_PATH = "cubetest_earth";

    private record Key(PlanetDefinition planet, WorldShape shape) {
    }

    private static final Map<Key, PlanetGeometry> CACHE = new ConcurrentHashMap<>();

    private PlanetGeometries() {
    }

    /** A geometria do planeta (guardada: é imutável e barata de reutilizar). */
    public static PlanetGeometry of(PlanetDefinition planet) {
        return of(planet, WorldShape.current());
    }

    /** A geometria do planeta num mundo da forma dada (os planetas de teste do cubo ignoram a forma: são sempre cubo). */
    public static PlanetGeometry of(PlanetDefinition planet, WorldShape shape) {
        return CACHE.computeIfAbsent(new Key(planet, shape), PlanetGeometries::create);
    }

    /** O planeta é um cubo-esfera? (mais de uma face). */
    public static boolean isCube(PlanetDefinition planet) {
        return of(planet).faceCount() > 1;
    }

    /** O cubo do planeta, ou {@code null} no cilindro. */
    public static CubeGeometry cubeOf(PlanetDefinition planet) {
        return of(planet) instanceof CubeGeometry cube ? cube : null;
    }

    /** O cubo do planeta num mundo da forma dada, ou {@code null} no cilindro. */
    public static CubeGeometry cubeOf(PlanetDefinition planet, WorldShape shape) {
        return of(planet, shape) instanceof CubeGeometry cube ? cube : null;
    }

    /** O planeta é um dos de TESTE do cubo (sempre cubo, em qualquer mundo)? */
    public static boolean isCubeTestBody(PlanetDefinition planet) {
        String path = planet.id().getPath();
        return CUBE_TEST_PATH.equals(path) || CUBE_TEST_EARTH_PATH.equals(path);
    }

    /** O planeta é um corpo de verdade do jogo (Terra, Lua, Marte, Vênus, Mercúrio)? Pelo id: serve a definições de teste com outra semente. */
    public static boolean isRealBody(PlanetDefinition planet) {
        for (PlanetDefinition body : Planets.ALL) {
            if (body.id().equals(planet.id())) {
                return true;
            }
        }
        return false;
    }

    private static PlanetGeometry create(Key key) {
        PlanetDefinition planet = key.planet();
        boolean cube = isCubeTestBody(planet) || (key.shape().isCube() && isRealBody(planet));
        return cube ? CubeGeometry.ofCircumference(planet.circumferenceBlocks()) : new CylinderGeometry(planet);
    }
}
