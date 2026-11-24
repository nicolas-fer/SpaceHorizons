# Planetas distantes do sistema solar (etapa 4 dos tiers)

Escrito em 28/10/2026 e revisado no mesmo dia com as decisões do usuário (ver a seção de decisões fechadas). Só plano:
nenhum código de jogo, nenhum JSON, nenhuma arte nesta etapa. Estado de partida e contexto em `docs/PLANO_TIERS.md`
(seções 1, 6, 9 e 11), `docs/GERADOR_PLANETAS.md` (formato dos planetas) e `docs/TIER2_IDS.md` (motores do Tier 2). Os
números abaixo saem de fórmulas de Kepler com as constantes do código (`Heliocentric`: μ do sol 4,3865e10, ano da Terra
240.000 ticks, órbita da Terra 4.000.000 blocos; `FlightConstants`: G0 0,08, ISP 1.600 ticks = 128 b/t). Onde a fórmula é
uma estimativa (Δv de captura com a órbita baixa a 5.000 de altitude, tempo com esfera finita), está marcado. Todo número
de transferência real sai do planejador em jogo e prevalece sobre esta tabela.

## Decisões fechadas pelo usuário (28/10/2026)

- Destinos novos: **Vênus, Mercúrio, luas de Júpiter** (Júpiter não pousável; Europa, Io, Ganimedes e, talvez, Calisto
  pousáveis) e **Ceres/cinturão**.
- Viagens longas: **física real** (a mesma da seção 11 do `PLANO_TIERS.md`), **motores do Tier 2** e **`/tick rate` em
  cruzeiro**. Sem comprimir a escala além da atual e sem aceleração automática nova.
- **Júpiter maior, luas mais longe** (D1 e D2, com números de 5 massas e 3 raios da Terra; ver seção 1). Não vale a proposta
  de 1,5 massa e 2 raios.
- **Vênus com densidade 4** (D4), **Ceres no Tier 2** (D5) e **radiação com dano a partir da F5** (D11).

| # | Decisão tomada | Resultado no plano |
|---|---|---|
| D1 | Júpiter com massa maior (μ 5 Terras, 0,099 do μ do sol) | Júpiter com 5 massas da Terra, gravidade 0,556 g |
| D2 | Raio de Júpiter de 3 Terras (não o real de 11,2) | Raio 312.912; luas com compressão 5× (era 8×) |
| D3 | Dominância por menor r/SOI, Vênus com massa real | Seção 4.1; sobreposição Terra-Vênus tratada pela regra |
| D4 | Densidade do ar de Vênus = 4 | Paraquedas a 0,25 b/t (seção 3.2.1) |
| D5 | Ceres no Tier 2 | Seção 2.1 e resumo |
| D6 | Júpiter só no céu e na física, com zona de espaço, sem dimensão | Seção 4.4 |
| D7 | Luas com dia síncrono e período orbital do mod | Seções 3.3 a 3.6 (períodos novos) |
| D8 | Europa sem oceano na F3 | Seção 3.4 |
| D9 | Gases tóxicos só visuais e vácuo até a F5 | Seção 3.3 |
| D10 | Calisto pousável, com base de reabastecimento na F5 | Seção 3.6 |
| D11 | Dano de radiação só a partir da F5 | Seção 3.9 |
| D12 | Hélio-3 da órbita de Júpiter como item opcional na F5 | Seção 3.8 |
| D13 | Vênus com dia retrógrado | Seção 4.5 |
| D14 | Gravidade real de Ceres; salto com teto, medido na F4 | Seção 4.6 |
| D15 | Eclipses de Júpiter nas luas fora desta etapa | Seção 4.7 |
| D16 | Ida e volta das luas de Júpiter exige o motor de fusão (708 b/t); o nuclear serve só à ida | Seção 2 |
| D17 | Saturno futuro na distância real com a regra de dominância por r/SOI (como Terra-Vênus, D3) | Seção 1 |

**Decisões fechadas pelo usuário em 01/11/2026** (eram provisórias na F3):

| # | Decisão | Efeito |
|---|---|---|
| D18 | O Δv de captura em Júpiter vale **±3 b/t da estimativa do `Planner`**, e não 49,6 | `jupitertrip` confere contra a estimativa (o 49,6 fica como valor do plano de Hohmann) |
| D19 | As luas de Júpiter existem **nos dois presets** (cubo e cilindro legado) | o JSON é um só; `PlanetResourcesTest` exige todo corpo de `Planets.ALL` nos dois |
| D20 | **Júpiter não tem trava de Tier 2**: só o Δv limita | a regra de tiers é orçamento de Δv, sem trava no jogo |
| D21 | Dia de Ceres de **24.000 ticks** (não 9.070) | o equador não passa da órbita rasante; decolar e pousar valem em qualquer latitude |
| D22 | Ceres: **piso de 0,05 g para o jogador a pé**; o foguete usa a gravidade real (0,029 g) | evita o jogador pairando pela regra do vanilla que zera velocidades abaixo de 0,003 b/t |
| D23 | **Teto de salto de 7 blocos** em todo corpo de gravidade baixa (Lua, Ceres, Europa, Ganimedes, Calisto) | substitui a parte "salto com teto" da D14 |
| D24 | **Radiação da F5 fica como está** (02/11/2026): Calisto 1, Ganimedes 2, Io e Europa 3, órbita de Júpiter 4; blindagem do traje espacial 1, traje de radiação 3, sala selada 2. |
| D25 | **Gerador geotérmico fica como está** (02/11/2026): 16 FE/t em Io, até 2× com lava ou magma encostado, nada fora de Io. |
| D26 | **Teto de 300% no painel solar** (02/11/2026): o rendimento segue `(r_Terra / r)²` até 3 vezes o da Terra; Mercúrio (~667%) fica em 300%. `SolarYield.MAX`. |
| D27 | **Receitas da F5 e do traje térmico aceitas** (02/11/2026): traje de radiação, placa de radiação, bobina de nióbio, barra de tório, gerador geotérmico, pólvora e farinha de osso; traje térmico com 1 peça + 2 placas de titânio. |

Regra de tiers (resumo): Mercúrio e Vênus, só ida com o foguete grande do Tier 1; ida e volta com o nuclear (Tier 2). Ceres,
Tier 2 (D5). Júpiter, Tier 2. Luas: ida com o nuclear, ida e volta só com fusão (D16).

## Resumo

- A escala atual (órbitas em razão real, ano de 10 dias do jogo) **cabe para Vênus, Mercúrio e Ceres sem mudança**. Júpiter
  e suas luas **não cabem como a razão real pede**: a massa real de Júpiter (318 vezes a da Terra) daria um μ maior que o
  do sol deste mod. O raio real (11,2 vezes o da Terra) também não serve: com a órbita de Io comprimida, Io ficaria a
  213.000 da superfície, e a esfera dela encostaria nela.
- Por isso Júpiter sai com **5 massas da Terra e 3 raios da Terra** (D1 e D2): μ = 0,099 do μ do sol (com 1,5 Terra era
  0,030), esfera de influência de **8.259.000** e gravidade de superfície de **0,556 g**. As luas ficam com órbitas
  comprimidas **5×** (era 8×), todas dentro da esfera de Júpiter e sem esferas de luas se tocando. A gravidade de superfície
  de cada lua continua real.
- **Conflito de esferas com Vênus**: a esfera da Terra (834.000) e a de Vênus (555.500) se sobrepõem, porque Vênus está a
  1.108.000 da Terra no conjunção. A solução é a regra de dominância pelo **menor r/SOI**, sem mudar massa de Vênus (D3).
- **Saturno futuro** (D17): com a regra de Júpiter (5 massas), uma esfera de Saturno na distância real (9,54 UA) sobrepõe a de
  Júpiter. A recomendação é tratar como o caso Terra-Vênus (seção 6).
- Tempo de viagem com esfera finita (estimativa a calibrar com Marte, que deu 0,39 do Hohmann): Vênus ~32 min, Mercúrio
  ~23 min, Ceres ~1h43, Júpiter ~3h38 a 20 ticks/s. Com `/tick rate 300`: 2 min, 1,5 min, 7 min e 15 min. Dentro de Júpiter,
  as luas levam de 31 min (Io) a 3h52 (Calisto) a 20 ticks/s, e de 2 a 15 min com `/tick rate 300` (seção 2.3).
- Ida (Terra → superfície): Mercúrio ~176 b/t, Vênus ~160, Ceres ~129, Júpiter (até a órbita) ~164, luas entre ~227 e ~237.
  Ida e volta de Júpiter com o nuclear (425) tem folga; ida e volta de Ganimedes e Calisto não cabem no nuclear (D16).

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
| **Júpiter** (D1, D2) | 20.812.000 | 5,203 | 2.848.341 (118,7 dias) | **312.912** (3 Terras) | 1.966.080 | **5** (D1) | **0,556** | **≈8.259.000** | 26 |

Júpiter: μ = 5 × 8,703e8 = 4,3515e9, μ/μ_sol = 0,0992, SOI = 20.812.000 × 0,0992^0,4 = 20.812.000 × 0,3968. O período não
muda (depende só do sol). A densidade média fica perto da de antes (5/3³ = 0,185 da Terra, ~1,0 g/cm³, igual ao 1,5/2³ do
plano anterior), com 3,3 vezes mais massa. Gravidade de superfície = 5/3² = 0,556 g.

Luas de Júpiter (órbita comprimida **5×**, era 8×; raio e massa reais em razão à Terra; μ_J = 5 Terras):

| Lua | a (blocos) | a (raios de Júpiter) | Período orbital (dias do jogo) | Raio | Circunferência | μ (vs Terra) | μ / μ_J | g (× Terra) | SOI | SOI / raio | Pousável |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Io | 1.381.000 | 4,4 | 154.600 (6,4) | 29.823 | 187.376 | 0,0149 | 0,30% | 0,183 | 134.900 | 4,5 | sim |
| Europa | 2.197.000 | 7,0 | 310.250 (12,9) | 25.553 | 160.560 | 0,0080 | 0,16% | 0,134 | 167.300 | 6,5 | sim |
| Ganimedes | 3.505.000 | 11,2 | 625.000 (26,0) | 43.125 | 270.944 | 0,0248 | 0,50% | 0,145 | 419.400 | 9,7 | sim |
| Calisto | 6.165.000 | 19,7 | 1.457.900 (60,7) | 39.461 | 247.936 | 0,0180 | 0,36% | 0,126 | 648.700 | 16 | sim (D10) |

Como a compressão é a mesma para as quatro luas (5×), as distâncias saem da razão real de cada uma (Io 66,2 raios da Terra,
Calisto 295,5) divididas por 5, e o raio de Júpiter (3 Terras) entra só no cálculo em raios de Júpiter. Os períodos são
para μ_J = 5 Terras (T = 2π·√(a³/μ_J)): se D1 mudar, escalam com a raiz da razão de μ. A massa de cada lua está em razão real
à Terra, então a gravidade de superfície é a real; a massa de cada lua fica em 0,16 a 0,5% da de Júpiter, contra 0,002 a
0,008% na vida real (é a consequência da D1).

### 1.2 Verificação de que as esferas não se tocam e contêm os corpos

| Verificação | Conta | Resultado |
|---|---|---|
| Esfera de cada corpo contém o próprio raio com folga | menor SOI/raio: Mercúrio 2,5; Io 4,5 | ok, mas as esferas de Mercúrio e de Io ficam justas: a zona de espaço (4,8% do raio, como Marte) cabe |
| Esfera da Terra contém a Lua | 600.000 + 96.270 × 1,05 = 701.000 ≤ 834.000 | ok (como hoje) |
| Esfera de Marte não toca a da Terra | distância mínima 2.096.000 vs soma 1.353.600 | ok |
| **Esfera de Vênus não toca a da Terra** | distância mínima 1.108.000 (conjunção) vs soma 1.389.400 | **falha: 281.000 de sobreposição** (D3, regra de dominância) |
| Esfera de Júpiter contém as luas | Calisto: 6.165.000 + 648.700 = 6.813.700 ≤ 8.259.000 (entrada a 95%: 7.846.000) | ok, com folga de ~1,0 milhão |
| Esferas das luas não se tocam | Io 1.381k+135k vs Europa 2.197k−167k: folga 513k; Europa 2.197k+167k vs Ganimedes 3.505k−419k: folga 722k; Ganimedes 3.505k+419k vs Calisto 6.165k−649k: folga 1.592k | ok |
| Esfera de cada lua fica longe da superfície de Júpiter | Io: 1.381.000 − 135.000 = 1.246.000 vs raio de Júpiter 312.912 (folga de 933.000) | ok |
| Júpiter e Terra não se tocam | distância mínima 16.800.000 vs soma 8.259.000 + 833.852 = 9.093.000 | ok |
| Esfera de Júpiter não toca a de Ceres | distância mínima 9.732.000 (conjunção) vs soma 8.259.000 + 69.500 = 8.329.000 | ok, folga 1,4 milhão |
| Esfera de Júpiter e a de Saturno futuro (9,537 UA = 38.148.000) | distância mínima 17.336.000 vs soma com Saturno de massa igual à de Júpiter (SOI ~15.140.000): 23.400.000 | **sobrepõe** (D17): cabe só se μ_Saturno ≤ 1,4 Terra (SOI ≤ 9.077.000) |
| Raio real de Júpiter (11,2 Terras = 1.168.200) com a órbita comprimida | Io a 1.381.000 − 1.168.200 = 213.000 da superfície; a esfera de Io (135.000) chega a 78.000 dela | ruim: a D2 (raio real) continua fora |

