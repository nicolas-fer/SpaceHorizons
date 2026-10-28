# Planetas distantes do sistema solar (etapa 4 dos tiers)

Escrito em 28/10/2026. Só plano: nenhum código de jogo, nenhum JSON, nenhuma arte nesta etapa. Estado de partida e
contexto em `docs/PLANO_TIERS.md` (seções 1, 6, 9 e 11), `docs/GERADOR_PLANETAS.md` (formato dos planetas) e
`docs/TIER2_IDS.md` (motores do Tier 2). Os números abaixo saem de fórmulas de Kepler com as constantes do código
(`Heliocentric`: μ do sol 4,3865e10, ano da Terra 240.000 ticks, órbita da Terra 4.000.000 blocos; `FlightConstants`:
G0 0,08, ISP 1.600 ticks = 128 b/t). Onde a fórmula é uma estimativa (Δv de captura com a órbita baixa a 5.000 de
altitude, tempo com esfera finita), está marcado. Todo número de transferência real sai do planejador em jogo e
prevalece sobre esta tabela.

## Decisões fechadas pelo usuário (28/10/2026)

- Destinos novos: **Vênus, Mercúrio, luas de Júpiter** (Júpiter não pousável; Europa, Io, Ganimedes e, talvez, Calisto
  pousáveis) e **Ceres/cinturão**.
- Viagens longas: **física real** (a mesma da seção 11 do `PLANO_TIERS.md`), **motores do Tier 2** e **`/tick rate` em
  cruzeiro**. Sem comprimir a escala além da atual e sem aceleração automática nova.

## Resumo

- A escala atual (órbitas em razão real, ano de 10 dias do jogo) **cabe para Vênus, Mercúrio e Ceres sem mudança**. Júpiter
  e suas luas **não cabem como a razão real pede**: a massa real de Júpiter (318 vezes a da Terra) daria um μ maior que o
  do sol deste mod, e o raio real de Júpiter (11,2 vezes o da Terra) deixaria as luas, em órbita comprimida, fora da esfera dele.
  Por isso Júpiter sai **com 1,5 massa da Terra e 2 raios da Terra** (decisões D1 e D2), e as luas ficam com órbitas
  comprimidas ~8× em relação aos tamanhos. A gravidade de superfície de cada lua continua real.
- **Conflito de esferas com Vênus**: a esfera da Terra (834.000) e a de Vênus (555.500) se sobrepõem, porque Vênus está a
  1.108.000 da Terra no conjunção. A solução proposta é a regra de dominância pelo **menor r/SOI**, sem mudar massa de
  Vênus (D3).
- Tempo de viagem com esfera finita (estimativa a calibrar com Marte, que deu 0,39 do Hohmann): Vênus ~32 min, Mercúrio
  ~23 min, Ceres ~1h43, Júpiter ~3h38 a 20 ticks/s. Com `/tick rate 300`: 2 min, 1,5 min, 7 min e 15 min.
- Tier por destino (com os motores do Tier 2): Mercúrio e Vênus, só ida com o foguete grande do Tier 1; ida e volta com o
  nuclear (Tier 2). Ceres cabe no Tier 1 (ida e volta, D5). Júpiter e luas, Tier 2 (nuclear no limite, fusão com folga).

---

## 1. Escala

### 1.1 Órbitas, raios, massas e esferas

Razões reais de distância ao sol (UA) sobre os 4.000.000 da Terra. Raio em razão real ao da Terra do mod (104.304,
circunferência 655.360). Massa em razão real à Terra (μ = massa × μ da Terra, 8,703e8). Gravidade de superfície em g da
Terra. Esfera de influência (Laplace, `SOI = a·(μ/μ_sol)^0,4`).

| Corpo | a (blocos) | a (UA) | Período (ticks / dias do jogo) | Raio (blocos) | Circunferência | μ (vs Terra) | g (× Terra) | SOI (blocos) | SOI / raio |
|---|---|---|---|---|---|---|---|---|---|
| Sol | — | — | — | 400.000 (`SUN_RADIUS`) | — | 4,3865e10 | — | — | — |
| Mercúrio | 1.548.000 | 0,387 | 57.780 (2,4 dias) | 39.938 | 250.944 | 0,0553 | 0,377 | 101.400 | 2,5 |
| Vênus | 2.892.000 | 0,723 | 147.543 (6,1 dias) | 99.078 | 622.528 | 0,815 | 0,903 | 555.500 | 5,6 |
| Terra | 4.000.000 | 1,000 | 240.000 (10 dias) | 104.304 | 655.360 | 1 | 1 | 833.852 | 8,0 |
| Marte | 6.096.000 | 1,524 | 451.532 (18,8 dias) | 55.510 | 348.160 | 0,107 | 0,38 | 520.268 | 9,4 |
| Ceres | 11.080.000 | 2,77 | 1.106.448 (46,1 dias) | 7.688 | 48.304 | 1,57e-4 | 0,029 | 69.500 | 9,0 |
| **Júpiter** (decisão) | 20.812.000 | 5,203 | 2.848.341 (118,7 dias) | **208.608** (2 Terras) | 1.310.720 | **1,5** (D1) | **0,375** | **≈5.105.000** | 24 |

Luas de Júpiter (órbita comprimida, raio e massa reais em razão à Terra; μ_J = 1,5 Terra):

