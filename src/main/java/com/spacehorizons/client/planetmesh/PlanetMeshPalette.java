package com.spacehorizons.client.planetmesh;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfaceColors;
import com.spacehorizons.planet.SurfacePalette;
import com.spacehorizons.planet.SurfaceType;
import com.spacehorizons.planet.spec.WaterSpec;

import net.minecraft.resources.Identifier;

/**
 * Cores da malha orbital de um planeta. A terra vem da paleta do planeta: a cor declarada para o papel nos parâmetros dele
 * ou, sem ela, a cor de mapa do bloco de topo (a mesma fonte de chunks e faixa de LOD, então não há salto de tom); a água vem dos
 * parâmetros da água, porque o topo do OCEAN na paleta é o fundo de areia.
 *
 * Também usada pelos corpos vistos de fora (client/space), para a cor ser a mesma. Só chamar depois que os blocos estão
 * registrados (na primeira renderização de um level).
 */
public final class PlanetMeshPalette {
    private static final Map<Identifier, PlanetMeshGeometry.Palette> CACHE = new ConcurrentHashMap<>();

    private PlanetMeshPalette() {
    }

    /** Paleta do planeta (cacheada por id). */
    public static PlanetMeshGeometry.Palette of(PlanetDefinition planet) {
        return CACHE.computeIfAbsent(planet.id(), id -> create(planet));
    }

    /** Cores de reserva de Júpiter (bandas bege, ocre, marrom e ferrugem), por papel, para quando o mapa do corpo não abre. */
    private static PlanetMeshGeometry.Palette giant() {
        SurfaceType[] types = SurfaceType.values();
        int[] land = new int[types.length];
        for (SurfaceType type : types) {
            land[type.ordinal()] = SurfaceColors.of(type);
        }
        land[SurfaceType.HIGHLAND.ordinal()] = 0xE3D3B4;
        land[SurfaceType.REGOLITH.ordinal()] = 0xC9A27A;
        land[SurfaceType.MARE.ordinal()] = 0x8F5E40;
        land[SurfaceType.CRATER_FLOOR.ordinal()] = 0xB5693F;
        return new PlanetMeshGeometry.Palette(land, 0x000000, 0x000000);
    }

    private static PlanetMeshGeometry.Palette create(PlanetDefinition planet) {
        if (!Planets.hasSpec(planet)) {
            return giant();
        }
        SurfacePalette surface = SurfacePalette.of(planet);
        SurfaceType[] types = SurfaceType.values();
        int[] land = new int[types.length];
        for (SurfaceType type : types) {
            if (!surface.types().contains(type)) {
                // papel que o planeta não produz: nunca é lido, mas fica com a cor padrão em vez de preto
                land[type.ordinal()] = SurfaceColors.of(type);
                continue;
            }
            int declared = surface.declaredColor(type);
            int color = declared >= 0 ? declared : surface.top(type).getBlock().defaultMapColor().col;
            if (declared < 0 && type == SurfaceType.FOREST) {
                // floresta: mesmo bloco de topo da planície, mas de longe aparece mais escura por causa das copas
                color = scale(color, 0.75);
            }
            land[type.ordinal()] = color;
        }
        WaterSpec water = Planets.spec(planet).water();
        return new PlanetMeshGeometry.Palette(land, water.shallowColor(), water.deepColor());
    }

    private static int scale(int rgb, double factor) {
        int r = (int) Math.round((rgb >> 16 & 0xFF) * factor);
        int g = (int) Math.round((rgb >> 8 & 0xFF) * factor);
        int b = (int) Math.round((rgb & 0xFF) * factor);
        return r << 16 | g << 8 | b;
    }
}