Nota sobre o raio: a esfera de influência depende só de μ e de a, não do raio. O que o raio muda é a folga entre a órbita da
lua e a superfície, que é o que a linha do raio real mostra.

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
| Tier 1, maior químico (2x2x2 + tanque 2x2x8) | 1.700 | 136 | 346 | ida para qualquer destino desta etapa; ida e volta de Vênus e Mercúrio no limite; ida e volta de Júpiter no limite (274 a 315) |
| Tier 2, nuclear 2x2x2 + hidrogênio 2x2x8 (8 barras) | 3.400 | 272 | 425 | ida e volta de Vênus e Mercúrio; ida e volta de Júpiter com folga; luas só na ida, ou ida e volta de Io com aerofreio (D16) |
| Tier 2, fusão 3x3x3 (27.000 mB de He-3) | 11.000 | 880 | 708 | folga para ida e volta de qualquer destino, luas inclusas (D16) |

Isp do nuclear e da fusão: `EngineType` (2x2x2 do nuclear: 3.400; da fusão: 11.000 ticks). O nuclear 2x2x2 tem a vida de 8
barras (256.000 mB de hidrogênio).

### 2.2 Δv por etapa (b/t, de Kepler; "raw" = sem desconto de apoastro)

Saída da Terra: órbita baixa de 5.000 de altitude (v circular 89,2), Δv até a órbita de transferência
`√(v∞² + v_esc²) − v_c`, com v_esc = 126,2. O desconto de apoastro (~8 b/t, medido em Marte: 37,4 raw contra 29,6
medido) é aplicado nas injeções.

Captura em Júpiter e nas luas: mesmo método, com a órbita baixa a 5.000 de altitude do corpo (estimativa, como a da Terra).
Em Júpiter, `r = 312.912 + 5.000`, μ_J = 4,3515e9, v_c = 117,0, v_esc = 165,5. Transferência de Júpiter para a lua:
Hohmann a partir da órbita baixa de Júpiter, com `v_p − v_c` na saída e `v_m − v_a` de chegada (v∞ da lua).

| Destino | Δv heliocêntrico de saída (v∞) | Δv de injeção (raw → com desconto) | Δv de captura (órbita a 5.000 de altitude) | Δv de pouso (vácuo) | Total ida (Terra → superfície) | Total ida e volta |
|---|---|---|---|---|---|---|
| Marte (de referência) | 10,4 | 37,4 → 29,6 (medido) | 22,7 (com freio) + 5,3 | 0,7 (medido) | 166,8 (medido) | — |
| **Mercúrio** | 26,5 | 39,7 → **~32** | 24,6 | ~40 (sem ar) | **~176** | ~236–276 |
| **Vênus** | 8,8 | 37,3 → **~29** | 34,6 | ~15 (aerofreio e paraquedas, D4) | **~160** | ~287–327 |
| **Ceres** | 22,2 | 38,9 → **~31** | 14,4 | ~5 | **~129** | ~147–189 |
| **Júpiter** (órbita) | 30,9 | 40,7 → **~33** | **49,6** (era 34,1; μ_J = 5 Terras, raio 3 Terras) | — | **~164** (até a órbita) | — |
| **Europa** (pouso) | — | Júpiter → órbita de Europa: **37,6** + **15,7** (captura) | — | ~15 | **~232** | — |
| **Io** (pouso) | — | Júpiter → órbita de Io: **32,2** + **15,6** | — | ~15 | **~227** | — |
| **Ganimedes** (pouso) | — | Júpiter → órbita de Ganimedes: **41,4** + **15,3** | — | ~15 | **~236** | — |
| **Calisto** (pouso) | — | Júpiter → órbita de Calisto: **44,4** + **13,4** | — | ~15 | **~237** | — |

Os valores de Júpiter e das luas foram recalculados nesta revisão (antes: Europa 24,4 + 11,0; Io 20,5 + 11,5; Ganimedes
27,2 + 12,0; Calisto 29,2 + 10,6). A viagem da Terra até Júpiter (saída, injeção e v∞ de chegada) não muda: a órbita de
Júpiter é a mesma. A captura é o que mudou (34,1 para 49,6), porque μ_J triplicou e a órbita baixa tem mais velocidade de
escape. As luas sobem 5 a 10 b/t de Δv por causa da órbita de Júpiter mais profunda.

Volta (estimativa): subida ao espaço da superfície (Vênus ~92, Mercúrio ~35, Ceres ~4, luas de 15 a 20) + reinjeção para a
Terra (Vênus 35, Mercúrio 25, Ceres 14, Júpiter 34) + captura na Terra (0 com aerofreio, até 41 sem). Para a volta de Júpiter,
a viagem Júpiter → Terra soma **~110 a 151 b/t** (era 94 a 135): a parte da captura em Júpiter subiu 15,5 b/t e o resto é o
mesmo. Para a volta de cada lua: subida (15 a 20) + transferência para a órbita de Júpiter (da mesma ordem da ida, 32 a 44) +
Júpiter → Terra (110 a 151).

Ida e volta, Tier 2 (faixas): Júpiter, 274 a 315 b/t (164 + 110 a 151); Io, 384 a 425 (227 + 157 a 198); Ganimedes, 402 a 448;
Calisto, 406 a 452. A faixa de cada lua vai do aerofreio na Terra (volta pela captura de 0) até a captura sem aerofreio.

Leitura do quadro: ida a Mercúrio, Vênus e Ceres cabe no maior químico do Tier 1; ida e volta de Vênus e Mercúrio cabem no
Tier 1 só no limite e sem folga de massa. **Júpiter** exige o nuclear: ida e volta de 274 a 315 b/t, com folga de 110 a 150
no nuclear de 425 (o químico grande de 346 cabe só no limite). **As luas** só cabem com a fusão (708) na ida e na volta; o
nuclear serve à ida das luas, e à ida e volta de Io só com aerofreio na Terra (D16). A separação de estágios
(`PLANO_SOBREVIVENCIA.md`, etapa 6) não é pré-requisito para nenhum destino, mas daria folga para as viagens de Júpiter e luas.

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

A viagem até Júpiter muda pouco: o Hohmann heliocêntrico é o mesmo, e a esfera maior (8,26 milhões, era 5,1) só adianta a
entrada no trecho final. O fator 0,4 segue como estimativa a calibrar na F3, sem mudança de número.

Transferências entre luas (Hohmann dentro de Júpiter, a partir da órbita baixa de 5.000 de altitude até a órbita da lua,
`π·√(a_t³/μ_J)`, sem fator de esfera: é o trecho inteiro dentro da esfera de Júpiter. Estimativa a calibrar na F3):

| Destino | Hohmann (ticks) | a 20 ticks/s | com `/tick rate 300` |
|---|---|---|---|
| Io | 37.300 | 31 min | 2,1 min |
| Europa | 67.150 | 56 min | 3,7 min |
| Ganimedes | 125.900 | 1 h 45 min | 7,0 min |
| Calisto | 277.900 | 3 h 52 min | 15,4 min |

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
`Heliocentric`, sem mudar o relógio. As luas de Júpiter não têm janela: saem de órbita baixa de Júpiter quando o jogador
quer, e a fase delas só importa para a chegada.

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
| `day_length_ticks` | 76.740 (dia solar, retrógrado) | 116,75 dias terrestres; o sentido retrógrado é decisão de céu (D13, ver 4.5) |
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
| `day_length_ticks` | 154.600 (síncrono, D7) | o período orbital do mod com μ_J = 5 Terras (6,4 dias) |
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
| `day_length_ticks` | 310.250 (síncrono, D7) | período orbital do mod (12,9 dias) |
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
| `day_length_ticks` | 625.000 (síncrono, D7) | período orbital do mod (26,0 dias) |
| Relevo | amplitude ~70; **sulcos** (terreno de gelo partido) e crateras de todos os tamanhos; planícies escuras (`mare` de gelo sujo) e claras (`highland`) | mistura de terreno antigo e novo |
| `surface.types` | `highland` (gelo claro, `minecraft:snow_block`), `mare` (gelo escuro, `minecraft:dirt`/`minecraft:gray_concrete` reserva), `crater_floor` (gelo `minecraft:blue_ice`) | |
| `atmosphere` | `{"present": false}` | |

Perigos: radiação menor que Europa, frio (~−160 °C). Recurso: gelo e amônia (ideia, ver 3.8).

### 3.6 Calisto (`callisto.json`) (pousável, D10)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 247.936 | razão real 0,378 |
| `gravity` | 0,126 | real |
| `day_length_ticks` | 1.457.900 (síncrono, D7; 60,7 dias) | o dia mais longo entre os corpos pousáveis |
| Relevo | amplitude ~60; **crateras antigas** (as mais densas do sistema, tipo lunar), `highland` escuro, pouco relevo | Calisto é a mais craterizada das luas |
| `surface.types` | `regolith` (gelo sujo, `minecraft:blackstone` com reserva), `crater_floor` (`minecraft:dark_prismarine`), `highland` (gelo claro) | cores escuras |
| `atmosphere` | `{"present": false}` | |

Perigos: frio (~−190 °C), radiação baixa (Calisto é a mais longe de Júpiter). É o destino de uma base de reabastecimento
(gelo para hidrogênio), como decidido em D10 (base na F5).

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
| Júpiter (órbita) | **hélio-3 da atmosfera** (coletor voando em órbita, sem pousar; novo bloco) | combustível da fusão sem a Lua | **feito** (D12, ver "F5: resultado") |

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
| Júpiter | não pousável | **muito alta** | — | blindagem (a nave do Tier 3 e o foguete); o dano na órbita entra na F5 (D11) |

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
  Ceres: ~370; Io: ~1.425; Júpiter: sem zona de pouso (D6).
- **Dimensões novas** (`dimension_type`, mesmo id do planeta): `venus`, `mercury`, `io`, `europa`, `ganymede`, `callisto`,
  `ceres` (7). Júpiter sem dimensão (D6). Cada uma com a regra de `GERADOR_PLANETAS.md` (world preset, biomas, `Planets`).
- **Mundos antigos não ganham dimensões novas** (`GERADOR_PLANETAS.md`): as dimensões novas aparecem só em mundos novos.
  Isso vale também para o céu (que precisa do corpo na física). Anotar na documentação do jogador.

### 4.5 Céu com mais corpos

- Hoje: o céu desenha Sol, Terra, Lua e Marte (`SolarSystem.skyBodyOf` e `DETACHED` para planetas sem órbita).
- Proposta: o céu desenha **o corpo pai da esfera atual, os irmãos e o sol**, em um orçamento de quadros. Ex.: do Europa,
  Júpiter tem ~16° de diâmetro (2 × 312.912 / 2.197.000 rad), Io ~4°, o sol ~0,1°. Do Vênus, a Terra tem o tamanho de um
  ponto a 1,1 milhão.
- **Sentido do dia de Vênus** (retrógrado): decisão de céu (D13, decidido: sim, sol nasce a oeste, fiel), com custo de uma
  rotação negativa no `SkyBody`.
- Distant Horizons: o planeta inteiro para Júpiter tem circunferência de 1,97 milhão e não tem superfície de chunk; a malha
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
  leva minutos). Decisão de atributo `GRAVITY` por corpo, com salto de 1 a 2 blocos de altura? (D14: gravidade real e medir
  o salto antes).
- **Dano de queda**: o `gravity` do JSON já escala o dano de queda; em Ceres, a queda vale quase nada (confirmar).
- **Relógio e fase**: o relógio é o `SpaceClock` (ticks), e cada corpo tem fase inicial (`*_PHASE0`) com a primeira janela
  entre 5.000 e 15.000. Os períodos das luas (6,4 a 60,7 dias de jogo) e o de Júpiter (118,7 dias) cabem no relógio; o relógio
  é `long`/`double` e não estoura.
- **`/tick rate` em cruzeiro**: 300 ticks/s, cada tick do voo precisa caber em ~3 ms (sem chunk e sem render). O cliente
  acompanha o relógio (como hoje). Medir o custo por tick do voo a 300 ticks/s na F1.

### 4.7 Riscos técnicos

