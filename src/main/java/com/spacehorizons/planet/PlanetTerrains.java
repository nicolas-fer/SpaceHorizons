package com.spacehorizons.planet;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.planet.map.PlanetMap;
import com.spacehorizons.planet.map.PlanetMapTerrain;
import com.spacehorizons.planet.terrain.GiantTerrain;
import com.spacehorizons.planet.terrain.ParametricTerrain;
import com.spacehorizons.planet.terrain.SphericalTerrain;

/**
 * Ponto de acesso único ao terreno visto de longe de cada planeta (cacheado, thread-safe).
 *
 * Os planetas por parâmetros (Lua, Marte) são analíticos (ParametricTerrain). A Terra vem do gerador vanilla do mundo: {@link #get} devolve um terreno que
 * responde pelo {@link PlanetMap} pré-calculado quando ele existe (servidor e cliente compartilham a mesma fonte) e
 * pelo terreno analítico simples enquanto ele não chega. O mapa é um estado estático por JVM: quem o publica
 * ({@code PlanetMapService} no servidor, o handler de rede no cliente) o limpa ao sair do mundo.
 */
public final class PlanetTerrains {
    /** Terreno de um planeta numa forma de mundo: o mesmo planeta tem terrenos diferentes no cilindro e no cubo. */
    private record Key(PlanetDefinition planet, WorldShape shape) {
    }

    private static final Map<Key, PlanetTerrain> ANALYTIC = new ConcurrentHashMap<>();
    private static final Map<Key, PlanetTerrain> CACHE = new ConcurrentHashMap<>();

    private PlanetTerrains() {
    }

    /** Terreno de longe do planeta: com mapa (Terra) quando disponível, senão o analítico. */
    public static PlanetTerrain get(PlanetDefinition planet) {
        return get(planet, WorldShape.current());
    }

    /** Como {@link #get(PlanetDefinition)}, para um mundo da forma dada. */
    public static PlanetTerrain get(PlanetDefinition planet, WorldShape shape) {
        return CACHE.computeIfAbsent(new Key(planet, shape), PlanetTerrains::create);
    }

    /**
     * Terreno analítico puro (ruído da esfera), que NÃO consulta o mapa. É o que um gerador de chunks analítico
     * (PlanetChunkGenerator/PlanetBiomeSource) deve usar, para nunca ler um mapa que veio de outro gerador.
     */
    public static PlanetTerrain analytic(PlanetDefinition planet) {
        return analytic(planet, WorldShape.current());
    }

    /** Como {@link #analytic(PlanetDefinition)}, para um mundo da forma dada (os geradores de chunks a carregam no JSON). */
    public static PlanetTerrain analytic(PlanetDefinition planet, WorldShape shape) {
        return ANALYTIC.computeIfAbsent(new Key(planet, shape), PlanetTerrains::createAnalytic);
    }

    /** Publica o mapa do planeta (troca o anterior). Só planetas estilo Terra têm mapa. */
    public static void setMap(PlanetMap map) {
        mapTerrain(map.planet(), map.shape()).setMap(map);
    }

    /** Remove o mapa do planeta (volta ao terreno analítico). */
    public static void clearMap(PlanetDefinition planet) {
        if (get(planet) instanceof PlanetMapTerrain terrain && terrain.hasMap()) {
            terrain.setMap(null);
        }
    }

    /** Remove todos os mapas (saída do mundo). */
    public static void clearMaps() {
        for (PlanetTerrain terrain : CACHE.values()) {
            if (terrain instanceof PlanetMapTerrain mapTerrain && mapTerrain.hasMap()) {
                mapTerrain.setMap(null);
            }
        }
    }

    /** O mapa atual do planeta, ou null. */
    public static @Nullable PlanetMap map(PlanetDefinition planet) {
        return get(planet) instanceof PlanetMapTerrain terrain ? terrain.map() : null;
    }

    /**
     * Número que muda sempre que o mapa do planeta é publicado ou removido; 0 para planetas sem mapa. Consumidores
     * que guardam malhas comparam com o valor de quando construíram.
     */
    public static int version(PlanetDefinition planet) {
        return get(planet) instanceof PlanetMapTerrain terrain ? terrain.version() : 0;
    }

    /** Número que muda quando chegam tiles da pirâmide de dados do planeta; 0 para planetas sem mapa. */
    public static int detailVersion(PlanetDefinition planet) {
        return get(planet) instanceof PlanetMapTerrain terrain ? terrain.detailVersion() : 0;
    }

    /** O terreno com mapa da forma do mapa (a forma da sessão pode ainda não ter chegado ao cliente). */
    private static PlanetMapTerrain mapTerrain(PlanetDefinition planet, WorldShape shape) {
        if (get(planet, shape) instanceof PlanetMapTerrain terrain) {
            return terrain;
        }
        throw new IllegalArgumentException("o planeta " + planet.id() + " não usa mapa");
    }

    private static PlanetTerrain create(Key key) {
        PlanetDefinition planet = key.planet();
        if (!Planets.hasSpec(planet)) {
            return analytic(planet, key.shape());
        }
        return switch (planet.style()) {
            case EARTH -> new PlanetMapTerrain(planet, analytic(planet, key.shape()));
            case PARAMETRIC -> analytic(planet, key.shape());
        };
    }

    private static PlanetTerrain createAnalytic(Key key) {
        PlanetDefinition planet = key.planet();
        if (!Planets.hasSpec(planet)) {
            // gigante gasoso fora do catálogo (Júpiter): esfera lisa em bandas, só para o corpo visto do espaço
            return new GiantTerrain(planet);
        }
        return switch (planet.style()) {
            case EARTH -> new SphericalTerrain(planet, key.shape());
            case PARAMETRIC -> new ParametricTerrain(planet, key.shape());
        };
    }
}
