package com.spacehorizons.survival.suit;

/**
 * Regras puras da radiação (sem Minecraft), testáveis sem iniciar o jogo (F5 dos planetas distantes, D11). Todas as constantes de
 * balanceamento ficam aqui; os valores são PROVISÓRIOS (registrados em "Decisões em aberto" do {@code STATUS.md}).
 *
 * <p>O ambiente tem um NÍVEL de radiação (a tabela 3.9 do plano: 0 nenhuma, 1 baixa, 2 média, 3 alta, 4 muito alta). O traje e o abrigo
 * descontam nível por BLINDAGEM; o que sobra ({@link #effective}) fere, e fere mais depressa quanto maior é a sobra:
 * <ul>
 *   <li>cada peça do traje espacial (ou do térmico) vale {@value #SPACE_SUIT_PROTECTION} de blindagem por inteiro, na proporção do peso da peça
 *       (capacete 15%, peitoral 40%, calças 30%, botas 15%): o traje completo cobre a radiação BAIXA (Calisto);</li>
 *   <li>cada peça do traje de RADIAÇÃO vale {@value #RADIATION_SUIT_PROTECTION} por inteiro: completo, cobre a ALTA (Io, Europa);</li>
 *   <li>uma sala selada e pressurizada (as paredes grossas da base) vale {@value #SHELTER_PROTECTION};</li>
 *   <li>a órbita de Júpiter (nível 4) passa do traje de radiação: sobra 1, e só o abrigo (o convés da nave com sala selada) a zera.</li>
 * </ul>
 */
public final class SuitRadiation {
    /** Blindagem do traje espacial (ou térmico) completo. */
    public static final double SPACE_SUIT_PROTECTION = 1.0;
    /** Blindagem do traje de radiação completo. */
    public static final double RADIATION_SUIT_PROTECTION = 3.0;
    /** Blindagem de uma sala selada e pressurizada. */
    public static final double SHELTER_PROTECTION = 2.0;
    /** Peso de cada peça na blindagem: capacete, peitoral, calças, botas (somam 1). */
    public static final double HELMET_WEIGHT = 0.15;
    public static final double CHESTPLATE_WEIGHT = 0.40;
    public static final double LEGGINGS_WEIGHT = 0.30;
    public static final double BOOTS_WEIGHT = 0.15;
    /** Sobra de nível abaixo da qual não há dano. */
    public static final double MIN_EFFECTIVE = 0.05;
    /** Dano de cada golpe (meio coração). */
    public static final float DAMAGE = 1.0F;
    /** Intervalo entre golpes com a sobra de 1 nível: 80 ticks (4 s); com a sobra de n níveis, 80/n ticks, no mínimo 20. */
    public static final int BASE_INTERVAL_TICKS = 80;
    public static final int MIN_INTERVAL_TICKS = 20;

    private SuitRadiation() {
    }

    /** Soma dos pesos das peças vestidas (0 a 1). */
    public static double weight(SuitPieces pieces) {
        return (pieces.helmet() ? HELMET_WEIGHT : 0.0) + (pieces.chestplate() ? CHESTPLATE_WEIGHT : 0.0)
                + (pieces.leggings() ? LEGGINGS_WEIGHT : 0.0) + (pieces.boots() ? BOOTS_WEIGHT : 0.0);
    }

    /**
     * Blindagem do traje: {@code space} são as peças que valem como traje espacial (as do traje de radiação e do térmico incluídas) e
     * {@code radiation} as do traje de radiação. Cada peça de radiação vale {@value #RADIATION_SUIT_PROTECTION} (na proporção do peso) e as demais
     * peças de traje {@value #SPACE_SUIT_PROTECTION}.
     */
    public static double protection(SuitPieces space, SuitPieces radiation) {
        double radiationWeight = weight(radiation);
        double otherWeight = Math.max(0.0, weight(space) - radiationWeight);
        return radiationWeight * RADIATION_SUIT_PROTECTION + otherWeight * SPACE_SUIT_PROTECTION;
    }

    /** Nível que sobra depois da blindagem do traje e do abrigo (nunca negativo). */
    public static double effective(double level, double suitProtection, boolean sheltered) {
        return Math.max(0.0, level - suitProtection - (sheltered ? SHELTER_PROTECTION : 0.0));
    }

    /** O jogador sofre a radiação? Só com a regra de jogo ligada, fora do criativo/espectador e com sobra de nível. */
    public static boolean exposed(boolean enabled, boolean exempt, double effective) {
        return enabled && !exempt && effective >= MIN_EFFECTIVE;
    }

    /** Intervalo (ticks) entre golpes para a sobra {@code effective}. */
    public static int intervalTicks(double effective) {
        return (int) Math.max(MIN_INTERVAL_TICKS, Math.round(BASE_INTERVAL_TICKS / Math.max(effective, MIN_EFFECTIVE)));
    }

    /** Dano de radiação neste tick: {@link #DAMAGE} a cada {@link #intervalTicks} ticks, zero sem sobra. */
    public static float damageAt(double effective, int tickCount) {
        if (effective < MIN_EFFECTIVE) {
            return 0.0F;
        }
        return Math.floorMod(tickCount, intervalTicks(effective)) == 0 ? DAMAGE : 0.0F;
    }
}