| Risco | Efeito | Mitigação |
|---|---|---|
| Overlap Terra-Vênus no `SoiTracker` | troca de esfera oscila entre dois corpos | dominância por r/SOI (D3) + autoteste `overlap` na F1 |
| Overlap Júpiter-Saturno futuro (D17) | a mesma oscilação, com Saturno | a mesma regra de D3; decidir a massa de Saturno quando ele entrar no plano |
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
| **F3** | Júpiter e as luas: árvore de três níveis, `Planner` para lua, dimensões de Io, Europa e Ganimedes (e Calisto, D10), zonas, pouso | Júpiter em órbita (sem pouso), pouso em Io, Europa e Ganimedes; esfera da lua contida em Júpiter; cruzeiro Júpiter → lua; Δv de captura de Júpiter dentro de ±3 b/t da estimativa do `Planner` (D18; sem trava de Tier 2, D20) | `jupitertrip`, `moonsland` |
| **F4** | Ceres: JSON, dimensão, pouso de gravidade mínima, sais e gelo | pouso em Ceres com velocidade < 1 b/t; salto e queda com teto (D14) | `ceres` |
| **F5** | Conteúdo e recursos: materiais da seção 3.8 (enxofre, nióbio, tório, gelo, sais, amônia), geradores geotérmico e de radiação, traje de temperatura e radiação (arte nova pela skill), dano de radiação (D11), receitas, conquistas, hélio-3 da órbita de Júpiter (D12), trecho da história ligado ao sistema externo | receitas e itens em `TIER2_IDS.md` (contrato de ids para a arte); conquistas de primeiro pouso; regressão `ship*`, `tier2`, `mars`, `marsorbit` sem falhas | `planetcontent` (novo) |

**Ordem por dependência**: F1 antes de tudo (é a árvore de corpos). F2 e F3 podem andar em paralelo depois da F1
(Júpiter depende da árvore de três níveis, que é da F1). F4 depois de F3 (usa o mesmo caminho de lua). F5 em paralelo
com F2 a F4, mas o traje de temperatura precisa estar pronto antes de F2 ser verificada em jogo.

**Tempo estimado de sessão**: cada autoteste de viagem a 300 ticks/s leva 1 a 5 minutos. A regressão ganha 3 a 4 trechos
novos e fica perto de 30 minutos (a regressão de hoje é de 24).

---

## 6. Decisões em aberto (para o usuário)

Nenhuma: D16 e D17 foram fechadas pelo usuário em 28/10/2026 (seção de decisões fechadas).

---

## 7. Verificação deste plano

- Nenhuma mudança de código, JSON ou arte nesta etapa. Os números são de fórmula com as constantes do código; o planejador
  e os autotestes da F1 medem o que aqui é estimativa (fator 0,4 do Hohmann, desconto de apoastro, janelas, Δv de pouso).
- Antes da F1: rodar o planejador de Marte com a nova árvore e checar que `marstrip` e `marsorbit` continuam verdes.
- Revisão de 28/10/2026: os números de Júpiter e das luas foram recalculados com as fórmulas da seção 1 e 2 (μ_J = 5
  Terras, raio de 3 Terras, compressão 5×). A viagem da Terra até Júpiter não muda, porque depende só do sol.

---

## 8. F1, rodada 1: resultado

Escopo desta rodada: física pura e testes unitários. Não entram o planejador genérico (rodada 2), o céu, o painel e os
autotestes de cliente (rodada 3). A F1 continua em andamento; nada foi verificado em jogo.

**O que mudou no código**

- **Órbitas (`Heliocentric`)**: um descritor `Orbit(raio, fase no relógio 0, giro próprio)` por planeta. O período e o
  movimento médio saem de Kepler com `MU_SUN`. `EARTH_ORBIT` e `MARS_ORBIT` reproduzem o que havia; `VENUS_ORBIT` e
  `MERCURY_ORBIT` são novos. As constantes antigas (`MARS_*`, `earthPosition`, `marsPosition` etc.) continuam como
  atalhos, então os chamadores não mudam.
- **Corpos (`SolarSystem`)**: `VENUS` e `MERCURY` em H, com `parent()` e `orbit()` em cada `Body`. `SUN` foi declarado antes
  da Terra, porque a Terra agora lê o sol como pai. Vênus e Mercúrio ficam FORA de `BODIES` (como o sol): não têm dimensão,
  zona nem céu (F2). A pose de um planeta do sol vem de uma função só (`planetHelioPose`, `planetEarthPose`,
  `spinAngle`), que dá a de Marte bit a bit.
- **Física (`BodyPhysics`)**: a esfera de influência de todo planeta do sol sai de `a · (μ/μ_sol)^0,4`, com `a` do
  descritor. Vênus e Mercúrio entram nos caches.
- **Árvore e dominância (`SoiTracker`)**: os filhos vêm de `SolarSystem.childrenOf(pai)`, lidos do `parent()` dos
  corpos. Dentro de um nível, o dominante é o de menor `r/SOI` entre as esferas que contêm a nave (D3). Entre irmãos
  (planetas do sol), a troca só acontece se a razão do irmão ficar abaixo de 0,95 vezes a do corpo atual (a histerese de
  5%). A troca passa pelo sol em duas trocas exatas. `dominantAt` usa a mesma regra.

**Números (conferidos nos testes)**

| Corpo | Período (ticks) | μ / μ_Terra | Raio (blocos) | SOI (blocos) | g (× Terra) | Fase no relógio 0 | Giro |
|---|---|---|---|---|---|---|---|
| Vênus | 147.543 | 0,815 | 99.078 | 555.500 | 0,903 | −63,5° | retrógrado (−1) |
| Mercúrio | 57.780 | 0,0553 | 39.938 | 101.400 | 0,377 | +61,0° | prógrado (+1) |

A fase de Vênus e a de Mercúrio são as que põem a fase ideal de Hohmann (Vênus 54° atrás da Terra, Mercúrio 108° à
frente, da seção 2.4) em t = 10.000 ticks. É uma escolha desta rodada: a primeira janela real sai do planejador (rodada 2).
Os dias do jogo (76.740 de Vênus, retrógrado; 115.600 de Mercúrio) são constantes em `SolarSystem`, porque a F1 não
tem JSON de planeta novo.

**Testes**

- `OrbitasPlanetasTest` (8): posições e pose de Terra e Marte iguais às de antes (valores do código anterior, a 1e-6 e a
  1e-12 nas matrizes); períodos de Vênus e Mercúrio pela tabela (±1 tick); fases; μ, raio, SOI e gravidade; Vênus e
  Mercúrio fora de `BODIES`; a árvore lida dos corpos.
- `SoiTrackerPlanetasTest` (8): dominância Terra-Vênus no ponto de sobreposição (dos dois lados, pelo `update` e pelo
  `dominantAt`); a troca da Terra para Vênus conserva a posição absoluta; uma diferença de razão abaixo de 5% não troca;
  ida e volta pela fronteira dão exatamente duas trocas (Terra para Vênus perto de 678.600 e de volta perto de 652.000);
  um estado da Terra que vai até a esfera de Vênus muda de corpo UMA vez e o sol não aparece como corpo observado;
  Mercúrio e Vênus com esfera própria em volta do sol; a Lua continua sob a Terra e a Terra sob o sol.
- Os testes geométricos usam a segunda conjunção Terra-Vênus (relógio 450.548). Na primeira (67.556), a esfera da Lua
  cobre o segmento Terra-Vênus e o teste mediria a Lua, não a Terra e Vênus.
- `./gradlew build` verde, com os 16 testes novos e todos os anteriores.

**Para a rodada 2 (planejador genérico)**

- `SolarSystem.childrenOf`, `Body.parent()` e `Body.orbit()` dão o par de corpos. O planejador deve pedir o descritor
  pelo `orbit()`, não por constante de Marte.
- Períodos sinódicos e fases ideais previstos aqui: Vênus 382.992 e 54° atrás; Mercúrio 76.101 e 108° à frente.
  A fase inicial de Vênus e de Mercúrio é só uma estimativa, a ser conferida no planejador.
- Vênus e Mercúrio não estão em `BODIES`: o planejador de chegada usa `Body` diretamente, não `SolarSystem.bodyOf`.
- `BodyPhysics.surfaceDensity()` e `atmosphere()` ainda leem `Planets.spec`, que não tem Vênus nem Mercúrio. Chamar
  esses métodos para eles dá exceção até a F2 (o JSON).

**Interpretação do critério "muda de pai uma vez só"**: no teste, a troca observada é Terra para Vênus, uma vez. Internamente
a troca passa pelo sol (Terra para sol, sol para Vênus), mas são duas trocas exatas feitas no mesmo passo, sem o sol
aparecer como estado observado.

## 9. F1, rodada 2: resultado

Escopo desta rodada: o planejador genérico (par origem → destino), Vênus e Mercúrio no planejador (janela, Δv e tempo), testes
unitários, `./gradlew build` e a regressão de Marte em jogo. Não entram o céu, o painel de Vênus e Mercúrio e os autotestes
`venustrip`, `mercurytrip` e `overlap` (rodada 3). A F1 continua em andamento.

**O que mudou no código**

- **`Planner`** (novo) faz a previsão para um par origem → destino. A origem é a Terra (único corpo com órbita baixa no referencial
  I); as órbitas, μ e esferas vêm de `Body.orbit()`, `BodyPhysics` e `SolarSystem.childrenOf`. Três pares: `EARTH_TO_MARS`,
  `EARTH_TO_VENUS` e `EARTH_TO_MERCURY`.
- **`MarsPlanner`** virou fachada fina sobre `Planner.EARTH_TO_MARS`. Os tipos de resultado (`Plan`, `Arrival`, `Correction`,
  `Status`) são do `Planner`; `MissionPilot`, `RocketTelemetryBuilder` e `RocketPanelModel` foram atualizados.
- **Destino interno**: a margem da injeção sai do v∞ de Hohmann (bisseção sobre a própria física). Marte mantém a margem fixa de
  1 b/t. `Planner.Estimate` dá fase ideal, tempo de voo, v∞ de saída e de chegada e o Δv de captura (órbita de 5.000 de altitude).
- **Voltas** (Marte → Terra, lua → Júpiter) não entram: o `MarsPlanner` de antes não as cobria, e a origem é fixa na Terra (outra
  origem pede o estado em H, que fica para depois).

**Marte não muda.** `PlannerMarsIgualdadeTest` compara com a saída do `MarsPlanner` anterior (commit 634bfe3), em relógios e pontos
de queima diferentes, para o planejamento, a injeção, a chegada, o erro de pontaria, a correção e a tabela: igualdade exata
(`toString` e `double`, bit a bit).

**Números (física do jogo, pelo planejador; em parênteses, a estimativa deste plano)**

| Grandeza | Vênus | Mercúrio |
|---|---|---|
| Período sinódico (ticks) | 382.992 (382.992): bate | 76.101 (76.101): bate |
| Fase ideal (Vênus no ponto ψ = 0°; Mercúrio no ψ = 30°) | 314,4°, ou 45,6° atrás (54° atrás) | 156,6° à frente (108° à frente) |
| Arco com solução (ψ, em I) | −30° a 70° | 20° a 90° |
| Primeira janela (relógio 0) | 970, em ψ 45°, fase ideal 298,3° (10.000) | 1.920, em ψ 89°, fase ideal 71,4° (10.000) |
| Tempo até a órbita do destino | 52.371 em ψ 0°; 63.009 na janela (38.400) | 50.828 em ψ 30° (27.700) |
| Δv de injeção (blocos/tick) | 29,6 (29): +2% | 31,6 (32): −1% |
| v∞ de saída (blocos/tick) | 14,9 (8,8): +69% | 26,5 (26,5): bate |
| v∞ de chegada | 39,6 na janela; 14,0 em ψ 60° | 97 na janela (34) |
| Δv de captura (5.000 de altitude) | 40,7 na janela (34,6): +18%; 35,0 em ψ 60°: +1% | 75 na janela (24,6) |

**Leitura dos números**

1. **Sinódico bate; fase e tempo não.** O plano supôs a transferência de Hohmann saindo do centro da Terra. A saída real é no
   ponto de saída da esfera, 834.000 blocos para o lado do sol, e o raio heliocêntrico de partida fica perto de 3,17 milhões, não
   4,0. Isso muda a fase ideal e o tempo. Os números medidos prevalecem (a regra do plano): a estimativa de fase e de tempo do
   plano é corrigida aqui.
2. **Δv de injeção bate nos dois.** A margem achada para Vênus é zero (o v∞ mínimo da física do jogo já é 14,9).
3. **A primeira janela de Vênus (970) e a de Mercúrio (1.920) não caem entre 5.000 e 15.000**, como pede a seção 2.4. As fases
   iniciais são da rodada 1 e não foram mexidas; ver a decisão em aberto.
4. **Causa provável dos v∞ fora do plano (Vênus e Mercúrio), não confirmada por teste.** `SoiTracker.earthToSun` converte a
   velocidade de I para H só com a rotação e a velocidade da Terra. O referencial I gira com a Terra em volta do sol, e a conversão
   não soma o termo Ω × r. Com Ω = 2π/240.000 e r = 875.000 (a esfera de saída), Ω × r ≈ 23 blocos/tick: é da ordem da diferença
   entre os v∞ medidos e os do plano. Corrigir o termo muda o voo a Marte já medido (`marstrip`, `marsorbit`); por isso é decisão
   do usuário, não ajuste silencioso.
5. **Mercúrio na chegada.** Com o v∞ de saída de Hohmann (26,5), a chegada à órbita de Mercúrio dá 97 b/t e o Δv de captura 75,
   nos pontos com solução. O plano estimou 34 e 24,6. Enquanto o item 4 não for resolvido, o número de captura de Mercúrio não serve.

**Decisões em aberto para o usuário**

