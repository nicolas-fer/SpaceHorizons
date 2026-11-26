# Ids do conteúdo da F5 dos planetas distantes (contrato entre código e arte)

Fixado em 01/11/2026, no mesmo formato de `docs/TIER2_IDS.md`. **Arte feita em 02/11/2026**: as 22 texturas abaixo foram escolhidas pelo usuário e aplicadas (modelos apontam para `spacehorizons:item/<id>` e `spacehorizons:block/<id>`; o traje de radiação tem o equipment asset `radiation_suit`, `RadiationSuit.ASSET`; o fundo do gerador geotérmico usa `machine_casing`). O texto abaixo descreve o estado de 01/11/2026. O código registra estes ids com texturas **provisórias** (cada modelo JSON aponta
para uma textura que já existe, do vanilla ou do mod; nenhum PNG novo foi criado). A arte (skill `minecraft-entity`, página de escolha no
navegador, com o usuário escolhendo) grava os arquivos finais com os mesmos nomes e troca a textura no JSON do modelo. Números e receitas ficam
em `docs/PLANO_PLANETAS_DISTANTES.md` ("F5: resultado"). Mudança de id: atualize este arquivo e avise os dois lados.

Como trocar a textura provisória pela final:

- **Item**: grave `assets/spacehorizons/textures/item/<id>.png` (16x16) e troque o `layer0` de `models/item/<id>.json` para `spacehorizons:item/<id>`.
- **Bloco**: grave `assets/spacehorizons/textures/block/<id>.png` e troque o `all` (ou `side`/`top`/`bottom`) de `models/block/<id>.json`.
- **Armadura**: as quatro peças têm só o ícone de item; a camada vestida é um arquivo por tipo em `textures/entity/equipment/humanoid/` e
  `humanoid_leggings/` (64x32), apontada por `assets/spacehorizons/equipment/<asset>.json`. Hoje o traje de radiação e o térmico usam o asset do
  traje espacial (`space_suit`); com arte própria, crie `equipment/radiation_suit.json` (e `thermal_suit.json`) e troque o `SpaceSuit.ASSET` do
  material em `RadiationSuit` (e em `ThermalSuit`).

## Itens (8 texturas de 16x16)

| Id | Tipo | Descrição visual curta | Referência vanilla (hoje) |
|---|---|---|---|
| `sulfur` | item | pó amarelo vivo, em montinho, como o `glowstone_dust` mas amarelo-limão e opaco | `item/glowstone_dust` |
| `raw_niobium` | item | pedaço bruto de metal cinza-azulado com veios claros | `item/raw_copper` |
| `niobium_ingot` | item | lingote cinza-azulado frio (entre o aço e o titânio do mod) | `item/iron_ingot` |
| `raw_thorium` | item | pedaço bruto cinza-escuro com manchas verde-amareladas discretas | `item/raw_gold` |
| `water_ice` | item | cristal de gelo azul-claro, facetado | `item/snowball` |
| `ammonia` | item | cristais pequenos azul-esverdeados pálidos, em cacho | `item/prismarine_crystals` |
| `salt_crystals` | item | cristais brancos cúbicos, translúcidos, em pilha | `item/sugar` |
| `radiation_plate` | item | placa de blindagem cinza-chumbo com símbolo de radiação discreto (mesma forma da placa de titânio do mod) | `item/titanium_plate` (do mod) |

## Traje de radiação (4 ícones de 16x16 + 2 camadas vestidas de 64x32 = 6 texturas)

| Id | Tipo | Descrição visual curta | Referência (hoje) |
|---|---|---|---|
| `radiation_helmet` | armadura (item) | capacete do traje espacial com viseira escura e faixa cinza-chumbo, símbolo de radiação na testa | `item/space_helmet` (do mod) |
| `radiation_chestplate` | armadura (item) | peitoral do traje espacial com painéis cinza-chumbo grossos e o símbolo no peito | `item/space_chestplate` (do mod) |
| `radiation_leggings` | armadura (item) | calças do traje espacial com placas cinza-chumbo nas coxas | `item/space_leggings` (do mod) |
| `radiation_boots` | armadura (item) | botas do traje espacial com biqueira e solado cinza-chumbo | `item/space_boots` (do mod) |
| `radiation_suit` (camadas vestidas) | armadura (equipment asset) | `humanoid/radiation_suit.png` e `humanoid_leggings/radiation_suit.png` (64x32): o traje espacial com blindagem cinza-chumbo e faixas amarelas de aviso | `equipment/space_suit` (do mod) |

## Blocos (8 texturas)

