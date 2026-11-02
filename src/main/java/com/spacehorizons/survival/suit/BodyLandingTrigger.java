package com.spacehorizons.survival.suit;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Gatilho de conquista {@code spacehorizons:body_landing} (F5 dos planetas distantes): o jogador está de pé na superfície de um corpo. O JSON da
 * conquista escolhe o corpo: {@code "conditions": {"body": "io"}} (o id do planeta sem namespace; sem o campo vale qualquer corpo). Gatilho
 * próprio porque o "primeiro pouso" é o corpo da dimensão do jogador, que nenhum critério do vanilla enxerga por tipo de dimensão do mod.
 */
public class BodyLandingTrigger extends SimpleCriterionTrigger<BodyLandingTrigger.TriggerInstance> {
    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    /** Chamado no servidor, a cada segundo em que o jogador está de pé na superfície do corpo {@code body}. */
    public void trigger(ServerPlayer player, String body) {
        this.trigger(player, instance -> instance.matches(body));
    }

    public record TriggerInstance(Optional<Holder<LootItemCondition>> player, Optional<String> body)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                LootItemCondition.CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player),
                Codec.STRING.optionalFieldOf("body").forGetter(TriggerInstance::body))
                .apply(instance, TriggerInstance::new));

        public boolean matches(String landedOn) {
            return body.isEmpty() || body.get().equals(landedOn);
        }
    }
}
