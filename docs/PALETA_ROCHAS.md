# Paleta de rochas e areias dos planetas

Decidido com o usuário em 02/11/2026: os corpos param de usar blocos da Terra (deepslate, terracota, arenito,
concreto em pó…) e passam a usar uma **família genérica de rocha e areia por cor**, reaproveitável entre corpos.
Bloco da Terra só quando fizer muito sentido (gelo de água em Europa e Ganimedes, basalto vulcânico de Io se a cor
bater).

- **Formas**: só `<cor>_rock` (rocha, dropa a si mesma) e `<cor>_sand` (areia, cai com gravidade). Escadas, lajes,
  tijolos e pedregulho ficam para depois.
- **Minérios**: cada minério ganha uma variante com o fundo da rocha onde aparece (`<cor>_rock_<minério>_ore`), feita
  sem Gemini (veio do minério sobre a textura da rocha); dropa o mesmo item.
- **Arte**: 32x32. Um padrão base de rocha e um de areia gerados no Gemini (referências: vanilla `stone`/`sand` e
  `ad_astra` moon/mars/venus stone e sand do ATM10), escolhidos pelo usuário; as cores saem por recolor com rampa.

## Cores (escolhidas pelo usuário em 02/11/2026: rocha 2 e areia 1 do Gemini, todas as cores na rampa exata "R")

| Id | Cor | Onde |
|---|---|---|
| `pale_gray` | cinza-claro (anortosito) | Lua (terras altas) |
| `ash_gray` | cinza médio | Lua (regolito), Mercúrio |
| `dark_gray` | cinza-escuro | Mercúrio, Calisto |
| `black` | preto basáltico | Lua (mares), Io (lava fria), Mercúrio |
| `umber` | marrom-escuro | Calisto, Ganimedes (terreno escuro) |
| `ochre` | ocre | Vênus |
| `rust` | vermelho-ferrugem | Marte |
| `sulfur` | amarelo-enxofre | Io |
| `vermilion` | laranja-avermelhado | Io (depósitos), Vênus (lava fria) |
| `chalk` | branco-sal | Ceres (sais), Europa (manchas claras) |
| `carbon` | cinza-carvão azulado | Ceres (regolito carbonáceo) |

Ids: `spacehorizons:<cor>_rock` e `spacehorizons:<cor>_sand` (lista em `ContentIds.PLANET_COLORS`, dados de cor do mapa e
da poeira em `PlanetStone`). Tags `spacehorizons:planet_rocks` (picareta) e `spacehorizons:planet_sands` (pá), as duas em
`rocket_terrain`. Arte de trabalho em `art/_work/rochas/` (fora do commit).

## Mapeamento por corpo (`data/spacehorizons/planet/*.json`)

Topo / enchimento de cada tipo de superfície; o subsolo é onde os veios de minério entram. O campo `color` dos tipos passou
a ser a média da textura do topo.

| Corpo | Subsolo | Regolito | Mare | Terras altas | Fundo de cratera | Vulcânico / calota |
|---|---|---|---|---|---|---|
| Lua | ash_gray_rock | ash_gray_sand / ash_gray_rock | black_sand / black_rock | pale_gray_rock | dark_gray_sand / dark_gray_rock | — |
| Mercúrio | dark_gray_rock | dark_gray_sand / dark_gray_rock | black_rock | ash_gray_rock | umber_sand / dark_gray_rock | — |
| Vênus | black_rock | ochre_sand / ochre_rock | umber_rock / black_rock | ochre_rock | vermilion_sand / ochre_rock | black_rock |
| Marte | rust_rock | mars_regolith / rust_rock | umber_sand / black_rock | rust_rock | rust_sand / rust_rock | vermilion_rock / black_rock; calota de neve e gelo (vanilla) |
| Io | black_rock | sulfur_sand / sulfur_rock | black_sand / black_rock | ochre_rock | vermilion_sand / vermilion_rock | vermilion_rock / black_rock |
| Europa | packed_ice | chalk_sand / packed_ice | umber_sand / packed_ice | packed_ice | blue_ice | blue_ice (calota) |
| Ganimedes | packed_ice | chalk_sand / packed_ice | umber_sand / umber_rock | pale_gray_rock / packed_ice | blue_ice | — |
| Calisto | dark_gray_rock | umber_sand / umber_rock | black_rock | ash_gray_sand / dark_gray_rock | chalk_sand / dark_gray_rock | — |
| Ceres | carbon_rock | carbon_sand / carbon_rock | dark_gray_sand / carbon_rock | carbon_rock | chalk_sand / carbon_rock | packed_ice (calota) |

Os sítios da história na Lua (base Selene-1 e sonda Vigia-3) usam ash_gray_rock na fundação e black_rock/dark_gray_rock
no pátio chamuscado.

Verificado: autoteste `rochas` 9/0 no preset do cubo (em cada corpo, as 2.401 colunas em volta do ponto de chegada têm topo
do mod, nenhum bloco da Terra; prints no chão e a 40 blocos de altura).

## Pendente

- Minérios com o fundo da rocha do corpo (lote 1b): hoje os minérios do mod e os vanilla de reserva ainda têm o fundo
  antigo. Hospedeiros: enxofre em black_rock (Io e Vênus), nióbio em black_rock (Vênus), tório em dark_gray_rock (Mercúrio),
  titânio em rust_rock (Marte), gelo lunar em ash_gray_rock (Lua), gelo de água em dark_gray_rock (Calisto), carbon_rock
  (Ceres) e gelo (Europa, Ganimedes), sais em carbon_rock (Ceres), amônia em gelo (Ganimedes).