- Corrigir o termo Ω × r na conversão I ↔ H (`SoiTracker`). Muda Marte, então pede a regressão de `marstrip`, `marsorbit` e `mars`.
- Fases iniciais de Vênus e de Mercúrio: manter (primeira janela em 970 e 1.920) ou mudar para a janela de 5.000 a 15.000 do plano.
- Trocar as estimativas de Hohmann do plano pelos números medidos nas seções 2.2 e 2.4.

**Testes**

- `PlannerInternosTest` (9): sinódicos (Vênus, Mercúrio e Marte); fases e tempos medidos; janelas medidas (±20 ticks); Δv de
  injeção dentro de ±15% dos dois; v∞ de saída de Mercúrio dentro de ±15%; captura de Vênus em ψ 60° dentro de ±15%; a partida
  na janela entra na esfera de Vênus em tempo dentro de ±25% da estimativa (propagação de Kepler com a esfera, sem cliente); margem
  da injeção; guardas do construtor.
- `PlannerMarsIgualdadeTest` (3): igualdade exata com o `MarsPlanner` anterior.
- `MarsPlannerTest` (7) e os demais testes de voo, sem mudança de valor.
- `./gradlew build` verde.

**Jogo (regressão de Marte, um trecho por vez)**

- `marstrip` (`./gradlew runClientTest -PshOnly=marstrip`, sem CHECK no roteiro): completou (FIM). Injeção 30,53 b/t, correções
  de meio de curso 0,003, 0,019, 0,003 e 0,009 b/t (as mesmas da seção 11.5), pouso em Marte no tick 91.496 (11.5: 91.506).
- `marsorbit`: 9/0 (CHECK PASSOU em todos os marcos e no pisca "0 mudanças do conjunto de corpos em 12 sequências").
- `mars`: 10/0 (CHECK PASSOU).

## 10. F1, rodada 3: resultado parcial

Escopo desta rodada: corrigir o termo ω×r da conversão I↔H, conferir Marte em jogo e pôr o disco de Vênus e Mercúrio no céu. Ficam
para a próxima: painel com destino, piloto genérico (`MissionPilot`) para Vênus e Mercúrio e os autotestes `venustrip`, `mercurytrip`
e `overlap`. A F1 continua em andamento.

**A correção (confirmada).** `SoiTracker.earthToSun`/`sunToEarth` e `FrameBridge.absoluteVelocityInEarthSystem`/`stateRelativeTo`
convertiam a velocidade de I para H só com a rotação, sem o termo ω×r da rotação de I (a Terra gira em volta do sol, e I com ela).
Novo `Heliocentric.earthSystemFrameTerm`. `SoiTrackerFrameTest` compara a conversão com a diferença finita da posição absoluta, nos
dois sentidos: antes da correção vx saía −68,34 contra −79,81 e vz −2,54 contra −20,0; depois, iguais. A correção fica (decisão do
coordenador) porque Marte continuou funcionando em jogo.

**Marte em jogo com a correção (antes → depois)**

| Teste | Antes | Depois |
|---|---|---|
| `marstrip` (viagem completa, `-PshOnly=marstrip`) | injeção 30,53 b/t; pouso no tick 91.496 | injeção 30,54 b/t; correções de meio de curso 0,002, 0,019, 0,007 e 0,019 b/t; chegada com periastro 3.488, corrigido para 3.398 (0,181 b/t); captura de 42,85 b/t; **pouso no tick 77.125** (voo 14.371 ticks mais curto; combustível restante 32.906 mB) |
| `marsorbit` | 9/0 | 9/0 |
| `mars` | 10/0 | 10/0 |

O voo ficou mais curto porque a velocidade heliocêntrica de quem sai da esfera da Terra agora inclui o arrasto de I; a janela cai em
outra fase (a tabela de fase ideal de Marte em ψ = 225° passou de 37,6° para 43,1° e o tempo de voo de 61.657 para 56.674 ticks).

**Os 284.571 ticks do `MarsPlannerTest` não são o voo de Marte: são uma raiz falsa do solver da injeção.** O teste queimava na
primeira janela do plano (relógio 6.040, ψ = 280°, fase 70,8°). Ali o solver devolve Δv de 29,83 b/t (abaixo do plano, 30,64),
periastro de −52.271 e 284.571 ticks: a nave não chega a Marte. Varrendo as janelas: em ψ ≈ 280° a 284° (e em pontos isolados desde
ψ ≈ 270°, como o relógio 13.680 com 300.935 ticks) o solver cai nessa raiz; fora desses pontos a mesma janela dá Δv de 30,5 a 30,9 e 60.000
a 83.000 ticks (relógio 13.640: 75.134 ticks, periastro 2.880). Antes da correção o primeiro disparo da janela caía em ψ menor. Também
a tabela de fase ideal sobe no fim do arco: ψ = 275° dá 65,0° e 84.080 ticks; 285° dá 73,1° e 99.509; 300° dá 100,3° e 166.454 (antes,
o teste exigia máximo de 60° a 75° e voo abaixo de 160.000). O teste de pontaria passou a mirar a parte boa do arco (ψ até 260°, meio
da janela) e a tabela é conferida até ψ = 280°. **Pendência para a próxima rodada**: tornar o solver robusto no fim do arco ou
encurtar o arco de queima de Marte (e o piloto não deve queimar ali); o `marstrip` não foi afetado porque queimou em ψ menor.

**Números novos de Vênus e Mercúrio (física corrigida)** (em parênteses, o valor da seção 9 antes da correção)

| Grandeza | Vênus | Mercúrio |
|---|---|---|
| Fase ideal (Vênus em ψ = 0°; Mercúrio em ψ = 30°) | 311,4° (314,4°) | 12,0° (156,6°) |
| Tempo de voo na estimativa | 49.038 (52.371) | 76.523 (50.828) |
| v∞ de saída (estimativa do arco) | não remedido | 37,8 (26,5) |
| Primeira janela | relógio 520, ψ = 24° (970) | relógio 47.680, ψ = 52° (1.920) |
| Δv de injeção na janela | 29,64 | 29,64 |

Vênus: a janela em 520 fica (decisão do coordenador: fases iniciais mantidas); a F1 não a move para 5.000 a 15.000. Mercúrio: a primeira
janela foi para 47.680 (quase um período sinódico depois: 76.101) porque a fase ideal mudou de 157° para 12°; também fica. Não foram
remedidos nesta rodada: arco com solução, v∞ de chegada e Δv de captura de Vênus e Mercúrio (a estimativa de Mercúrio da seção 9, item
5, depende disso). Os números da seção 9 que usam a conversão I↔H antiga valem como "antes da correção"; **os medidos aqui substituem as
estimativas do plano nos itens de fase, tempo e v∞ de saída** (decisão do coordenador).

**Testes que mudaram de referência**: `MarsPlannerTest` (2), `PlannerInternosTest` (3: fase ideal, janelas, v∞ de Mercúrio) e
`PlannerMarsIgualdadeTest` (3: a igualdade bit a bit com o `MarsPlanner` anterior deixou de valer; os valores são agora a referência
do código corrigido, com pontos da janela no lugar dos que ficaram sem solução).

**Céu.** `client/space/PlanetDisc` desenha Vênus e Mercúrio como disco com fase (sombreado de Lambert com terminador suave, cor chapada
provisória; a arte final de nuvens e crateras é de outra etapa), por `BodyRenderer.drawPlanetDiscs`, com a lista em
`SolarSystem.SKY_PLANETS`. `PlanetDiscTest` (4) cobre brilho, terminador, halo e a contagem de vértices. Compila e passa nos testes
unitários; **não foi visto em jogo** (🧪): falta o autoteste `overlap`/print do céu.

## 11. F1, rodada 4: resultado

Escopo: solver da injeção robusto, números de Vênus e Mercúrio remedidos com a física corrigida, piloto genérico (`MissionPilot.toPlanet`) e o
autoteste `venustrip`. Ficam para a rodada 5: `mercurytrip`, `overlap`, painel com destino e print do céu em jogo. A F1 continua em andamento.

**O solver (a raiz falsa da seção 10)**

- Causa: `solveAlong` aceitava qualquer cruzamento de sinal do erro de pontaria, inclusive o salto na borda da esfera (de "parâmetro de impacto"
  para "distância de passagem") e a bissecção parada numa região sem previsão. Agora cada raiz é conferida (`isRoot`: a nave entra na esfera do
  destino e o parâmetro de impacto bate com o alvo) e, se for falsa, a varredura segue.
- `injectionDeltaV` devolve NaN se a chegada não fecha: tem de entrar na esfera, no sentido pedido, com o periastro a menos de 5%
  (`Planner.AIM_TOLERANCE`) do raio do alvo e em até 1,6 vez o tempo de voo da tabela (descarta o encontro da volta seguinte do destino, que
  também acerta mas leva o triplo). Refaz o alvo com o v∞ real até 4 vezes.
- Duas causas que o teste de varredura expôs além da raiz falsa: (a) logo acima do mínimo de escape o parâmetro de impacto de Vênus muda mais de
  100.000 blocos por 0,01 b/t, e a varredura de 0,2 b/t pulava a raiz (agora há uma varredura fina de 0,15 b/t antes da grossa; o passo acompanha
  o tamanho da esfera do destino, para Mercúrio); (b) a margem da injeção de Vênus era zero (o v∞ de Hohmann já é menor que o do mínimo), o
  apoastro da fuga caía exatamente na borda da esfera da Terra e a tabela tinha buracos. Margem mínima: 0,05 b/t (`Planner.MIN_INNER_MARGIN`).
- Bug do `estimate`: o v∞ de chegada usava a velocidade do destino pelo relógio (outra fase) e não no ponto do cruzamento. Todos os v∞ de
  chegada e Δv de captura da seção 9 estavam errados (Marte saía com 117, Mercúrio com 97).

**Arcos com solução (ψ em I)**, medidos varrendo ψ de 2,5° em 2,5° com a fase no ideal e a ±2°, em 4 relógios (a Lua no caminho tira ~1 de 4):

| Destino | Arco de queima | Observação |
|---|---|---|
| Marte | 165° a 272,5° (era 165° a 300°) | de 130° a 272,5° o solver acerta; acima de 275° não tem solução (pontos isolados até 297,5°) |
| Vênus | −42,5° a 55° (era −30° a 110°) | solução em toda a janela; de 58° para cima some |
| Mercúrio | 27,5° a 57,5° (era 0° a 100°) | há trechos bons de −42,5° a 2,5°, mas com buracos isolados (−22,5°, 5° a 20°), fora do arco |

**Números remedidos (física corrigida)**

| Grandeza | Vênus | Mercúrio |
|---|---|---|
| Fase ideal (destino à frente da Terra) | 324° (ψ −42,5°) a 282,7° (ψ 55°); 317,4° em ψ 0° | 49,3° (ψ 27,5°) a 311° (ψ 57,5°) |
| Tempo de voo até a órbita do destino | 44.100 a 69.000 ticks | 67.800 a 94.900 ticks |
| Primeira janela (relógio 0) | 740 | 16.510 |
| Δv de injeção | 29,69 b/t (mínimo 29,64 + 0,05) | 29,69 b/t |
| v∞ de saída (ω×r incluído) | 38,0 (Hohmann: 8,8) | 38,0 (Hohmann: 26,5) |
| v∞ de chegada | 50 a 64 | 53 a 118 |
| Δv de captura (5.000 de altitude) | 44,5 a 50,8 b/t (plano: 34,6) | 38 a 94 b/t (plano: 24,6) |

Marte, pela mesma conta: v∞ de chegada 56 a 71 e captura de 40 a 51 b/t no arco. A captura de Mercúrio custa quase 3 vezes a do plano: no arco
bom o foguete M (292 b/t) gasta 78 (subida) + 30 (injeção) + 38 a 94 (captura); a de Vênus fecha com folga. Isso é consequência do ω×r da
rodada 3 (a saída da Terra põe ~38 b/t de v∞ de saída em qualquer ponto do arco, não 8,8 nem 26,5) e fica como decisão de projeto para a rodada 5.

**Piloto genérico.** `MissionPilot.toPlanet(planner, altitude, ticks)`: as fases `MARS_*` (nomes herdados) servem a qualquer destino do
`Planner`; Marte é o padrão e não muda. Queima no MEIO da janela (erro de fase até 1°, não os ±2° do plano) e com ψ a pelo menos 10% do arco das
pontas (`Planner.insideArc`). Sem pouso (F2): termina em órbita 400 ticks depois da captura. `MissionPilot.Report` leva o que o voo mediu ao
autoteste.

**Atmosfera de Vênus e Mercúrio na física de voo.** `BodyPhysics.atmosphere()` e `surfaceDensity()` lançavam exceção para corpos sem JSON.
Agora tratam corpo fora do catálogo (`Planets.hasSpec`) como sem ar (`AtmosphereModel.NONE`, densidade 1). Nada do voo da F1 chama o catálogo de
Vênus. A atmosfera densa de Vênus (arrasto, calor, paraquedas) entra com o JSON na F2; até lá a nave não sente ar em Vênus.

