package com.spacehorizons.mixin.dh;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.spacehorizons.client.planetmesh.dh.DhEdgeWalls;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * A parede que o DH levanta onde o vizinho de uma coluna não tem dado. Em {@code makeAdjVerticalQuad}, a única chamada direta de {@code addQuadAdj} é esse caso: vizinho vazio, ou com altura zero. As paredes entre
 * vizinhos que existem saem de {@code tryAddVerticalFaceWithSkyLightToBuilder}. O ramo de vizinho nulo de {@code addBoxQuadsToBuilder} não conta: {@code makeLodRenderData} sempre passa colunas do pool, vazias
 * quando o vizinho não chegou (medido: nenhuma passagem por ele). Alvo por nome e tipos por {@code @Coerce}: só a API do DH entra na compilação. Se uma versão nova do DH mudar isto, o mixin deixa de valer sem
 * derrubar o jogo, e o autoteste {@code lodedge} acusa.
 */
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.ColumnBox")
abstract class ColumnBoxEdgeWallMixin {
    @WrapWithCondition(
            method = "makeAdjVerticalQuad",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/LodQuadBuilder;addQuadAdj(Lcom/seibel/distanthorizons/core/enums/EDhDirection;SSSSSISBBB)V"))
    private static boolean spacehorizons$edgeWall(@Coerce Object builder, @Coerce Object direction, short x, short y, short z, short width, short height, int color, short texture, byte material,
            byte skyLight, byte blockLight) {
        return DhEdgeWalls.keep();
    }
}
