package com.spacehorizons.planet.terrain;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import org.jspecify.annotations.Nullable;

/**
 * Mapa de cor de um corpo sem chão, em projeção equirretangular: a largura cobre 360° de longitude (a coluna 0 começa em -180°) e a altura
 * cobre 180° de latitude (a linha 0 é o polo norte). Sem suavização: cada ponto pega o pixel em que cai, como toda textura do jogo.
 *
 * <p>Imutável, então serve às threads que montam as esferas.
 */
public final class SurfaceColorMap {
    private final int width;
    private final int height;
    private final int[] rgb;

    /** {@code rgb} tem {@code width * height} cores 0xRRGGBB, linha a linha, do norte para o sul. */
    SurfaceColorMap(int width, int height, int[] rgb) {
        if (width <= 0 || height <= 0 || rgb.length != width * height) {
            throw new IllegalArgumentException("mapa " + width + "x" + height + " com " + rgb.length + " cores");
        }
        this.width = width;
        this.height = height;
        this.rgb = rgb;
    }

    /** Lê o PNG do classpath; {@code null} se ele não existe ou não abre (quem chama fica com a arte de reserva). */
    public static @Nullable SurfaceColorMap load(String path) {
        try (InputStream in = SurfaceColorMap.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            BufferedImage image = ImageIO.read(in);
            if (image == null) {
                return null;
            }
            int w = image.getWidth();
            int h = image.getHeight();
            int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] &= 0xFFFFFF;
            }
            return new SurfaceColorMap(w, h, pixels);
        } catch (IOException e) {
            return null;
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** A cor (0xRRGGBB) em ({@code longitude}, {@code latitude}), em radianos. A longitude dá a volta; a latitude para nos polos. */
    public int colorAt(double longitude, double latitude) {
        double u = longitude / (2.0 * Math.PI) + 0.5;
        u -= Math.floor(u);
        double v = 0.5 - latitude / Math.PI;
        int column = Math.min(width - 1, (int) (u * width));
        int row = Math.max(0, Math.min(height - 1, (int) Math.floor(v * height)));
        return rgb[row * width + column];
    }
}