| Id | Tipo | Descrição visual curta | Referência vanilla (hoje) |
|---|---|---|---|
| `sulfur_ore` | bloco (minério) | rocha escura com veios e cristais amarelo-enxofre (Io e Vênus) | `block/gold_ore` |
| `niobium_ore` | bloco (minério) | rocha ocre de Vênus (tesserae) com pontos cinza-azulados metálicos | `block/deepslate_copper_ore` |
| `mercury_thorium_ore` | bloco (minério) | pedra cinza-escura de Mercúrio com pontos cinza-claros e um leve brilho esverdeado | `block/deepslate_iron_ore` |
| `ice_deposit` | bloco (minério) | gelo azul-claro leitoso com bolhas e rachaduras, sem fundo de rocha (Europa, Ganimedes, Calisto, Ceres) | `block/packed_ice` |
| `ammonia_ice_ore` | bloco (minério) | gelo azul-esverdeado pálido com cristais mais claros (Ganimedes) | `block/blue_ice` |
| `salt_deposit` | bloco (minério) | crosta branca cristalina sobre rocha clara (os pontos brilhantes de Ceres) | `block/calcite` |
| `geothermal_generator` (lados) | bloco (máquina) | `geothermal_generator_side.png`: carcaça de metal escuro com grade e aletas de calor, uma fresta alaranjada; mesma família das máquinas da base lunar (`machine_casing`) | `block/blast_furnace_top` |
| `geothermal_generator` (topo) | bloco (máquina) | `geothermal_generator_top.png`: tampa com um círculo de magma laranja brilhante no centro (o fundo reaproveita o topo ou o lado) | `block/magma` |

O gerador geotérmico usa `cube_bottom_top` (como o painel solar); se a arte quiser um estado aceso, ele tem a propriedade `lit` (blockstate
`lit=true`), hoje com o mesmo modelo dos dois lados.

## Total pedido na F5

**22 texturas novas**: 8 de item, 6 do traje de radiação (4 ícones + 2 camadas vestidas) e 8 de bloco (6 minérios + 2 do gerador geotérmico).

## Arte que já estava pendente de etapas anteriores (fora desta contagem)

- **Traje térmico** (F2): `thermal_helmet`, `thermal_chestplate`, `thermal_leggings`, `thermal_boots` (4 ícones) e as 2 camadas vestidas
  (`thermal_suit`), hoje cópias do traje espacial (os ícones são PNGs copiados, `textures/item/thermal_*.png`).
- **Júpiter** (textura de faixas e Grande Mancha) e a **superfície das luas** e de Ceres (hoje só blocos vanilla): F3 e F4 do plano.
- O disco de cada corpo no céu (cor chapada, `PlanetDisc`/`PlanetMeshPalette`).

**Feito em 03/11/2026**: Júpiter tem o mapa `textures/planet/jupiter.png` (128x64, equirretangular, faixas e Grande Mancha; variante 2 do
Gemini escolhida pelo usuário), lido por `SurfaceColorMap` no `GiantTerrain` (as bandas por código ficam só de reserva). Os discos não têm
textura: a cor é a média da superfície do próprio corpo (`BodyMeshCache.meanColor`), e o corpo vira esfera com a superfície real a partir de
0,012 rad de raio (volta a disco abaixo de 80% disso). A superfície das luas e de Ceres já vinha da paleta de rochas (`docs/PALETA_ROCHAS.md`).

## O que a F5 não fez (nenhuma arte pedida)

- **Coletor de hélio-3 em órbita de Júpiter** (D12): **feito em 21/11/2026**, bloco `helium3_collector` (id novo, 1 bloco; ver a seção abaixo).

## Id novo da D12 (21/11/2026): coletor de hélio-3

| Id | Tipo | Descrição visual curta | Referência (hoje, provisória) |
|---|---|---|---|
| `helium3_collector` | bloco (máquina, sem menu) | caixa de metal com uma grade larga de captação no topo e um funil afunilando para o tanque; estado `lit` (aceso) com o lado brilhando | `block/helium3_extractor_side`, `_side_on` e `_top` (do mod) e `block/machine_casing` no fundo |

A arte do coletor é **provisória**: o modelo (`models/block/helium3_collector.json` e `helium3_collector_on.json`) aponta para as texturas do extrator de hélio-3 e para o
`machine_casing`; **nenhum PNG novo foi criado**. A arte final (skill `minecraft-entity`, com escolha do usuário) grava `textures/block/helium3_collector_side.png`,
`helium3_collector_side_on.png` e `helium3_collector_top.png` e troca o `side`/`top` dos dois modelos JSON. Isto soma **3 texturas de bloco** ao pedido da F5 (fora da
contagem de 22 acima). Números e regra em `docs/PLANO_PLANETAS_DISTANTES.md` ("F5: resultado").
