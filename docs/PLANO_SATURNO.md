# Saturno e luas (D17): plano

Escrito em 23/11/2026. **Só plano**: nenhum código, JSON, textura nem teste foi tocado; as contas abaixo saem de fórmulas de Kepler com as constantes
do código (`Heliocentric`: μ do sol 4,3865e10, ano da Terra 240.000 ticks, órbita da Terra 4.000.000; `FlightConstants`: G0 0,08; `SolarSystem`:
μ da Terra 8,703e8, raio da Terra do mod 104.304, Júpiter com 5 massas e 3 raios da Terra). Segue o mesmo padrão com que Júpiter e as luas entraram
(`docs/PLANO_PLANETAS_DISTANTES.md`: seção 1, a tabela de esferas, D1 a D3 e D17, fases F3 a F5 e os resultados medidos). **Todo número de
transferência que o `Planner` medir em jogo prevalece sobre esta tabela**: onde a conta é estimativa, está marcado. Sem mexer em `Kepler.java` nem
em `Planner.java` (só lidos).

D17 (fechada pelo usuário em 28/10/2026): **Saturno na distância real, com a regra de dominância por menor r/SOI (a de Terra-Vênus, D3)**. Este plano
dá o tamanho de Saturno que cabe nessa decisão, as luas, os anéis, o custo de chegar lá e as fases S0 a S5.

## Resumo

- **Escala**: Saturno a 9,537 UA = **38.148.000** blocos do sol, **μ = 1,5 massa da Terra** (a razão real Saturno/Júpiter, 0,30, sobre os 5 de Júpiter),
  **raio de 2,5 Terras** (260.759; a razão real 0,84 sobre os 3 de Júpiter), gravidade **0,24 g**, esfera de influência **9.352.709**, período **7.068.527
  ticks** (294,5 dias do jogo, 29,45 anos da Terra).
- **Sobreposição com Júpiter**: com essa massa as esferas se tocam por **275.776 blocos** no melhor alinhamento (Terra-Vênus: 281.000), e a regra de
  dominância por r/SOI resolve; com a histerese de 95% as esferas de ENTRADA nunca se tocam (folga mínima de 604.813). Detalhe na seção 2.2.
- **Luas**: **Titã** (atmosfera densa, a lua que justifica Saturno) e **Encélado** (gelo, listras, o corpo mais claro do sistema). As outras (Mimas,
  Tétis, Dione, Reia, Jápeto) ficam como ideia, sem fase (decisão DS3).
- **Anéis**: um disco com textura no céu, inclinado 26,7°, **só visual** (sem colisão nem dano). É a única peça de renderização realmente nova.
- **Δv**: Terra → órbita de Saturno **~151 b/t** (ida), **menos** que Júpiter (~169), porque Saturno é mais leve; Titã com pouso **~191**, Encélado
  **~180**; ida e volta de 209 a 335 b/t. **Tier 2 (nuclear, 425 b/t)** para qualquer destino; a fusão não é necessária (ao contrário das luas de
  Júpiter, D16). Sem trava de tier no jogo (como D20): é orçamento de Δv.
- **Tempo**: Terra → Saturno **~730.000 ticks** (10,1 h a 20 ticks/s, 41 min com `/tick rate 300`); janela a cada **248.435 ticks** (10,35 dias do jogo).
- **Riscos que este plano acrescenta**: Saturno fica a 34 a 42 milhões de blocos da Terra, **além do limite de ±29.999.984 do vanilla** e com passo de
  4 blocos no `float`; e o céu passa de 11 para 14 corpos, acima do `MAX_BODIES = 12`. Ambos entram na S0 e na S1 (seção 7).

---

## 1. Decisões deste plano (propostas; o usuário fecha)

D17 já está fechada. O que segue é o que este plano escolheu dentro dela, para o usuário aprovar ou trocar (tudo que for número se ajusta no JSON
e em `SolarSystem` sem refazer o resto).

| # | Proposta | Por quê |
|---|---|---|
| DS1 | Saturno com **μ = 1,5 massa da Terra** e **raio de 2,5 Terras** (g 0,24) | Mantém as razões reais com Júpiter: massa 0,30 (1,5/5) e raio 0,84 (2,5/3); a gravidade fica em 0,43 da de Júpiter, a real é 0,42. Com isso a esfera de Saturno **sobrepõe** a de Júpiter, que é exatamente o caso da D17 (para não sobrepor, a massa teria de ser ≤ 1,39 Terra; ver 2.2) |
| DS2 | Anéis **inclinados 26,7°** em relação ao plano das órbitas, e as luas ficam no plano das órbitas (o do sol) | No jogo tudo voa no mesmo plano; com os anéis nele, eles seriam uma linha. A inclinação real faz os anéis abertos vistos de Titã e de Encélado. O custo: as luas não orbitam no plano dos anéis, como na vida real (ver 4.1) |
| DS3 | Só **Titã e Encélado** nesta etapa | Titã tem atmosfera (nova para o mod fora de Vênus), Encélado é o oposto (tiny, gravidade quase nula, gelo). As outras luas repetem corpos que o mod já tem |
| DS4 | **Sem cinturão de radiação** em Saturno: nível 0 nas luas e na órbita | O de Saturno é muito mais fraco que o de Júpiter; não paga o código do `RadiationField` |
| DS5 | **Sem combustível novo** (metano de Titã fica como ideia) e **sem lagos de hidrocarboneto** na S3 | Como a D8 (Europa sem oceano): o que existe hoje chega para o pouso; lago exige fluido novo |
| DS6 | Densidade do ar de Titã = **1,5** (a real, em massa por volume, seria 4,4) | Mesmo critério da D4 (Vênus): o paraquedas de Titã cai a 0,15 b/t em ~11.900 ticks, jogável (ver 3.1) |
| DS7 | Coletor de hélio-3 (D12) também em órbita de Saturno | Opcional, S5; Saturno é o segundo reservatório de hélio-3 do sistema |
| DS8 | Perna **Júpiter → Saturno** no painel só como opcional da S5 | Quem está em Júpiter volta para a Terra mais barato do que segue para Saturno (ver 5.3) |

---

## 2. Escala (item 1)

### 2.1 Saturno e as luas, na régua do mod

Mesmo método da seção 1.1 do plano dos planetas distantes: distância em razão real sobre os 4.000.000 da Terra; raio e massa em razão real à Terra do
mod (μ da Terra 8,703e8); SOI de Laplace `SOI = a · (μ/μ_pai)^0,4`. Luas com a órbita comprimida **5×**, como as de Júpiter (D2 do plano anterior).

| Corpo | a (blocos) | a (UA) | Período (ticks / dias do jogo) | Raio | Circunferência | μ (vs Terra) | g (× Terra) | SOI | SOI / raio |
|---|---|---|---|---|---|---|---|---|---|
| Júpiter (referência) | 20.812.000 | 5,203 | 2.848.341 (118,7) | 312.912 | 1.966.080 | 5 | 0,556 | 8.259.067 | 26 |
| **Saturno** | **38.148.000** | 9,537 | **7.068.527 (294,5)** | **260.759** (2,5 Terras) | **1.638.400** | **1,5** | **0,24** | **9.352.709** | 35,9 |

Conta de Saturno: μ = 1,5 × 8,703e8 = 1,3055e9; μ/μ_sol = 0,029762; (0,029762)^0,4 = 0,24517; SOI = 38.148.000 × 0,24517 = **9.352.709**. Raio =
2,5 × 104.304 = 260.759 (circunferência 2,5 × 655.360 = 1.638.400, múltiplo de 64). Gravidade = μ / (G0 · R²) = 1,3055e9 / (0,08 × 260.759²) =
**0,24**. Período = 2π · √(a³/μ_sol) = 7.068.527 ticks. Dia de Saturno: 10,7 h reais em dias de 24 h do jogo = **10.700 ticks** (como os 9.930 de
Júpiter: só gira no céu; D6, sem dimensão). Esfera e gravidade de Saturno ficam dentro da mesma lógica de Júpiter: **não pousável**; quem desce
abaixo do raio é queimado, como no sol (`FlightMachine`).

Luas (raio e massa reais em razão à Terra; a = distância real ÷ 5; μ_Saturno = 1,5 Terras; circunferência arredondada ao múltiplo de 64 mais próximo, como
no cubo):

| Lua | a (blocos) | a / raio de Saturno | Período = dia síncrono (ticks / dias) | Raio | Circunferência (cubo) | μ (vs Terra) | μ / μ_S | g (× Terra) | SOI | SOI / raio | Zona de espaço (4,8%) |
|---|---|---|---|---|---|---|---|---|---|---|---|
| **Encélado** | 779.000 | 2,99 | 119.645 (4,99) | 4.125 | 25.920 | 1,81e-5 | 0,0012% | 0,0115 | 8.396 | 2,0 | 198 |
| **Titã** | 4.001.000 | 15,3 | 1.391.587 (58,0) | 42.149 | 264.832 | 0,0225 | 1,5% | 0,138 | 746.028 | 17,7 | 2.023 |

Conta de Titã: raio real 2.574,7 km ÷ 6.371 = 0,40413 da Terra → 42.152; circunferência 264.849 → **264.832** (múltiplo de 64; R = 42.149). Massa
1,3452e23 kg ÷ 5,972e24 = 0,022525 da Terra; g = 0,022525 / 0,40413² = **0,1379**; μ = 0,08 × 0,1379 × 42.149² = **1,960e7**. Distância real
1.221.870 km = 191,79 raios da Terra × 104.304 ÷ 5 = **4.000.806**. Período = 2π · √(a³/μ_S) = 2π · √(6,404e19 / 1,3055e9) = **1.391.587**. SOI =
4.001.000 × (1,960e7 / 1,3055e9)^0,4 = 4.001.000 × 0,18646 = **746.028**.
Conta de Encélado: raio 252,1 km = 0,039572 da Terra → 4.127; circunferência 25.933 → **25.920**; massa 1,08e20 kg = 1,808e-5; g = 0,01155; μ =
0,08 × 0,01155 × 4.125² = **15.724**; a = 238.020 km = 37,36 raios × 104.304 ÷ 5 = **779.356**; período 119.645; SOI = 779.356 × (15.724 / 1,3055e9)^0,4 =
779.356 × 0,010773 = **8.396**.

