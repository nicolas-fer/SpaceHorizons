package com.spacehorizons.client.space;

import com.spacehorizons.client.planetmesh.PlanetMeshGeometry;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.map.PlanetMapTerrain;
import com.spacehorizons.planet.map.TerrainTiles;
import com.spacehorizons.space.SolarSystem;

import net.minecraft.client.Minecraft;

import org.jspecify.annotations.Nullable;

/**
 * Para onde o jogador está olhando, para a pirâmide de dados do terreno: o planeta com mapa embaixo dele e o ponto (x, z) do mundo desse planeta. No planeta é a própria posição; no espaço e na nave, o ponto da
 * superfície embaixo do observador virtual, enquanto o corpo estiver perto o bastante para a {@link BodyCap calota} valer.
 *
 * @param altitude blocos acima do nível do mar
 */
public record TileFocus(PlanetDefinition planet, double x, double z, double altitude) {
    /** O foco deste quadro, ou null se nenhum planeta com mapa está perto. */
    public static @Nullable TileFocus of(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return null;
        }
        PlanetDefinition here = Planets.forLevel(mc.level).orElse(null);
        if (here != null) {
            return new TileFocus(here, mc.player.getX(), mc.player.getZ(), mc.player.getY() - here.seaLevel());
        }
        SkyObserver observer = SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), SpaceSun.clock(mc.level)).orElse(null);
        if (observer == null) {
            return null;
        }
        TileFocus best = null;
        double[] basis = new double[9];
        double[] nadir = new double[3];
        double[] point = new double[2];
        for (SolarSystem.Body body : SolarSystem.SKY_BODIES) {
            PlanetDefinition planet = body.planet();
            if (!(PlanetTerrains.get(planet) instanceof PlanetMapTerrain terrain) || !terrain.hasMap()) {
                continue;
            }
            BodySky.Apparent a = observer.apparent(body);
            double altitude = a.distance() - planet.radius();
            // acima disto até o tile mais grosso já tem células menores que um pixel: o mapa global basta
            double limit = TerrainTiles.cell(1) / PlanetMeshGeometry.Layout.DEFAULT_PIXEL_ANGLE;
            if (altitude < 0.0 || altitude >= limit || (best != null && altitude >= best.altitude())) {
                continue;
            }
            observer.meshToLocal(body, basis);
            BodyCap.nadir(a, basis, nadir);
            BodyCapGeometry.terrainPoint(planet, nadir[0], nadir[1], nadir[2], point);
            best = new TileFocus(planet, point[0], point[1], altitude);
        }
        return best;
    }
}