| Lua | a (blocos) | a (raios de Júpiter) | Período orbital (dias do jogo) | Raio | Circunferência | μ (vs Terra) | μ / μ_J | g (× Terra) | SOI | SOI / raio | Pousável |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Io | 834.000 | 4,0 | 132.400 (5,5) | 29.823 | 187.376 | 0,0149 | 1,0% | 0,183 | 132.000 | 4,4 | sim |
| Europa | 1.327.000 | 6,4 | 265.900 (11,1) | 25.553 | 160.560 | 0,0080 | 0,5% | 0,134 | 163.800 | 6,4 | sim |
| Ganimedes | 2.117.000 | 10,2 | 535.600 (22,3) | 43.125 | 270.944 | 0,0248 | 1,7% | 0,145 | 410.000 | 9,5 | sim |
| Calisto | 3.723.000 | 17,9 | 1.249.000 (52,0) | 39.461 | 247.936 | 0,0180 | 1,2% | 0,126 | 634.500 | 16 | sim (talvez) |

Os períodos das luas são para μ_J = 1,5 Terra (escalam com a raiz de 1,08/1,5 se D1 mudar). A massa de cada lua está em
razão real à Terra, então a gravidade de superfície é a real; isso pesa 1 a 2% da massa de Júpiter, contra ~0,005% na
vida real (é a consequência da D1).

### 1.2 Verificação de que as esferas não se tocam e contêm os corpos

| Verificação | Conta | Resultado |
|---|---|---|
| Esfera de cada corpo contém o próprio raio com folga | menor SOI/raio: Mercúrio 2,5; Io 4,4 | ok, mas as esferas de Mercúrio e de Io ficam justas: a zona de espaço (4,8% do raio, como Marte) cabe |
| Esfera da Terra contém a Lua | 600.000 + 96.270 × 1,05 = 701.000 ≤ 834.000 | ok (como hoje) |
| Esfera de Marte não toca a da Terra | distância mínima 2.096.000 vs soma 1.353.600 | ok |
| **Esfera de Vênus não toca a da Terra** | distância mínima 1.108.000 (conjunção) vs soma 1.389.400 | **falha: 281.000 de sobreposição** (D3) |
| Esfera de Júpiter contém as luas | Calisto: 3.723.000 + 634.500 = 4.357.500 ≤ 5.105.000 | ok com folga (com histerese de 5%: 4.850.000 de entrada) |
| Esferas das luas não se tocam | Io 834k+132k vs Europa 1.327k−164k: folga 360k; Europa 1.327k+164k vs Ganimedes 2.117k−410k: folga 216k; Ganimedes 2.117k+410k vs Calisto 3.723k−635k: folga 561k | ok |
| Esfera de cada lua fica longe da superfície de Júpiter | Io: 834.000 − 132.000 = 702.000 vs raio de Júpiter 208.608 | ok |
| Júpiter e Terra não se tocam | distância mínima 16.800.000 | ok |
| Luas inteiras dentro da esfera de Júpiter (raio de Júpiter de 2 Terras, não 11,2) | com 11,2 Terras, a esfera teria ~1,3 milhão e a Calisto ficaria fora | motivo da D2 |

### 1.3 Por que a massa de Júpiter não é a real

Com a razão real (318 Terras) e o μ_sol do mod, Júpiter teria μ = 2,77e11, **6,3 vezes o μ do sol**: impossível. O mod
comprime o sol: a Terra tem μ/μ_sol = 0,0198 (real: 3,0e-6), porque o ano de 10 dias obriga o sol a ser "leve" em relação
aos planetas. Qualquer planeta com a razão real de massa à Terra quebra a órbita. Por isso a massa de cada planeta sai
de **g e raio reais** (a razão real de massa à Terra, que é o que dá gravidade real), e só Júpiter sai da regra, por
esfera (D1). Vênus não quebra a órbita, mas o efeito de esfera sobre a da Terra quebra (D3).

### 1.4 Tempo de jogo

Dias do jogo = 24.000 ticks. Um ano da Terra = 10 dias. Júpiter: 118,7 dias por volta (11,9 anos da Terra).

---

## 2. Δv e tempo de cada viagem

### 2.1 Referências do Tier 1 e do Tier 2 (do código e de `docs/PLANO_TIERS.md`, seção 9)

| Foguete | Isp (ticks) | ve (b/t) | Δv cheio do painel | O que cabe |
|---|---|---|---|---|
| Tier 1, o da missão M (`MarsSimTest`) | 1.600 | 128 | 292,6 | Marte ida e volta com folga (166,8 para ir a Marte e pousar) |
| Tier 1, maior químico (2x2x2 + tanque 2x2x8) | 1.700 | 136 | 346 | ida para qualquer destino desta etapa; ida e volta no limite |
| Tier 2, nuclear 2x2x2 + hidrogênio 2x2x8 (8 barras) | 3.400 | 272 | 425 | ida e volta de Vênus, Mercúrio e luas |
| Tier 2, fusão 3x3x3 (27.000 mB de He-3) | 11.000 | 880 | 708 | folga para ida e volta de qualquer destino |

Isp do nuclear e da fusão: `EngineType` (2x2x2 do nuclear: 3.400; da fusão: 11.000 ticks). O nuclear 2x2x2 tem a vida de 8
barras (256.000 mB de hidrogênio).

### 2.2 Δv por etapa (b/t, de Kepler; "raw" = sem desconto de apoastro)

Saída da Terra: órbita baixa de 5.000 de altitude (v circular 89,2), Δv até a órbita de transferência
`√(v∞² + v_esc²) − v_c`, com v_esc = 126,2. O desconto de apoastro (~8 b/t, medido em Marte: 37,4 raw contra 29,6
medido) é aplicado nas injeções.