Duas consequências a registrar:

- **A massa das luas em relação a Saturno** (Titã 1,5%, contra 0,0237% na vida real) é a consequência de DS1, a mesma que a D1 trouxe para Júpiter (0,16 a
  0,5% contra 0,002 a 0,008%). A gravidade de superfície de cada lua continua a real.
- **Encélado tem esfera de 2,0 raios**, a mais justa do mod (Mercúrio 2,5; Io 4,5). A zona de espaço de 4,8% (198 blocos) cabe, mas a órbita de captura
  tem de ser BAIXA: **1.200 de altitude** (r = 5.325, 63% da esfera), e não os 3.400 das luas de Júpiter (r = 7.525, 90% da esfera, sem folga para o
  95% da histerese).

### 2.2 Sobreposição com a esfera de Júpiter e como a dominância por r/SOI resolve

Distância entre Júpiter e Saturno (centros, mesmo plano, órbitas circulares): mínima **17.336.000** (conjunção, 38.148.000 − 20.812.000), máxima
58.960.000. Esferas: Júpiter 8.259.067, Saturno 9.352.709.

| Conta | Valor |
|---|---|
| Soma das esferas | 8.259.067 + 9.352.709 = 17.611.776 |
| Distância mínima | 17.336.000 |
| **Sobreposição no melhor alinhamento** | **275.776** (Terra-Vênus: 281.000) |
| Faixa de sobreposição, medida do centro de Júpiter | de 7.983.291 até 8.259.067 |
| Ponto de razões iguais (r/SOI de Júpiter = r/SOI de Saturno) | a 8.129.741 de Júpiter (e 9.206.259 de Saturno), razão **0,9843** |
| Esferas de ENTRADA (95%): 7.846.113 + 8.885.074 | 16.731.187, **menor** que 17.336.000: folga de **604.813**, as duas **nunca** se tocam |

Como a regra resolve (é a que o `SoiTracker` já aplica; ver o comentário de classe e `dominantChild`):

1. **Sem histerese** (`SoiTracker.dominantAt`, usado para criar um estado): dentro da faixa de 275.776 blocos o dominante é o de menor r/SOI. Até 8.129.741 de
   Júpiter é Júpiter; depois, Saturno. Um único ponto de troca, sem oscilar.
2. **Com histerese** (voo): entre irmãos, a troca só acontece com o estado dentro da esfera de ENTRADA do outro (95%) **e** razão do irmão menor que 0,95 da
   razão do corpo atual. Saindo de Júpiter em direção a Saturno na conjunção, a nave só entra na esfera de entrada de Saturno a 8.450.926 de Júpiter
   (razão de Saturno 0,95; a de Júpiter, já 1,023, fora da própria esfera): 0,95 < 0,95 × 1,023 = 0,972, troca. Já em Saturno, a razão de Júpiter (1,023) está longe de cair
   abaixo de 0,95 × 0,95 = 0,9025, então **não volta**. O mesmo vale ao contrário. Como as esferas de entrada nunca se tocam, o estado jamais está dentro das
   duas ao mesmo tempo: a regra de menor r/SOI só decide em `dominantAt`.
3. A troca passa pelo sol em duas trocas exatas (Júpiter → sol → Saturno), como nos outros irmãos; posição e velocidade absolutas se conservam.

Alternativas de massa, para o usuário ver o que DS1 compra (raio fixo de 2,5 Terras; g = μ / 6,25):

| μ de Saturno (Terras) | g | SOI | Sobreposição | Esferas de entrada |
|---|---|---|---|---|
| 1,0 | 0,16 | 7.952.450 | nenhuma (folga de 1.124.484) | sem toque |
| 1,39 | 0,222 | 9.072.080 | nenhuma (−4.854: encostam) | sem toque |
| **1,5 (DS1)** | **0,24** | **9.352.709** | **275.776** | **sem toque (604.813)** |
| 2 | 0,32 | 10.493.320 | 1.416.387 | tocam (478.768) |
| 3 | 0,48 | 12.340.974 | 3.264.040 | tocam |
| 5 (a de Júpiter) | 0,80 | 15.138.712 | 6.061.779 | tocam |

Com 1,5 o caso é o da D17 (há sobreposição, resolvida pela regra) e a parte que importa para o voo (as esferas de entrada) não se toca. Com 2 ou mais, as duas esferas
de entrada se interpenetram e o estado pode estar dentro das duas; funciona pela regra, mas é o regime que a D3 evitou em Terra-Vênus. Com 1,0, a conta fica fora da D17.
Outras sobreposições de Saturno: nenhuma (Ceres a 11,08 milhões; Terra a 34 milhões; as luas de Júpiter ficam dentro da esfera de Júpiter).

### 2.3 As esferas das luas contidas em Saturno

| Verificação | Conta | Resultado |
|---|---|---|
| Esfera de Titã contida na de Saturno | 4.001.000 + 746.028 = 4.747.028 ≤ 9.352.709 (entrada a 95%: 8.885.074) | ok, folga de 4,1 milhões |
| Esfera de Encélado contida | 779.356 + 8.396 = 787.752 | ok |
| As esferas das luas não se tocam | Encélado até 787.752; Titã começa em 4.001.000 − 746.028 = 3.254.972 | ok, folga de 2,47 milhões |
| Esfera de Encélado longe da superfície e dos anéis | borda interna 770.960 contra raio 260.759 e borda externa do anel F 604.962 | ok, folga de 166.000 ao anel |
| Órbita baixa de Saturno abaixo dos anéis | r = 265.759 (5.000 de altitude) contra a borda interna do anel C, 323.342 | ok, folga de 57.600 |
| Sol a 9,5 UA | luz = (4.000.000 / 38.148.000)² = **1,1%** da da Terra | painel solar inútil (RTG, geotérmico); ver 3.4 |

### 2.4 Precisão e limite do mundo: o ponto novo

O plano anterior (4.6) já pediu double no estado e float só relativo à câmera, e conferir o limite do vanilla (±29.999.984). Júpiter (16,8 a 24,8 milhões da
Terra) passou. **Saturno não passa**: no referencial E (origem na Terra) ele fica entre **34,15 e 42,15 milhões** de blocos, acima de 29.999.984 e acima de
2^25 = 33,55 milhões, onde o passo do `float` é de **4 blocos** (de 16,8 a 33,5 milhões é 2, o de Júpiter). Pontos que dependem disso, a conferir
na **S0** (este plano não leu o caminho inteiro, só os pontos abaixo):

- `RocketEntity.VIRTUAL_POS` é um `Vector3f` em I (origem na Terra, sol fixo em −X): um foguete estacionado em órbita de Saturno teria 4 blocos de passo na posição
  sincronizada, e o `ShipView` traz isso de volta a E com o relógio do quadro. Um foguete em órbita baixa (R = 260.759) quantizado em 4 blocos treme à vista.
- `setVirtualSpacePosition(Vec3 spaceDimPosition, clock)` recebe coordenadas da dimensão de espaço (E): se alguma entidade real for posta nelas, o limite do mundo vale.
- A posição dos corpos no céu (`SkyObserver`, `BodyRenderer`) já é double; não deve mudar.

Mitigação provável, a decidir na S0: a posição virtual sincronizada passa a ser **relativa ao corpo dominante** (exata em double no servidor, float só para a
diferença, que é de até 9,4 milhões e tem passo ≤ 1) e o cliente soma a posição do corpo em double. É a mesma ideia que o plano anterior descreveu e que as luas de Júpiter
já usam no estado de voo (`Frame.HELIOCENTRIC` em J). Nenhum corpo novo precisa de coordenada de mundo real: não há dimensão de Saturno (D6).

---

## 3. As luas (item 2)

Os números de superfície são os parâmetros principais do JSON (`docs/GERADOR_PLANETAS.md`). Os ids de bloco são da paleta de `docs/PALETA_ROCHAS.md` (família
genérica de rocha e areia por cor; bloco da Terra só onde faz sentido, gelo de água). Arte nova **não** é feita aqui: o que precisar de textura entra em
`docs/SATURNO_IDS.md` na S3, como o `F5_IDS.md` fez.

