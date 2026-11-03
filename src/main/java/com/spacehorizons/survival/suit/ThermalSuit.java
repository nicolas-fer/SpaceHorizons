package com.spacehorizons.survival.suit;

import java.util.EnumMap;
import java.util.Map;

import com.spacehorizons.SpaceHorizons;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

/**
 * Material de armadura do traje térmico (F2 dos planetas distantes): o traje espacial com isolamento contra o calor. Mesma defesa por peça
 * do traje espacial, um pouco mais de durabilidade, e o mesmo reparo (placa de aço). A arte é o traje espacial em dourado (equipment asset
 * {@code thermal_suit} e ícones próprios, escolhidos pelo usuário em 02/11/2026; ver docs/ARTE_32.md).
 */
public final class ThermalSuit {
    /** Multiplicador de durabilidade (o do traje espacial é 20). */
    private static final int DURABILITY_FACTOR = 24;
    private static final int ENCHANTMENT_VALUE = 9;

    /** Id do equipment asset: assets/spacehorizons/equipment/thermal_suit.json (traje espacial em dourado). */
    public static final ResourceKey<EquipmentAsset> ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID,
            Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "thermal_suit"));

    /** O material (criado na primeira chamada, depois do bootstrap do jogo, pelo mesmo motivo de {@link SpaceSuit#material()}). */
    public static ArmorMaterial material() {
        return Lazy.MATERIAL;
    }

    private static final class Lazy {
        static final ArmorMaterial MATERIAL = create();

        private static ArmorMaterial create() {
            Map<ArmorType, Integer> defense = new EnumMap<>(ArmorType.class);
            defense.put(ArmorType.HELMET, 1);
            defense.put(ArmorType.CHESTPLATE, 4);
            defense.put(ArmorType.LEGGINGS, 3);
            defense.put(ArmorType.BOOTS, 1);
            return new ArmorMaterial(DURABILITY_FACTOR, defense, ENCHANTMENT_VALUE, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F, SpaceSuit.REPAIRS,
                    ASSET);
        }
    }

    private ThermalSuit() {
    }
}