| Destino | Δv heliocêntrico de saída (v∞) | Δv de injeção (raw → com desconto) | Δv de captura (órbita a 5.000 de altitude) | Δv de pouso (vácuo) | Total ida (Terra → superfície) | Total ida e volta |
|---|---|---|---|---|---|---|
| Marte (de referência) | 10,4 | 37,4 → 29,6 (medido) | 22,7 (com freio) + 5,3 | 0,7 (medido) | 166,8 (medido) | — |
| **Mercúrio** | 26,5 | 39,7 → **~32** | 24,6 | ~40 (sem ar) | **~176** | ~236–276 |
| **Vênus** | 8,8 | 37,3 → **~29** | 34,6 | ~15 (aerofreio e paraquedas, D4) | **~160** | ~287–327 |
| **Ceres** | 22,2 | 38,9 → **~31** | 14,4 | ~5 | **~129** | ~147–189 |
| **Júpiter** (órbita) | 30,9 | 40,7 → **~33** | 34,1 (com μ_J = 1,5 Terra) | — | **~148** (até a órbita) | — |
| **Europa** (pouso) | — | Júpiter → órbita de Europa: 24,4 + 11,0 (captura) | — | ~15 | **~198** | — |
| **Io** (pouso) | — | 20,5 + 11,5 | — | ~15 | **~195** | — |
| **Ganimedes** (pouso) | — | 27,2 + 12,0 | — | ~15 | **~202** | — |
| **Calisto** (pouso) | — | 29,2 + 10,6 | — | ~15 | **~203** | — |

Volta (estimativa): subida ao espaço da superfície (Vênus ~92, Mercúrio ~35, Ceres ~4, luas de 15 a 20) + reinjeção para a
Terra (Vênus 35, Mercúrio 25, Ceres 14, Júpiter 34) + captura na Terra (0 com aerofreio, até 41 sem). Para a volta de Júpiter
e das luas, a viagem Júpiter → Terra soma ~94 a 135 b/t, contando a captura.

Leitura do quadro: ida a Mercúrio, Vênus e Ceres cabe no maior químico do Tier 1; ida e volta de Vênus e Mercúrio cabem no
Tier 1 só no limite e sem folga de massa; Júpiter e as luas exigem o nuclear (ida e volta ~300 a 340 b/t, no limite com o
químico grande, folga com o nuclear de 425) ou a fusão (708). A separação de estágios (`PLANO_SOBREVIVENCIA.md`, etapa 6)
não é pré-requisito para nenhum destino, mas daria folga para as viagens de Júpiter.

### 2.3 Tempo de transferência (ticks, a 20 ticks/s e a `/tick rate 300`)

Hohmann clássico = `π·√(a_t³/μ_sol)`. Calibração: para Marte dá 170.126 (a 20 ticks/s, 2 h 22 min) e o autoteste real
levou 66.888 ticks da injeção à esfera de Marte, ou 0,39 do Hohmann. Para os outros destinos a estimativa usa 0,4 do
Hohmann (a calibrar na F1).

| Destino | Hohmann (ticks) | Estimativa com esfera finita (ticks) | a 20 ticks/s | com `/tick rate 300` |
|---|---|---|---|---|
| Mercúrio | 69.303 | ~27.700 | 23 min | 1,5 min |
| Vênus | 95.954 | ~38.400 | 32 min | 2,1 min |
| Ceres | 310.562 | ~124.200 | 1 h 44 min | 6,9 min |
| Júpiter | 655.449 | ~262.200 | 3 h 38 min | 14,6 min |
| (Marte, medido) | 170.126 | 66.888 | 56 min | 3,7 min |

Captura, pouso, espera e correções somam poucos minutos a mais. Espera pela janela (abaixo) é o custo real.

### 2.4 Janelas (período sinódico) e fases

Sinódico = `1/|1/T_Terra − 1/T_planeta|`. A janela é o ponto em que o planeta está na fase ideal em relação à Terra
(`π − n·t_Hohmann` para planetas externos, com n o movimento médio do alvo).

| Destino | Sinódico (ticks / dias do jogo) | Espera média (meio sinódico) a 20 ticks/s | Fase ideal (estimativa Hohmann) |
|---|---|---|---|
| Mercúrio | 76.101 (3,2 dias) | 32 min | 108° à frente da Terra |
| Vênus | 382.992 (16 dias) | 2 h 40 min | 54° atrás da Terra |
| Marte (de referência) | 512.299 (21,3 dias) | 3 h 33 min | 34° a 66° à frente (planejador) |
| Ceres | 306.478 (12,8 dias) | 2 h 08 min | 79° à frente |
| Júpiter | 262.083 (10,9 dias) | 1 h 49 min | 97° à frente |

A janela dura uma fração do sinódico: Marte, ~10% (52.000 de 512.300, medido). Para os outros, a largura é calculada pelo
planejador genérico (F1) e não deve ser suposta. O relógio 0 ajusta a fase inicial de cada corpo (`MARS_PHASE0` hoje) para
que a primeira janela abra entre 5.000 e 15.000 ticks de um mundo novo, como em Marte. O cálculo sai de
`Heliocentric`, sem mudar o relógio.

Em síntese: **a espera costuma ser maior que a viagem**. Com `/tick rate 300`, a viagem a Júpiter leva ~15 min e a espera
média ~7 min; a sessão inteira é dominada pela espera, que o `/tick rate` acelera na mesma proporção.

---

## 3. O que cada corpo é