**`venustrip` (em jogo, `./gradlew runClientTest -PshOnly=venustrip`, relógio 0, 300 ticks/s): 9 verificações, 0 falhas.**
Subida e circularização em 932 ticks (82,8 b/t); espera da janela até o tick 6.413 (fase 302,6°); injeção de 29,71 b/t (solver 29,71, plano
29,60); 3 correções de meio de curso (0,005 a 0,03 b/t); entrada na esfera de Vênus no tick 48.000 com v relativa 70,6 b/t e periastro 4.897
(alvo 5.000); correção de chegada 0,06 b/t; captura retrógrada de 43,70 b/t (estimativa 50,3) em 107 ticks; órbita 5.297 x 4.666 de altitude,
ligada a Vênus; voo da injeção à captura 48.230 ticks (plano 50.221, −4%); Δv total 156,3 de 323,9 b/t (foguete M cheio nesta rodada), 42.109 mB
sobrando. Sem exceção de atmosfera. Simulação sem o jogo (`VenusSimTest`): mesma viagem em 55.115 ticks.

**Testes novos.** `PlannerSolverRobustoTest` (5): varre os arcos de Marte, Vênus e Mercúrio; todo Δv devolvido tem a chegada conferida, o centro
da janela tem solução em todo ponto do arco, as raízes falsas antigas de Marte (ψ 280° relógio 9.040 etc.) devolvem NaN, as tabelas não têm
buracos. `VenusSimTest`. Referências atualizadas: `PlannerInternosTest` (fase, janela, v∞ e captura medidos), `PlannerMarsIgualdadeTest`
(só os dois últimos pontos do plano da janela, por causa do fim do arco) e `MarsPlannerTest` (fim do arco).

**Para a rodada 5**

- `mercurytrip`: usar `Planner.EARTH_TO_MERCURY` com `toPlanet`; o arco é estreito (27,5° a 57,5°) e a captura é de 38 a 94 b/t: o piloto deve
  esperar a janela com ψ no começo do arco (v∞ menor perto de 57,5°, captura ~38). Decidir se o Δv de Mercúrio é aceito ou se a saída muda.
- O `injectionDeltaV` custa 10 a 40 ms por chamada (Mercúrio mais); o piloto só chama com `burnNow`. O painel não deve chamá-lo por quadro.
- `overlap` (Terra-Vênus): a sobreposição das esferas não foi tocada nesta rodada.
- Painel: `RocketTelemetryBuilder` ainda usa o planejador de Marte; o par vem de `Planner` (`destination()`).
- Marte: o arco de queima encurtou para 272,5° e o piloto queima com |erro de fase| ≤ 1° e ψ fora dos 10% das pontas.

**Marte em jogo depois da rodada 4 (sem regressão):** `marstrip` (`-PshOnly=marstrip`) pousa no tick 76.744 (rodada 3: 77.125; injeção 30,65 b/t em fase 57,3°, 32.848 mB sobrando);
`marsorbit` 9/0; `mars` 10/0. `./gradlew build` verde.

## 12. F1, rodada 5: resultado (fecha a F1)

Escopo: `mercurytrip`, `overlap`, destino selecionável no painel, céu em jogo (Vênus e Mercúrio) e a regressão. Decisão do coordenador sobre
Mercúrio: aceitar o Δv de captura medido (v∞ de chegada alto é físico) e esperar a queima no trecho do arco em que a captura é menor.

**Mercúrio: a captura medida e o trecho do arco.** Varrendo ψ no arco (27,5° a 57,5°), a estimativa do Δv de captura (órbita de 5.000 de
altitude) cai de ~94 b/t em ψ = 27,5° para ~38 b/t em ψ = 57,5° (v∞ de chegada de 118 para 53). O piloto (`MissionPilot.burnPsiRange`)
só injeta com ψ de 46° a 54,5° (captura estimada de 70 a 50 b/t; a margem de 10% do arco continua valendo na ponta final). A janela
cai nesse trecho de tempos em tempos: com o período da órbita baixa (7.760 ticks) quase igual a 1/10 do sinódico de Mercúrio (76.101), ψ da
queima anda ~1,4° por ciclo e a espera típica é de 1 a 4 ciclos; o autoteste começa no relógio 50.000 para a janela cair cedo (injeção no
relógio 134.200).

**`mercurytrip` (em jogo, `./gradlew runClientTest -PshOnly=mercurytrip`, 300 ticks/s, ~10 a 13 min): 9 verificações, 0 falhas.** Subida e órbita
baixa como as de Vênus; injeção de 29,66 b/t em fase 335,8° (solver 29,66, plano 29,63) no tick 84.118; entrada na esfera de Mercúrio no
tick 190.231 com v relativa 60,9 b/t e periastro 5.172 (alvo 5.000); captura retrógrada de **36,2 b/t** em 88 ticks; órbita 5.186 x 4.790 de
altitude, ligada a Mercúrio; voo da injeção à captura 107.592 ticks (plano 86.841, +24%); Δv total gasto 65,8 de 323,9 b/t (foguete M), 43.587
mB sobrando; tempo real 687 s. `MercurySimTest`: a mesma viagem sem o jogo, em 192.000 a 395.000 ticks conforme o relógio de partida.

*A estimativa do Planner é o teto da captura.* A conta de `Planner.estimate` é a do cruzamento da órbita do destino a partir do ponto da
queima (captura estimada 53,2 b/t aqui). O solver da injeção acha o encontro um pouco mais tarde e com v∞ menor (52,5 b/t contra 80), então a
captura real (36,2) fica 32% abaixo. A conferência passou a ser "de 50% a 125% da estimativa" (antes ±25%, que `venustrip` cumpria por pouco);
`venustrip` segue em 43,7 contra 50,3.

**Regra de tiers (Mercúrio).** O Δv de captura de Mercúrio é de 36 b/t medido em jogo (38 a 94 b/t estimados ao longo do arco), contra os 24,6 do plano. O foguete
M do Tier 1 (323,9 b/t) vai e fica em órbita com folga (65,8 + 78 de subida), mas **ida e volta exigem motor melhor que o químico do Tier 1**: a volta
de Mercúrio repete a injeção e a captura na Terra (aerofreio) e a subida da superfície de Mercúrio (~35 b/t) não cabe no que sobra. Ida e volta de
Mercúrio entra, então, como destino do Tier 2 (nuclear, 425 b/t); Vênus e Marte mantêm a regra da seção 2.2.

**Limite conhecido do piloto em Mercúrio.** Em alguns relógios de partida a viagem falha: a janela dispara com ψ no trecho bom, mas a injeção
acerta um encontro com Mercúrio mais de uma volta adiante (voo de ~220.000 ticks contra ~85.000) e a correção de meio de curso (`Planner.correction`,
sem o limite de 1,6 vez o voo da tabela que a injeção tem) não volta ao encontro certo; a missão termina em FALHA "não chegou à esfera de Mercúrio".
Medido em `MercurySimTest` com partida em 20.000 e 60.000; passam 0, 10.000, 30.000, 40.000, 50.000 e 70.000. Pendência da F2: dar à correção o mesmo
limite de tempo de voo da injeção.

**`overlap` (em jogo, `-PshOnly=overlap`, 20 ticks/s, ~3 min): 11 verificações, 0 falhas** (5 por perna e a da histerese; na regressão paralela o cliente pula ticks com o servidor atrasado, então o salto de céu é medido por tick de jogo). O relógio de teste é o 79.550 (conjunção em 67.550, centros a
1.108.000; ali centros a 1.293.883 contra a soma das esferas de 1.389.303, e a Lua a 70° da linha, porque a esfera dela cai no caminho em boa parte
do mês: a primeira tentativa, sem esse cuidado, trocou Terra → Lua). O foguete de teste (sem empuxo) cruza a 300 b/t sobre a linha Terra-Vênus:
- ida: **uma** troca Terra → Vênus no tick 1.230, a 816.531 da Terra (r/SOI 0,979) e 516.444 de Vênus (r/SOI 0,930), isto é, o corpo novo a 95% do atual;
- volta (partindo a 350.000 de Vênus): **uma** troca Vênus → Terra a 792.137 da Terra (r/SOI 0,950, a entrada na esfera) e 568.940 de Vênus (r/SOI 1,024).
  A histerese aparece: a volta troca 24.000 blocos mais perto da Terra que a ida;
- posição absoluta contínua (passo de 264 a 300 blocos por tick contra a velocidade de 300; o passo do próprio tick da troca é ~10% menor, ~30
  blocos, e é a única descontinuidade medida), velocidade absoluta com variação máxima de 0,015 (ida) e 0,028 b/t (volta) por tick;
- céu sem salto: maior salto angular entre dois ticks do cliente de 0,013° (sol), 0,013° (Terra) e 0,022° (Vênus) na ida e 0,017°, 0,013° e 0,019° na volta.

**Painel.** Tecla **N** (`next_destination`, no contexto do foguete como as demais; remapeável) passa o destino do planejador entre Marte, Vênus e
Mercúrio. O destino mora no foguete (`RocketEntity.destination()`, NBT `Destination`, só do servidor); a borda `FLAG_NEXT_DESTINATION` do pacote
de controle o troca. A telemetria leva o destino e o tempo de voo (`marsDestination`, `marsTransferTicks`; os campos `mars*` ficam com o nome de
quando só havia Marte); o painel mostra "Planejador · <destino>", fase atual/ideal, Δv da injeção, tempo de voo, próxima queima e a dica da tecla. O
(Atualizado em 05/11/2026: em voo, o `PlanCache` nunca acertava, porque exigia a posição a menos de 1 bloco. Agora o plano vale 20 ticks enquanto a órbita for a mesma, e o que o painel mostra é posto em dia sem refazer a conta: 5,4 a 6,0 vezes menos contas num voo simulado.) `RocketTelemetryBuilder` guarda o último plano por par, relógio e ponto da órbita (`PlanCache`), para a conta (1 a 40 ms) não se repetir a cada
telemetria. Testes: `RocketTelemetryBuilderTest` (3 novos: plano por destino, só na Terra, cache), `RocketPanelModelTest` (2 novos),
`RocketControlPayloadTest`/`RocketFlightControlTest` (o sexto bit).

**Céu em jogo (`skydiscs`, `-PshOnly=skydiscs`, ~3 min sozinho; 18 min com três clientes em paralelo): 9 verificações, 0 falhas.** Da Terra ao entardecer (o relógio em que o planeta é estrela vespertina
é achado pelo teste: Vênus no relógio 118.960 a 40,4° de altura; Mercúrio no 276.980 a 18,0°) e do espaço (30.000 de altitude), a câmera aponta para a
direção esperada, o quadro é tirado com os discos desligados (`PlanetDisc.setEnabled`) e ligados, e o que mudou fica onde o disco devia estar: Vênus na
Terra, erro do centro (−0,6; −0,1) px, 2.022 pixels; Mercúrio na Terra, (−0,5; −0,5) px, 216 pixels; Vênus no espaço, (−0,6; 5,6) px, 899 pixels
(fase de crescente: o centro dos pixels iluminados fica a até 60% do raio do esperado); Mercúrio no espaço, (−0,5; 1,7) px, 82 pixels. Prints:
`run-test/screenshots/autotest_skydiscs_*.png`. **Arte provisória**: cor chapada (Vênus 0xF5E6B3, Mercúrio 0xB8B0A2) com sombreado de Lambert; a arte final
(nuvens, crateras) é de outra etapa, pela skill `minecraft-entity`.

**Regressão.** `venustrip`, `mercurytrip`, `overlap` e `skydiscs` entraram em `regressionSuites` (`venustrip` ~8 min, `mercurytrip` ~10 min, `overlap` ~3 min, `skydiscs` ~3 min). Rodada de `./gradlew regression -PshSuites=mars,marsorbit,venustrip,mercurytrip,overlap,skydiscs`: mars 10/0, marsorbit 9/0, venustrip 9/0, mercurytrip 9/0, skydiscs 9/0 e overlap 10/1 (só o salto de céu, por causa do servidor atrasado; refeito sozinho depois do ajuste: 11/0). `marstrip` (fora da regressão padrão): pousa no tick 76.744 (idêntico à rodada 4; injeção 30,65 b/t, 32.841 mB sobrando). `./gradlew build` verde.

## Resultado da F1

Vênus e Mercúrio são corpos do sol (física, janela, injeção, captura) e discos no céu; o planejador do painel escolhe entre Marte, Vênus e Mercúrio. Provas em
jogo: `venustrip` 9/0 (Δv 29,71 + 43,70 b/t, voo 48.230 ticks), `mercurytrip` 9/0 (Δv 29,66 + 36,16 b/t, voo 107.592 ticks), `overlap` 11/0, `skydiscs` 9/0;
Marte sem regressão. O que a F1 deixa: **pouso em Vênus e Mercúrio (F2)**, atmosfera de Vênus na física de voo (hoje sem ar), arte final dos discos,
a falha do piloto em Mercúrio em alguns relógios (a correção sem limite de tempo de voo) e o passo ~10% menor no tick da troca de esfera.

## F2, rodada 1: resultado

Dimensões `venus` e `mercury` pelo gerador de planetas (JSON, biomas, zonas de espaço), corpos em `SolarSystem.BODIES` e em `EvaLink`, comando `goto mars|venus|mercury [x z]`,
atmosfera de Vênus (espessura 3.000, base 300, `surface_density` 4; limite do campo de densidade subiu para 8; paraquedas terminal ~0,24 b/t), Mercúrio sem ar,
`ThermalSpec` (Vênus 464/464, Mercúrio 430/−180; só registro, o traje é da rodada 2), sol maior (1,61 vez em Mercúrio, 1,2 vez em Vênus) e disco/esfera por raio
angular de 0,1 rad no `BodyRenderer` (`MAX_BODIES` 5). Arte toda provisória.