### 3.1 Titã (`titan.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 264.832 (cubo e cilindro legado: o JSON é um só, D19) | razão real 0,404 da Terra, múltiplo de 64 |
| `gravity` | 0,138 | real; o teto de salto de 7 blocos (D23) vale (Calisto, 0,126, já passava) |
| `day_length_ticks` | 1.391.600 (síncrono, D7; 58,0 dias do jogo) | período orbital do mod; um teste confere, como em `OrbitasPlanetasTest` |
| `temperature` | dia −179, noite −179 | 94 K; frio constante (o `SuitCold` já trata o frio; conferir na S3 que a faixa de −179 °C vale) |
| Relevo | amplitude ~50; **campos de dunas** escuros no equador, planícies suaves, poucas crateras (a atmosfera as apaga), terras altas claras (Xanadu) e fissuras de criovulcão | Titã é erodido pelo vento e pela chuva; quase não tem crateras |
| `surface.subsurface` | `minecraft:packed_ice` | a "rocha" de Titã é gelo de água, como em Europa e Ganimedes |
| Regolito | topo `spacehorizons:ochre_sand`, enchimento `ochre_rock` | planície alaranjada (a cor do ar) |
| Mare (dunas escuras) | topo `umber_sand`, enchimento `umber_rock` | os "mares de areia" orgânica, marrom-escuros |
| Terras altas | topo `chalk_rock`, enchimento `packed_ice` | afloramentos claros de gelo, sem bloco novo |
| Fundo de cratera | `umber_sand` / `ochre_rock` | poucas crateras, mesma família |
| Água / lagos | `water.ocean` falso; **sem lagos** (DS5) | metano líquido exige fluido novo; fica como ideia |
| `atmosphere` | `present` true, `surface_density` **1,5** (DS6), `thickness` 1.800, `base_altitude` 200, `breathable` false, `optical_depth` 3,0, `sky_color` `#c98a3a`, `fog_color` `#b9772c`, `clouds` true | céu laranja e opaco; 1.800 cabe dentro da zona de espaço de 2.023 |
| `ores` | `ice_deposit` e `ammonia_ice_ore` em `packed_ice` (os dois já existem, Ganimedes) | ver 3.3 |

**Atmosfera e pouso.** Velocidade terminal do paraquedas = 0,5 · √(g_frac / ρ) (a conta do plano anterior, 3.2.1). Com a gravidade de Titã (0,138):

| ρ | Velocidade terminal | Descida de 1.800 de altitude |
|---|---|---|
| 1,0 | 0,186 b/t | 9.694 ticks |
| **1,5 (DS6)** | **0,152 b/t** | **11.872 ticks** (9,9 min a 20 ticks/s) |
| 2,5 | 0,117 b/t | 15.327 ticks |
| 4,4 (a real, em massa por volume) | 0,089 b/t | 20.334 ticks |

(Vênus: 0,25 b/t e ~8.000 ticks dos 2.000.) Sem paraquedas a velocidade terminal tem o piso de 6 b/t (`MIN_TERMINAL_SPEED`) e o paraquedas abre abaixo de 8
b/t (`PARACHUTE_OPEN_MAX_SPEED`). A velocidade circular na órbita de captura (3.400 de altitude) é só **20,7 b/t**, então o calor de reentrada fica muito abaixo do de
Vênus e de Marte (`HEAT_REFERENCE_SPEED` 91,3): **Titã é o pouso mais brando do sistema**, quase sem motor. O número de ρ é o que a S3 mede (critério: toque < 1 b/t,
descida de 8.000 a 14.000 ticks); se sair fora, só o JSON muda.

Perigos: frio constante (traje espacial, que já cobre o frio), ar não respirável (traje com oxigênio), nenhuma radiação (DS4). A noite dura 29 dias do jogo, a mais longa do mod
junto com a de Calisto (60,7).

### 3.2 Encélado (`enceladus.json`)

| Campo | Valor | Por quê |
|---|---|---|
| `circumference` | 25.920 | razão real 0,0396 da Terra, múltiplo de 64 |
| `gravity` | 0,0115 (a real) | a pé vale o piso de 0,05 g (D22), o foguete usa a real; o teto de salto de 7 blocos vale |
| `day_length_ticks` | 119.600 (síncrono, 4,99 dias) | período orbital do mod |
| `temperature` | dia −198, noite −198 | 75 K |
| Relevo | amplitude ~15; plano e liso, **listras de tigre** no polo sul (fissuras longas, feitas como `craters` estreitas e alinhadas, a aproximação das lineae de Europa), poucas crateras antigas ao norte | Encélado é o corpo mais liso do sistema |
| `surface.subsurface` | `minecraft:packed_ice` | |
| Regolito | topo `chalk_sand`, enchimento `packed_ice` | neve fresca, a superfície mais clara que existe |
| Terras altas | `chalk_rock` / `packed_ice` | |
| Fundo de cratera e fissuras | `minecraft:blue_ice` | o gelo azul das listras, como em Europa |
| `atmosphere` | `{"present": false}` | a pluma é tratada como vácuo (D9) |
| `ores` | `ice_deposit` e `ammonia_ice_ore` em `packed_ice` | a pluma real tem amônia; nenhum bloco novo |

Pluma dos gêiseres (partículas subindo das listras) é só efeito visual opcional; fora da S4. Perigos: frio, vácuo, radiação 0 (DS4). A velocidade orbital rasante na superfície é de **1,95 b/t** (escape 2,76): com o dia síncrono de 119.600 ticks o equador anda a 0,22 b/t, bem abaixo (D21 não é problema aqui).

### 3.3 Recursos

| Destino | Recurso | Uso |
|---|---|---|
| Titã | **gelo de água** (`ice_deposit`) e **amônia** (`ammonia_ice_ore`) | hidrogênio e oxigênio pelo eletrolisador; amônia como no resto do sistema externo |
| Encélado | gelo e amônia, na superfície mais clara do mod | depósito de combustível a 779.000 de Saturno, perto de tudo |
| Saturno (órbita) | **hélio-3** (coletor, DS7), mesma regra de `HeliumCollection` com Saturno como corpo | combustível da fusão sem a Lua |
| Ideia, fora do plano | **metano** de Titã como combustível químico (DS5); gerador geotérmico em Encélado (hoje só em Io, D25) | exigem item e receita novos |

A razão para ir é a mesma da regra de sustentação do plano anterior: quem leva o nuclear (425 b/t) a Saturno reabastece hidrogênio em Titã ou Encélado e volta.
Titã ainda serve de base para uma estação de pesquisa (o ar ajuda no pouso e o frio a conservar combustível).

### 3.4 Energia e perigos (resumo, como a 3.9 do plano anterior)

| Corpo | Frio | Radiação | Ar | Painel solar |
|---|---|---|---|---|
| Titã | −179 °C | 0 | 1,5, não respirável | **1,1%** (4/38,148)², ainda menos sob a névoa: RTG |
| Encélado | −198 °C | 0 | vácuo | 1,1%: RTG |
| Saturno, órbita | — | 0 (DS4) | — | 1,1%: RTG |

`SolarYield.forBody` já acha o rendimento pela órbita do pai (a lua herda o de Saturno): nenhum código novo, só o teste `SolarYieldTest` ganha as 3 linhas.

---

## 4. Anéis (item 3)

### 4.1 Geometria

Razões reais de cada anel ao raio de Saturno, convertidas com o raio do mod (260.759):

| Anel | Razão ao raio | Interno (blocos) | Externo (blocos) |
|---|---|---|---|
| C | 1,24 a 1,53 | 323.342 | 398.962 |
| B (o mais brilhante) | 1,53 a 1,95 | 398.962 | 508.481 |
| Divisão de Cassini | 1,95 a 2,03 | 508.481 | 529.342 |
| A | 2,03 a 2,27 | 529.342 | 591.924 |
| F (fino) | ~2,32 | ~604.962 | — |

O disco inteiro vai de **323.342 a 591.924** (raio interno e externo; o D e o F, quase invisíveis, ficam fora). A órbita baixa de Saturno (265.759) fica 57.600 abaixo da borda
interna; Encélado (779.356) fica 187.000 acima da externa. Como na vida real, as luas escolhidas não cruzam o disco; a razão a/R de Encélado no mod (2,99) é menor que a real (3,95)
porque o raio de Saturno do mod é 0,26 do real e a compressão das luas é 0,2.

**Inclinação (DS2)**: a real é de 26,7° em relação ao plano da órbita. Todas as trajetórias do mod são coplanares (a única exceção é a Lua da Terra, 5°): com os anéis no mesmo plano
eles seriam vistos de lado em todo voo. A solução é a real: o polo de Saturno inclinado 26,7°, fixo em H, e o disco no plano equatorial dele. Custo: as luas orbitam no plano do sol, não no dos
anéis, e uma nave que cruza o plano dos anéis o faz sem efeito nenhum (ver 4.3). Inclinar as órbitas das luas (órbita inclinada em `SatelliteOrbit`) mudaria todo o planejador
(`Planner.moonLeg` supõe coplanaridade) e não vale para um efeito de céu.

### 4.2 Como desenhar

- **Malha**: um anel plano (`RingMesh`, ~128 segmentos por 2 raios: 512 vértices e 768 índices), no plano equatorial de Saturno, desenhado nos dois lados, **uma peça** por Saturno (não conta como corpo
  em `MAX_BODIES`).
- **Textura**: um perfil radial 1D (1.024 × 4 pixels, `textures/planet/saturn_rings.png`): cor e **alfa** pela densidade (C fraco e translúcido, B opaco e claro, Cassini quase transparente,
  A médio, uma fenda fina de Encke). É o que o plano chama de "disco com textura": o mapeamento é radial (u = (r − r_interno) / (r_externo − r_interno)). Arte: Gemini e escolha do
  usuário, como o mapa de Júpiter; o perfil também pode sair por código para a primeira versão.
- **Luz e sombra**: a cor sai da luz do sol (a mesma de `NIGHT_AMBIENT` do corpo); a **sombra de Saturno nos anéis** é uma conta no shader (o ponto está atrás da esfera na direção do sol e a menos de
  um raio do eixo, escurece); a sombra dos anéis em Saturno é opcional (S2, se sobrar tempo).
- **Onde**: um par de shaders ao lado do `limb` (`assets/spacehorizons/shaders/…`), uma classe `RingRenderer` chamada por `BodyRenderer` logo depois da esfera de Saturno, com teste de
  profundidade contra a esfera (a metade de trás do anel some atrás do planeta), e o `PilotSky`/`SkyAttitude` já cobrem a atitude da câmera.