Os números de superfície são os parâmetros principais do JSON (`docs/GERADOR_PLANETAS.md`). Os ids de bloco entram com
reserva (`SurfacePalette.resolve`), então a arte nova pode chegar depois sem mudar o JSON. "Arte nova" marca o que precisa
de textura pela skill `minecraft-entity`, que **não** é feita nesta etapa de plano.

### 3.1 Mercúrio (`mercury.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 250.944 | razão real 0,383 da Terra do mod |
| `gravity` | 0,377 | real |
| `style` | `parametric` | relevo de crateras |
| `day_length_ticks` | 115.600 (dia solar = 2 anos de Mercúrio) | 176 dias terrestres; a noite dura ~58.000 ticks (48 min a 20 tps) |
| Relevo | amplitude ~40; planícies lisas (`mare` escuro); crateras em 4 escalas densas, bordas altas; sem cordilheiras, sem vulcão | Mercúrio é o mais craterizado do sistema |
| `surface.types` | `regolith` (cinza-escuro), `mare` (basalto escuro), `highland` (cinza claro), `crater_floor` (cinza); `polar_ice` só nas crateras sombreadas (gelo, ideia) | blocos com reserva |
| `atmosphere` | `{"present": false}` | sem ar |
| Minério | veio de tório/urânio (`mercury_thorium_ore`), reserva `minecraft:deepslate_iron_ore`/`minecraft:iron_ore` | fonte de barra nuclear (ver 3.8) |

Perigos: calor de dia (~430 °C) e frio à noite (~−180 °C); sem ar (vácuo do traje atual). Traje: isolamento térmico.

### 3.2 Vênus (`venus.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 622.528 | razão real 0,950 |
| `gravity` | 0,903 | real |
| `day_length_ticks` | 76.740 (dia solar, retrógrado) | 116,75 dias terrestres; o sentido retrógrado é decisão de céu (ver 4.5) |
| Relevo | amplitude ~60; **planície basáltica** (`mare`) ampla, **tesserae** (terra alta fraturada, `highland`) com cordilheiras, vulcões em escudo densos (`volcanic`), crateras poucas e rasas | Vênus tem poucas crateras (superfície jovem) e muita lava |
| `surface.types` | `mare` (basalto `minecraft:basalt`, reserva `blackstone`), `highland` (tesserae, `minecraft:terracotta` amarelado, reserva), `volcanic` (lava escura), `regolith` (crosta de enxofre, `minecraft:yellow_terracotta`) | cores amarelas e ocre |
| `atmosphere` | presente, `surface_density` **4** (D4), `breathable: false`, `optical_depth` 2,0, `sky_color` `#d9c27a`, `fog_color` `#e8d49a`, nuvens `true` (véu espesso) | ver 3.2.1 |

**3.2.1 Atmosfera densa, calor e pouso.** A pressão real (92 bar) e a temperatura (464 °C) não cabem em uma escala de
arrasto: a velocidade terminal do paraquedas é `0,5·√(gfrac/ρ)` (Marte: 0,8 b/t com ρ 0,15). Com ρ real (~65), o
paraquedas daria 0,06 b/t (a queda levaria ~27 minutos da altitude de 2.000). Com ρ 4 (D4): 0,25 b/t, uma queda lenta
de ~8.000 ticks dos 2.000 de altitude, jogável. O calor de reentrada (`HEAT_REFERENCE_SPEED`) sobe com a densidade, e a
superfície de 464 °C não tem mecânica hoje: é um **estado de temperatura novo** (ver 3.9). O pouso exige motor (o foguete
freia até ~6 b/t no ar, o paraquedas faz o resto, como em Marte), e a captura é sem aerofreio na F2 (aerofreio fica para
depois).

### 3.3 Io (`io.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 187.376 | razão real 0,286 |
| `gravity` | 0,183 | real |
| `day_length_ticks` | 132.400 (síncrono, D7) | o período orbital do mod (5,5 dias) |
| Relevo | amplitude ~80; **vulcanismo**: muitos vulcões (`probability` alta, `height` ~110 com caldeira), planícies `mare` com `volcanic` em volta das calderas; montanhas curtas (`mountains`) | Io é o corpo mais vulcânico do sistema |
| `surface.types` | `volcanic` (`minecraft:magma_block` no topo das calderas, reserva `red_terracotta`), `mare` (basalto), `highland` (enxofre amarelo, `minecraft:yellow_terracotta`) | enxofre amarelo |
| `atmosphere` | `{"present": false}` (SO₂ rarefeito tratado como vácuo) | o traje trata como vácuo |
| `ores` | veio de enxofre (`sulfur`, novo), reserva `minecraft:gold_ore` | ver 3.8 |

Perigos: lava e calor de caldeira, gases de SO₂ (tratados como vácuo na F3, D9), e a radiação do cinturão de Júpiter
(ver 3.9).

### 3.4 Europa (`europa.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 160.560 | razão real 0,245 |
| `gravity` | 0,134 | real |
| `day_length_ticks` | 265.900 (síncrono, D7) | |
| Relevo | amplitude ~30 (quase plana, baixo relevo); fissuras (`lineae`): sulcos longos feitos como `craters` estreitas e alinhadas (aproximação), `polar_ice` em grandes áreas | Europa é lisa e gelada |
| `surface.types` | `polar_ice` (`minecraft:packed_ice`, topo `minecraft:ice`), `highland` (gelo sujo, reserva `minecraft:snow_block`), `crater_floor` (gelo azul `minecraft:blue_ice` nas fissuras) | |
| `atmosphere` | `{"present": false}` | O₂ de 10⁻¹² bar, tratado como vácuo |
| Oceano | sem oceano na F3 (D8); o oceano sob o gelo é a parte mais valiosa de Europa e fica como ideia | |