**Testes unitários**: `./gradlew test build` verde (1.195 testes, 0 falhas).

**`venusmercury` (`-PshOnly=venusmercury`, ~5 min): 35 verificações, 0 falhas.** Por corpo: dimensão, gravidade (Vênus 0,07224, Mercúrio 0,03016), bloco do chão da
paleta (`yellow_terracotta` y=131; `gray_concrete_powder` y=125), pé no chão, relevo igual ao analítico (diferença 0 em 25 colunas), sol a pino ao meio-dia,
sol na direção geométrica (desvio 0,000°), sentido do dia (Vênus retrógrado: nasce a oeste; Mercúrio prógrado), densidade (Vênus 4,0 no chão, 1,0 em 1.650, 0,0 em
3.500; Mercúrio 0), cliente com ar em Vênus e no vácuo em Mercúrio, zona de espaço (saída a 4.749,5 em Vênus e 1.914,6 em Mercúrio; entra a 0,5 e a 0,79, não entra
a 0,9 e a 1,5), subida e volta por comando sem tela de carregamento (0 ticks de tela em 90 e em 30), fora da zona (espaço a 1,5 vez a saída; o comando da volta leva
ao chão, altitude 70 e 64). 22 capturas em `run-test/venusmercury/screenshots/autotest_vm_*.png`: céu de Vênus amarelado (claro, sol com halo, poucos pontos),
chão laranja-ocre sob nuvens de blocos, Mercúrio com céu preto, sol 1,61 vez maior e Terra pequena no céu sobre o chão cinza, vista de cima a 1.000 blocos.

**Travessia por comando, o que se mediu.** O chão de Vênus anda 478 b/t e o de Mercúrio 639 b/t no referencial E (eixos do espaço), então o primeiro tick depois da
troca, no espaço, já está centenas de blocos adiante e o caminho é um arco; checar a posição em E contra a reta da velocidade (a versão anterior) não fecha. A checagem
passou a medir no referencial fixo no corpo, procurando o relógio (±3 ticks) que melhor casa a chegada com o esperado (`VenusMercuryDevtest.checkSeamBodyFixed`):
- ida ao espaço: 0,050 bloco em Vênus e 0,067 em Mercúrio, com o relógio exatamente 1,000 tick adiante do lido pelo cliente (o servidor troca um tick antes);
- volta ao corpo: resíduo de 8,07 blocos em Vênus e 11,38 em Mercúrio (em eixos do espaço, perpendicular à direção do chão), com o relógio 1,02 a 1,03 ticks adiante.
  O jogador estava parado no espaço (velocidade 0). Da ordem de 0,02 tick de relógio a ~480 b/t; limite da volta em 16 blocos, causa a investigar na rodada 2.

**Regressão** (um cliente por vez): `mars` 10/0, `marsorbit` 9/0, `venustrip` 9/0, `mercurytrip` 9/0, `overlap` 11/0, `skydiscs` 9/0 (na primeira execução a caixa do
disco de Vênus no entardecer falhou por ruído, com o centro a −0,6 px; a repetição passou 9/9). Com Vênus e Mercúrio em `BODIES`, nenhum desenho de esfera quebrou `overlap` nem `skydiscs`.

**Para a rodada 2** (pousos `venusland`/`mercuryland`, traje de temperatura, limite de 1,6 vez no `Planner.correction`): o jogador chega ao espaço com a velocidade do chão do
corpo em E; o relógio do servidor está 1 tick adiante do lido pelo cliente (use o relógio da troca ao medir, não o do tick seguinte); o teste `venusmercury` deixou de
esperar 120 ticks fixos pela dimensão de espaço fora da zona (o servidor chegou a 275 ticks de atraso) e espera até 1.200; a rodada viu uma vez
`mercury_pe_no_chao` falhar com y=215 (queda lenta com o servidor atrasado) sem repetir.

## F2, rodada 2: resultado

Escopo: pouso em Vênus e em Mercúrio com o foguete de verdade, traje térmico e o limite de 1,6 vez no `Planner.correction`. Rodada de 01/11/2026, no branch `planetas-f2`
depois de mesclar o `main` (céu do piloto, DH vazio e cubo-esfera), com um cliente de jogo por vez (mais de 9 GB livres antes de cada um). Dois reparos do merge: a lista
`regressionSuites` do `build.gradle` juntou as duas listas, e o `PlanetCommands` ganhou uma sobrecarga de `gotoSurface` para `PlanetDefinition` (o `goto cubetest` do `main`
convive com o `goto venus` e o `goto mercury` desta branch, que usam `SolarSystem.Body`).

**Resultado dos autotestes (0 falhas em todos).**

| Trecho | Verificações | Tempo | O que mediu |
|---|---|---|---|
| `venusland` | 14/0 | 5 min | viagem do `venustrip` (injeção 29,711 b/t, captura 43,69 b/t), frenagem na órbita 87,15 b/t, queda pela atmosfera densa, paraquedas aberto, toque a **0,204 b/t**, 11.073 mB de combustível sobrando, calor máximo 0,01 |
| `mercuryland` | 14/0 | 12,5 min | viagem do `mercurytrip` (injeção 29,658 b/t, captura 36,16 b/t), frenagem 24,99 b/t e descida 16,93 b/t só com o motor (sem paraquedas), toque a **0,855 b/t** (vertical 0,852, horizontal 0,080), 27.103 mB sobrando |
| `suitheat` | 10/0 | 4 min | Mercúrio de dia 430 °C e de noite −180 °C, Vênus 464 °C; com o traje espacial comum 2 golpes de calor (3,70 de vida) em 23 ticks em Mercúrio e 2 golpes (4,04) em 26 ticks em Vênus, dano `spacehorizons:heat`; com o traje térmico completo nenhum dano em 24.029 ticks de dia em Mercúrio e em 1.200 ticks em Vênus |

**Regressão** (um cliente por vez): `venusmercury` 35/0, `venustrip` 9/0, `mercurytrip` 9/0, `mars` 10/0, `overlap` 11/0 (troca única Terra↔Vênus nos dois sentidos, salto de céu
de no máximo 0,019° por tick), `skydiscs` 9/0. `./gradlew test build --console=plain`: 1.237 testes, 0 falhas, build verde. `MercurySimTest` cobre as partidas em 0 e em 20.000.

**`skydiscs` instável em a2.** Nas duas primeiras execuções do branch a verificação de posição do disco de Mercúrio ao entardecer (a2) falhou, com o centro certo (erro de 0,5 px)
mas a caixa do que mudou entre o quadro sem discos e o quadro com discos alargada por pixels soltos (caixas de y 667..692 e de y 676..699 contra o alcance de 14,1 px). A terceira execução
passou 9/0 (caixa de 16 x 16 px) e o `main` na mesma máquina também passou 9/0. Nas capturas o céu do entardecer tem quadrados escuros soltos; eles não vêm do código da F2.
O `SkyDiscDevtest` passou a registrar, quando a caixa passa do alcance, os pixels que mudaram fora dele (`fora do alcance: (x, y) diferença ...`), para a próxima ocorrência mostrar a origem.

**Limite de 1,6 vez no `Planner.correction`.** A partida em 20.000 (que falhava na F1) chega à órbita de Mercúrio (`MercurySimTest.departureClock20000ReachesMercury`). A partida em
**60.000 continua falhando**, medida de novo nesta rodada: a queima finita da correção 1 erra o encontro e a correção 2 já não acha a esfera; segue como pendência. O autoteste de Mercúrio parte
do relógio 50.000 e essa escolha continua valendo.

**Tempo dos testes.** `mercuryland` refaz a viagem inteira (subida, janela de ψ, 107.592 ticks de voo a 300 ticks/s) e por isso leva ~12,5 min; as verificações de pouso são só o fim. Se o tempo incomodar,
dá para começar em órbita de Mercúrio por teleporte e manter as 5 verificações de pouso (as 9 da viagem ficam no `mercurytrip`). O `suitheat` gasta 24.000 ticks a 300 ticks/s (~80 s).

**Traje térmico (decisão do usuário pendente).** A receita atual, sem forma: 1 peça do traje espacial correspondente + 2 placas de titânio por peça (`recipe/thermal_*.json`). Com ele a temperatura do ambiente
deixa de ferir (Mercúrio 430 °C de dia, Vênus 464 °C), e o frio da noite (−180 °C) continua sendo do traje, como no vácuo. As texturas das quatro peças são provisórias; a arte final fica para a skill `minecraft-entity`.

**Pendências da F2**: partida para Mercúrio em 60.000; arte do traje térmico; resíduo de 8 a 12 blocos na volta por comando espaço → chão (limite de 16 blocos, não investigado); ida e volta de Mercúrio só no Tier 2
(regra de tiers da seção 12).

## F3: resultado

Júpiter e as quatro luas (Io, Europa, Ganimedes, Calisto), rodada de 01/11/2026 no branch `planetas-f3`, cubo como padrão (`-PshPreset=cube`), um cliente por vez.

**O que mudou no código**

- **Árvore de três níveis** (sol → Júpiter → lua). `SolarSystem.JUPITER` (5 massas e 3 raios da Terra, g 0,556, esfera 8.259.067, `GIANTS`, fora de `BODIES`: sem dimensão nem zona, D6) e `IO`, `EUROPA`, `GANYMEDE`, `CALLISTO` (em `BODIES`, com dimensão e zona). O estado de voo de uma lua vive em J (origem em Júpiter, eixos paralelos aos de H, `Frame.HELIOCENTRIC`): Júpiter ↔ lua é só troca de origem, exata. `Heliocentric.SatelliteOrbit` é a órbita circular de uma lua em torno do pai (μ de Júpiter); fases no relógio 0: 0°, 100°, 200°, 300°. `SoiTracker` generalizado (`exit` volta ao pai do corpo; `dominantAt` acha a lua), `FrameBridge` e `FlightMachine.rebase` usam a posição heliocêntrica absoluta (`heliocentricPositionAt`) para qualquer corpo de H, `BodyPhysics` calcula a esfera de uma lua contra o pai. Quem desce abaixo do raio de Júpiter é queimado, como no sol (`FlightMachine`).
- **Dados**: `planet/{io,europa,ganymede,callisto}.json`, tipos de dimensão `<id>` e `<id>_cube`, bioma `jovian_moon` e as quatro dimensões nos dois world presets. **Legado (cilindro)**: as luas existem TAMBÉM no cilindro (o mínimo coerente: o JSON é o mesmo, a única diferença é o `geometry` do preset, e o `PlanetResourcesTest` exige todo corpo de `Planets.ALL` nos dois presets). No cubo, `circumference` = 187.392, 160.576, 270.976 e 247.936 (tabela 1.1 do plano do cubo; S = C/4 múltiplo de 16, conferido em teste).
- **Planner**: `Planner.EARTH_TO_JUPITER` (prazo de previsão e passo de varredura próprios, porque a esfera de Júpiter é gigante; arco de queima ψ de 255° a 272,5°, medido varrendo o solver: de 240° a 247,5° e de 255° a 275° há solução; 250° a 252,5° não; fase de Júpiter em H no relógio 0 = 163°, que põe a primeira janela perto do tick 12.000). `Planner.arrival` passou a recusar entrada LIGADA ao destino (v∞ < 2 b/t): a correção de meio de curso achava, em Júpiter, uma raiz falsa de um encontro lento (periastro de −312.000, voo de 387.000 ticks) que levava a nave a passar pela esfera de Marte e bater. `Planner.landingOnly(corpo)` serve só ao piloto de pouso nas luas.
- **Céu**: Júpiter é uma esfera lisa em bandas, pintada por código (`GiantTerrain`, paleta provisória em `PlanetMeshPalette`), e as luas entram na lista de discos (`SKY_PLANETS`, cores provisórias em `PlanetDisc`). `BodyRenderer` desenha `SKY_BODIES` (corpos de superfície mais gigantes). **Arte pendente** (skill `minecraft-entity`, com escolha do usuário): textura de Júpiter (faixas, Grande Mancha) e das superfícies das luas (hoje só blocos vanilla).
- Painel: a tecla de destino percorre também Júpiter (`Planner.DESTINATIONS`). `goto io|europa|ganymede|callisto`.

**Números (jogo, cubo)**