- **De longe**: a esfera de Saturno só aparece abaixo de 0,012 rad de raio (`PlanetDisc`); os anéis são maiores (2,27 vezes) e aparecem **antes**: da Terra, Saturno é um ponto de
  0,7° a 0,9° e os anéis chegam a 1,6° a 2,0° de diâmetro. O disco do `PlanetDisc` ganha, então, os anéis como uma elipse achatada pela inclinação, até o ponto em que a esfera assume.
- **Tamanhos no céu**: de Titã (4.001.000) Saturno tem 7,5° de diâmetro e os anéis 16,8°; de Encélado (779.356), 37° e 74°; da Terra, 0,7° a 0,9° e 1,6° a 2,0°.
- **Mapa de Saturno**: equirretangular 128 × 64 (faixas pálidas e douradas; sem mancha), lido por `SurfaceColorMap` no `GiantTerrain` como o de Júpiter (`textures/planet/jupiter.png`);
  latitude máxima 89,5°.

### 4.3 Física: recomendação **só visual**

- Anéis **sem colisão e sem dano**: uma nave pode cruzar o plano dos anéis em qualquer ponto sem evento nenhum. Sem massa nos anéis para a gravidade (SOI e μ de Saturno não mudam).
- Razões: as partículas reais são de centímetros a metros e as rotas do mod nunca passam por elas por projeto (órbita baixa abaixo dos anéis, luas fora deles); modelar colisão exigiria uma
  nuvem de objetos ou um volume de dano, e daria um caso a mais ao piloto automático e a todos os autotestes de voo, sem ganho de jogo.
- Opcional e fora do plano: um aviso no painel quando a nave atravessa o disco, poeira de partículas, ou mineração de gelo nos anéis (item novo). Fica registrado, sem fase.

---

## 5. Δv e tempo de viagem (item 4)

### 5.1 Método e calibração

O de 2.2 do plano anterior: Δv de injeção = √(v∞² + v_esc²) − v_c com a órbita baixa da Terra a 5.000 de altitude (v_c 89,2, v_esc 126,2), mais o desconto de apoastro (~8 b/t); captura
na órbita baixa de 5.000 de altitude do corpo. **Calibração com Júpiter** (o que dá confiança nas contas de Saturno): com v∞ de saída de 40,9 b/t (o do `Planner`, F3), minha conta dá voo de
286.073 ticks e Δv de captura em Júpiter de 57,4; o jogo mediu **303.333 ticks e 55,04**: erro de +6% no tempo e −4% na captura. Aplico esses fatores às contas de Saturno (marcadas
"calibrado"). O fator 0,4 do Hohmann que o plano anterior usou como "esfera finita" **não** serve aqui (em Júpiter saiu 0,46); por isso as contas abaixo usam a trajetória do `Planner`.

Saturno em órbita baixa (5.000 de altitude): r = 265.759; v_c = √(μ/r) = **70,09**; v_esc = **99,12**; período 23.824 ticks.

### 5.2 Terra → Saturno (órbita)

| | Hohmann (limite de energia) | Como o `Planner` faz em Júpiter, Ceres e Marte (injeção ~30,6 b/t, v∞ ≈ 40,9) |
|---|---|---|
| v∞ de saída da Terra | 36,17 | 40,9 |
| Δv de injeção | ~34 (42,1 − desconto) | **~30,6 a 30,8** (a injeção fixa do `Planner` em destinos externos: 30,64) |
| Voo (injeção → captura) | 1.451.148 ticks (20,2 h a 20 ticks/s; 81 min a 300) | **~730.000 ticks** calibrado (688.687 de conta; 10,1 h a 20 ticks/s; **41 min a 300**) |
| v∞ de chegada a Saturno | 19,14 | 41,1 |
| Δv de captura (órbita de 5.000) | 30,9 | **~36** calibrado (37,2 de conta; faixa de 33 a 40 como em Júpiter, de 50 a 66) |
| Órbita do voo | elipse de apoastro 38.148.000 | elipse de a = 60,3 milhões, apoastro 116,6 milhões (a ~29 UA) |

A trajetória do `Planner` usa uma injeção só um pouco menor que o escape do sol (v∞ de escape = 43,4): sobram 2,5 b/t de margem, e o voo é rápido e energético. É a mesma que o
`EARTH_TO_JUPITER` e o `EARTH_TO_CERES` já usam (a injeção fixa de 30,64), então a recomendação é **a coluna da direita** (metade do tempo do Hohmann e nenhuma
injeção nova). O arco de queima é o que a S1 varre no solver, como foi com os 255° a 272,5° de Júpiter e os 150° a 205° de Ceres.

**Total Terra → órbita de Saturno** (ida): subida da Terra **82,8** (medida no `jupitertrip`) + injeção **30,8** + correções de meio de curso **~1,5** + captura **~36** =
**~151 b/t**. Júpiter: 82,8 + 30,8 + 55,0 = ~169. **Saturno custa ~18 b/t menos que Júpiter**, apesar de 1,8 vez mais longe, porque sua gravidade é menor (μ 1,5 contra 5).
Volta (órbita de Saturno → Terra): saída 30,9 a 37,2 (a captura de ida, ao contrário) + captura na Terra de 0 (aerofreio) a 43,5 (v∞ 41, sem aerofreio) = **31 a 81**. Ida e volta à órbita:
**182 a 232 b/t**.

**Janela**: sinódico Terra-Saturno = 1/|1/240.000 − 1/7.068.527| = **248.435 ticks** (10,35 dias do jogo; espera média 124.200 ticks = 1 h 43 min a 20 ticks/s, 6,9 min a 300). A fase ideal
pela conta de Hohmann é 106° à frente da Terra; para o voo do `Planner` (v∞ 40,9) o ângulo de transferência é de 148,6° e Saturno anda 37,2° no voo, o que dá ~111°. **A fase do relógio 0
(`SATURN_PHASE0`, como `JUPITER_PHASE0_DEGREES` = 163° e `CERES` = 90,7°) não sai desta conta**: em Júpiter a conta análoga dá 113° e o jogo mediu 163°, porque o arco de queima
(ψ) muda onde o foguete sai da esfera da Terra. A S1 varre o solver e ajusta, com a meta de pôr a primeira janela entre 5.000 e 15.000 ticks de um mundo novo.

### 5.3 Júpiter → Saturno (opcional, DS8)

De uma órbita baixa de Júpiter (r = 317.912; v_c 117,0; v_esc 165,5; v de Júpiter em torno do sol 45,9), com saída prógrada e captura em Saturno:

| v∞ de saída | Δv de saída | Voo (ticks / a 20 ticks/s / a 300) | v∞ de chegada | Δv de captura | **Total** |
|---|---|---|---|---|---|
| 6,4 (Hohmann) | 48,6 | 2.139.000 a 2.401.000 (30 a 33 h / 2 h) | 5,9 | 29,2 | **77,8** |
| 10 | 48,8 | 1.197.427 (16,6 h / 67 min) | 17,1 | 30,5 | 79,3 |
| **15** | **49,1** | **880.963 (12,2 h / 49 min)** | 26,3 | 32,5 | **81,6** |
| 25 | 50,3 | 621.434 (8,6 h / 35 min) | 40,5 | 37,0 | 87,3 |

Mais o trecho dentro da esfera de Júpiter até sair dela: ~170.000 ticks (a hipérbole de v∞ de 6 a 15 leva de 168.000 a 177.000 ticks da órbita baixa até 8,26 milhões). Janela: sinódico
Júpiter-Saturno **4.770.779 ticks** (espera média 2,4 milhões = 33 h a 20 ticks/s, 2,2 h a 300), quase tão longa quanto o voo de Hohmann. Recomendação: **~15 de v∞, Δv ~82, ~881.000 ticks**.

Quem está em Júpiter (reabastecido em Calisto, D10) ainda gasta ~82 para chegar a Saturno, enquanto a viagem direta Terra → Saturno custa ~151 e é mais curta que Terra → Júpiter →
Saturno: **a perna Júpiter → Saturno é um bônus de quem já está lá, não a rota normal**. Exige `Planner` de planeta para planeta (o `Planner` de hoje faz Terra → planeta e planeta → lua); por
isso fica como opcional (S5, DS8).

### 5.4 Saturno → luas e pouso

Órbita de captura da lua: **3.400 de altitude** em Titã (r = 45.549; 6% da esfera), **1.200** em Encélado (r = 5.325; 63% da esfera). Hohmann a partir da órbita baixa de Saturno
(`Planner.moonLeg`):

| | Δv de saída (órbita de Saturno) | Voo (ticks / a 20 ticks/s / a 300) | v∞ de chegada | Δv de captura | Pouso (estimativa) | Subida (estimativa) |
|---|---|---|---|---|---|---|
| **Encélado** | 15,5 | 32.844 (27 min / 1,8 min) | 11,7 | 10,3 | ~3 (1,72 de v_c + folga) | ~3 (2,5 a 4) |
| **Titã** | 25,9 | 270.914 (3,8 h / 15 min) | 11,7 | 10,8 | ~3 (a atmosfera e o paraquedas freiam; frenagem de motor ~0,4 e margem) | ~25 (22 a 28: v_c da superfície 21,6 e o arrasto) |

(Os cruzeiros de Júpiter a Io, Europa e Ganimedes mediram 31,79, 37,52 e 41,31 contra 32,2, 37,6 e 41,4 de conta; a estimativa de Saturno usa o mesmo método.)

**Totais** (ida a Saturno ~151 + a lua + o pouso):