Perigos: radiação forte de Júpiter (ver 3.9); frio (~−160 °C), e a superfície lisa de gelo tem atrito baixo. Recurso: gelo
(hidrogênio e oxigênio para combustível).

### 3.5 Ganimedes (`ganymede.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 270.944 | razão real 0,413 |
| `gravity` | 0,145 | real |
| `day_length_ticks` | 535.600 (síncrono, D7) | |
| Relevo | amplitude ~70; **sulcos** (terreno de gelo partido) e crateras de todos os tamanhos; planícies escuras (`mare` de gelo sujo) e claras (`highland`) | mistura de terreno antigo e novo |
| `surface.types` | `highland` (gelo claro, `minecraft:snow_block`), `mare` (gelo escuro, `minecraft:dirt`/`minecraft:gray_concrete` reserva), `crater_floor` (gelo `minecraft:blue_ice`) | |
| `atmosphere` | `{"present": false}` | |

Perigos: radiação menor que Europa, frio (~−160 °C). Recurso: gelo e amônia (ideia, ver 3.8).

### 3.6 Calisto (`callisto.json`) (talvez pousável, D10)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 247.936 | razão real 0,378 |
| `gravity` | 0,126 | real |
| `day_length_ticks` | 1.249.000 (síncrono, D7; 52 dias) | o dia mais longo entre os corpos pousáveis |
| Relevo | amplitude ~60; **crateras antigas** (as mais densas do sistema, tipo lunar), `highland` escuro, pouco relevo | Calisto é a mais craterizada das luas |
| `surface.types` | `regolith` (gelo sujo, `minecraft:blackstone` com reserva), `crater_floor` (`minecraft:dark_prismarine`), `highland` (gelo claro) | cores escuras |
| `atmosphere` | `{"present": false}` | |

Perigos: frio (~−190 °C), radiação baixa (Calisto é a mais longe de Júpiter). É o destino de uma base de reabastecimento
(gelo para hidrogênio), se D10 aprovar.

### 3.7 Ceres (`ceres.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 48.304 | razão real 0,074 |
| `gravity` | 0,029 | real: um pulo de dezenas de blocos (decidir o limite de salto e de queda no servidor, ver 4.6) |
| `day_length_ticks` | 9.070 | 9,07 horas reais |
| Relevo | amplitude ~20; crateras de impacto em escala pequena e média; **pontos brilhantes** (sal de sódio, como Occator) em 2 a 3 crateras grandes | |
| `surface.types` | `regolith` (argila clara, `minecraft:clay`/`minecraft:calcite`), `crater_floor` (sal branco, `minecraft:white_concrete` como pontos brilhantes), `polar_ice` (gelo em crateras sombreadas, reserva `minecraft:packed_ice`) | |
| `atmosphere` | `{"present": false}` | |

Perigos: frio (~−100 °C), gravidade quase zero: o traje sem propulsor faz o jogador flutuar (ver 3.9). Recurso: gelo de
água (hidrogênio), sais de sódio e amônia (ideias de F5).

### 3.8 Recursos e materiais novos (ligação ao Tier 2 e 3)

Cada destino precisa de uma razão para ir (`PLANO_TIERS.md`, seção 2: "um tier não deixa o anterior obsoleto").

| Destino | Material novo | Usado em | Ligação |
|---|---|---|---|
| Vênus | **enxofre** (crosta, vulcões) e **nióbio** (minério do tesserae, `niobium_ore`) | bobina supercondutora (fusão) usa nióbio em vez de cobre; o enxofre faz a placa de isolamento térmico | o Tier 2 pede **bobina** da fusão |
| Mercúrio | **tório/urânio** (minério, `mercury_thorium_ore`) | barra de combustível nuclear mais barata (a barra de hoje usa pó de pedra luminosa, então o minério de Mercúrio a substitui) | o nuclear do Tier 2 fica mais barato, com minério de Mercúrio |
| Io | **enxofre** (veio) e **calor geotérmico** (novo bloco de geração) | gerador geotérmico (alternativa ao RTG); o enxofre entra no isolamento | o motor iônico precisa de energia (RTG hoje) |
| Europa | **gelo** (água) e **hidrogênio** pelo eletrolisador | hidrogênio de combustível nuclear sem galão de Marte | depósito de hidrogênio para o nuclear |
| Ganimedes | **gelo** e **amônia** (nova, ideia) | amônia como refrigerante do traje (ideia, F5) | depósito de combustível |
| Calisto | gelo (base de reabastecimento) | hidrogênio e oxigênio | ponto de volta |
| Ceres | **gelo de água**, **sais de sódio** | hidrogênio no cinturão; sal como fundente (ideia) | depósito de combustível para o cinturão |
| Júpiter (órbita) | **hélio-3 da atmosfera** (coletor voando em órbita, sem pousar; novo bloco) | combustível da fusão sem a Lua | opcional, F5 (D12) |

Regra de sustentação: a fusão (708 b/t) e o nuclear (425) precisam de hélio-3 e de hidrogênio. O hidrogênio de Europa e
Ceres dá o combustível para voltar, então quem vai ao sistema externo não carrega tudo na ida.

### 3.9 Perigos e o que o traje precisa

O traje de hoje trata oxigênio e vácuo (`PLANO_SOBREVIVENCIA.md`, etapa 2), com dano e frio no vácuo. O que falta:

| Corpo | Calor / frio | Radiação | Ar | O que o traje precisa |
|---|---|---|---|---|
| Mercúrio | −180 a +430 °C | não | vácuo | isolamento térmico com faixa de temperatura |
| Vênus | +464 °C, 92 bar (no mod: ρ 4) | não | não respirável | refrigeração (energia) e sem ar: traje de calor e abrigo selado |
| Io | calor de caldeira (local), −150 °C fora | **alta** (cinturão) | vácuo (SO₂) | blindagem de radiação e isolamento |
| Europa | −160 °C | **alta** | vácuo | blindagem e isolamento |
| Ganimedes | −160 °C | média | vácuo | isolamento |
| Calisto | −190 °C | baixa | vácuo | isolamento |
| Ceres | −100 °C | nenhuma | vácuo | isolamento; gravidade quase zero: propulsor do traje (ou cordas) |
| Júpiter | não pousável | **muito alta** | — | blindagem (a nave do Tier 3 e o foguete); o dano na órbita é decisão (D11) |

Consequência de design: dois atributos novos no traje, **temperatura** e **radiação**, cada um com faixa e isolamento
(peças de Tier 2 de arte nova). O sol a 5,2 UA dá 3,7% da luz da Terra: **painel solar não serve em Júpiter nem nas luas**
(as luas recebem essa mesma luz), e a energia é RTG ou geotérmica. Em Ceres (2,77 UA) o painel rende ~13%, e em Vênus (0,72
UA) ~190%.

---

## 4. Técnica

### 4.1 Esferas encadeadas em três níveis (sol → Júpiter → lua)

- Hoje: `SoiTracker` com sol ⊃ Terra ⊃ Lua e sol ⊃ Marte (entrada a 95%, saída a 105%, troca exata). A árvore é
  **fixa** (quatro corpos, duas profundidades) e a lista é `SolarSystem.BODIES = List.of(EARTH, MOON, MARS)`.
- Proposta: a árvore vira **dados** (`Orbit`: pai, a, T, fase0, inclinação, μ) lidos dos JSON de planeta. Júpiter é pai das
  quatro luas, e as luas são irmãs de Júpiter na mesma árvore. A profundidade é 3 (sol → Júpiter → lua).
- **Regra de dominância** (D3): o corpo dominante é o de **menor r/SOI** entre os que contêm a nave (não o primeiro
  encontrado). Com ela, a sobreposição Terra-Vênus não é erro: a nave dentro das duas esferas fica com o corpo de menor
  razão. A histerese continua a 95% e 105% do próprio SOI, medida na mesma razão.
- Troca de esfera: como hoje, exata (posição e velocidade absolutas se conservam). Entre Júpiter e uma lua, os vetores
  mudam só de origem (translação, sem giro: os eixos de Júpiter são os de H, sem rotação; o giro `Ry(θ_T)` é só da Terra).

### 4.2 Referenciais

| Referencial | Origem | Eixos | Quem usa |
|---|---|---|---|
| H (heliocêntrico) | sol | fixos | planetas, Júpiter, Ceres |
| I (Terra-Lua) | Terra | sol fixo em −X | Terra, Lua (inalterado) |
| J (Júpiter) | Júpiter | paralelos a H (sem giro) | luas de Júpiter |
| Moon-local | corpo | do corpo (giro próprio) | física de superfície de cada corpo |

Só I gira com a Terra (`Ry(θ_T)`). H e J não giram: a troca entre eles é translação, o que simplifica.

### 4.3 Planejador genérico no lugar de `MarsPlanner`

- Hoje: `MarsPlanner` faz a previsão para Marte com esferas e Kepler (saída, varredura heliocêntrica, hipérbole de chegada,
  correção de meio de curso, injeção por bissecção).
- Proposta: `Planner` com **par de corpos** como entrada (origem, destino) e a mesma sequência. Ele serve para: Terra →
  planeta; planeta → Terra (volta); Júpiter → lua; lua → Júpiter. Cada par tem um Δv de captura e um de injeção (raw e
  com apoastro, como hoje), e a janela sai do sinódico do par, com o mesmo método de fase.
- O `MarsPlanner` vira o caso `Planner(TERRA, MARTE)`; o autoteste `marsorbit` e o `marstrip` servem de regressão.
- O painel (caixa de planejador) mostra o destino escolhido, o Δv de cada fase e a próxima janela.

### 4.4 Zonas e dimensões

- **Zona de espaço por corpo**: 4,8% do raio, como Marte (2.656 para 55.510 de raio). Mercúrio: ~1.910; Vênus: ~4.750;
  Ceres: ~370; Io: ~1.425; Júpiter: sem zona de pouso (ver D6).
- **Dimensões novas** (`dimension_type`, mesmo id do planeta): `venus`, `mercury`, `io`, `europa`, `ganymede`, `callisto`,
  `ceres` (7). Júpiter sem dimensão (D6). Cada uma com a regra de `GERADOR_PLANETAS.md` (world preset, biomas, `Planets`).
- **Mundos antigos não ganham dimensões novas** (`GERADOR_PLANETAS.md`): as dimensões novas aparecem só em mundos novos.
  Isso vale também para o céu (que precisa do corpo na física). Anotar na documentação do jogador.

### 4.5 Céu com mais corpos

- Hoje: o céu desenha Sol, Terra, Lua e Marte (`SolarSystem.skyBodyOf` e `DETACHED` para planetas sem órbita).
- Proposta: o céu desenha **o corpo pai da esfera atual, os irmãos e o sol**, em um orçamento de quadros. Ex.: do Europa,
  Júpiter tem ~29° de diâmetro, Io ~5°, o sol ~0,1°. Do Vênus, a Terra tem o tamanho de um ponto a 1,1 milhão.
