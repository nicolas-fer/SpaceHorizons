package com.spacehorizons.planet;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.planet.spec.PlanetSpec;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

/**
 * Catálogo de planetas. Cada um é descrito por parâmetros em {@code data/spacehorizons/planet/<id>.json} (ver
 * {@link PlanetSpec}), lidos do jar na primeira vez que esta classe é usada; aqui ficam só os ids e os atalhos.
 */
public final class Planets {
    private static final Map<Identifier, PlanetSpec> SPECS = new LinkedHashMap<>();

    /**
     * Terra de teste (10x a escala original, R ≈ 104.303) para a curvatura ficar evidente: a 40.960 blocos o chão já caiu
     * ~8.000 blocos abaixo do horizonte plano. Mundo do gerador vanilla.
     */
    public static final PlanetDefinition EARTH = register("earth");

    /**
     * Lua pequena (R ≈ 26.076, um quarto da Terra): curvatura forte, sem água nem atmosfera, gravidade de ~1/6. seaLevel 63
     * é só a referência de altitude.
     */
    public static final PlanetDefinition MOON = register("moon");

    /**
     * Marte (R ≈ 55.412, 0,53 da Terra do mod, a mesma razão da real): gravidade 0,38, atmosfera fina avermelhada sem
     * oxigênio, crateras, vulcões em escudo e calotas de gelo. Na física orbital desde a etapa 3 dos tiers.
     */
    public static final PlanetDefinition MARS = register("mars");

    /**
     * Vênus (R ≈ 99.070, 0,95 da Terra do mod): gravidade 0,903, atmosfera densa (densidade de superfície 4, D4 dos planetas
     * distantes), amarelada e sem oxigênio, planície basáltica, tesserae e vulcões em escudo; 464 °C de superfície.
     */
    public static final PlanetDefinition VENUS = register("venus");

    /**
     * Mercúrio (R ≈ 39.938, 0,383 da Terra do mod): gravidade 0,377, sem ar, o mais craterizado do sistema; 430 °C de dia e
     * −180 °C à noite.
     */
    public static final PlanetDefinition MERCURY = register("mercury");

    /**
     * Io (R ≈ 29.824, 0,286 da Terra do mod, circunferência 187.392 ajustada a múltiplo de 64 para o cubo): gravidade 0,183, sem ar, a lua mais
     * vulcânica; dia síncrono de 6,4 dias do jogo. Lua de Júpiter (F3 dos planetas distantes).
     */
    public static final PlanetDefinition IO = register("io");

    /** Europa (R ≈ 25.556, circunferência 160.576): gravidade 0,134, sem ar, gelo liso e fissuras; dia síncrono de 12,9 dias. */
    public static final PlanetDefinition EUROPA = register("europa");

    /** Ganimedes (R ≈ 43.127, circunferência 270.976): gravidade 0,145, sem ar, gelo partido e crateras; dia síncrono de 26 dias. */
    public static final PlanetDefinition GANYMEDE = register("ganymede");

    /** Calisto (R ≈ 39.460, circunferência 247.936): gravidade 0,126, sem ar, a mais craterizada (D10: pousável); dia síncrono de 60,7 dias. */
    public static final PlanetDefinition CALLISTO = register("callisto");

    /**
     * Ceres (F4 dos planetas distantes; R ≈ 7.690, circunferência 48.320 ajustada a múltiplo de 64 para o cubo): gravidade 0,029 (a real), sem ar,
     * regolito claro de argila e calcita, sais brancos nos fundos de cratera e gelo nos polos; dia de 24.000 ticks. Planeta do sol, a 2,77 UA.
     */
    public static final PlanetDefinition CERES = register("ceres");

    public static final PlanetDefinition TITAN = register("titan");

    public static final PlanetDefinition ENCELADUS = register("enceladus");

    /**
     * Planeta de TESTE do cubo-esfera (spike F1 de {@code docs/PLANO_CUBO_ESFERA.md}): face de 4.096 blocos, R ≈ 2.608, relevo da Lua,
     * dimensão {@code spacehorizons:cubetest}. Fica FORA de {@link #ALL}: não é um corpo do jogo, só existe no catálogo para o
     * gerador de planetas e as consultas por tipo de dimensão acharem os parâmetros.
     */
    public static final PlanetDefinition CUBETEST = register("cubetest");

    /**
     * Terra de TESTE do cubo-esfera (F2 de {@code docs/PLANO_CUBO_ESFERA.md}): o mundo do gerador vanilla numa face de 8.192
     * blocos (R ≈ 5.215), dimensão {@code spacehorizons:cubetest_earth}. Fora de {@link #ALL}, como {@link #CUBETEST}.
     */
    public static final PlanetDefinition CUBETEST_EARTH = register("cubetest_earth");

    public static final List<PlanetDefinition> ALL = List.of(EARTH, MOON, MARS, VENUS, MERCURY, IO, EUROPA, GANYMEDE, CALLISTO, CERES, TITAN, ENCELADUS);

    private Planets() {
    }

    private static PlanetDefinition register(String path) {
        Identifier id = Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, path);
        PlanetSpec spec = PlanetSpec.load(id);
        SPECS.put(id, spec);
        return spec.definition();
    }

    public static Optional<PlanetDefinition> byId(Identifier id) {
        return Optional.ofNullable(SPECS.get(id)).map(PlanetSpec::definition);
    }

    /** O planeta tem parâmetros no catálogo (JSON)? O sol (corpo central da física) não tem; todos os planetas e luas têm. */
    public static boolean hasSpec(PlanetDefinition planet) {
        return SPECS.containsKey(planet.id());
    }

    /**
     * Parâmetros completos de um planeta do catálogo. Pelo id: uma definição com a mesma identidade e outros números (testes
     * com outra semente) usa os parâmetros do planeta de mesmo id.
     */
    public static PlanetSpec spec(PlanetDefinition planet) {
        PlanetSpec spec = SPECS.get(planet.id());
        if (spec == null) {
            throw new IllegalArgumentException("planeta fora do catálogo: " + planet.id());
        }
        return spec;
    }

    /**
     * Planeta de um level, pelo TIPO de dimensão (não pelo id da dimensão): com o tipo de mundo
     * "Space Horizons" o Overworld usa o tipo spacehorizons:earth. O cliente também conhece o tipo,
     * então servidor e cliente chegam à mesma resposta sem pacote extra.
     */
    public static Optional<PlanetDefinition> forLevel(Level level) {
        return level.dimensionTypeRegistration().unwrapKey().flatMap(key -> byDimensionType(key.identifier()));
    }

    /**
     * Planeta de um tipo de dimensão. Os tipos do cubo-esfera ({@code spacehorizons:earth_cube}, ...) apontam para o MESMO
     * planeta (mesmo JSON) do tipo do cilindro: só a forma muda ({@link WorldShape#ofDimensionType}).
     */
    public static Optional<PlanetDefinition> byDimensionType(Identifier type) {
        Optional<PlanetDefinition> exact = byId(type);
        if (exact.isPresent() || !type.getPath().endsWith(WorldShape.CUBE_SUFFIX)) {
            return exact;
        }
        String base = type.getPath().substring(0, type.getPath().length() - WorldShape.CUBE_SUFFIX.length());
        return byId(Identifier.fromNamespaceAndPath(type.getNamespace(), base));
    }
}