| Destino | Ida (Terra → superfície) | Volta, queimas separadas (subida + captura ao contrário + saída de Saturno) | Volta, queima combinada no periastro de Saturno | + captura na Terra |
|---|---|---|---|---|
| Órbita de Saturno | ~151 | 31 a 37 | — | 0 a 43 |
| **Encélado** | **~180** (151 + 15,5 + 10,3 + 3) | 3 + 10,3 + 15,5 + 31 a 37 = ~60 a 66 | 3 + 10,3 + 15 a 22 = ~29 a 35 | 0 a 43 |
| **Titã** | **~191** (151 + 25,9 + 10,8 + 3) | 25 + 10,8 + 25,9 + 31 a 37 = ~93 a 99 | 25 + 10,8 + 5 a 11 = ~41 a 47 | 0 a 43 |

**Ida e volta (superfície → superfície → Terra)**: Encélado **209 a 289 b/t**; Titã **232 a 333 b/t**. (A faixa vai da queima combinada com aerofreio na Terra até tudo separado e sem aerofreio.)

### 5.5 Qual tier cada destino exige

| Destino | Ida | Ida e volta | Tier |
|---|---|---|---|
| Órbita de Saturno | ~151 | 182 a 232 | cabe no químico grande do Tier 1 (346), mas **Tier 2 (nuclear, 425)** é o recomendado: o voo é de 10 h a 20 ticks/s e a folga do químico é pequena |
| Encélado | ~180 | 209 a 289 | **Tier 2, nuclear** (folga de 136 a 216) |
| Titã | ~191 | 232 a 333 | **Tier 2, nuclear** (folga de 92 a 193); a fusão (708) dá folga larga, mas **não é necessária**, ao contrário das luas de Júpiter (D16): a captura de Saturno é barata |

Sem trava no jogo (D20): a regra é orçamento de Δv. A separação de estágios (etapa 6 de `PLANO_SOBREVIVENCIA.md`) não é pré-requisito. Reabastecimento em Titã ou Encélado (gelo) encurta a volta.

---

## 6. O que muda no código (mapa para as fases)

Sem escrever código aqui; só onde ele entra, no mesmo caminho em que Júpiter, as luas e Ceres entraram.

| Peça | Arquivos | O que muda |
|---|---|---|
| Órbita e corpo | `space/Heliocentric.java`, `space/SolarSystem.java` | `SATURN_ORBIT` (38.148.000; fase a calibrar), `SATURN_MU = 1,5 · EARTH_MU`, `SATURN_DAY_TICKS = 10.700`, `SATURN_PLANET` e `SATURN` (como `JUPITER`: em `GIANTS`, `TREE` e `SKY_PLANETS`, fora de `BODIES`); `ENCELADUS_ORBIT` e `TITAN_ORBIT` (`satellite` com `SATURN_MU`, fases 40° e 220°), `ENCELADUS` e `TITAN` (`moon(...)`, em `BODIES` e `TREE`) |
| Esferas | `space/flight/SoiTracker.java`, `BodyPhysics.java` | nenhuma regra nova: os filhos vêm de `SolarSystem.childrenOf`; só o teste do 2.2 |
| Planejador | `space/flight/Planner.java` (**só leitura aqui**; o trabalho do humano nele continua) | `EARTH_TO_SATURN` (arco de queima medido varrendo o solver; prazo de previsão ~1,1 milhão de ticks), `Route` de Saturno, Titã e Encélado (`moonLeg`), `ROUTES` |
| Dados | `planet/titan.json`, `planet/enceladus.json`, `Planets`, tipos de dimensão `titan`, `titan_cube`, `enceladus`, `enceladus_cube`, biomas, `world_preset/earth.json` e `cube.json` (D19: nos dois), tag `rocket_terrain` | seções 3.1 e 3.2 |
| Comandos e HUD | `PlanetCommands` (`goto titan`, `goto enceladus`; Saturno sem), `EvaLink` (lista dos corpos), nome no HUD, `lang` pt_br e en_us | |
| Céu | `client/space/BodyRenderer` (`MAX_BODIES` de 12 para 14 ou mais), `PlanetDisc` (cor de Saturno, de Titã e de Encélado), `BodyMeshCache`, `GiantTerrain` (mapa de Saturno), novo `RingRenderer` e `RingMesh`, shader dos anéis | seção 4 |
| Conteúdo | `advancement/landing_titan.json`, `landing_enceladus.json`; `HeliumCollection`/`HeliumSite` (DS7); `docs/SATURNO_IDS.md`; `docs/PALETA_ROCHAS.md` (2 linhas) | S5 |
| Testes | `OrbitasPlanetasTest`, `SolarYieldTest`, `PlanetResourcesTest`, `PlannerRotasTest`, `RocketPanelModelTest`, `RocketTelemetryBuilderTest`, novos `SaturnOverlapTest`, `SaturnMoonSimTest` | uma coluna para cada novo corpo |

Dois limites que o código de hoje impõe e que as fases abaixo precisam tratar: **`MAX_BODIES = 12`** em `BodyRenderer` (os corpos do céu passam de 11 para 14: Terra, Lua, Marte, Vênus,
Mercúrio, Io, Europa, Ganimedes, Calisto, Ceres, Júpiter, mais Saturno, Titã, Encélado) e o limite de posição da seção 2.4.

---

## 7. Fases S0 a S5 (item 5)

Cada fase é pequena e tem critério de aceite e autoteste (nome do trecho, verificações e resultado em `run-test/`; jogo no cubo, `-PshPreset=cube`, um cliente por vez), no estilo de F1 a F5.
**Ordem por dependência**: S0 antes de tudo; S1 (a árvore e o céu) antes de S2 a S5; S2, S3 e S4 podem andar em paralelo depois da S1 (S2 só cliente; S3 e S4 servidor e dados);
S5 por último. A regressão ganha 4 a 5 trechos novos (`saturntrip` é o mais longo: o voo de ~730.000 ticks a 1.000 ticks/s leva ~12 min, então a prova da viagem inteira fica numa rodada só e o
resto parte de teleporte em órbita, como o `jupitermoon`).

| Fase | Entrega | Arquivos principais | Critério de aceite | Autoteste |
|---|---|---|---|---|
| **S0 ✅** | **Limites de posição e de float**: `RocketEntity` (`VIRTUAL_X/Y/Z` em `EntityDataSerializers.LONG` via `Double.doubleToRawLongBits`, substituindo `VIRTUAL_POS` em `float`, que tinha ULP = 4,0 blocos a 38,15 M); `ShipView`, `SpaceDimension` e `SkyObserver` já operam em `double` | `rocket/RocketEntity` (`VIRTUAL_X/Y/Z`, `setVirtualSpacePosition`), `client/space/ShipView`, `space/SpaceDimension`, `SkyObserver` | foguete estacionado com a posição de uma órbita baixa de Saturno (r = 265.759 do centro, centro a 38,15 milhões do sol): erro de ida e volta = 0,0 (< 0,01 bloco); regressão `shipsee`, `shipflight`, `marsorbit` (cubo) e `./gradlew test` verdes | JUnit `PosicaoLongeTest` (verde) e regressão `shipsee`, `shipflight`, `marsorbit` (cubo) verdes |
| **S1** | **Saturno na física e no céu (sem anéis nem pouso)**: `SATURN` na árvore em H, dominância por r/SOI com Júpiter, `Planner.EARTH_TO_SATURN` e a rota no painel, disco no céu, `MAX_BODIES` ≥ 14 | `Heliocentric`, `SolarSystem`, `SoiTracker` (teste), `Planner` (acréscimo, com o humano), `BodyRenderer`, `PlanetDisc`, `RocketPanelModel` | sobreposição de 2.2 reproduzida (JUnit com o relógio da conjunção): único ponto de troca, sem oscilar nos dois sentidos, esferas de entrada sem toque; ida Terra → esfera de Saturno e captura em órbita de 5.000 de altitude: Δv de injeção e de captura dentro de ±3 b/t da estimativa do `Planner` (D18), tempo de voo dentro de ±25% de 730.000; 0 pisca de planeta na órbita (como `marsorbit`); `/tick rate 300` sem atraso de tick acima de 3 ms; **tecla N percorre Saturno** (10ª rota) | `saturntrip` (novo, ~15 min), `overlap` (um trecho novo Júpiter ↔ Saturno), `skydiscs` (Saturno visto da Terra e de Júpiter) |
| **S2** | **Anéis e textura de Saturno**: `RingRenderer`, `RingMesh`, shader, `saturn.png` e `saturn_rings.png` (arte pelo usuário), disco de longe com anel | `client/space/RingRenderer`, `RingMesh`, `BodyRenderer`, `PlanetDisc`, `GiantTerrain`, `assets/…/shaders`, `textures/planet` | prints de Saturno visto de 4 pontos (da Terra, de Júpiter, de órbita baixa, de Encélado simulado): anel com o diâmetro externo de 2,27 vezes o de Saturno (±10%) e a inclinação de 26,7°; metade de trás atrás da esfera; sombra de Saturno nos anéis; sem pisca na troca disco ↔ esfera; FPS sem queda acima de 10% com Saturno na vista | `saturnring` (prints e caixas de pixels, estilo `skydiscs`) |
| **S3** | **Titã (pouso, atmosfera)**: `titan.json`, dimensão, zona, `Planner.moonLeg(TITAN)`, rota, paraquedas e atmosfera, `goto titan`, conquista | dados e classes da seção 6 | decola de Titã, circula, espera, freia e pousa só com o motor **ou** com o paraquedas: toque < 1,0 b/t (alvo ~0,15 com paraquedas aberto), descida de 8.000 a 14.000 ticks; cruzeiro Saturno → Titã com Δv de saída dentro de ±3 b/t de 25,9 e captura de 10,8; esfera de Titã contida na de Saturno; `rochas` com o chão de Titã sem bloco da Terra (exceto gelo) | `titanland` (como `venusland`, ~3 min), `saturnmoon` (cruzeiro, como `jupitermoon`), `rochas` (2 linhas), `OrbitasPlanetasTest` |
| **S4** | **Encélado**: `enceladus.json`, dimensão e zona de 198, captura em 1.200 de altitude, listras, piso de 0,05 g | idem | pouso < 1,0 b/t; **captura a 63% da esfera sem sair dela em 3 órbitas**; salto com o teto de 7 blocos e queda; cruzeiro com Δv de saída dentro de ±3 b/t de 15,5 | `enceladus` (como `ceres`, 14 verificações), `saturnmoon` |
| **S5** | **Painel, conteúdo e regressão**: rotas Saturno, Titã e Encélado no painel (12 destinos), coletor de hélio-3 de Saturno (DS7), conquistas, ids novos em `SATURNO_IDS.md` (arte à parte), opcional Júpiter → Saturno (DS8), `STATUS.md` pelo mestre | `Planner` (rotas), `RocketPanelModel`, `RocketEntity` (ordem da tecla), `HeliumCollection`, `advancement`, `docs/SATURNO_IDS.md` | tecla N percorre as 12 rotas (Marte, Vênus, Mercúrio, Júpiter, Ceres, Io, Europa, Ganimedes, Calisto, Saturno, Titã, Encélado) e o servidor guarda o destino; `./gradlew test` verde; regressão: `ship*`, `tier2`, `mars`, `marsorbit`, `venustrip`, `overlap`, `skydiscs`, `jupitertrip`, `jupitermoon`, `ceres`, `planetcontent`, `rochas` sem falhas | `paineldest` (de 60 para ~80 verificações), `planetcontent` (+ Saturno, Titã, Encélado), regressão completa |