- **Sentido do dia de Vênus** (retrógrado): decisão de céu (D13): sol nasce a oeste; recomendação: sim (fiel), com
  custo de uma rotação negativa no `SkyBody`.
- Distant Horizons: o planeta inteiro para Júpiter tem circunferência de 1,31 milhão e não tem superfície de chunk; a malha
  orbital já cuida de planetas sem chunk (como Marte), e Júpiter sai só pela malha. Não há LOD de chunk para ele.

### 4.6 Precisão, física e gravidade

- **Posição em double**: a 20,8 milhões (Júpiter) um `float` tem passo de 2 blocos. Isso serve para o céu (erro angular
  de 10⁻⁷ rad), mas não para a posição da nave dentro da esfera de uma lua, que é de centenas de milhares de blocos com
  erro de 0,02 bloco. Regra: **estado em double no servidor e no estado de voo; `float` só para o que vai à GPU, relativo à
  câmera**. O `ShipView` (posição em I, convertida por `RocketEntity.setVirtualSpacePosition`) já é double até a
  conversão; a posição de E (float) passa a ser só para o céu.
- **Limite do mundo**: o vanilla vai até ±29.999.984 de coordenada. Júpiter a 20,8 milhões está dentro desse limite.
  Confirmar que nenhum corpo fica além dele.
- **Gravidade de Ceres** (0,029 g): o salto do jogador e a queda do voo precisam de teto (com a gravidade real, um pulo
  leva minutos). Decisão de atributo `GRAVITY` por corpo, com salto de 1 a 2 blocos de altura? (D14: recomendação de
  manter a gravidade real e medir o salto antes).
- **Dano de queda**: o `gravity` do JSON já escala o dano de queda; em Ceres, a queda vale quase nada (confirmar).
- **Relógio e fase**: o relógio é o `SpaceClock` (ticks), e cada corpo tem fase inicial (`*_PHASE0`) com a primeira janela
  entre 5.000 e 15.000. Períodos de Júpiter e das luas somam o 2,8 milhões do ano de Júpiter; o relógio é `long`/`double`
  e não estoura.
- **`/tick rate` em cruzeiro**: 300 ticks/s, cada tick do voo precisa caber em ~3 ms (sem chunk e sem render). O cliente
  acompanha o relógio (como hoje). Medir o custo por tick do voo a 300 ticks/s na F1.

### 4.7 Riscos técnicos

| Risco | Efeito | Mitigação |
|---|---|---|
| Overlap Terra-Vênus no `SoiTracker` | troca de esfera oscila entre dois corpos | dominância por r/SOI (D3) + autoteste `overlap` na F1 |
| Júpiter fora da escala real (D1, D2) | a física de Júpiter não bate com os livros | documentar no README e no painel; é o trade-off aprovado |
| Precisão do float no céu e no voo | a nave treme a 20 milhões | double no estado, float só relativo à câmera |
| Custo de tick a 300 ticks/s | servidor atrasa e o cruzeiro vira lento | medir na F1; se estourar, o `/tick rate` vai até 150 em cruzeiro |
| Dimensões novas nos mundos antigos | ninguém tem Vênus no mundo de hoje | mundos novos, como a Lua e Marte |
| Eclipses de Júpiter nas luas | sombra de Júpiter sobre Io e Europa (sem mecânica hoje) | fora desta etapa (D15), registrar |
| Arte nova (blocos de 7 corpos, materiais, traje com 2 atributos novos) | o plano pede muita arte | a skill `minecraft-entity` com provisório (F5) |
| Europa com oceano escondido | a parte mais interessante do corpo fica de fora | D8 |
| Traje de temperatura e radiação | muda o traje de Tier 2 e Tier 1 | atributos novos com o padrão atual como valor zero |

---

## 5. Ordem de entrega

Cada fase é pequena e tem critério de aceite e autoteste (estilo `marstrip`/`marsorbit`: nome do trecho, verificações e
resultado em `run-test/`).

| Fase | Entrega | Critério de aceite | Autoteste |
|---|---|---|---|
| **F1** | Vênus e Mercúrio no céu e na física (sem pouso): JSON de planeta (sem superfície final), `Orbit` na árvore, dominância por r/SOI, `Planner` genérico (com Marte como caso de regressão), janela e fase inicial, céu com Vênus e Mercúrio | ida Terra → esfera de Vênus e captura em órbita; Δv de injeção e captura dentro de ±3 b/t da estimativa da seção 2.2; tempo de ida dentro de ±25% de 38.400 ticks; 0 mudanças de quadro na órbita (como `marsorbit`); a nave atravessa a sobreposição com Terra sem trocar de corpo fora da regra; `/tick rate 300` sem atraso de tick acima de 3 ms | `venustrip`, `mercurytrip`, `overlap` (novo, 3 trechos) |
| **F2** | Pouso em Vênus e Mercúrio: dimensões `venus` e `mercury`, world preset, biomas, zona de espaço, pouso com paraquedas em Vênus, pouso a motor em Mercúrio | pouso vertical < 1,0 b/t em Vênus (com paraquedas) e Mercúrio; traje de temperatura em Mercúrio (sem dano em 20 min de dia, com o traje) | `venusland`, `mercuryland` |
| **F3** | Júpiter e as luas: árvore de três níveis, `Planner` para lua, dimensões de Io, Europa e Ganimedes (e Calisto se D10), zonas, pouso | Júpiter em órbita (sem pouso) com o Tier 2 (nuclear ou fusão), pouso em Io, Europa e Ganimedes; esfera da lua contida em Júpiter; cruzeiro Júpiter → lua a 300 ticks/s | `jupitertrip`, `moonsland` |
| **F4** | Ceres: JSON, dimensão, pouso de gravidade mínima, sais e gelo | pouso em Ceres com velocidade < 1 b/t; salto e queda com teto (D14) | `ceres` |
| **F5** | Conteúdo e recursos: materiais da seção 3.8 (enxofre, nióbio, tório, gelo, sais, amônia), geradores geotérmico e de radiação, traje de temperatura e radiação (arte nova pela skill), receitas, conquistas, hélio-3 da órbita de Júpiter (D12), trecho da história ligado ao sistema externo | receitas e itens em `TIER2_IDS.md` (contrato de ids para a arte); conquistas de primeiro pouso; regressão `ship*`, `tier2`, `mars`, `marsorbit` sem falhas | `planetcontent` (novo) |

