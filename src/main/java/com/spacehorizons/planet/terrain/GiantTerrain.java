package com.spacehorizons.planet.terrain;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.SurfaceType;

import org.jspecify.annotations.Nullable;

/**
 * O "terreno" de um gigante gasoso (Júpiter, F3 dos planetas distantes), só para o corpo visto do espaço: esfera lisa (altura constante)
 * pintada pelo mapa {@code textures/planet/<id>.png} (ver {@link SurfaceColorMap}). Sem o PNG, fica a reserva de BANDAS de latitude com um
 * pouco de turbulência, nas cores de {@link com.spacehorizons.client.planetmesh.PlanetMeshPalette} para corpos fora do catálogo.
 *
 * <p>Determinístico e barato: uma função de (longitude, latitude), sem estado que mude.
 */
public final class GiantTerrain implements PlanetTerrain {
    /** Número de bandas de pólo a pólo. */
    static final int BANDS = 15;
    private static final SurfaceType[] CYCLE = {SurfaceType.HIGHLAND, SurfaceType.REGOLITH, SurfaceType.MARE, SurfaceType.REGOLITH,
            SurfaceType.HIGHLAND, SurfaceType.CRATER_FLOOR, SurfaceType.MARE};

    private final PlanetDefinition planet;
    private final @Nullable SurfaceColorMap map;

    public GiantTerrain(PlanetDefinition planet) {
        this(planet, load(planet));
    }

    GiantTerrain(PlanetDefinition planet, @Nullable SurfaceColorMap map) {
        this.planet = planet;
        this.map = map;
    }

    private static @Nullable SurfaceColorMap load(PlanetDefinition planet) {
        String path = "assets/" + planet.id().getNamespace() + "/textures/planet/" + planet.id().getPath() + ".png";
        SurfaceColorMap loaded = SurfaceColorMap.load(path);
        if (loaded == null) {
            SpaceHorizons.LOGGER.warn("Mapa de {} não encontrado em {}; o corpo fica com as bandas de reserva", planet.id(), path);
        }
        return loaded;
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

    @Override
    public boolean hasSurfaceColors() {
        return map != null;
    }

    @Override
    public int surfaceColor(int blockX, int blockZ) {
        if (map == null) {
            return PlanetTerrain.super.surfaceColor(blockX, blockZ);
        }
        double radius = planet.radius();
        return map.colorAt(blockX / radius, blockZ / radius);
    }

    /** Nuvens não têm água: o tipo de reserva nunca é oceano, e o mapa não muda isso. */
    @Override
    public boolean isWater(int blockX, int blockZ) {
        return false;
    }
}