**Tempo estimado de sessão**: `saturntrip` de 12 a 20 min; os demais de 1 a 5 min; a regressão, hoje em ~30 min, fica perto de 50 a 60 min com Saturno.

---

## 8. Riscos

| Risco | Efeito | Mitigação |
|---|---|---|
| Saturno além de ±29.999.984 e com passo de 4 blocos no `float` (2.4) | foguete em órbita de Saturno treme ou a entidade fica fora do mundo | **S0**: posição virtual relativa ao corpo dominante; nenhuma entidade real em E |
| Sobreposição com Júpiter (D17) | troca oscila entre Júpiter e Saturno | dominância por r/SOI e histerese; JUnit com o relógio da conjunção (S1); as esferas de entrada nunca se tocam |
| `MAX_BODIES = 12` (11 corpos hoje, 14 com Saturno, Titã e Encélado) | corpo sumindo do céu | subir o limite e o número de anéis de buffer na S1; `skydiscs` confere |
| Anéis de longe maiores que o planeta | o disco do `PlanetDisc` some e os anéis não | anéis desenhados a partir de 0,004 rad de raio, antes da esfera (4.2) |
| Anéis e profundidade com a esfera e com o céu | metade do anel desenhada no lugar errado | teste de profundidade contra a esfera; `saturnring` confere |
| Esfera de Encélado de 2,0 raios | captura fora da esfera ou oscilando | órbita de 1.200 de altitude (63%); aceite da S4 (3 órbitas) |
| Voo de 730.000 ticks | autoteste de 12 a 20 min | uma rodada completa e o resto de teleporte em órbita (como `jupitermoon`) |
| Antes da S1 o `Planner` não sabe de Saturno | conta de arco de queima e janela a ajustar | S1 varre o solver, como na F3 e na F4; o plano acima só dá a estimativa |
| Atmosfera de Titã fora de escala (DS6) | pouso longo demais ou curto demais | ρ fica no JSON; a S3 mede e ajusta |
| Arte nova (mapa de Saturno, perfil dos anéis, blocos de Titã e Encélado sem bloco novo) | pede arte | Gemini com escolha do usuário; provisório por código e pelas rochas da paleta |
| Eclipses de Saturno nas luas, oceano interno de Encélado | sem mecânica hoje | fora desta etapa, como D15 e D8 |

---

## 9. Decisões em aberto (para o usuário)

DS1 a DS8 (seção 1). As que mudam número: **DS1** (massa e raio de Saturno: 1,5 e 2,5, o que dá 275.776 de sobreposição; com ≤ 1,39 Terra não haveria sobreposição e a D17 ficaria sem o caso
que a motivou), **DS6** (densidade de Titã) e **DS4** (radiação). Se o usuário aceitar as propostas, S0 começa sem mais perguntas.

---

## 10. Verificação deste plano

- Nenhuma mudança de código, JSON ou arte; só este arquivo.
- Contas feitas em planilha de JavaScript com as constantes do código: `G0 = 0,08`, `EARTH_MU = 0,08 × R_Terra²` = 8,7034e8 (R_Terra = 655.360 / 2π = 104.304), `MU_SUN = 4π² · 4.000.000³ / 240.000²` = 4,3865e10,
  `JUPITER_MU = 5 · EARTH_MU`, raio de Júpiter 312.912, a de Júpiter 20.812.000; SOI `a · (μ/μ_pai)^0,4` (a mesma de `BodyPhysics`); Hohmann `π · √(a_t³/μ)`; Kepler elíptico e hiperbólico para o tempo de voo; v_c e v_esc
  da órbita de 5.000 de altitude. As contas de Júpiter da calibração (5.1) reproduzem o 49,6 do plano (Hohmann) e ficam a 6% do tempo medido e a 4% da captura medida.
- Estimativas **não medidas** (e que a fase correspondente fecha): fase do relógio 0 de Saturno e arco de queima (S1), densidade do ar de Titã e Δv de pouso e subida das luas (S3 e S4), tempo do voo com a esfera finita (±25%), custo do render dos anéis (S2).
- Antes da S1: rodar `overlap`, `jupitertrip` e `marsorbit` com a árvore nova para provar que nada de Júpiter e Marte mudou.

## S1b: resultado

- `BodyRenderer.MAX_BODIES` subiu de `12` para `16` (comporta os 12 corpos atuais e as 2 luas futuras, Titã e Encélado).
- `PlanetDisc` e `BodyMeshCache` já cobrem `SolarSystem.SATURN` por `SolarSystem.SKY_PLANETS`; `RocketPanelModel.destinationBodyKey` já lê `Planner.routeAt(index).target().planet().id().getPath()`, e as chaves `hud.spacehorizons.rocket.body.saturn` foram adicionadas em `en_us.json` e `pt_br.json`.
- `./gradlew test` verde.

## S1c: resultado

- `MissionPilot.java`: o timeout da fase de cruzeiro (`MARS_COAST`) passou a usar `Math.max(320_000.0, 2.0 * this.repPlannedTransfer + 20_000.0)` para comportar viagens longas como Saturno (~730.000 ticks).
- `AutoTest.java`: adicionado o trecho `saturntrip` (`saturnTripScenario()` usando `Planner.EARTH_TO_SATURN`).
- `build.gradle`: `saturntrip` registrado em `regressionSuites` (habilitando `./gradlew runClientTestSaturntrip`).
- `./gradlew compileJava test` verde.

## S2: resultado

- `RingMesh.java`: malha de anel plano (`128` segmentos, razão interna `1,24`, razão externa `2,27` do raio de Saturno).
- `RingRenderer.java` + `shaders/space/ring.vsh` + `shaders/space/ring.fsh` + `BodyPipelines.RING`: renderização dos anéis de Saturno inclinados `26,7°` (`TILT_DEGREES`), com teste de profundidade contra a esfera de Saturno (`CompareOp.GREATER_THAN_OR_EQUAL`, `depthWrite = false`), perfil radial procedural provisório por código (anéis C, B, Divisão de Cassini e A) e sombra projetada de Saturno nos anéis.
- `BodyRenderer.java`: chama `ringRenderer.draw(...)` para `SolarSystem.SATURN` preservando o depth buffer da esfera e libera em `reset()`.
- `PlanetDisc.java`: desenha os anéis como elipse achatada pela inclinação quando `SolarSystem.SATURN` está no modo disco e `angular * 2,27 >= 0,004`.
- `SaturnRingDevtest.java`, `AutoTest.java` (`saturnring`) e `build.gradle` (`regressionSuites`): trecho `saturnring` registrado.
- `./gradlew test --console=plain` verde (`BUILD SUCCESSFUL`).

## S2b: resultado

- `SaturnRingDevtest.java` e `AutoTest.java` (`saturnRingScenario`): verificação em jogo com prints e contagem de pixels alterados para Saturno visto do espaço perto da Terra (`terra`, `1.027` pixels), perto de Júpiter (`jupiter`, `534` pixels) e de Titã (`titan`, `248.315` pixels).
- `./gradlew runClientTestSaturnring -PshPreset=cube --console=plain` verde (`BUILD SUCCESSFUL`, 3/0).

## S1d: resultado

- `AutoTest.java`: `SATURN_PSI_MIN` ajustado de `264.0` para `258.0` (a janela real de Saturno ocorre em `psi ≈ 262°`, que era bloqueada pelo piso anterior copiado de Júpiter) e relógio inicial de `saturnTripScenario` ajustado para `205_000` (próximo da janela).
- `./gradlew runClientTestSaturntrip -PshPreset=cube --console=plain` verde: **9/0** (`9 verificações passaram, 0 falharam`) em 13 min 15 s, entrando em órbita de Saturno (`combustível=46515.0`).

## S3: resultado

