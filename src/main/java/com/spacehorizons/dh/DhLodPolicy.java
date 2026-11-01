package com.spacehorizons.dh;

import java.util.Set;

/**
 * Quais dimensões do mod nunca têm LOD do Distant Horizons. Sem classes do Minecraft nem do DH, para testar sem o jogo.
 *
 * O espaço aberto e o estaleiro (altura 16) não têm terreno para mostrar de longe: deixar o DH gerar ali só cria tarefas e
 * dados vazios. Os planetas ficam de fora desta lista, o DH continua gerando e desenhando neles.
 */
public final class DhLodPolicy {
    private static final String NAMESPACE = "spacehorizons";
    private static final Set<String> NO_LOD_TYPES = Set.of("space", "shipyard");

    private DhLodPolicy() {
    }

    /** O tipo de dimensão (namespace:path) é um dos que não têm LOD? */
    public static boolean noLod(String namespace, String path) {
        return NAMESPACE.equals(namespace) && NO_LOD_TYPES.contains(path);
    }
}