**Ordem por dependência**: F1 antes de tudo (é a árvore de corpos). F2 e F3 podem andar em paralelo depois da F1
(Júpiter depende da árvore de três níveis, que é da F1). F4 depois de F3 (usa o mesmo caminho de lua). F5 em paralelo
com F2 a F4, mas o traje de temperatura precisa estar pronto antes de F2 ser verificada em jogo.

**Tempo estimado de sessão**: cada autoteste de viagem a 300 ticks/s leva 1 a 5 minutos. A regressão ganha 3 a 4 trechos
novos e fica perto de 30 minutos (a regressão de hoje é de 24).

---

## 6. Decisões em aberto (para o usuário)

| # | Decisão | Opções | Recomendação |
|---|---|---|---|
| **D1** | Massa de Júpiter | (a) 1,5 Terras, gravidade 0,375 g; (b) 3 Terras, 0,75 g, esfera de 6,7 milhões; (c) 10 Terras, 2,5 g, esfera de 10,9 milhões | **(a)**: menor esfera que contém as luas; gravidade de Júpiter só aparece no painel (não pousável) |
| **D2** | Raio de Júpiter | (a) 2 Terras (208.608); (b) real, 11,2 Terras (1,17 milhão), que não cabe na esfera | **(a)**: a Calisto ficaria fora da esfera com (b) |
| **D3** | Vênus e a esfera da Terra se sobrepõem | (a) regra de dominância por r/SOI, Vênus com massa real; (b) reduzir a massa de Vênus a ~0,24 Terra (quebra a gravidade real de 0,9 g) | **(a)** |
| **D4** | Densidade do ar de Vênus (`surface_density`) | (a) 4 (paraquedas 0,25 b/t); (b) 65 (real, paraquedas a 0,06 b/t, ~27 min de queda); (c) 1 (Terra) | **(a)**: a queda fica jogável e a atmosfera ainda é densa no visual |
| **D5** | Ceres: Tier 1 ou Tier 2 | (a) Tier 2 (como os destinos distantes); (b) Tier 1 (ida e volta cabem em 292,6 b/t, ~147 a 189) | **(a)**, para seguir a regra de que destinos distantes abrem o Tier 2 |
| **D6** | Júpiter tem dimensão? | (a) só no céu e na física, com zona de espaço (sem pouso); (b) dimensão de nuvens sem chão | **(a)** |
| **D7** | Dia das luas (síncrono ou real) | (a) síncrono com o período orbital do mod (5,5 a 52 dias de jogo); (b) dias reais de cada lua (1,8 a 16,7 dias de jogo, sem sincronia) | **(a)**: é o que a física pede; dias reais dão 1,8 dia de jogo a Io, que não cabe no mod |
| **D8** | Oceano sob o gelo de Europa | (a) fora desta etapa; (b) bloco de água subterrânea com mecânica nova | **(a)** |
| **D9** | Gases tóxicos (SO₂ de Io, CO₂ de Vênus) | (a) só visual e vácuo; (b) dano de gás no traje | **(a)** até a F5; o traje de temperatura já cobre Vênus |
| **D10** | Calisto pousável | (a) sim, com base de reabastecimento na F5; (b) não, só órbita | **(a)**: é a lua mais craterizada e fica longe de Júpiter, então a radiação é baixa |
| **D11** | Dano de radiação | (a) sem dano na F3, só barra no HUD; (b) dano real e blindagem | **(b)** a partir da F5 (é a razão de ir a Europa e Io, mas precisa de traje antes) |
| **D12** | Hélio-3 da atmosfera de Júpiter | (a) coletor em órbita na F5; (b) só He-3 da Lua | **(a)** como item opcional na F5 |
| **D13** | Vênus com dia retrógrado | (a) sim; (b) prógrado | **(a)** |
| **D14** | Gravidade de Ceres (salto e queda) | (a) gravidade real e salto com teto; (b) gravidade de 0,1 g (mais jogável) | **(a)**, medir o salto na F4 antes de mudar |
| **D15** | Eclipses de Júpiter nas luas | (a) fora desta etapa; (b) sombra com efeito de luz | **(a)** |

---

## 7. Verificação deste plano

- Nenhuma mudança de código, JSON ou arte nesta etapa. Os números são de fórmula com as constantes do código; o planejador
  e os autotestes da F1 medem o que aqui é estimativa (fator 0,4 do Hohmann, desconto de apoastro, janelas, Δv de pouso).
- Antes da F1: rodar o planejador de Marte com a nova árvore e checar que `marstrip` e `marsorbit` continuam verdes.
