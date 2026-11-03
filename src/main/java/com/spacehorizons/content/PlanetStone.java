package com.spacehorizons.content;

import net.minecraft.world.level.material.MapColor;

/**
 * Dados de cada cor da paleta de rochas e areias (docs/PALETA_ROCHAS.md): a cor do mapa e a cor da poeira da areia caindo
 * (média da textura da areia, ARGB opaco).
 */
public record PlanetStone(String color, MapColor mapColor, int dust) {
    public static PlanetStone of(String color) {
        return switch (color) {
            case "pale_gray" -> new PlanetStone(color, MapColor.STONE, 0xFFADADA9);
            case "ash_gray" -> new PlanetStone(color, MapColor.COLOR_GRAY, 0xFF82817D);
            case "dark_gray" -> new PlanetStone(color, MapColor.DEEPSLATE, 0xFF504F4E);
            case "black" -> new PlanetStone(color, MapColor.COLOR_BLACK, 0xFF2B2928);
            case "umber" -> new PlanetStone(color, MapColor.TERRACOTTA_BROWN, 0xFF5D4838);
            case "ochre" -> new PlanetStone(color, MapColor.SAND, 0xFFB78D55);
            case "rust" -> new PlanetStone(color, MapColor.TERRACOTTA_RED, 0xFFAB5331);
            case "sulfur" -> new PlanetStone(color, MapColor.COLOR_YELLOW, 0xFFD4C158);
            case "vermilion" -> new PlanetStone(color, MapColor.COLOR_ORANGE, 0xFFC85B33);
            case "chalk" -> new PlanetStone(color, MapColor.QUARTZ, 0xFFE3E0D8);
            case "carbon" -> new PlanetStone(color, MapColor.TERRACOTTA_GRAY, 0xFF3B3E47);
            default -> throw new IllegalArgumentException("cor fora da paleta: " + color);
        };
    }
}
