package com.spacehorizons.planet.terrain;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.SurfaceType;

/**
 * O "terreno" de um gigante gasoso (Júpiter, F3 dos planetas distantes), só para o corpo visto do espaço: esfera lisa (altura constante)
 * pintada em BANDAS de latitude com um pouco de turbulência. É PROVISÓRIO e gerado por código (sem textura): a arte final de Júpiter
 * (faixas, a Grande Mancha Vermelha) é de outra etapa, pela skill {@code minecraft-entity}. Os quatro papéis de cor são os de
 * {@link com.spacehorizons.client.planetmesh.PlanetMeshPalette} para corpos fora do catálogo.
 *
 * <p>Determinístico e barato: uma função de (longitude, latitude), sem estado.
 */
public final class GiantTerrain implements PlanetTerrain {
    /** Número de bandas de pólo a pólo. */
    static final int BANDS = 15;
    private static final SurfaceType[] CYCLE = {SurfaceType.HIGHLAND, SurfaceType.REGOLITH, SurfaceType.MARE, SurfaceType.REGOLITH,
            SurfaceType.HIGHLAND, SurfaceType.CRATER_FLOOR, SurfaceType.MARE};

    private final PlanetDefinition planet;

    public GiantTerrain(PlanetDefinition planet) {
        this.planet = planet;
    }

    @Override
    public PlanetDefinition planet() {
        return planet;
    }

    @Override
    public int surfaceHeight(int blockX, int blockZ) {
        return planet.seaLevel();
    }

    /** A banda da coluna (x = longitude·R, z = latitude·R): a latitude sobe os papéis em ciclo, e a longitude ondula a borda entre as faixas. */
    @Override
    public SurfaceType surfaceType(int blockX, int blockZ) {
        double radius = planet.radius();
        double lat = Math.max(-Math.PI / 2, Math.min(Math.PI / 2, blockZ / radius));
        double lon = blockX / radius;
        // turbulência: a borda das faixas ondula com a longitude (alguns lóbulos), sem ruído de verdade
        double wobble = 0.045 * Math.sin(5.0 * lon + 9.0 * lat) + 0.025 * Math.sin(13.0 * lon - 4.0 * lat);
        double t = (lat + Math.PI / 2) / Math.PI + wobble;
        int band = (int) Math.floor(t * BANDS);
        band = Math.max(0, Math.min(BANDS - 1, band));
        return CYCLE[band % CYCLE.length];
    }
}
