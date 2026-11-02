package com.spacehorizons.survival.suit;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;

/**
 * Material de armadura do traje de radiação (F5 dos planetas distantes): o traje espacial com blindagem, para Io, Europa, Ganimedes e Calisto
 * ({@link SuitRadiation}). Defesa um pouco maior que a do traje espacial e a mesma durabilidade do térmico; reparo com placa de aço. A arte é
 * PROVISÓRIA: usa o equipment asset e as texturas de item do traje espacial (a arte própria sai pela skill {@code minecraft-entity}, ver
 * {@code docs/F5_IDS.md}).
 */
public final class RadiationSuit {
    private static final int DURABILITY_FACTOR = 24;
    private static final int ENCHANTMENT_VALUE = 9;

    /** O material (criado na primeira chamada, depois do bootstrap do jogo, pelo mesmo motivo de {@link SpaceSuit#material()}). */
    public static ArmorMaterial material() {
        return Lazy.MATERIAL;
    }

    private static final class Lazy {
        static final ArmorMaterial MATERIAL = create();

        private static ArmorMaterial create() {
            Map<ArmorType, Integer> defense = new EnumMap<>(ArmorType.class);
            defense.put(ArmorType.HELMET, 2);
            defense.put(ArmorType.CHESTPLATE, 5);
            defense.put(ArmorType.LEGGINGS, 4);
            defense.put(ArmorType.BOOTS, 2);
            return new ArmorMaterial(DURABILITY_FACTOR, defense, ENCHANTMENT_VALUE, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F, SpaceSuit.REPAIRS,
                    SpaceSuit.ASSET);
        }
    }

    private RadiationSuit() {
    }
}