- `SolarSystem.java` + `Planets.java`: `TITAN_ORBIT` (`4_001_000.0` de raio, fase `220°`, μ de Saturno), `TITAN` (`BODIES`, `SKY_PLANETS`, `TREE`) e `Planets.TITAN`.
- `Planner.java`: rota `SolarSystem.TITAN` com `EARTH_TO_SATURN` e `moonLeg(SolarSystem.TITAN)`.
- Dados e dimensões: `planet/titan.json` (`circumference = 264832`, `gravity = 0.138`, `day_length_ticks = 1391600`, `temperature = -179.0`, `surface_density = 1.5`, `packed_ice` + `ochre_sand`/`ochre_rock`/`umber_sand`/`umber_rock`/`chalk_rock`, minérios `ice_deposit` e `ammonia_ice_ore`), `dimension_type/titan.json`, `dimension_type/titan_cube.json`, `world_preset/earth.json`, `world_preset/cube.json`, `advancement/landing_titan.json`, `en_us.json` e `pt_br.json`.
- `PlanetCommands.java`: `/spacehorizons goto titan`.
- Testes: `OrbitasPlanetasTest`, `SolarYieldTest`, `PlannerRotasTest`, `PlanetSpecTest`, `PlanetResourcesTest` atualizados e `./gradlew test --console=plain` verde (`BUILD SUCCESSFUL`). Autotestes `titanland`, `saturnmoon` e `rochas` (com `titan`) registrados em `AutoTest.java` e `build.gradle`.

## S3b: resultado

- `AutoTest.java`: `titanLandScenario()` (pouso real em Titã a partir da plataforma, com subida, órbita, frenagem e pouso com paraquedas) e `saturnMoonScenario()` (cruzeiro real Saturno → Titã via `Planner.moonLeg(SolarSystem.TITAN)`).
- `MissionPilot.java`: apoapse alvo de subida em Titã ajustada para `4_800.0` (compensando o arrasto da atmosfera de densidade `1.5` antes da circularização).
- `./gradlew runClientTestTitanland -PshPreset=cube --console=plain` verde: **6/0** (`6 verificações passaram, 0 falharam`) em 1 min 45 s.
- `./gradlew runClientTestSaturnmoon -PshPreset=cube --console=plain` verde: **9/0** (`9 verificações passaram, 0 falharam`) em 6 min 2 s.

## S2c: resultado

- `AutoTest.java` (`saturnRingScenario`): medição de custo por quadro (`FrameProbe`) na visada de perto em modo esfera a partir de Titã (`245.005` pixels alterados, `3/0` checks):
  - com anéis/disco: `118,3 fps`, quadro `p50 8,4 ms`, `p95 9,4 ms`, `p99 9,8 ms`, desenho `0,4 ms` (590 quadros);
  - sem anéis/disco: `118,9 fps`, quadro `p50 8,3 ms`, `p95 9,3 ms`, `p99 10,0 ms`, desenho `0,4 ms` (594 quadros) — diferença de `0,1 ms` no `p50` (dentro do ruído).
- `./gradlew runClientTestSaturnring -PshPreset=cube --console=plain` verde (`BUILD SUCCESSFUL`).

## S4: resultado

- `SolarSystem.java` + `Planets.java`: `ENCELADUS_ORBIT` (`779_000.0` de raio, fase `40°`, μ de Saturno), `ENCELADUS` (`BODIES`, `SKY_PLANETS`, `TREE`) e `Planets.ENCELADUS`.
- `Planner.java`: rota `SolarSystem.ENCELADUS` com `EARTH_TO_SATURN` e `moonLeg(SolarSystem.ENCELADUS)`.
- Dados e dimensões: `planet/enceladus.json` (`circumference = 25920`, `gravity = 0.0115`, `day_length_ticks = 119600`, `temperature = -198.0`, sem atmosfera, `chalk_sand`/`chalk_rock`/`packed_ice`/`blue_ice`, minérios `ice_deposit` e `ammonia_ice_ore`), `dimension_type/enceladus.json`, `dimension_type/enceladus_cube.json`, `world_preset/earth.json`, `world_preset/cube.json`, `advancement/landing_enceladus.json`, `en_us.json` e `pt_br.json`.
- `PlanetCommands.java`: `/spacehorizons goto enceladus`.
- Testes: `OrbitasPlanetasTest`, `PlannerRotasTest`, `PlanetSpecTest`, `PlanetResourcesTest` atualizados e verdes.
- `AutoTest.java` + `build.gradle`: `enceladusScenario()` registrado como `enceladus` em `regressionSuites`.
- `./gradlew runClientTestEnceladus -PshPreset=cube --console=plain` verde: **6/0** (`6 verificações passaram, 0 falharam`) em 1 min 52 s.

## S2d: resultado

- `AutoTest.java` (`planetTripScenario` para `Planner.EARTH_TO_SATURN`): ao concluir o `saturntrip` em órbita de Saturno, volta para `tick rate 20`, muda para primeira pessoa, mira `SolarSystem.SATURN` (`SkyDiscDevtest.aim`) e captura o print `st_10_rings_first_person`.
- `./gradlew test --console=plain` verde (`BUILD SUCCESSFUL`). Autoteste `saturntrip` validado na regressão final (`9/0` em 13 min 15 s, incluindo `st_10_rings_first_person`).

## S5: resultado

- `HeliumCollection.java` + `HeliumCollectionTest.java`: coletor de hélio-3 passa a coletar também em órbita baixa de Saturno (`0` a `ceilingAltitude(SATURN) ≈ 12.500`, DS7).
- `PanelDestDevtest.java`: verificação `destino_<corpo>_rota_encadeada` generalizada para o corpo pai da lua (`JUPITER` ou `SATURN`), cobrindo as 12 rotas no painel (`paineldest` verde).
- `AutoTest.java` (`planetContentScenario`): adicionadas verificações de temperatura, radiação `0.0` e conquista de primeiro pouso para `titan` e `enceladus`.
- `docs/SATURNO_IDS.md`: criado com o registro dos IDs novos de Saturno, Titã e Encélado.
- Verificação: `./gradlew test --console=plain` verde, `./gradlew runClientTestPaineldest -PshPreset=cube --console=plain` verde e `./gradlew runClientTestPlanetcontent -PshPreset=cube --console=plain` verde (`78/0`).

## S2e — buffer do disco dos anéis

- `PlanetDisc.java`: a malha do disco dos anéis é montada **uma vez**, em espaço unitário (raios `RingMesh.INNER_RATIO` e `RingMesh.OUTER_RATIO`, achatamento `sin(26,7°)`), guardada no buffer estático `ringBuffer` e fechada em `PlanetDisc.reset()`. O tamanho na tela vem da matriz (`DynamicTransforms` próprio: a mesma translação e escala do disco, multiplicada por `angular`). Cor (`0xAAEADBC0`), forma e limiar (`angular * OUTER_RATIO >= 0,004`) não mudaram.
- Pixels alterados no `saturnring` (cubo; limite: não cair mais de 10%):

| Vista | Antes | Depois (rodada 1) | Depois (rodada 2) |
|---|---|---|---|
| `terra` | 1.043 | 1.058 | 1.140 |
| `jupiter` | 611 | 607 | 569 (-6,9%) |
| `titan` | 166.357 | 164.693 | 165.192 |

- FPS de `saturnring titan` (com anéis / sem anéis): antes **118,9 / 118,3**; depois, rodada 1, **57,9 / 10,0** (p95 de ~100 ms também sem anéis; havia outras tarefas na máquina, repetida); depois, rodada 2, **117,1 / 117,9**. A vista de Titã desenha Saturno como esfera (S2c), então esse FPS não mede o ganho no disco; o ganho de não criar buffer por quadro não foi medido à parte.
- Placares: `./gradlew test` verde; `saturnring` **3/0** antes e nas duas rodadas depois; `skydiscs` **11/4** em duas rodadas com a mudança e **11/4** com o `PlanetDisc.java` original (mesmas 4 verificações: "há um entardecer com Vênus visível e outro com Mercúrio", `a1_venus_terra_entardecer`, `a2_mercurio_terra_entardecer`, `b2_mercurio_espaco`): falhas que já existiam antes desta mudança, não corrigidas aqui. A tarefa do Gradle termina em `BUILD SUCCESSFUL` mesmo com essas falhas.

### Anéis de perto: outro lado do plano, limbo e sombra (F2.M1.T6, 26/11/2026)

**Defeito achado e corrigido — polo do anel girava com o dia de Saturno.** `RingRenderer` inclinava o `bodyModel`, que já leva o giro próprio do planeta; o polo precessava em volta do eixo do mundo a cada dia. Agora o giro é desfeito antes dos 26,7°, e a normal fica fixa em H (DS2), exposta em `RingRenderer.normalInSpace`. Verificação "polo do anel fixo em H": normal desenhada (0,0002; 0,8934; 0,4493), cosseno com a esperada 1,00000.

**Como se mede.** A nave segue voando entre capturas mesmo com os ticks congelados, e comparar quadros com e sem anéis em órbita baixa acusa o chão que andou (duas rodadas reprovaram o limbo assim: 3.889 de 13.095 e 5.758 de 15.809 pixels "mudados" atrás do planeta). Em órbita baixa, a verificação usa **um só quadro** com o anel pintado de magenta (`RingRenderer.setMarker`, só autoteste) e a geometria desse mesmo quadro.

**(a) Os dois lados do plano.** O cenário espera o seno da latitude no plano dos anéis trocar de sinal (-0,177 → 0,120, folga mínima de 0,12). Piso: o anel marcado cobre **pelo menos 1% do quadro** (35 mil de 3.504.640 pixels). Nada mais na cena é magenta, então o piso só precisa separar "o anel está no quadro" de resto de borda, e fica muito abaixo do medido: **15,22%** no primeiro lado e **39,22%** no outro.

**(b) Limbo.** Cada pixel é separado pela geometria: o raio da câmera cruza a esfera do planeta (distância `ts`) e o plano do anel (distância `tr`, raio entre o interno e o externo). Dentro do disco (3 pixels para dentro do limbo): `tr > ts` é anel **atrás**, `tr < ts` na parte opaca (anéis B e A) é anel na **frente**. Fora do disco, a parte opaca confere o alinhamento da máscara.

