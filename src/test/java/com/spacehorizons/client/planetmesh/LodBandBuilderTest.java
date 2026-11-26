package com.spacehorizons.client.planetmesh;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfaceType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class LodBandBuilderTest {
    /** Anda dentro de uma mesma raiz até o cache encher e descartar blocos: a vista nunca pode sair vazia. */
    @Test
    @Timeout(120)
    void aFullCacheNeverEmptiesTheView() throws InterruptedException {
        LodBandBuilder builder = new LodBandBuilder();
        PlanetMeshGeometry.Palette palette = new PlanetMeshGeometry.Palette(new int[SurfaceType.values().length], 1, 2);
        PlanetDefinition planet = Planets.CUBETEST_EARTH;
        double radius = LodBandRenderer.radius(planet);
        for (int step = 0; step < 30; step++) {
            double x = 2_100.0 + (step % 5) * 900.0;
            double z = 2_100.0 + (step / 5 % 5) * 900.0;
            int pending = 1;
            for (int task = 0; task < 40 && pending > 0; task++) {
                builder.submit(new LodBandBuilder.Request(planet, x, 2.0, z, radius, palette, 0, 0));
                LodBandBuilder.Built built;
                while ((built = builder.poll()) == null) {
                    Thread.sleep(2L);
                }
                assertTrue(LodBandGuard.hasGeometry(built.patches(), built.vertices()), "passo " + step + ", tarefa " + task + ": " + builder.stats());
                pending = built.pending();
                builder.release();
            }
        }
    }
}
