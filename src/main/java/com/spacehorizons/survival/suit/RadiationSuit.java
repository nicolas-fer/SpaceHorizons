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
 * Material de armadura do traje de radiação (F5 dos planetas distantes): o traje espacial com blindagem, para Io, Europa, Ganimedes e Calisto
 * ({@link SuitRadiation}). Defesa um pouco maior que a do traje espacial e a mesma durabilidade do térmico; reparo com placa de aço. A arte é a
 * do traje espacial em cinza-chumbo (equipment asset {@code radiation_suit}, escolhida pelo usuário em 02/11/2026; ver {@code docs/F5_IDS.md}).
 */
public final class RadiationSuit {
    private static final int DURABILITY_FACTOR = 24;
    private static final int ENCHANTMENT_VALUE = 9;

    /** O material (criado na primeira chamada, depois do bootstrap do jogo, pelo mesmo motivo de {@link SpaceSuit#material()}). */
    public static ArmorMaterial material() {
        return Lazy.MATERIAL;
    }

    /** Id do equipment asset: assets/spacehorizons/equipment/radiation_suit.json (traje espacial em cinza-chumbo). */
    public static final ResourceKey<EquipmentAsset> ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID,
            Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "radiation_suit"));

    private static final class Lazy {
        static final ArmorMaterial MATERIAL = create();

        private static ArmorMaterial create() {
            Map<ArmorType, Integer> defense = new EnumMap<>(ArmorType.class);
            defense.put(ArmorType.HELMET, 2);
            defense.put(ArmorType.CHESTPLATE, 5);
            defense.put(ArmorType.LEGGINGS, 4);
            defense.put(ArmorType.BOOTS, 2);
            return new ArmorMaterial(DURABILITY_FACTOR, defense, ENCHANTMENT_VALUE, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F, SpaceSuit.REPAIRS,
                    ASSET);
        }
    }

    private RadiationSuit() {
    }
}