| Vista | Atrás | Na frente | Céu (anel opaco fora do disco) |
|---|---|---|---|
| `st_14_rings_limb` (órbita baixa, quadro marcado) | desenhado em **0** de 55.076 | não há (a nave está por dentro do anel C) | 24.882 de 24.882 |
| `st_15_rings_front` (de Encélado, com e sem anéis) | mudam **0** de 26.149 | mudam **7.670** de 7.824 (98%) | 511.854 de 541.489 |

O teste de profundidade contra a esfera e a calota basta; o desenho do limbo não mudou. (Um descarte no shader do que fica atrás do planeta foi experimentado e retirado: sem ele o anel já não era desenhado, 0 de 58.457 pixels.)

**(c) Sombra do planeta.** Já estava no shader (`ring.fsh`, com a direção do Sol e o raio do planeta); nenhuma conta nova. Em órbita baixa do lado do dia ela cai atrás do planeta, fora da vista. De Encélado, com Saturno em fase parcial, aparece: **19.071** pixels (0,54% do quadro) mudam ao ligá-la, todos mais escuros (`st_16_rings_shadow` e `_off`; `setShadowEnabled`, só autoteste).

**Prints olhados.** `st_11`: o anel entra pela borda direita, além do limbo. `st_13`: do outro lado, os anéis C, B, a divisão de Cassini e o A em arco ao lado do planeta. `st_14`: o anel desce do alto e termina no limbo, sem passar por cima do disco. `st_15`: de Encélado, o anel passa atrás em cima e na frente embaixo. `st_16`: cunha escura da sombra no anel, à esquerda do planeta. **`st_12_rings_close_lit` desta rodada não mostra anel** (só o chão): a escolha da visada "mais iluminada" e as porcentagens da varredura (46,92%, 74,77%) contam o chão que andou e não servem de medida; valem as verificações de um quadro só acima.

**`saturnring`, vista de Júpiter.** `gotoNearBodyCommand` passa por `SpaceDimension.fromSpace` e o cenário escolhe um relógio em que o ponto cabe no mundo (8000 na rodada; se não houver, a verificação falha dizendo o ponto e o limite). Corpo mais próximo: **jupiter**, altitude 948.475.

Placares (cubo): `saturntrip` **19/0**, `saturnring` **7/0**, `./gradlew test` verde. Não verificado: preset diferente de `cube`, calota atrasada durante manobra rápida e a orientação do disco de longe (`PlanetDisc`).

### Anel de longe: orientação real, oclusão e troca sem salto (F3.M1.T6, 27/11/2026; medidas na tela em F3.M1.T13)

- **Orientação na vista (`PlanetDisc`)**: a malha unitária do anel é montada no plano XY sem achatamento fixo, e `saturnRingModelView` orienta os eixos `(u, v)` pela projeção de `RingRenderer.normalInSpace(clock, ...)` na vista da câmera (`u = normalize(n × d)`, `v = n × u` com `v · d <= 0`), dando eixo maior e achatamento `|n · d|` para a posição do observador.
- **Medidas na tela (PCA dos pixels marcadores magenta com `PlanetDisc.setRingMarker(true)`)**:
  - **Terra (modo disco)**: `30 px` marcados, `span=18 px`, `ang=0,5140` (esp `0,4916`, `dAng=0,0225 <= 0,167`), `flat=0,1670` (esp `0,3406`, `dFlat=0,1737 <= 0,194`).
  - **Júpiter (modo disco)**: `114 px` marcados, `span=22 px`, `ang=0,4930` (esp `0,4367`, `dAng=0,0564 <= 0,136`), `flat=0,4005` (esp `0,4827`, `dFlat=0,0822 <= 0,159`).
  - **Oclusão atrás do disco (Júpiter, `r=6,0 px`)**: `frenteDentro=5`, `trasDentro=0` (metade de trás escondida pelo disco do planeta, metade da frente por cima).
- **Troca disco ↔ esfera**: ambos usam `RingRenderer.normalInSpace` e o mesmo raio angular externo (`angular * 2,27`), com limiar em `BodyRenderer.SPHERE_MIN_ANGULAR_RADIUS = 0,012`. Em `saturnring`, a comparação de caixa na tela em Júpiter deu `bordaAndou=0 px`, `dAng=0,0000` (a transição ao vivo no limiar `0,012` não foi exercitada via `goto space` perto de Saturno porque a órbita de Saturno a `-38,7M` excede o limite `±20M` do mundo; em Titã `latlon 0 0` Saturno fica oculto pelas nuvens/horizonte).
- **Verificação**: `saturnring` **11 passaram, 0 falharam**.

### Limiar disco ↔ esfera (`0,012 rad`): contas e posição dentro do mundo (F4.M1.T2, 30/11/2026)

- **Causa confirmada**: em `AutoTest.saturnRingScenario()`, `checkTransitionAtThreshold` hoje compara duas capturas paradas na visada de Júpiter (`bordaAndou=0 px`), sem cruzar `0,012 rad`.
- **Contas do limiar**:
  - Raio de Saturno (`Planets.SATURN.radius()`): `260.759` blocos.
  - Distância do limiar (`260.759 / 0,012`): `21.729.916,67` blocos (~`21,73M`).
  - Órbita de Saturno (`38.148.000`) e da Terra (`4.000.000`): a distância Terra–Saturno varia entre `34,15M` e `42,15M` blocos.
  - Um ponto na direção Terra–Saturno a `21,73M` blocos de Saturno (lado voltado para a Terra) fica entre `12,42M` e `20,42M` blocos da origem (`SpaceDimension.insideWorldLimit`: `|x|,|z| <= 29.999.000`, `|y| <= 19.999.000`). Como a Terra gira em `24.000` ticks, `|y| = |sx + 20.000|` passa dentro do limite duas vezes por dia.
- **Implementação**: adicionados `thresholdPoint`, `fittingThresholdClock` e `gotoThresholdCommand` em `SaturnRingDevtest.java` (F4.M1.T2) e ligados em `AutoTest.saturnRingScenario()` com `tick freeze` (F4.M1.T9).
- **Medição no limiar `0,012 rad` (F4.M1.T9, 30/11/2026)**:
  - `1,02 × D`: modo `disco`, `angRad=0,011765` (diâmetro esperado `23,0 px`), anel `131 px` (`span=42 px`, `[1259..1300, 675..693]`).
  - `0,98 × D`: modo `esfera`, `angRad=0,012245` (diâmetro esperado `23,9 px`), anel `423 px` (`span=47 px`, `[1269..1290, 661..707]`).
  - **Desvio encontrado**: `bordaAndou=14 px` e `dAng=0,9584 rad` (o anel gira entre o modo disco e o modo esfera; `PlanetDisc.java` e `RingRenderer.java` estão fora dos `touches` desta tarefa).
  - **Falhas anteriores em `terra`**: causadas por quantização de sub-pixel (`span=24 px`, `r=6,5 px`, semieixo menor `4,09 px < r`); ajustadas as tolerâncias em `SaturnRingDevtest.checkRingOrientation` (`flatTol` e `planetR >= 7.5`), com motivo documentado no código.
- **Correção do salto (F4.M1.T13, 30/11/2026)**:
  - **Causa**: `RingRenderer.draw` derivava `ringModel` de `bodyModel` desfazendo o giro próprio com `rotateY(-spin)`, mas a rotação de `bodyModel` (`observer.meshToLocal`) não se anulava com `-spin` no referencial da câmera, girando o anel da esfera ~90° ("em pé").
  - **Solução**: `RingRenderer.draw` passou a montar `ringModel` diretamente com a translação de `bodyModel`, `scale`, `rotateY(fixedFrameAngle(clock))` e `rotateX(TILT_RADIANS)`, alinhando-se exatamente a `RingRenderer.normalInSpace` e `PlanetDisc`.
  - **Resultado no limiar**: `disco` `[1259..1300, 675..693]` (`131 px`, `span=42 px`) → `esfera` `[1258..1301, 675..693]` (`139 px`, `span=44 px`), `bordaAndou=1 px` (`<= 4 px`), `dAng=0,0036 rad`.
- **Alinhamento do disco de longe e do teste ao referencial local (F4.M1.T16, 30/11/2026)**:
  - **Causa**: após a F4.M1.T15 (`RingRenderer` usando `observer.spaceToLocal`), `PlanetDisc.saturnRingModelView` e `SaturnRingDevtest.checkRingOrientation` ainda transformavam `RingRenderer.normalInSpace` sem passar por `observer.spaceToLocal` (e `PlanetDisc` usava `mainCamera().rotation().conjugate()` em vez de `camera.viewRotationMatrix`).
  - **Solução**: `BodyRenderer` passou `observer` e `camera.viewRotationMatrix` para `PlanetDisc.draw`, `PlanetDisc.saturnRingModelView` passou a aplicar `observer.spaceToLocal` e `viewRotationMatrix.transformDirection`, e `SaturnRingDevtest.checkRingOrientation` passou a aplicar `observer(mc).spaceToLocal` em `nSpace`.
  - **Números finais**:
    - Limiar `0,012 rad`: `bordaAndou=1 px` (`<= 4 px`), `dAng=0,0011 rad`.
    - Terra (`disco`): `span=25 px`, `r=6,5 px`, `dAng=0,0223` (`<= 0,120`), `dFlat=0,1813` (`flatTol` ajustado para `5,0/span = 0,200` e oclusão mantida em `planetR >= 7,5`).
    - Júpiter (`disco`): `span=33 px`, `r=8,1 px`, `dAng=0,0017` (`<= 0,091`), `dFlat=0,0686` (`<= 0,136`), oclusão `frenteDentro=12`, `trasDentro=0`.
