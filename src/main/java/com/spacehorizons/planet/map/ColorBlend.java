package com.spacehorizons.planet.map;

/** A interpolação de cor entre os quatro nós em volta de um ponto do terreno, sem misturar terra com água. Java puro. */
final class ColorBlend {
    private ColorBlend() {
    }

    /**
     * Média por canal das cores 0xRRGGBB dos nós da classe {@code water}, com os pesos dados. Se nenhum nó de peso positivo é dessa classe, a média de todos: acontece só em arredondamento, no limiar da regra de água.
     */
    static int sameClass(int c00, boolean water00, double w00, int c10, boolean water10, double w10, int c01, boolean water01, double w01, int c11, boolean water11, double w11, boolean water) {
        double a = water00 == water ? w00 : 0.0;
        double b = water10 == water ? w10 : 0.0;
        double c = water01 == water ? w01 : 0.0;
        double d = water11 == water ? w11 : 0.0;
        double total = a + b + c + d;
        if (total <= 1.0e-9) {
            a = w00;
            b = w10;
            c = w01;
            d = w11;
            total = a + b + c + d;
        }
        int rgb = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            double v = (a * (c00 >> shift & 0xFF) + b * (c10 >> shift & 0xFF) + c * (c01 >> shift & 0xFF) + d * (c11 >> shift & 0xFF)) / total;
            rgb |= (int) Math.round(Math.max(0.0, Math.min(255.0, v))) << shift;
        }
        return rgb;
    }
}