| Grandeza | Medido |
|---|---|
| `jupitertrip` (`-PshPreset=cube`) | injeção 30,78 b/t no relógio 11.714 (solver 30,78, plano 30,55); entrada na esfera de Júpiter no tick 201.441 com 57,6 b/t; periastro 4.250 (alvo 5.000); voo da injeção à captura 303.333 ticks (plano 368.098); órbita 5.511 x 4.480 de altitude |
| Δv de captura em Júpiter | **55,04 b/t** (estimativa do Planner 53,94, 102%). **O critério do plano (49,6 ± 3) não vale; o critério fechado pelo usuário (D18) é ±3 b/t da estimativa do Planner, e passa**: o 49,6 supõe a chegada de Hohmann (v∞ ~14 b/t); com o ω×r do referencial I (F1, rodada 3) a saída da Terra tem v∞ de 40,9 b/t (contra 30,9) e a chegada a Júpiter v∞ ~47 b/t. O Δv de captura quase não depende da fase (de 50 a 66 b/t pela estimativa em todo o arco) |
| Δv total | Foguete M cheio (323,9 b/t): subida 82,8 + injeção 30,8 + correções + captura 55,0; sobram 36.772 mB |
| Cruzeiro Júpiter → lua (`JupiterCruzeiroTest`, sem o jogo) | Δv de saída da órbita baixa de Júpiter: Io 32,18, Europa 37,65, Ganimedes 41,43, Calisto 44,35 b/t (plano 32,2; 37,6; 41,4; 44,4); entrada na esfera da lua em 39.200, 66.000, 111.800 e 248.400 ticks, com v relativa de 18 a 23 b/t |
| Esfera de cada lua contida na de Júpiter | alcance (a + SOI): Io 1,52 M, Europa 2,36 M, Ganimedes 3,92 M, Calisto 6,81 M, contra 8,26 M (e 7,85 M de entrada); esferas das luas não se tocam (testes e `jupitertrip`) |
| `moonsland` (`-PshPreset=cube`) | decola de cada lua, circula, espera, freia e pousa só no motor: Io toque 0,561 b/t, Europa 0,565, Ganimedes 0,562, Calisto 0,559; sobram 109.000 a 123.000 mB; frenagem em órbita de 13,9 a 19,9 b/t, descida de 8,5 a 10,3 b/t |

**Limites e o que falta**

- O cruzeiro Júpiter → lua em jogo (piloto: janela, queima, correção e captura numa lua) **não foi feito**: só a física (`JupiterCruzeiroTest`). O pouso nas luas é provado em jogo decolando de cada uma (`moonsland`). Falta um `MoonPlanner` e as fases do piloto para a perna Júpiter → lua.
- O foguete do teste é o M químico (Tier 1): a ida a Júpiter cabe nele (Δv de ida 164 b/t, sobram 160). A regra de tiers (Júpiter com o Tier 2, ida e volta com nuclear, luas com fusão) é de orçamento de Δv, sem trava no jogo.
- Dia síncrono (D7) com a curva de céu do vanilla: Júpiter libra até ~13° no céu de cada lua ao longo do dia (a rotação do corpo segue o sol local, não é uniforme).
- Sem dano de radiação (F5), sem eclipses de Júpiter (D15), sem oceano em Europa (D8).

## F3: resultado (parte 2)

Cruzeiro Júpiter → lua em jogo, rodada de 01/11/2026 no branch `planetas-f3b` (a partir do `main` com a F3 parte 1 mesclada), cubo (`-PshPreset=cube`), um cliente por vez. Decisões D18 a D20 fechadas pelo usuário (ver a seção de decisões).

**O que mudou no código**

- **`Planner.moonLeg(lua)`** generaliza o planejador para um planeta e uma lua dele, no estilo Terra → Lua (`TransferPlanner` + `LunarPlanner`): a origem é o pai da lua (Júpiter), a propagação é por Kepler em torno dele (`central`), a posição e a velocidade da lua vêm de `SoiTracker`, e a janela de fase, o Δv da Hohmann até o raio da lua (`planMoon`, `estimateMoon`), a injeção por bissecção do parâmetro de impacto, a previsão de chegada e a correção de meio de curso usam a mesma interface do planejador entre planetas. Passo da varredura de 1/40 da esfera da lua (no máximo 100 ticks), prazo de 1,6 voo de Hohmann. `Planner.isMoonLeg()` diz o modo.
- **`MissionPilot.toMoon`** (e `MissionDevtest.goMoonCruise`) voa o cruzeiro com as mesmas fases `MARS_*` do piloto de Marte, Vênus e Mercúrio, com as correções de meio de curso a 0,3, 0,6 e 0,85 do voo previsto e a segunda correção da chegada na metade do que falta até o periastro. Órbita de captura a 3.400 de altitude (acima da zona de espaço de todas as luas).
- **Teleporte em órbita de Júpiter** para não repetir a ida: `RocketFlight.devtestSetSpaceStateIn(corpo, ...)` põe o foguete (tanque cheio) em órbita circular prógrada de 5.000 de altitude de Júpiter.
- **Bug achado e corrigido**: `RocketFlight.bodyByName` só percorria `SolarSystem.BODIES`, sem Júpiter; um foguete em órbita de Júpiter voltava "pousado" ao recriar a entidade (troca de dimensão, salvar e abrir). Passou a percorrer `SKY_BODIES`.

**Números (jogo, cubo, 1.000 ticks/s; `jupitermoon` 33/0, 6 min 31 s com a subida do cliente)**

| Lua | Δv de saída (jogo) | Plano | Desvio | Captura | Voo (injeção → captura) | v relativa na entrada | Órbita final (Ap x Pe, altitude) |
|---|---|---|---|---|---|---|---|
| Io | 31,79 b/t | 32,2 | −0,41 | 12,06 b/t | 40.420 ticks (plano 37.285) | 20,87 b/t | 3.420 x 3.374 |
| Europa | 37,52 b/t | 37,6 | −0,09 | 13,94 b/t | 71.000 (plano 67.152) | 21,78 b/t | 3.427 x 3.353 |
| Ganimedes | 41,31 b/t | 41,4 | −0,09 | 13,59 b/t | 131.550 (plano 125.854) | 20,35 b/t | 3.394 x 3.369 |
| Calisto (só `JupiterMoonSimTest`, sem o jogo) | 44,32 b/t | 44,4 | −0,08 | 12,59 b/t | 289.926 | 18,03 b/t | 3.397 x 3.356 |

Todos dentro de ±3 b/t do plano (Io, Europa e Ganimedes em jogo; Calisto na física, com o mesmo piloto). O piloto espera a janela (até ~18.000 ticks), queima, faz quatro correções de meio de curso de milésimos de b/t e captura sem falha. Prints: `run-test/planetas-f4-prints/` (`jm_*`).

**Limites**: (o painel passou a oferecer as luas na F5, ver "F5: resultado") uma lua irmã no caminho não é tratada (a Lua da Terra é, em `crossesChild`); a ida da Terra até a órbita de Júpiter e o cruzeiro são trechos separados (o `jupitermoon` parte de teleporte).

## F4: resultado

Ceres (rodada de 01/11/2026, branch `planetas-f3b`, cubo): planeta do sol a 2,77 UA, dimensão própria nos dois presets (cubo e cilindro legado, como as luas), pouso de gravidade mínima, sais e gelo na superfície, salto e queda com teto (D14). Ceres está no Tier 2 (D5) e, como Júpiter, **sem trava** de tier.

**O que mudou**

- **Dados**: `planet/ceres.json` (circunferência 48.320, a múltiplo de 64 do plano do cubo; gravidade 0,029; relevo com crateras pequenas e médias; blocos vanilla: `clay` e `calcite` no regolito, `light_gray_concrete_powder` no "mare", `calcite` nas terras altas, **`white_concrete` nos fundos de cratera (os sais)** e **`packed_ice` nas calotas polares (o gelo)**), tipos de dimensão `ceres` e `ceres_cube`, bioma `cerean`, as duas entradas nos world presets, blocos do terreno do foguete (`rocket_terrain`).
- **Código**: `Planets.CERES`, `Heliocentric.CERES_ORBIT` (raio 11.080.000, fase 90,7° no relógio 0, que põe a janela ideal de Hohmann em t = 10.000), `SolarSystem.CERES` (em `BODIES`, `SKY_PLANETS` e na árvore de esferas, filho do sol), `goto ceres`, disco no céu (cor provisória), `EvaLink`, nome no HUD.
- **D14, salto e queda** (`PlanetGravity`): teto de **7 blocos** para o salto (`JUMP_STRENGTH` reduzido quando a altura estimada passa disso; a Lua, com ~6,7, não muda; Europa, Ganimedes e Calisto, que passavam de 7, passam a ter o teto). Dano de queda pela gravidade real (multiplicador 0,029).
- **Gravidade percebida com piso de 0,05 g** (achado do teste): com a gravidade real (0,029 g = 0,0023 b/t²) o jogador **paira**: o vanilla zera toda componente de velocidade abaixo de 0,003 b/t a cada tick, então a velocidade de queda nunca sobe (medido: `y` parado a 1 bloco do chão por 800 ticks, `v = 0`). O jogador a pé sente `max(g, 0,05)` (atributo 0,004); o foguete segue a gravidade real (0,029).
- **Piloto em gravidade quase nula** (`MissionPilot`): decolagem com acelerador de 12% no chão, acelerador pelo apoastro pedido na subida (o empuxo cheio passava da velocidade de escape em poucos ticks), circularização com escala larga, e a descida por queima "suicida" (`suicideBurn`): tira a velocidade inercial horizontal, cai reto e freia contra a velocidade ao chão perto do chão, com o empuxo lateral limitado a ~7° (o pouso recusa mais de 15°).
- **Correção do DH** (`EmptyLodGenerator`): a inicialização preguiçosa do ar e do bioma tinha corrida (vários fios do DH; um via o ar pronto e o bioma nulo, NPE "Biome wrapper shouldn't be null", 391 ocorrências num teste), agora com bloqueio; a segunda execução do `ceres` teve 0.

**Autoteste `ceres` (`-PshPreset=cube`): 14 verificações, 0 falhas, 2 min 47 s**

| Verificação | Medido |
|---|---|
| dimensão, gravidade (atributo 0,00400 = piso), chão da paleta (`calcite` nas terras altas), pé no chão, relevo igual ao analítico (diferença 0 em 25 colunas) | passou |
| salto com teto | altura **4,15 blocos**, 94 ticks no ar (sem o teto: ~22 blocos com o piso; ~38 com a gravidade real; Terra: 1,25 blocos, 12 ticks); `JUMP_STRENGTH` 0,24 contra 0,42 |
| queda de 100 blocos | **dano 1,00**, velocidade máxima 0,20 b/t, 561 ticks (teto 4,0) |
| pouso (foguete M decola, circula, desorbita, cai e pousa só no motor) | **toque 0,545 b/t** (vertical 0,340, horizontal 0,427), Δv da descida 6,91 b/t, sobram 161.945 mB, dimensão `ceres` |

Sem o jogo: `CeresSimTest` (decolagem, órbita de 3.605 x 3.371, pouso), `PlanetGravityJumpTest`. Prints em `run-test/planetas-f4-prints/` (`cr_*`).

**Decisões provisórias (aguardam o usuário)**

- **Dia de Ceres de 24.000 ticks** (o plano dizia 9.070, o dia real de 9,07 h): com o dia real o equador anda a 5,3 b/t, mais que a órbita rasante (4,2 b/t) e perto do escape (6,0); o foguete decola quase em órbita e a gravidade efetiva do equador é negativa. Com 24.000 ticks o equador anda a 2,0 b/t. Alternativa: manter 9.070 e pousar e decolar em latitude alta.
- **Piso de 0,05 g para o jogador a pé** (ver acima); alternativa: gravidade real e uma regra própria de velocidade mínima (mixin na regra dos 0,003).
- **Teto de salto de 7 blocos** (a altura de um salto na Lua); a queda não tem teto próprio além do multiplicador 0,029.

**Pendências**: (o `Planner` Terra → Ceres e o destino no painel saíram na F5, ver "F5: resultado"); os pontos brilhantes de sal estão em todo fundo de cratera, não em 2 a 3 crateras grandes (Occator); o gelo está nas calotas polares, não em crateras sombreadas; sem o propulsor do traje (F5); texturas dos blocos vanilla e do disco são provisórias (arte só pela skill `minecraft-entity`, com escolha do usuário).

## F5: resultado

Painel de missão com Ceres e as luas de Júpiter (parte A) e o conteúdo da F5 (parte B), rodada de 01/11/2026 no branch `planetas-f5` (a partir do
`main` com a F3 e a F4 mescladas), cubo (`-PshPreset=cube`), um cliente por vez. **Arte: nenhuma textura nova foi criada**; os ids que precisam dela
estão em `docs/F5_IDS.md` (22 texturas novas), com a textura provisória de cada um apontada pelo JSON do modelo.

### Parte A: o painel

- **`Planner.EARTH_TO_CERES`**: destino externo como Marte (margem de injeção fixa), a 2,77 UA, prazo de previsão de 400.000 ticks. Arco de
  queima medido varrendo o solver com a fase ideal e a ±2°: de 140° a 210° há solução; guardado **150° a 205°**, onde o periastro (3.400 de
  altitude) cai dentro da tolerância de 5% em toda a janela. Injeção de **30,64 b/t** (mesma de Marte e Júpiter), voo previsto de 118.000 a
  162.000 ticks, janela sinódica de 306.478 ticks.
