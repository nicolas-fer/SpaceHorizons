package com.spacehorizons.planet.map;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetMath;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.SurfaceType;

/**
 * Terreno visto de longe de um planeta cujo mundo vem do gerador vanilla: responde pelo {@link PlanetMap} quando ele
 * já existe e, enquanto ele não chega, pelo terreno analítico de reserva (a vista de longe troca sozinha quando o mapa
 * fica pronto; {@link #version()} sobe a cada troca para os consumidores reconstruírem suas malhas).
 *
 * Thread-safe: o mapa é publicado por um campo volátil e nunca muda depois de publicado.
 */
public final class PlanetMapTerrain implements PlanetTerrain {
    private final PlanetDefinition planet;
    private final PlanetTerrain fallback;
    private volatile @Nullable PlanetMap map;
    private volatile @Nullable TerrainTiles tiles;
    private volatile int version;
    private volatile int detailVersion;

    public PlanetMapTerrain(PlanetDefinition planet, PlanetTerrain fallback) {
        this.planet = planet;
        this.fallback = fallback;
    }

    @Override
    public PlanetDefinition planet() {
        return planet;
    }

    /** true se há um mapa real: só então as cores e a água vêm do mundo (senão valem a paleta e o terreno de reserva). */
    public boolean hasMap() {
        return map != null;
    }

    @Override
    public boolean hasSurfaceColors() {
        return hasMap();
    }

    public @Nullable PlanetMap map() {
        return map;
    }

    /** Muda a cada mapa publicado ou removido. */
    public int version() {
        return version;
    }

    public synchronized void setMap(@Nullable PlanetMap newMap) {
        this.map = newMap;
        this.tiles = null;
        this.version++;
    }

    /** Entrega os tiles da pirâmide de dados, que valem por cima do mapa; a malha orbital se reconstrói ({@link #detailVersion()}). */
    public synchronized void setTiles(@Nullable TerrainTiles newTiles) {
        this.tiles = newTiles;
        this.detailVersion++;
    }

    /** Os tiles atuais, criados na primeira vez. */
    public synchronized TerrainTiles tilesOrCreate() {
        TerrainTiles t = tiles;
        if (t == null) {
            t = new TerrainTiles();
            tiles = t;
        }
        return t;
    }

    /** Avisa que chegaram tiles. À parte de {@link #version()}: quem constrói esferas inteiras não refaz tudo a cada tile, só a malha orbital. */
    public synchronized void touchDetail() {
        this.detailVersion++;
    }

    public int detailVersion() {
        return detailVersion;
    }

    /** O tile mais fino pronto no ponto; {@code canonical} recebe o ponto canônico que se consulta nele. Null sem mapa ou sem tile. */
    private TerrainTiles.@Nullable Tile tileAt(@Nullable PlanetMap m, int blockX, int blockZ, double[] canonical) {
        TerrainTiles t = tiles;
        if (t == null || m == null) {
            return null;
        }
        m.canonical(blockX, blockZ, canonical);
        return t.finestAt(canonical[0], canonical[1]);
    }


    @Override
    public int surfaceHeight(int blockX, int blockZ) {
        PlanetMap m = map;
        double[] c = new double[2];
        TerrainTiles.Tile tile = tileAt(m, blockX, blockZ, c);
        if (tile != null) {
            return (int) Math.round(tile.heightAt(c[0], c[1]));
        }
        return m == null ? fallback.surfaceHeight(blockX, blockZ) : (int) Math.round(m.heightAt(wrap(m, blockX), blockZ));
    }

    @Override
    public SurfaceType surfaceType(int blockX, int blockZ) {
        PlanetMap m = map;
        double[] c = new double[2];
        TerrainTiles.Tile tile = tileAt(m, blockX, blockZ, c);
        if (tile != null) {
            return tile.typeAt(c[0], c[1]);
        }
        return m == null ? fallback.surfaceType(blockX, blockZ) : m.typeAt(wrap(m, blockX), blockZ);
    }

    @Override
    public int surfaceColor(int blockX, int blockZ) {
        PlanetMap m = map;
        double[] c = new double[2];
        TerrainTiles.Tile tile = tileAt(m, blockX, blockZ, c);
        if (tile != null) {
            return tile.colorAt(c[0], c[1]);
        }
        return m == null ? fallback.surfaceColor(blockX, blockZ) : m.colorAt(wrap(m, blockX), blockZ);
    }

    @Override
    public boolean isWater(int blockX, int blockZ) {
        PlanetMap m = map;
        double[] c = new double[2];
        TerrainTiles.Tile tile = tileAt(m, blockX, blockZ, c);
        if (tile != null) {
            return tile.waterAt(c[0], c[1]);
        }
        return m == null ? fallback.isWater(blockX, blockZ) : m.waterAt(wrap(m, blockX), blockZ);
    }

    /** No cilindro o X dá a volta; no cubo o mapa leva o ponto do plano à face certa e o X fica como veio. */
    private double wrap(PlanetMap m, int blockX) {
        return m.isCube() ? blockX : PlanetMath.wrapX(planet, blockX);
    }
}
