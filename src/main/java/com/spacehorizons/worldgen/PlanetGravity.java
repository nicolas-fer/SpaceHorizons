package com.spacehorizons.worldgen;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.ship.eva.EvaZones;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Gravidade de cada planeta como modificador transitório do atributo GRAVITY (valor base 0,08) nos jogadores
 * e nos mobs do level. O atributo é sincronizável, então o cliente prevê o movimento com a mesma gravidade.
 *
 * O dano de queda NÃO acompanha a gravidade sozinho (ele depende só da distância caída): com gravidade baixa
 * o jogador cai mais devagar mas a distância continua a mesma, então FALL_DAMAGE_MULTIPLIER recebe o mesmo
 * fator. O modificador é transitório (não vai para o disco): é reaplicado a cada tick de jogador e na entrada
 * de mobs, e removido quando o jogador está num level sem planeta ou com gravidade 1. No espaço aberto
 * ({@link SpaceDimension}) o fator é 0: o modificador de -100% zera a gravidade e o dano de queda.
 */
final class PlanetGravity {
    private static final Identifier GRAVITY_ID = Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "planet_gravity");
    private static final Identifier FALL_ID = Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "planet_fall_damage");
    private static final Identifier JUMP_ID = Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "planet_jump");
    private static final double EPSILON = 1.0E-9;
    /** Altura máxima do salto de um jogador (blocos): o TETO da D14 dos planetas distantes (Ceres, 0,029 g, daria ~38 blocos e 18 s no ar). A da Lua (~6,7) fica abaixo e não muda. */
    static final double JUMP_CAP_BLOCKS = 7.0;
    /** Força de salto do vanilla (blocos/tick) e gravidade base (blocos/tick²), para estimar a altura do salto. */
    private static final double BASE_JUMP = 0.42;
    private static final double BASE_GRAVITY = 0.08;
    /**
     * Gravidade mínima que o jogador a pé sente (fração da base 0,08): o vanilla zera toda componente de velocidade abaixo de 0,003 b/t a cada tick, então
     * com a gravidade real de Ceres (0,029 g = 0,0023 b/t²) o jogador paira no ar e nunca cai. Abaixo de ~0,04 g o chão deixa de existir; o piso de 0,05 g
     * (0,004 b/t²) é o menor valor que cai de verdade. A física do foguete segue a gravidade real do corpo.
     */
    static final double MIN_WALK_GRAVITY = 0.05;

    private PlanetGravity() {
    }

    /** Chamado a cada tick de level (servidor): confere os jogadores, que mudam de dimensão sem evento de entrada. */
    static void onLevelTick(ServerLevel level) {
        double factor = factorOf(level);
        for (ServerPlayer player : level.players()) {
            // no estaleiro a gravidade é por posição: fora da caixa da nave (a plataforma de EVA) é zero, como no espaço (fase 2c)
            apply(player, ShipYard.is(level) && EvaZones.outsideShips(level.getServer(), player.getX(), player.getY(), player.getZ()) ? 0.0 : factor);
        }
    }

    /** Mobs que entram no level (spawn, carregamento de chunk, troca de dimensão). */
    static void onEntityJoin(Level level, net.minecraft.world.entity.Entity entity) {
        if (level.isClientSide() || !(entity instanceof LivingEntity living) || entity instanceof Player) {
            return;
        }
        apply(living, factorOf(level));
    }

    /** Fator de gravidade do level: o do planeta; zero no espaço aberto (nem queda nem dano de queda); 1 nos outros mundos. */
    static double factorOf(Level level) {
        return Planets.forLevel(level).map(PlanetDefinition::surfaceGravity).orElseGet(() -> SpaceDimension.is(level) ? 0.0 : 1.0);
    }

    static void apply(LivingEntity entity, double factor) {
        double walking = walkingGravity(factor);
        set(entity.getAttribute(Attributes.GRAVITY), GRAVITY_ID, walking);
        set(entity.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER), FALL_ID, factor);
        set(entity.getAttribute(Attributes.JUMP_STRENGTH), JUMP_ID, jumpFactor(walking));
    }

    /** A gravidade que o jogador sente: a do corpo, com o piso de {@link #MIN_WALK_GRAVITY} (zero no espaço aberto continua zero). */
    static double walkingGravity(double factor) {
        return factor <= EPSILON ? factor : Math.max(factor, MIN_WALK_GRAVITY);
    }

    /**
     * Fator da força de salto para o teto de {@link #JUMP_CAP_BLOCKS}: a altura do salto é ~{@code v² / (2g)}; com a gravidade do planeta
     * acima do teto a força cai pela raiz da razão (1 = sem mudança). Gravidade nula (espaço aberto): sem mudança.
     */
    static double jumpFactor(double gravityFactor) {
        if (gravityFactor <= EPSILON || gravityFactor >= 1.0) {
            return 1.0;
        }
        double height = BASE_JUMP * BASE_JUMP / (2.0 * BASE_GRAVITY * gravityFactor);
        return height <= JUMP_CAP_BLOCKS ? 1.0 : Math.sqrt(JUMP_CAP_BLOCKS / height);
    }

    private static void set(AttributeInstance attribute, Identifier id, double factor) {
        if (attribute == null) {
            return;
        }
        if (Math.abs(factor - 1.0) < EPSILON) {
            if (attribute.hasModifier(id)) {
                attribute.removeModifier(id);
            }
            return;
        }
        double amount = factor - 1.0;
        AttributeModifier current = attribute.getModifier(id);
        if (current == null || Math.abs(current.amount() - amount) > EPSILON) {
            // multiplicador sobre o valor total: 0,08 * fator para a gravidade, 1,0 * fator para o dano de queda
            attribute.addOrUpdateTransientModifier(
                    new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