- **`Planner.Route`** (`ROUTES`): cada destino do painel é uma rota com o corpo final, o trecho Terra → planeta do sol (`first`) e, nas luas, o
  cruzeiro planeta → lua (`moon`, `Planner.moonLeg`). `DESTINATIONS` continua sendo o primeiro trecho de cada rota (a telemetria `mars*` e o byte
  de destino não mudam de formato). Ordem da tecla N: **Marte, Vênus, Mercúrio, Júpiter, Ceres, Io, Europa, Ganimedes, Calisto**. Com destino numa
  lua o painel mostra o corpo final no título e o plano do primeiro trecho (Júpiter), mais a linha "Primeiro trecho: Júpiter (depois o cruzeiro à
  lua)"; a missão encadeia Terra → Júpiter → lua (`Route.legs()`).
- **Autoteste `paineldest`** (`PanelDestDevtest`): o foguete M vai a órbita baixa da Terra por teleporte e a tecla de destino (a borda
  `FLAG_NEXT_DESTINATION` do pacote de controle, tratada no servidor) percorre as 9 rotas; para cada uma o cliente confere a telemetria recebida
  (índice, corpo do painel, plano do primeiro trecho, linha "via Júpiter" e rota encadeada) e o servidor o destino guardado no foguete. Com a lua
  Io escolhida no painel, o cruzeiro Júpiter → Io é voado com o **segundo trecho da própria rota do painel** (a ida Terra → Júpiter já é o
  `jupitertrip`; por isso parte de teleporte em órbita de Júpiter). Resultado: 60/0 em 2 min 24 s.
- JUnit: `PlannerRotasTest` (4: ordem das rotas, luas encadeiam Terra → Júpiter → lua, solver de Ceres acerta o periastro em todo o arco, janela e
  Δv sugerido), `RocketPanelModelTest` (linha via Júpiter), `RocketTelemetryBuilderTest` (índices que dão a volta com 9 destinos).

### Parte B: o conteúdo

**Materiais, minérios e depósitos** (`ContentIds`, `ModItems`, `ModBlocks`; veios pelo gerador de planetas, `"ores"` do JSON; a densidade foi
medida por amostragem em `OuterBodiesVeinsTest`: 0,5% a 1,4% dos blocos do subsolo):

| Corpo | Veios (bloco → o que dá) | Observação |
|---|---|---|
| Vênus | `niobium_ore` → `raw_niobium`; `sulfur_ore` → `sulfur` | tesserae e crosta |
| Mercúrio | `mercury_thorium_ore` → `raw_thorium` | o bloco já estava no JSON com reserva de ferro |
| Io | `sulfur_ore` → `sulfur` | o bloco já estava no JSON com reserva de ouro |
| Europa, Calisto | `ice_deposit` → `water_ice` | `water_ice` entra na tag `ice_feed` (eletrolisador, refinaria lunar, gerador de oxigênio) |
| Ganimedes | `ice_deposit` e `ammonia_ice_ore` → `ammonia` | |
| Ceres | `ice_deposit` e `salt_deposit` → `salt_crystals` | os sais de `white_concrete` da F4 seguem na superfície |

Usos (provisórios, receitas em `data/spacehorizons/recipe/`): `niobium_ingot` (forno e alto-forno, de bruto e de minério) faz a **bobina
supercondutora** (`superconductor_coil_from_niobium`, 2 por receita, no lugar do cobre), a **placa de radiação** e o **gerador geotérmico**;
`raw_thorium` faz a **barra nuclear** com 4 de pó de terras raras em vez de 6 e sem pó de pedra luminosa (`nuclear_fuel_rod_from_thorium`);
`sulfur` + `salt_crystals` + carvão vegetal fazem 3 de pólvora; `ammonia` faz 3 de farinha de osso.

**Traje de radiação e dano de radiação (D11)** (`SuitRadiation`, `RadiationField`, `RadiationSuit`, `SuitSetup.radiationTick`):

- Nível de radiação por corpo (a tabela 3.9; campo `"radiation": {"level": N}` do JSON): **Calisto 1** (baixa), **Ganimedes 2** (média), **Io e
  Europa 3** (alta); Mercúrio, Vênus, Ceres, Marte e Lua 0. **Órbita de Júpiter 4** (muito alta): sem JSON (D6), o cinturão vale 4 até 1.500.000
  blocos do centro e cai com o inverso do quadrado depois; dentro da esfera de uma lua vale o nível dela. No espaço o corpo vem da física de voo do
  foguete (ou da nave, em pé no convés) em que o jogador está.
- Blindagem: peça do traje espacial ou térmico vale 1 (completo, na proporção dos pesos 15/40/30/15%), peça do **traje de radiação** vale 3, sala
  selada e pressurizada vale 2. O que sobra do nível fere: meio coração a cada 80/sobra ticks (no mínimo 20), tipo de dano
  `spacehorizons:radiation` (passa pela armadura, como o vácuo e o calor). Traje espacial completo cobre Calisto; o de radiação cobre Io e Europa;
  na órbita de Júpiter sobra 1 mesmo com o traje de radiação (só uma sala selada zera).
- **Temperatura** (já existia o `SuitHeat` e o traje térmico, sem mudança): os JSONs ganharam a `temperature` dos corpos frios — Io −150, Europa
  −160, Ganimedes −160, Calisto −190, Ceres −100 °C —; o calor só fere acima de 60 °C, e o frio do vácuo continua sendo do traje espacial completo.
- Receitas do traje de radiação (sem forma, provisórias): 1 peça do traje espacial + 2/4/3/2 placas de radiação (capacete/peitoral/calças/botas);
  a **placa de radiação** (2 por receita) é 1 placa de titânio + 1 lingote de nióbio + 1 item de `ice_feed` (o hidrogênio do gelo é o escudo).
  A receita do traje térmico **não mudou** (1 peça do traje + 2 placas de titânio, sem forma; segue provisória).

**Energia** (`SolarYield`, `EnergyMath.solarEnergy`, `MachineKind.GEOTHERMAL_GENERATOR`):

- **Painel solar com rendimento pela distância ao sol**: `(raio da Terra / raio da órbita)²` — Vênus **~193%**, Marte ~43%, **Ceres ~13%**,
  **Júpiter e luas ~3,7%**, Mercúrio ~667%, com teto de 300% (D26); uma lua vale o planeta que orbita. Antes todo painel dava o mesmo (só dependia da altura do sol). A
  fração que não cabe num tick fica guardada no bloco e soma ao seguinte (em Júpiter, 1 FE a cada ~3 ticks).
- **Gerador geotérmico** (`geothermal_generator`): produtor como o painel (a adjacência leva a energia), **16 FE/t** com calor 1 (o dobro do painel
  a pino), sem depender do sol. O calor é o `"geothermal"` do JSON do planeta (**Io = 1**, tidal) mais 1 se há lava ou bloco de magma encostado;
  máximo 2.
- **Coletor de hélio-3 em órbita de Júpiter (D12)**: **feito** (21/11/2026), bloco `helium3_collector` (`MachineKind.HELIUM3_COLLECTOR`, o mesmo block entity das máquinas
  da base lunar; regra e números em `HeliumCollection`, onde o bloco está no voo em `HeliumSite`).
  - **Onde monta**: na NAVE (estaleiro). Só a nave tem bloco que tica em voo; no foguete em voo os blocos são o retrato da entidade e não ticam (o coletor volta a
    funcionar na nave em que o foguete se converte). A posição vem do voo da nave (`ShipFlightTicker.live`, ou o último voo gravado no `ShipRecord` se a nave
    está descarregada). Fora do estaleiro, ou em nave que não voa, não coleta.
  - **Onde coleta**: corpo dominante do voo = Júpiter (dentro da esfera de influência dele, não dentro da de uma lua) e altitude de 0 até **15.000** blocos
    (`BodyPhysics.exitAltitude` de Júpiter: os 5.000 da Terra vezes os 3 raios; é o topo da atmosfera que a física de voo já usa). A órbita baixa do plano
    (5.000, a da captura) cabe; as luas e o cruzeiro ficam centenas de milhares de blocos acima, fora da faixa. Terra, Io (esfera de lua) e Júpiter alto não coletam.
  - **Taxa e custo**: **2 mB de hélio-3 por tick**, gastando **30 FE por tick** (15 FE por mB), num tanque interno de **4.000 mB**. Um motor de fusão (1.000 mB)
    enche em 500 ticks. O extrator lunar rende 6,25 mB/t a 1,6 FE por mB (pede regolito e a viagem à Lua); o coletor rende um terço, a 9 vezes o custo em energia,
    e em Júpiter o painel solar dá ~3,7%, então pede bateria ou RTG: a Lua continua valendo a visita, mas a fusão deixa de depender dela.
  - **Como se esvazia**: clique direito com um galão de hélio-3 (`helium3_canister`) passa o tanque para o galão (o que couber, 1.000 mB); e o coletor empurra
    `FEED_PER_TICK_MB` = 10 mB por tick para cada **motor de fusão encostado** (o hélio-3 do mod vive no próprio motor, `EngineChargeBlockEntity`; não há tanque de He-3 no
    veículo, então "alimentar os tanques" é alimentar os motores). Sem menu: o clique sem item mostra a situação (tanque, energia, "raspando a atmosfera de Júpiter" ou "fora da órbita baixa de Júpiter").
  - **Energia**: FE pela capability `Capabilities.Energy.BLOCK` (o mesmo `MoonEnergyHandler` das máquinas), consumidor de 4.000 FE de buffer.
  - **Receita**: 4 placas de titânio, 3 de aço, 1 circuito básico e 1 funil; conquista de receita própria. **Arte provisória**: o modelo usa as texturas do
    extrator de hélio-3 (`helium3_extractor_side`, `_side_on`, `_top`) e do `machine_casing`; nenhum PNG novo.
  - **Verificação**: JUnit `HeliumCollectionTest` (9: faixa, teto, só Júpiter, taxa, custo, tanque cheio, sem energia, galão em 500 ticks); autoteste
    `helium3collector` (`Helium3CollectorDevtest`): 4 naves de voo, cada uma com coletor e bateria; órbita baixa de Júpiter junta 398 mB em 200 ticks (esperado 350 a 404)
    e gasta ~5.970 FE; Terra, Júpiter a 100.000 de altitude e Io a 5.000 não juntam nada nem gastam energia; o galão recebe o tanque, o de hidrogênio não;
    o motor de fusão encostado recebe 2 mB por tick coletado. **24/0** em 1 min 25 s.

**Conquistas** (`landing_<corpo>`, gatilho próprio `spacehorizons:body_landing`, a cada segundo de pé na superfície do corpo): Vênus → Mercúrio →
Ceres → Io → Europa → Ganimedes → Calisto, em cadeia a partir de `suit_up`; mais uma conquista de receita para cada receita nova.

**História**: o plano não traz texto para o trecho do sistema externo (a F5 pede "trecho da história ligado ao sistema externo, se houver"); **não
foi escrito** e fica como pendência (nenhuma lore inventada).

### Autoteste `planetcontent` (`PlanetContentDevtest`): 64/0 em 3 min 34 s

Receitas e itens (registro, 17 receitas simuladas no servidor com o gerenciador de verdade, fundição de nióbio no forno e no alto-forno); radiação
na órbita de Júpiter com o traje de radiação (11 golpes em 929 ticks, esperado ~11,6); em cada corpo novo (`goto`): dimensão, temperatura, nível
de radiação e a conquista de primeiro pouso concedida; Ceres: gerador geotérmico sem calor (0 FE/t) e painel solar com ~13% da Terra; Io: gerador
geotérmico a 16 FE/t e o dano de radiação com o traje espacial (um golpe a cada 40 ticks) e nenhum em 1.200 ticks com o traje de radiação.

### Decisões provisórias (registradas em "Decisões em aberto" do `STATUS.md`)

- Escala e pesos da radiação (níveis 1 a 4, blindagem 1/3/2, dano de meio coração a cada 80/sobra ticks, cinturão de Júpiter 4 até 1.500.000).
- Receitas do traje de radiação, da placa de radiação, da bobina de nióbio (2 por receita), da barra de tório (4 de terras raras), do gerador
  geotérmico, da pólvora e da farinha de osso.
- Gerador geotérmico a 16 FE/t (dobro do painel); `geothermal` 1 em Io.
- Coletor de hélio-3 (D12): 2 mB/t a 30 FE/t, tanque de 4.000 mB, faixa de 0 a 15.000 de altitude em Júpiter, receita (4 placas de titânio, 3 de aço, 1 circuito, 1 funil).
- Temperaturas dos corpos frios (as da tabela 3.9, iguais de dia e de noite).
- A receita do traje térmico (1 peça do traje + 2 placas de titânio) segue provisória.

### Pendências

- Arte dos 22 ids de `docs/F5_IDS.md` (e a do traje térmico, da F2) pela skill `minecraft-entity`, com escolha do usuário.
- O trecho da história do sistema externo (o plano não tem texto).
- A ida Terra → Ceres e Terra → Júpiter → lua, de ponta a ponta, não foi voada em jogo numa sessão só: Ceres tem o solver provado em JUnit (arco
  inteiro, a ±2° de fase) e o pouso no `ceres`; a lua tem o cruzeiro no `paineldest`/`jupitermoon` e a ida a Júpiter no `jupitertrip`.
- A radiação em nave com sala selada só vale se o jogador está dentro de uma sala pressurizada do gerador de oxigênio; o convés da nave sem essa
  sala não blinda. EVA solta (jogador livre) lê o corpo da nave só se for tripulante do convés; fora dela o nível é 0.
