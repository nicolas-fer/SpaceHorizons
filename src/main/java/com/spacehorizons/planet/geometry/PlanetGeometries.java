package com.spacehorizons.planet.geometry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.spacehorizons.planet.PlanetDefinition;

/**
 * Qual geometria cada planeta usa. Por enquanto (spike F1 do plano do cubo-esfera) só a dimensão de teste
 * {@code spacehorizons:cubetest} é cubo; todos os planetas de verdade seguem no cilindro de hoje. O seletor definitivo (tipos de
 * dimensão {@code *_cube} e {@code WorldShape}) entra na F4 do plano.
 */
public final class PlanetGeometries {
    /** Caminho (no namespace do mod) do planeta de teste do cubo-esfera: S = 4.096, R ≈ 2.608, zona fantasma de 1.024. */
    public static final String CUBE_TEST_PATH = "cubetest";

    /** A Terra de teste do cubo (F2): gerador vanilla numa face de 8.192 blocos. */
    public static final String CUBE_TEST_EARTH_PATH = "cubetest_earth";

    private static final Map<PlanetDefinition, PlanetGeometry> CACHE = new ConcurrentHashMap<>();

    private PlanetGeometries() {
    }

    /** A geometria do planeta (guardada: é imutável e barata de reutilizar). */
    public static PlanetGeometry of(PlanetDefinition planet) {
        return CACHE.computeIfAbsent(planet, PlanetGeometries::create);
    }

    /** O planeta é um cubo-esfera? (mais de uma face). */
    public static boolean isCube(PlanetDefinition planet) {
        return of(planet).faceCount() > 1;
    }

    /** O cubo do planeta, ou {@code null} no cilindro. */
    public static CubeGeometry cubeOf(PlanetDefinition planet) {
        return of(planet) instanceof CubeGeometry cube ? cube : null;
    }

    private static PlanetGeometry create(PlanetDefinition planet) {
        if (CUBE_TEST_PATH.equals(planet.id().getPath()) || CUBE_TEST_EARTH_PATH.equals(planet.id().getPath())) {
            return CubeGeometry.ofCircumference(planet.circumferenceBlocks());
        }
        return new CylinderGeometry(planet);
    }
}
