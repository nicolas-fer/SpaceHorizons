# Retrabalho da arte em 32x32

Decidido com o usuário em 02/11/2026: as texturas do mod passam para 32x32 (48x48 quando 32 perder detalhe demais),
geradas pela skill `minecraft-entity` com referências do modpack ATM10, sempre escolhidas pelo usuário na página de escolha.
Onde ele preferir a textura atual, ela fica (16x16 convive com 32x32 no atlas).

| Lote | O quê | Estado |
|---|---|---|
| 1 | Rochas e areias dos planetas (22 blocos novos) | ✅ `docs/PALETA_ROCHAS.md` |
| 1b | Minérios sobre a rocha de cada corpo (10, 2 novos) | ✅ `docs/PALETA_ROCHAS.md` |
| 2 | Itens (ícones) | ✅ 02/11/2026 |
| 2b | Roupas vestidas dos trajes (espacial, térmico, radiação; camadas 64x32 de `textures/entity/equipment/`) | ✅ 02/11/2026 |
| 3 | Máquinas e blocos da base | ⬜ |
| 4 | Motores e vidros/tanques conectados | ⬜ |

## Lote 2: itens

Gerados no Gemini (3 variantes, 32x32, 1 vanilla + 1 do ATM10 de referência): placa de aço, martelo de forja, circuito
básico, bobina supercondutora, barra de combustível nuclear, galão de combustível, tanques de oxigênio pequeno e grande,
plantas (em branco e de foguete), registro de diário, as 4 peças do traje espacial, gelo de água, cristais de sal e amônia.

Por recolor dos escolhidos (sem Gemini): galões de hidrogênio, hélio-3 e xenônio (do galão), placas de titânio e de
radiação (da placa de aço), gelo lunar (do gelo de água), trajes térmico (rampa dourada) e de radiação (rampa
cinza-chumbo) a partir do traje espacial.

O usuário manteve as atuais (16x16): lingote, pepita e mistura de aço, titânio bruto e enxofre; por isso também ficam os
derivados deles (lingotes de titânio e nióbio, nióbio e tório brutos, pó de terras raras).

Corrigido junto: os modelos de item do traje térmico apontavam para as texturas do traje espacial.

Verificado: o autoteste `rochas` põe 9 ícones novos na barra de atalhos e os prints mostram todos; sem textura faltando no log.

## Lote 2b: trajes vestidos

Camadas 64x32 no layout vanilla (`humanoid` e `humanoid_leggings`), montadas por `art/trajes/montar.py` a partir de dois
materiais 16x16 do Gemini (tecido acolchoado e metal; o usuário escolheu tecido 2 e metal 2) repetidos 1:1 nas faces
(geometria em `art/trajes/faces.json`, do `build_atlas.py` da skill), com viseira, painel do peito, mochila de oxigênio,
punhos, solas, cinto e joelheiras. Térmico e radiação: os mesmos materiais recoloridos com as rampas dos ícones (dourado e
cinza-chumbo) e viseira na cor de cada um. O traje térmico ganhou o equipment asset próprio `thermal_suit`
(`ThermalSuit.ASSET`). Verificado: o autoteste `rochas` veste os três trajes e tira um print de frente
(`rochas_traje_<traje>`).
