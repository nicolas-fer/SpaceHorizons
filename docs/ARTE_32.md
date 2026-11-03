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
| 3 | Máquinas com faces de cubo, blocos de aço e titânio, casco de máquina e regolito marciano | ✅ 02/11/2026 |
| 4a | Blocos com modelo do Blockbench (refinaria, compressor, peças do foguete, blocos da nave, terminal, plataforma, RTG) | ✅ 03/11/2026 |
| 4b | Tanques conectados e janela da nave | ✅ 03/11/2026 |
| — | Motores (químico, nuclear, íon, fusão, impulso, 2x2 e 3x3) | ficam como estão (decisão do usuário, 03/11/2026) |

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

## Lote 3: máquinas e blocos da base

Gerados no Gemini (3 variantes, 32x32; referências: a textura atual e uma máquina do ATM10): gerador antigravidade, bateria,
eletrolisador, gerador geotérmico, extrator de hélio-3, refinaria lunar e gerador de oxigênio (lado e topo), cabo de
energia, painel solar, bloco de aço, casco de máquina (`machine_casing`, que entra nos modelos de quase todos os blocos) e
regolito marciano. O Gemini trocou o código de cores pastel por aço cinza com a cor nos detalhes; o usuário escolheu assim.
Mantido o atual: bloco de titânio.

Versões acesas (eletrolisador, gerador de oxigênio, extrator, refinaria lunar) e o antigravidade descarregado: derivadas do
lado escolhido sem Gemini (frestas, janela ou núcleo acesos; núcleo dessaturado), escolhidas pelo usuário.

Verificado: o autoteste `rochas` monta uma fileira das máquinas e tira um print (`rochas_maquinas`); sem textura faltando.

## Lote 4a: blocos com modelo do Blockbench

Os modelos (`art/models/`, `art/naves/`) recortam a textura pela posição de cada peça no bloco, então as texturas funcionam
como faces inteiras e foram trocadas sem mexer na geometria. Gerados no Gemini (3 variantes, 32x32; prompts dos
`art/*/jobs.json` originais, mais RTG e terminal escritos agora; referências: a textura atual e um casco de máquina do
ATM10): refinaria (frente, lado, topo, coluna de cobre), faixa de alerta, compressor de oxigênio (frente, lado, topo,
cilindro), cabine do foguete (frente, lado, topo), casco do foguete, perna de pouso, paraquedas, plataforma de lançamento,
RTG, ponte, assento e eclusa da nave e terminal de dados. Mantido o atual: vidro da cabine. O teclado da ponte ficou em
branco na escolha e recebeu a variante 1 (combina com a frente e o lado escolhidos).

Refinaria acesa e compressor ligado: derivados da frente escolhida sem Gemini (fogo na boca da fornalha; brilho entre as
pás). Verificado: o autoteste `rochas` monta uma fileira desses blocos e tira um print (`rochas_modelos`).

## Lote 4b: tanques conectados e janela

`tools/gen_connected_block.py` e `tools/derive_tank_frame.py` passaram a aceitar qualquer lado múltiplo de 16 (o tamanho vem da
imagem; período `N - 2*frame`). Em 32x32 a moldura é de 4 px (`--frame 4`), a mesma proporção dos 2 px em 16x16:

```bash
python tools/derive_tank_frame.py rocket_fuel_tank hydrogen_tank xenon_tank
python tools/gen_connected_block.py --name <tanque> --texture spacehorizons:block/<tanque>_frame     --texture-end spacehorizons:block/<tanque>_frame_end --frame 4 --render-type solid --particle spacehorizons:block/<tanque>
python tools/gen_connected_block.py --name ship_window --texture spacehorizons:block/ship_window --frame 4 --render-type translucent
```

Lado e topo dos três tanques e a janela gerados no Gemini (3 variantes, 32x32; prompts dos jobs originais) e escolhidos pelo
usuário (no xenônio havia também o hidrogênio recolorido de roxo; ele ficou com a variante 2 do Gemini). A janela volta a
ser translúcida por processamento: moldura de 4 px opaca, vidro com alfa 80 e os 20% mais claros (brilhos) com 150.
Verificado: o autoteste `rochas` monta colunas 2x2x2 dos três tanques e uma parede 3x2 de janela (`rochas_tanques`): sem
moldura entre blocos vizinhos; no tanque de combustível o miolo (faixas laranja) se repete a cada 24 px dentro da coluna.
