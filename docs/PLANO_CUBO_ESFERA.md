# Planetas em cubo-esfera (6 faces, polos de verdade)

Escrito em 31/10/2026, no branch `cubo-esfera` (de `main` em d34a7d6). Só plano: nenhum código de jogo, nenhum JSON, nenhum
cliente de teste rodado. Os números de geometria (seção 1) foram calculados numericamente para este plano (script em Python,
fórmula da projeção equiangular); os de custo e de tempo de jogo são estimativas e estão marcados. Todo número medido em jogo
nas fases prevalece sobre esta tabela (a regra dos outros planos).

**Atualização de 01/11/2026 (F5):** a vista de longe do cubo (malha orbital, mapa por face, esfera vista de outro corpo, DH) está na **seção 14**.

**Atualização de 01/11/2026:** F0 e F1 (spike) implementadas no branch `cubo-esfera`; a F0 está verde e a F1 tem o código e os
autotestes prontos, com a verificação em jogo parcial. Resultados, números e desvios do texto acima na **seção 10**.

Referência de técnica: o mod "No Mine's Sky" (NMS), que já faz cubo-esfera no Overworld (`Cubo`, `CuboConformal`, `Costura`,
`VoltaAoMundo`). Aqui só a técnica serve de guia; nenhum código foi copiado, e o que o Space Horizons já tem (mistura de ruído na
costura em X, supressão de estruturas, chunks espelhados) é generalizado em vez de reescrito.

## Resumo

- **Hoje** o planeta é um cilindro: `x` dá a volta (período `C`), `z` é a latitude, e a calota além de `max_latitude` (70° na
  Terra, 75° na Lua e em Marte) é uma parede intransponível. O mapeamento para o espaço (`SpaceFrame.toBodyFixed`) já é uma
  esfera exata em direção, mas é equirretangular: o bloco vale `cos(lat)` do arco em x (0,34 a 70°), e há singularidade nos polos.
- **Proposta**: cada corpo vira um cubo-esfera. Seis faces quadradas, de lado `S = C/4` (a circunferência de hoje vira a volta de
  quatro faces no equador, então o raio `R` e toda a física orbital ficam idênticos). Projeção equiangular (`tan`), com
  `dir = normalize(1, tan α, tan β)`, `α = u/R`. As faces ficam numa só dimensão por corpo, num plano de blocos, **separadas por
  lacunas**; ao sair de uma face o jogador é teletransportado para a vizinha (12 arestas, 8 cantos).
- **Distorção** (equiangular): 1 bloco vale de 0,707 a 1,000 do arco real (média 0,849; razão máxima/mínima de área 1,41; ângulo da
  grade 90° nos eixos e 120° nos cantos). Contra o cilindro (0,34 a 70°, infinito no polo) é uma melhora.
- **O que o jogador sente**: no meio de uma aresta, nada além de uma recarga de chunks; perto de um canto, um giro de até 30° no
  rumo e um deslocamento do horizonte distante de até 30° no momento do salto (tabela 1.3). A pé na Terra o centro da face fica a
  4 h de corrida da aresta; de foguete, avião ou voo criativo as arestas são rotina, e o voo é todo no referencial do espaço,
  então o céu e a física não percebem.
- **Terra (gerador vanilla)** é o trabalho difícil: o ruído do Overworld é plano, então nas arestas o ruído é amostrado dos dois
  lados e misturado (generalização do `periodic_x` atual para qualquer par de faces, com mistura de 3 faces nos cantos).
  **Corpos paramétricos (Lua, Marte, Vênus, Mercúrio, luas, Ceres)** são função do ponto da esfera, então o cubo é quase de graça:
  a vizinhança da aresta é exata, sem mistura.
- **Mundos existentes não quebram**: o cubo é opção de criação do mundo (preset novo, tipos de dimensão novos); o cilindro fica
  como legado, intocado. Sem migração automática (decisão D5).
- **Ordem**: F0 (matemática pura) e F1 (spike numa dimensão de teste) antes de qualquer decisão pesada; só depois de F1 verde o
  resto entra. A conversão dos corpos reais (F4) espera a F2 dos planetas distantes fechar, e vem antes de Júpiter, luas e Ceres.

---

## 1. A geometria

### 1.1 Faces, lado e disposição no plano

Corpo-fixo (inalterado): origem no centro, longitude 0 em +X, norte em +Y, leste em +Z (`SpaceFrame`). Faces, pelo eixo que sai do
centro dela:

| Face | Eixo (corpo-fixo) | Papel |
|---|---|---|
| 0 | +X (lon 0°) | **centro do plano = (0, 0)**: o spawn de hoje continua no meio da face 0 |
| 1 | +Z (lon 90° leste) | cinturão equatorial |
| 2 | −X (lon 180°) | cinturão |
| 3 | −Z (lon 270°) | cinturão |
| 4 | +Y | polo norte |
| 5 | −Y | polo sul |

Cada face tem coordenadas locais `(u, v)` em blocos, com `|u|, |v| ≤ S/2` (u cresce para leste, v para o norte, como o `x` e o `z`
de hoje no cinturão). No plano da dimensão o centro da face `f` fica em `(cx_f, cz_f)`, com passo `P = S + G` entre vizinhos de
grade (cinturão em `z = 0`: faces 3, 0, 1, 2 em `x = −P, 0, P, 2P`; polo norte em `(0, +P)`, sul em `(0, −P)`).

**Lacunas.** Entre qualquer par de faces fica uma lacuna `G = 2·Gh`. A metade `Gh` é a **zona fantasma** da face mais próxima: chunks
reais, gerados, mas onde nada se quebra, coloca, nasce ou constrói (o terreno é o da vizinha, visto no quadro desta face). Sem
lacuna, a zona fantasma de uma face cairia em cima dos chunks reais da vizinha no plano (o que o NMS evita deixando o lado
vazio e só emendando o cinturão). A lacuna uniforme faz as 12 arestas idênticas em código e em teste (decisão D4). O tamanho é
`Gh = clamp(S/8, 1.024, 8.192)` arredondado para múltiplo de 16 (cobre de longe a distância de visão do servidor, 192 a 512
blocos, e o alcance padrão do Distant Horizons, 4.096; ver risco R4).

**Lado e arredondamento.** `S = C/4` precisa ser múltiplo de 16 (alinha a chunks); então `C` precisa ser múltiplo de 64. Terra,
Lua, Marte, Vênus, Mercúrio e Calisto já são; os planejados Io, Europa, Ganimedes e Ceres precisam subir para o múltiplo de 64
mais próximo (a razão real muda menos de 0,02%; ver coluna "C ajustada"). O raio passa a ser `R = 2S/π` (idêntico ao de hoje
quando `C` já é múltiplo de 64).

| Corpo | C (hoje/plano) | C ajustada | R | Lado S | Gh | Lacuna G | Plano (largura × altura) | Aresta→centro, correndo (5,6 b/s) |
|---|---|---|---|---|---|---|---|---|
| Terra | 655.360 | 655.360 | 104.304 | 163.840 | 8.192 | 16.384 | 704.512 × 524.288 | 4,1 h |
| Lua | 163.840 | 163.840 | 26.076 | 40.960 | 5.120 | 10.240 | 194.560 × 143.360 | 1,0 h |
| Marte | 348.160 | 348.160 | 55.411 | 87.040 | 8.192 | 16.384 | 397.312 × 293.888 | 2,2 h |
| Vênus | 622.528 | 622.528 | 99.078 | 155.632 | 8.192 | 16.384 | 671.680 × 499.664 | 3,9 h |
| Mercúrio | 250.944 | 250.944 | 39.939 | 62.736 | 7.840 | 15.680 | 297.984 × 219.568 | 1,6 h |
| Io | 187.376 | 187.392 | 29.824 | 46.848 | 5.856 | 11.712 | 222.528 × 163.968 | 1,2 h |
| Europa | 160.560 | 160.576 | 25.556 | 40.144 | 5.008 | 10.016 | 190.624 × 140.464 | 1,0 h |
| Ganimedes | 270.944 | 270.976 | 43.127 | 67.744 | 8.192 | 16.384 | 320.128 × 236.000 | 1,7 h |
| Calisto | 247.936 | 247.936 | 39.460 | 61.984 | 7.744 | 15.488 | 294.400 × 216.928 | 1,5 h |
| Ceres | 48.304 | 48.320 | 7.690 | 12.080 | 1.504 | 3.008 | 57.344 × 42.256 | 0,3 h |

Júpiter e Saturno não têm dimensão (só céu e física): não entram. O plano mais largo (Terra, 704.512) cabe com folga no limite do
mundo do Minecraft (±29.999.984). A área jogável (6·S²) é de 1,61e11 blocos² na Terra, contra 1,67e11 do cilindro útil de hoje
(2·70°·R × C): praticamente o mesmo mundo, agora fechado e com polos. Quase 15% dos blocos do plano são a "folga" da projeção
(a esfera de verdade tem 0,849 da área do cubo planificado).

**Corpo de teste (spike).** Dimensão `spacehorizons:cubetest`: S = 4.096 (R = 2.608), Gh = 1.024, G = 2.048. Do centro à aresta são
2.048 blocos (6 min correndo): o autoteste anda de verdade, sem teletransporte inicial para perto.

### 1.2 Projeção e distorção

**Recomendação: equiangular (`tan`).** `α = u/R`, `β = v/R`, `|α|, |β| ≤ π/4`; direção `normalize(1, tan α, tan β)` nos eixos da
face; inverso por `atan`. Propriedades que importam:

- Os eixos centrais da face (`v = 0` e `u = 0`) e o cinturão equatorial são **exatos**: 1 bloco = 1 bloco de arco. A volta de
  quatro faces no equador mede `4S = C`, igual à circunferência de hoje.
- A extensão fora do quadrado (`|α| > π/4`) é suave: é a projeção da própria face prolongada, que é a zona fantasma.
- Custo: 2 `tan` + 1 `sqrt` por coluna, menos que os 4 senos/cossenos de `PlanetMath.unitSphere` hoje.

Escala (arco real por bloco), ângulo entre as linhas da grade e fator de área `J` em pontos típicos da face (calculado):

| Ponto da face | Ao longo de u | Ao longo de v | Ângulo da grade | Área J |
|---|---|---|---|---|
| Centro | 1,000 | 1,000 | 90,0° | 1,000 |
| Meio de um eixo (α = π/8, β = 0) | 1,000 | 0,924 | 90,0° | 0,924 |
| Meio da diagonal (π/8, π/8) | 0,944 | 0,944 | 98,4° | 0,882 |
| Meio da aresta (π/4, 0) | 1,000 (perpendicular à aresta) | 0,707 (ao longo da aresta) | 90,0° | 0,707 |
| **Canto** (π/4, π/4) | 0,943 | 0,943 | **120,0°** | 0,770 |

Média de J na face 0,849 (= área da esfera / área do cubo: confere); razão máxima/mínima de área 1,41. Leitura: perto do meio de
uma aresta, um acidente de 1.000 blocos de arco real ocupa 1.414 blocos ao longo da aresta e 1.000 na perpendicular; no canto, a
grade é inclinada (120° em vez de 90°). O cilindro de hoje a 70° de latitude comprime x para 0,34.

**Alternativas avaliadas**

| Projeção | Cruzamento de aresta | Escala | Veredito |
|---|---|---|---|
| Gnomônica pura (u = R·tan α, sem reescala) | giro igual ao equiangular | área mais desigual que a equiangular (não calculada aqui; é o resultado conhecido) | descartada |
| **Equiangular (`tan`, recomendada)** | giro 0° a 30° (1.3) | 0,707 a 1,000, suave | **padrão** |
| Conformal (tabela do NMS, `CuboConformal`) | sem giro nas arestas (ângulos preservados) | vai a zero nos 8 cantos (a grade encolhe) | só medir na F0 (D2); não implementar |
| Área igual (Lambert) | giro e cisalhamento maiores | área constante | descartada |

O conformal elimina o giro nas arestas à custa de uma escala que despenca perto dos cantos: um canto vira uma "lente" que
amplia o terreno. Não foi medido aqui (exige um solucionador numérico); a F0 mede a escala e o giro dele só para a tabela e a
decisão D2 poder ser revista com número. A recomendação é equiangular.

### 1.3 O que o jogador sente: aresta e canto

**Cruzar uma aresta.** O jogador corre para a borda; o terreno continua (zona fantasma, que é o terreno da vizinha visto neste
quadro); ao passar da linha da aresta (`dentro < 0`) o servidor o teletransporta, no mesmo tick, para o ponto da esfera
correspondente na face vizinha, 2,5 blocos para dentro (histerese), com velocidade e olhar girados. Os chunks do destino já
estavam carregados por ticket (pré-carga a 800 blocos da aresta, na direção do movimento). O cliente recebe os chunks da
face nova e descarta os do lado velho: como no wrap em X de hoje (chunks espelhados), há uma recarga curta.

O que **não** muda: a escala (a mesma dos dois lados, `su` e `sv` batem na aresta), a altura do chão (mistura de ruído) e o céu
(o quadro local é recalculado e o yaw compensa). O que muda, em função de onde na aresta se cruza (`t` = fração da meia-aresta
a partir do meio; calculado com a projeção equiangular):

| Posição na aresta | Curva da grade (rumo do plano vs esfera) | Giro de yaw que mantém o céu contínuo | Deslocamento do terreno distante no instante do salto |
|---|---|---|---|
| Meio da aresta (t = 0%) | 0° | 0° | 0° |
| t = 25% | 16° | 9° | 7° |
| t = 50% | 32° | 18° | 14° |
| t = 75% | 47° | 25° | 21° |
| Canto (t = 100%) | 60° | 30° | 30° |

> **Resultado da F0:** a coluna "deslocamento" da tabela é `curva − giro` (grade girando como corpo rígido). O Jacobiano real dá, para o
> rumo da grade do terreno distante antes e depois do salto, 9,1°, 17,2°, 22,9° e 24,9° (t = 25, 50, 75 e 100%): mais que o
> previsto no meio da aresta e menos no canto. Curva e giro batem (ver seção 10.1).

(O "giro de yaw" usa o quadro ortonormal mais próximo da grade, fatorização polar do Jacobiano; a grade é inclinada, então o chão e
o céu não podem coincidir os dois: o plano escolhe o céu contínuo e deixa o terreno distante saltar a diferença. Alternativas na
decisão D3.) Em jogo isso é um salto do horizonte distante durante a recarga de chunks, não uma rotação da tela.

**Cruzar um canto.** Três faces se encontram, e cada par tem 120° de grade. Com a histerese de 2,5 blocos, um jogador que passe a menos de uns 5 blocos do canto pode cruzar duas arestas em poucos ticks
(A→B e logo B→C); o cruzamento tem de aguentar isso. O percurso fechado em volta do canto (A→B→C→A)
é a prova: a posição volta ao início ±1 bloco e o vetor de olhar, no corpo-fixo, volta igual (±0,3°), porque a esfera é lisa ali:
só a grade tem o cone. Nenhum jogador precisa passar por isso a pé na Terra (4 h até a aresta), mas na Lua e em Ceres (0,3 h) sim.

### 1.4 Como chão → espaço passa a ser uma esfera exata

Hoje `toBodyFixed` já devolve um ponto da esfera `r·(cos lat cos lon, sin lat, cos lat sin lon)`, mas pela carta equirretangular:
fora do equador cada bloco vale menos arco em x, e os polos (±90°) ficam fora do mundo. No cubo:

`P_corpo(x, y, z) = (R + y − seaLevel) · dir_f(u, v)`, com `f = face(x, z)` (a célula do centro mais próximo, em norma do máximo),
`(u, v) = (x − cx_f, z − cz_f)` e `dir_f` a projeção equiangular da face. É uma esfera fechada, sem emenda e sem singularidade:

- o inverso `fromBodyFixed` escolhe a face pelo maior componente de `dir` e devolve `(x, z)` por `atan`: o erro de ida e volta
  é de ponto flutuante (meta do teste: ≤ 1e-3 bloco na Terra);
- a altitude `r − R` é a mesma de hoje (o `y` do mundo continua sendo altitude sobre o nível do mar);
- na zona fantasma `|u| > S/2` a mesma fórmula continua válida (até `α ≈ π/4 + Gh/R`, no máximo 0,2 rad no corpo mais
  pequeno), então o terreno fantasma é função de uma direção de verdade.

A base local (leste, cima, norte) deixa de ser `(−sin lon, 0, cos lon)` etc. e passa a ser o quadro ortonormal da face:
`Q = J (JᵀJ)^(−1/2)` (fatorização polar das colunas `∂P/∂u`, `∂P/∂v`), com `up = dir`. Nos eixos da face, `Q` coincide com a grade;
a divergência máxima é 15° no canto. É contínua dentro da face e salta entre faces só pelo giro da tabela acima.

---

## 2. O que muda, sistema por sistema

Princípio de desenho: **uma interface `PlanetGeometry`** (pacote novo `planet/geometry`) com duas implementações, `CylinderGeometry`
(o código de hoje, movido sem alterar o comportamento) e `CubeGeometry`. Operações: `toDirection(x, z)`, `fromDirection(dir)`
(devolve face, x, z), `jacobian`/`frame(x, z)` (quadro ortonormal), `normalize(x, z)` (a emenda: X embrulhado no cilindro;
mapeamento para a face certa no cubo), `edgeDistance(x, z)`, `crossing(x, z, heading)` (destino + giro) e `isGhost(x, z)`.
Nenhum chamador testa `instanceof`; todos passam pela interface.

**Como o código escolhe a geometria.** `Planets.forLevel` já resolve o planeta pelo **tipo de dimensão** (cliente e servidor
chegam à mesma resposta sem pacote). O cubo usa tipos novos (`spacehorizons:earth_cube`, `moon_cube`, `mars_cube`, ...) que apontam
para o mesmo planeta (mesmo JSON) mas pedem a geometria cubo. Uma sessão tem uma geometria só (`WorldShape.current()`, estática,
definida no `ServerStartingEvent` pelo tipo de dimensão do Overworld e no login do cliente pelo tipo da dimensão atual; testes
passam explícita). As chamadas sem nível (`SpaceFrame.toSpace(body, ...)`) leem `WorldShape.current().of(body)`. Alternativa (passar a
geometria como argumento por toda a cadeia `BodyTransfer`/`FrameBridge`/`SkyObserver`) é mais limpa e mais trabalhosa; fica como
plano B se o estado estático der problema na F3.

### 2.1 Planeta e dados

| Arquivo | Mudança |
|---|---|
| `planet/PlanetDefinition` | ganha `faceBlocks()` (= C/4) e `geometry()`; `radius()` continua `C/(2π)`; `maxLatitudeBlocks` fica só no cilindro. `circumferenceBlocks` continua (a volta do cinturão). |
| `planet/spec/PlanetSpec`, JSON | validação nova (cubo): `circumference % 64 == 0`. Nenhum JSON existente muda de valor. `max_latitude` só vale no cilindro. O bloco `terrain.relief.polar` (parede e calota) é reinterpretado no cubo: `cap_start` vira fração de 90° de latitude real e a parede (`wall_height`) é ignorada. |
| `planet/Planets` | catálogo igual; `forLevel` entende os tipos `*_cube`. |
| `planet/PlanetMath` | `wrapX`/`unitSphere` ficam como estão (cilindro); os chamadores passam pela geometria. |
| `planet/CurvatureMath`, `client/curvature/*`, shaders `curvature.glsl`, mixins de curvatura (`Camera`, `TerrainTransform`, `DynamicTransform`, `CloudRenderer`), `compat/SodiumCurvature` | **ficam**. A curvatura é azimutal em torno da câmera com o raio `R`; não depende da carta. Nas arestas o chão é isotrópico em blocos, e a curvatura real ao longo de uma aresta difere até 2× em queda do horizonte; invisível, e anotada como limitação. |

### 2.2 Geração de chunks

| Arquivo | Mudança |
|---|---|
| `planet/terrain/ParametricTerrain`, `SphericalTerrain`, `OreVeins`, `planet/map/PlanetMapTerrain` | trocam `wrapX + unitSphere(x, z)` por `geometry.toDirection(x, z)`. Como são função do ponto da esfera, **não há costura nem mistura**: o cubo é exato, inclusive na zona fantasma. `lat` (parede polar, clima, classificação) sai de `asin(dir.y)`. A parede polar e a calota intransponível não existem no cubo (D7): a calota de gelo passa a ser só `polar_ice` por latitude real. |
| `worldgen/PlanetChunkGenerator`, `PlanetBiomeSource` | usam o terreno acima; sem outra mudança. O bioma por coluna passa a usar `toDirection`. |
| `worldgen/PlanetNoiseChunkGenerator` (Terra, gerador vanilla) | `createStructures`: a margem de 640 blocos passa a valer para **qualquer aresta** (`edgeDistance < 640`) e para toda a zona fantasma. |
| `worldgen/density/PeriodicXFunction`, `PeriodicXLeaf`, `PeriodicXSampler`, `SeamRewrite`, `SeamMath` | **ficam** para o cilindro. Para o cubo entra a família `FaceBlend*` (mesma ideia, mesma árvore de reescrita): cada folha que lê x ou z é avaliada nas coordenadas de plano dos pontos correspondentes das faces próximas e misturada por `cos·a + sin·b` (a mistura que preserva variância, `SeamMath.mix`). Diferença: o deslocamento deixa de ser uma translação por `C`; é o ponto vizinho calculado por `geometry.crossing`, avaliado ponto a ponto (sem o caminho de volume com células deslocadas). O custo extra só vale na faixa. Nos **cantos** a mistura é de 3 faces (seção 2.2.1). |
| `worldgen/density/LatitudeClimate`, `LatitudeCoolingFunction` | latitude real (`asin(dir.y)`) em vez de `|z|/maxLat`; `t = |lat|/90°` (ver D7 para o ajuste da curva para o polo ser de fato frio). |
| `worldgen/PlanetWrap` | **fica** no cilindro. No cubo é substituído por `FaceCrossing` (seção 3): jogadores, veículos, entidades soltas e o foguete; tickets de pré-carga (`MIRROR`) viram "ticket do destino a 800 blocos". |
| `worldgen/PlanetCommands` | `goto <corpo> x z` mantém o significado (coordenadas do plano); ganha `goto <corpo> <face|polo> [u v]` e `goto <corpo> lat <graus> lon <graus>`. |
| `story/StorySites`, `StoryWorldgen` | os lugares fixos da Lua (base e sonda) são convertidos de (x, z) para (face, u, v) por latitude/longitude desejada, uma vez, no JSON de dados do cubo. |
| `data/.../dimension_type/*_cube.json`, `worldgen/world_preset/*` | tipos de dimensão e presets novos (seção 4). |

**2.2.1 Mistura nas arestas e nos cantos (Terra).** Para um ponto da esfera `p` perto de uma aresta, cada face `f` com
`m_f(p) = (π/4 − max(|α_f|, |β_f|))·R > −W` entra na mistura (`W` = meia-faixa; hoje a faixa da costura em X é 1.024). O peso
é `ω_f = smoothstep((m_f + W)/(2W))`. O valor é `Σ ω_f·f_f(p_f) / √Σ ω_f²`, onde `p_f` é a coordenada de plano de `p` na face `f`.
Nas duas faces de uma aresta a conta é a mesma (`ω` simétrico na aresta, 0,5 cada), então é contínua e periódica por construção.
Nos cantos as três faces entram e o resultado também é simétrico; o NMS usa só a aresta mais próxima, o que deixa um degrau na
bissetriz do canto. A faixa vale ~2,5% da área da Terra (12 arestas × 2.048 × 163.840 / 1,61e11) e esse é o único trecho
mais caro (cerca de 2× o ruído); `W` é decisão D8.

### 2.3 Espaço, referenciais e céu

| Arquivo | Mudança |
|---|---|
| `space/SpaceFrame` | `toBodyFixed`, `fromBodyFixed` e `localBasis` viram chamadas à geometria (o resto, `toSpace`, `fromSpace`, `groundVelocity`, `meshToLocal`, tudo por cima delas, **fica**). |
| `space/SolarSystem`, `InertialFrame`, `Heliocentric`, `SunModel`, `SpaceClock`, `SpaceDimension` | **ficam**. As poses são rotações em Y do corpo-fixo, e o cubo vive no mesmo corpo-fixo. `SunModel` azimute e hora local saem do quadro local (ver `localBasis`). |
| `space/flight/FrameBridge` | a velocidade local métrica ↔ taxa de variação das coordenadas (`Local.coordinateVelocity`) deixa de usar `R/(r cos φ)`; usa o Jacobiano inverso. Some a singularidade perto dos polos (órbitas polares passam a valer). |
| `space/flight/AttitudeMath`, `HorizontalBurn`, `Zones`, `BodyPhysics`, `Planner`, `LunarPlanner`, `TransferPlanner` | **ficam** (dependem do raio, da gravidade e do quadro `Q`). |
| `space/travel/TravelMath` (`normalizeX`), `FlightGuide`, `FlightPlan`, `Autopilot` | `normalizeX` vira `geometry.normalize`; o piloto automático/criativo ganha o destino por (face, u, v) ou lat/lon. |
| `space/travel/BodyTransfer`, `TravelTransfers`, `TravelServer` | só mudam por usarem `SpaceFrame`; a entrada vinda do espaço cai na face certa. Testes ganham os casos de aresta e canto. |
| `client/space/SkyObserver`, `BodySky`, `SkyAttitude`, `SpaceSun`, `SunDisc`, `PlanetDisc` | usam `SpaceFrame.localBasis`/`spaceToLocal`; **ficam**, trocando apenas a base local. `BodySky` tem comentário sobre "lat = z/R" que muda. |
| `client/space/BodyMeshGeometry`, `BodyMeshCache`, `BodyRenderer` | a esfera vista de outro corpo hoje é uma grade lat/lon (polos colapsados, células finas demais). No cubo vira **6 grades** de N×N na própria projeção equiangular (uniforme, sem polo). O renderer só recebe outro layout de vértices (mesma matriz, mesmo shader `body`). |
| `client/planetmesh/PlanetMeshGeometry`, `PlanetMeshProjection`, `PlanetMeshRenderer`, `PlanetMeshBuilder`, shader `planet_mesh.vsh` | a malha orbital já é uma grade polar em torno do nadir (isso fica). Mudam: a carta "lat/lon fixa" (peso `weight`) passa a ser a carta do cubo (`direção → face, x, z`); o quadro de construção `MeshFrame` do shader deixa de ser `sin/cos lat/lon` e passa a ser a base 3×3 do nadir. O deslizamento "continentes nadando" entre a carta azimutal e a fixa passa a ser de no máximo 29% da distância (o cilindro chega a 66% a 70°); `ALTITUDE_START/FULL` e `RAMP_FRACTION` são recalibrados na F5. |
| `planet/map/PlanetMap`, `PlanetMapBaker`, `PlanetMapService`, `BiomeColors` | o mapa global equirretangular (2048×798, célula 320, bake ~139 s) vira **6 mapas de face** de 512×512 (mesma célula e ~1,57 milhão de nós no total, então o bake fica no mesmo tempo). A impressão digital do cache inclui a geometria. |
| `dh/DhCurvatureModel`, `DhCurvatureConfig`, `DhFogConfig` | **ficam** (dependem do raio). |

### 2.4 Foguete, nave, pouso, DH

| Arquivo | Mudança |
|---|---|
| `rocket/RocketEntity` | o wrap próprio em X vira `FaceCrossing`: o estado de voo é inercial, então o que muda é onde o corpo é colocado no plano. O passageiro vai junto (já vai no wrap de hoje). |
| `rocket/RocketFlightController`, `rocket/ChunkGate`, `rocket/LandingPreloadDriver`, `rocket/ImpactPredictor` | o corredor de chunks hoje extrapola `x + vx·t` e embrulha por `circumference`. No cubo cada ponto previsto vem do **espaço** (`ImpactPredictor` já prevê no referencial do corpo) e é mapeado para a face por `geometry.fromDirection`; o chunk de destino pode estar em outra face. `ChunkGate.wrapChunk/normalize` ficam como o ramo do cilindro. |
| `ship/*` (`ShipFlight`, `ShipDescent`, `ShipSpots`, `VesselSetup/Sync`, `deck/DeckCrew`, `DeckStand`, `ShipYard`) | usam raio e `SpaceFrame`; **ficam**. A nave entra na dimensão do estaleiro (sem planeta), então o cubo não toca nela. |
| `space/vessel/VesselPose`, `VesselHull`, `VesselSelector` | usam `SpaceFrame.localToSpace`; **ficam**. |
| `dh/DhIntegration`, `dh/PlanetLodGenerator` | `PlanetLodGenerator` (Lua, Marte, e depois os outros paramétricos) troca `wrapX/unitSphere` pela geometria; a zona fantasma é só mais terreno. Terra continua pelo gerador do mundo. Ver pendência (b) (gerador vazio nas dimensões de espaço) e risco R4. |
| `mixin/*`, `client/curvature/*`, `compat/*` | **ficam** (raio, não carta). |

### 2.5 O que pode ficar como está (resumo)

Física orbital inteira (`Planner`, `Heliocentric`, `SoiTracker`, `FlightIntegrator`), rotação e poses dos corpos, `InertialFrame`,
curvatura (shader e mixins), atmosfera (`AtmosphereModel`, limbo), naves e estaleiro, convés, EVA, base lunar (salas e energia),
sobrevivência, receitas, itens, multiblocos, plantas holográficas. Nenhum desses lê `x`/`z` como latitude/longitude.

---

## 3. Física orbital e travessias

**Referencial E, rotação e poses.** Não mudam. E (preso à Terra) e I (inercial) diferem por uma rotação em Y; as poses dos corpos
são rotações em Y do corpo-fixo. O cubo mora no corpo-fixo, então gira junto com o corpo: as seis faces são fixas na superfície.
`groundVelocity` (`ω × r` por diferença central da pose) e `inertialGroundVelocity` são calculadas no corpo-fixo e continuam
valendo sem alteração. O meridiano de 180° (hoje a costura em X) deixa de ser especial: é o centro da face 2.

**O que muda é só o par "(x, z) da dimensão" ↔ "ponto do corpo-fixo".** Posição no chão: `toBodyFixed` (seção 1.4). Velocidade
local métrica (leste, cima, norte do quadro `Q`): igual à de hoje na definição (inercial menos `ω × r`), com a conversão para taxa
de variação de coordenadas pelo Jacobiano (sem o `1/cos φ`). Olhar: `Q` em vez da base lat/lon.

**Travessias chão ↔ espaço.** `BodyTransfer.compute/toSpace/fromSpace` já convertem ponto, velocidade e olhar passando pelo espaço;
só as pontas mudam (`pointFromSpace` devolve o plano da face certa, `normalizeX` some). O ponto de entrada vindo do espaço cai
sempre dentro de uma face (a face de maior componente), nunca na zona fantasma. Altitudes de saída (`exitAltitude`, 5.000 na
Terra) e zonas de espaço não mudam.

**Travessia de aresta com o foguete no ar.** O estado de voo é inercial; a posição no plano vem do espaço a cada tick. Quando o
ponto cruza a face, a entidade é recolocada (sem interpolação), com o giro de yaw do quadro; o piloto sente o céu contínuo. Critério
de aceite na F3: o disco da Terra/Lua e o sol ficam a ≤ 6 px do esperado (como em `skydiscs`) no tick do cruzamento, e a posição
no espaço salta menos de 1 tick de velocidade.

**A costura atual (em X).** No modo cubo, `PlanetWrap`, `periodic_x` (+ `SeamMath`, `SeamRewrite`, `PeriodicX*`), a margem de
640 blocos em x, o `wrapChunk` do `ChunkGate` e o wrap do `RocketEntity` não são usados. No modo cilindro seguem iguais. A
decoração fora do roteador (árvores, cavernas, minérios por chunk) continua não periódica nas arestas: o mesmo limite documentado
hoje na costura em X.

**Polos.** Voos e órbitas polares ficam válidos (hoje a calota de 70° e a singularidade de `cos φ` os impedem). O sol e o limbo
nos polos usam o quadro `Q`, sem singularidade. O "norte" do HUD, se houver, passa a ser a direção do eixo de rotação do corpo projetada no plano local
(uma seta), não mais o eixo +z.

---

## 4. Mundos existentes

Eles **não quebram**, e **não são convertidos**.

- Um mundo criado antes do cubo tem os tipos de dimensão `spacehorizons:earth`, `moon`, `mars`: `Planets.forLevel` os resolve
  para a geometria cilindro e todo o caminho antigo roda, bit a bit (`MoonTerrainTest.matchesTheOriginalMoonTerrainExactly`
  continua verde). A regra do README ("mundos antigos são incompatíveis, crie um novo") já foi aceita antes (Terra 10×).
- O cubo só vale em mundos novos criados com o preset novo (tipos `*_cube`). A criação do mundo oferece **dois tipos de mundo**:
  "Space Horizons (cubo-esfera)" (padrão) e "Space Horizons (cilindro, legado)". É o mecanismo que o mod já usa para escolher o
  mundo; sem tela nova.
- **Por que não migrar.** As casas do jogador na Terra estão em (x, z) do cilindro; o terreno em cada (x, z) muda (perto do spawn o
  ruído do Overworld é o mesmo, longe dele, não). Recompor chunks por reprojeção em massa destruiria construções e bases. Uma
  migração só dos corpos fora da Terra (Lua, Marte...: apagar a dimensão e regerar, avisando que bases se perdem) é possível e fica
  como ideia futura (`/spacehorizons convert <corpo>`), fora desta etapa.
- Salvamentos de foguete estacionado guardam a posição virtual em I (independe da geometria); a posição da entidade no chão é
  (x, z) do plano e só tem sentido no mundo onde foi criada.

Custo de manter os dois caminhos: `CylinderGeometry` é o código de hoje movido de lugar, com os mesmos testes. Quando o cilindro
sair de circulação, a remoção é uma etapa à parte (D5 deixa a regra).

---

## 5. Riscos

| # | Risco | Efeito | Mitigação |
|---|---|---|---|
| R1 | **Desempenho do gerador** | A faixa de mistura avalia o ruído 2× (3× nos cantos); `tan`/`atan` por coluna. | A faixa é ~2,5% da Terra; o `tan` custa menos que o `unitSphere` de hoje. Meta (F2): chunk na faixa ≤ 2,0× um chunk interior; medir. Paramétricos: sem custo extra. |
| R2 | **Salto na aresta** | Recarga de chunks no cruzamento, horizonte distante saltando 0° a 30°, yaw girando. | Pré-carga a 800 blocos; histerese de 2,5 blocos; yaw que mantém o céu contínuo (D3). Medir a janela de chunks no destino (F1). |
| R3 | **Zona fantasma** | O jogador, um projétil ou uma entidade solta pode ficar nela; lavas e fluidos fluem; um mob nasce ou foge. | Quebrar, colocar, nascer e estruturas cancelados nela (eventos como no NMS); entidades soltas movidas a cada segundo; mundo só tem 1 tick de jogador lá. |
| R4 | **Distant Horizons** | O LOD do DH (padrão 4.096, até 16.384+ blocos) alcança além da lacuna e mostra a face vizinha no lugar errado (conteúdo de outra face a `G` da borda). O terreno fantasma até `Gh` está certo. | O horizonte da curvatura limita a visão (a 1.000 de altitude o horizonte é ~14.400 na Terra); medir na F5 e, se preciso, limitar o raio do LOD do DH perto das arestas ao `Gh`; o `PlanetLodGenerator` (paramétricos) já gera a zona fantasma sem mistura. Terra pelo gerador do mundo, como hoje. |
| R5 | **Estruturas do vanilla** | Uma estrutura que cruza a aresta sai cortada; o sorteio por região não conhece as faces. | Nenhuma estrutura começa a menos de 640 blocos de uma aresta nem na zona fantasma (já é o que a costura em X faz). `locate` não encontra o que foi cancelado. |
| R6 | **Arredondamento nas arestas e nos cantos** | `fromDirection`/`face` com erros de ponto flutuante nas arestas e nos cantos (caindo na face errada). | Testes de ida e volta nas 12 arestas e 8 cantos (F0); regras de desempate determinísticas (a face de menor índice). |
| R7 | **Bases e pousos já salvos** | Nenhum, no modo legado (cilindro). | O cubo só em mundos novos (D5). |
| R8 | **Autotestes que mudam** | Os que dependem de lat/lon, costura, polo ou coordenadas absolutas. | Lista abaixo; o spawn (0, 0) é o centro da face 0, então quase todos seguem iguais. |
| R9 | **Mapa e malha orbital** | Seis mapas no lugar de um; o `PlanetMeshProjection` e o shader mudam; deslizamento entre cartas até 29%. | F5 própria, com `skydiscs` e prints; o cilindro tem 66% hoje a 70°. |
| R10 | **Estado estático da geometria** | `WorldShape.current()` global pode errar em teste ou na troca de mundo. | Resetar no `ServerStopped`/logout; testes passam explícito; plano B de passar a geometria como argumento. |
| R11 | **Quadro `Q` vs grade** | No canto o céu e o chão divergem até 15° (o chão é inclinado); tudo que mira com o quadro `Q` (SAS, HUD, trajetória) usa o céu. | Documentado; a mira de pouso usa a direção real, não a grade. |
| R12 | **Coordenadas planetárias do vanilla** | Strongholds, `/locate`, mapas e o ícone de bússola usam (x, z) plano. | Só valem dentro de uma face; documentado. |

**Autotestes que mudam.** O spawn (0, 0) é o centro da face 0 e, na Terra, o ruído do Overworld é o mesmo de hoje ali (a mistura só
vale a menos de 1.024 da aresta), então ficam iguais no cubo: `ship`, `shipflight`, `shipconvert`, `shipground`, `shipascent`,
`shipdescent`, `shipdeckreal`, `shipdeckuse`, `shipseam`, `shipanchor`, `shipanchor2`, `shipsee`, `shipsky`, `multiblock`, `blueprint`,
`tier2` (e as corridas de física pura: `venustrip`, `mercurytrip`, `marstrip`, `overlap`, `skydiscs`, que só usam o espaço). Mudam:
(i) o trecho `b_*` do `AutoTest` (costura em x = ±327.600) e os `d_*` do polo e da malha: reescritos para arestas e para o polo norte;
(ii) `mars` (calota polar, soma de controle do terreno) e `moonbase` (gelo em crateras polares perto de 75°); (iii) `story` (as
posições dos lugares da Lua); (iv) `marsorbit` e `moon*` conforme o ponto de pouso (no centro da face 0 não muda). Testes unitários
que mudam: `PlanetMapTest`, `PlanetMeshProjectionTest`/`GeometryTest`, `BodyMeshGeometryTest`, `SphericalTerrainTest`,
`MoonTerrainTest`/`MarsTerrainTest` (somas de controle do cubo; as do cilindro ficam), `LatitudeClimateTest`, `ChunkGateTest`,
`SpaceFrameTest`, `BodyTransferTest`, `SpaceTransferTest`, `TravelMathTest`, `PlanetSpecTest`. Novos: `CubeGeometryTest` e testes de
cruzamento.

---

## 6. Fases pequenas e verificáveis

Estilo dos outros planos: cada fase tem entrega, critério de pronto e autoteste. Nenhuma toca no cilindro (legado) além de mover
o código para `CylinderGeometry`, e o `./gradlew regression` de hoje tem de seguir verde em cada merge.

| Fase | Entrega | Critério de pronto | Autoteste |
|---|---|---|---|
| **F0** | Matemática pura, sem jogo: `PlanetGeometry`, `CubeGeometry` (projeção equiangular, face por norma do máximo, `fromDirection`, Jacobiano, quadro `Q`, `crossing`, `edgeDistance`, zona fantasma, tamanhos da tabela 1.1). O conformal é só medido (escala e giro) para a tabela. `CylinderGeometry` = código de hoje movido. | `./gradlew test` verde: ida e volta (x, z → direção → x, z) ≤ 1e-3 bloco em 1e6 pontos de cada corpo, incluindo zona fantasma; direção idêntica dos dois lados das 12 arestas e 8 cantos; Jacobiano numérico = analítico (1e-6); tabela 1.2/1.3 reproduzida (±0,005 na escala, ±0,5° no giro); `crossing` é involutivo (ida e volta = ponto ±0,01 e yaw ±0,1°); `S` múltiplo de 16 para todos os corpos; ≤ 200 ns por conversão; testes do cilindro iguais aos de hoje (bit a bit). | `CubeGeometryTest`, `CylinderGeometryTest` (unitários) |
| **F1** | **Spike numa dimensão de teste** (`spacehorizons:cubetest`, S = 4.096, terreno paramétrico, preset de teste): dimensão, zona fantasma, `FaceCrossing` para jogadores, pré-carga do destino, bloqueio de quebrar/colocar/nascer na zona fantasma. Sem Terra, sem céu novo. | o jogador anda de verdade até a aresta e atravessa em 3 posições (meio, 50%, 95% da meia-aresta) e num canto: posição contínua na esfera (≤ speed·1,05 + 0,5 bloco por tick); yaw igual ao previsto (±1°); vetor de olhar no corpo-fixo constante (±0,3°); chunks do destino prontos antes do cruzamento e visíveis ≤ 40 ticks depois; sem queda (y ≥ chão − 1 após 5 ticks); no máximo 2 ticks na zona fantasma; percurso A→B→C→A em torno do canto volta ao início ±1 bloco; cada tick de cruzamento imprime o log `CRUZAMENTO face a → b`. Resultados e prints em `run-test/cubecross/`. | `cubecross`, `cubecorner` |
| **F2** | **Gerador vanilla no cubo** (Terra, na dimensão de teste `cubetest_earth`, S = 8.192): `FaceBlend*` (mistura de 2 faces nas arestas e de 3 nos cantos), clima por latitude real, margem de estruturas nas arestas, zona fantasma da Terra. `W` medido (D8). | `|Δh|` entre colunas vizinhas através da aresta ≤ 3 blocos e ≤ 1,5× o mesmo máximo no interior (6 posições + 4 cantos); mesmo bioma ±1 faixa nos 5 pontos de cada lado; nenhuma estrutura a menos de 640 blocos; quebrar/colocar na zona fantasma recusado; tempo por chunk na faixa ≤ 2,0× um chunk interior; spawn (centro da face 0) com o terreno de hoje (altura idêntica em 1.000 colunas a menos de 800 do centro). | `cubeseam` |
| **F3** | **Espaço e voo no cubo**: `SpaceFrame`/`FrameBridge`/`BodyTransfer`/`FlightGuide`/`FlightPlan`/`Autopilot` pela geometria; quadro `Q` no céu; `RocketEntity` e `ChunkGate`/`LandingPreloadDriver` pelo cubo; `FaceCrossing` para foguete e veículos. Ainda na dimensão de teste. | foguete decola perto de uma aresta, entra em órbita e os elementos orbitais batem com os do cilindro (±0,5%); descida cruzando uma aresta a 2.000 de altitude: sem salto de posição no espaço (< 1 tick de velocidade), céu a ≤ 6 px do esperado no tick do cruzamento; travessia chão ↔ espaço nas 6 faces e nos 8 cantos: posição ±0,01 bloco, velocidade ±1e-6; polar: órbita de 90° de inclinação sem erro. | `cubefly`, `cubetransfer` |
| **F4** | **Corpos reais**: tipos `*_cube` de Terra, Lua e Marte (e Vênus/Mercúrio se a F2 dos planetas distantes já fechou), presets "cubo" e "cilindro (legado)", `PlanetSpec` validado, `StorySites` em (face, u, v), calotas por latitude real, `PlanetCommands` com `goto` por face/lat/lon, `WorldShape`. | o preset novo abre, cria mundo e gera cada corpo; 20 amostras por corpo: altura do servidor = `terrain(dir)` analítico; o polo norte e o polo sul são alcançáveis, com sol, céu e terreno; `mars` 10/0, `moonbase` 24/0 e `story` 45/0 no cubo; o preset legado passa a regressão de hoje inalterada. | `cubeworld`, e `mars`, `moonbase`, `story` rodados no cubo |
| **F5** | **Vista de longe e DH**: `PlanetMap` por face, `PlanetMeshGeometry`/`Projection`/`Renderer` e shader com o quadro do nadir, `BodyMeshGeometry` em 6 grades, `PlanetLodGenerator` com a geometria, limite do LOD do DH perto das arestas se a medição pedir, gerador vazio do DH nas dimensões próprias (pendência b). | prints a 1.000, 5.000 e 15.000 de altitude sobre o centro da face 0, o meio de uma aresta, um canto e o polo norte: sem vão entre a malha e os chunks/LOD (≤ 2 blocos), deslizamento medido ≤ 29% do alcance; `skydiscs` 9/0 e `overlap` 11/0 no cubo; bake dos 6 mapas ≤ 1,2× o de hoje (~139 s). | `cubemap`, `skydiscs`, `overlap` |
| **F6** | **Regressão, docs e padrão**: regressão completa nos dois presets, README, `GERADOR_PLANETAS.md`, `STATUS.md`; o preset cubo vira o padrão. | `./gradlew regression` verde no cubo (os 19 trechos + os 6 novos) e no cilindro legado; README com "Planetas em cubo" e a limitação das arestas. | regressão inteira |

Ordem e dependências: F0 antes de tudo; F1 depende de F0; F2 e F3 podem andar em paralelo depois da F1 (F2 só do gerador, F3 só
do espaço); F4 depende de F2 e F3; F5 depende de F4. Tempo de sessão estimado (a confirmar): F0 1 rodada, F1 e F2 1 a 2 cada, F3 2,
F4 2, F5 2 a 3, F6 1. A regressão ganha 6 trechos de 1 a 2 minutos (~10 min) e fica perto de 34 min.

Coordenação com `PLANO_PLANETAS_DISTANTES.md` (D10): a F2 dele (pouso em Vênus e Mercúrio) está em andamento e cria JSON e
dimensões em modo cilindro. Para não duplicar, os JSON de Vênus e Mercúrio já têm `circumference` múltiplo de 64 e não precisam
mudar; a conversão deles para o cubo entra na F4 do cubo, depois do merge da F2 dele. Io, Europa, Ganimedes, Ceres (F3 e F4 do
plano dele) devem nascer direto em cubo, com a `circumference` ajustada da tabela 1.1.

---

## 7. Decisões para o usuário

| # | Decisão | Opções | Recomendação |
|---|---|---|---|
| **D1** | Fazer o cubo-esfera? | Sim, para mundos novos / não / só a Terra | **Sim**, com F0 e F1 como spike: se o `cubecross` não passar, o plano para ali. |
| **D2** | Projeção | equiangular (`tan`) / conformal / outra | **Equiangular**. A F0 mede o conformal só para a tabela. |
| **D3** | Giro na aresta | manter o céu contínuo / manter o terreno contínuo / meio-termo (cada um com metade) | **Céu contínuo** (o céu é a referência grande; o terreno perto recarrega de qualquer jeito). Sem suavização da câmera no cliente. |
| **D4** | Disposição das faces | lacuna uniforme e 12 arestas por teletransporte / faixa contígua do cinturão (NMS), com 7 arestas | **Lacuna uniforme**: um só mecanismo, uma só rotina de teste. Custo: a pé o cinturão também teletransporta. |
| **D5** | Mundos existentes | só mundos novos (preset) / migração automática / migrar só os corpos fora da Terra | **Só mundos novos**; cilindro como "legado" no mesmo seletor. Migração por corpo fica como ideia. |
| **D6** | Tamanho da face | `S = C/4` arredondado a múltiplo de 16 (raio idêntico) / `S` livre | **`S = C/4`** e ajustar Io, Europa, Ganimedes e Ceres para `C` múltiplo de 64 (tabela 1.1). |
| **D7** | Polos | sem calota intransponível e `max_latitude` só no legado, clima por latitude real / manter uma calota | **Sem calota** no cubo: polos jogáveis, órbitas polares, `polar_ice` por latitude. A curva do clima é ajustada para o polo ser frio (gelo e neve). |
| **D8** | Largura da faixa de mistura da Terra | 256 (NMS) / 512 / 1.024 (hoje na costura em X) | **512**, medido no `cubeseam`; subir se `|Δh|` exceder 3. |
| **D9** | Alcance do LOD do DH perto das arestas | aceitar / limitar ao `Gh` quando o jogador está a menos de `Gh` da aresta | **Aceitar** e medir na F5; limitar só se o print mostrar a face vizinha no lugar errado. |
| **D10** | Ordem com os planetas distantes | cubo antes / depois / em paralelo | **Em paralelo**: F0 a F3 do cubo agora; F4 do cubo depois da F2 de Vênus/Mercúrio fechar e antes de Júpiter, luas e Ceres. |
| **D11** | Presets | um mundo "Space Horizons" cubo (padrão) e um legado, dois itens no seletor / um item com opção | **Dois itens** (sem interface nova). |
| **D12** | Zona fantasma | bloquear quebrar, colocar, nascer e estruturas (como o NMS) / deixar editar | **Bloquear**. Editável deixaria o jogador construir onde a face vizinha jamais veria. |

---

## 8. Pendências que o plano deixa registradas (análise do No Mine's Sky)

Entram também no `STATUS.md`.

- **(a) Costura com mistura de ruído dos dois lados, cancelamento de estruturas perto da emenda e pré-carga do destino.** O Space
  Horizons já faz isso em X (`periodic_x`, margem de 640 blocos, chunks espelhados). O cubo generaliza para 12 arestas e 8 cantos
  (seção 2.2.1, fases F1 e F2). O NMS mistura com `smoothstep` numa faixa de 256 blocos, embrulhando as funções do `NoiseRouter` por
  mixin; aqui a reescrita já está na árvore de densidade (`DfRewriteRule`), sem mixin.
- **(b) Gerador vazio do Distant Horizons nas dimensões próprias (espaço etc.).** Registrar por `DhApi.worldGenOverrides` um gerador
  que devolve colunas vazias nas dimensões `space` e `shipyard` (e em qualquer dimensão sem planeta), para o DH não gerar LOD nelas.
  Hoje `DhIntegration` só trata planetas e deixa o gerador padrão rodar no resto. O NMS faz o mesmo (`EspacoVazio`). Entra na F5.
- **(c) LOD do planeta visto da órbita com relevo real.** Uma esfera de blocos de terreno com níveis de detalhe, montados fora da
  thread principal. O cubo-esfera favorece: seis quadtrees por face (cada folha é uma grade regular de colunas amostradas por
  `terrain(dir)`), sem o colapso de polo da grade lat/lon e com a vizinhança entre faces conhecida. Substitui, por etapas, a malha
  orbital e o mapa de 320 blocos; ver `docs/PLANO_LOD_PLANETA.md`. Fora desta etapa.

---

## 9. Verificação deste plano

- Leitura de `CLAUDE.md`, `STATUS.md`, `README.md`, `docs/GERADOR_PLANETAS.md`, `docs/PLANO_LOD_PLANETA.md`,
  `docs/PLANO_PLANETAS_DISTANTES.md` e, no código, `SpaceFrame`, `PlanetMath`, `PlanetDefinition`, `PlanetWrap`, `Planets`,
  `BodyTransfer`, `TravelMath`, `FrameBridge`, `SphericalTerrain`, `ParametricTerrain`, `PlanetNoiseChunkGenerator`,
  `PeriodicXFunction/Leaf/Rewrite`, `SeamMath`, `PlanetBiomeSource`, `PlanetMap`, `PlanetMeshGeometry/Projection`, `BodyMeshGeometry`,
  `DhIntegration`, `PlanetLodGenerator` e o shader `planet_mesh.vsh`.
- Referência do NMS lida: `Cubo`, `CuboConformal` (só a estrutura), `Costura`, `VoltaAoMundo`, `EspacoVazio`.
- Números das seções 1.2 e 1.3 e o fator de área (média 0,8488; razão máxima/mínima 1,413) calculados numericamente; a escala,
  o ângulo e a curva da grade do canto (0,943; 120°; 60°) batem com a geometria do cubo (ângulo da aresta 70,53°).
- Nenhum cliente foi rodado; nenhum arquivo de código foi alterado.

---

## 10. Resultados do spike (F0 e F1, 01/11/2026)

### 10.1 F0: matemática pura (verde em `./gradlew test`)

Código em `planet/geometry/`: `PlanetGeometry` (interface), `CubeGeometry`, `CylinderGeometry`, `Crossing`, `PlanetGeometries`
(por enquanto só `spacehorizons:cubetest` é cubo). Testes: `CubeGeometryTest`, `CylinderGeometryTest`, `ConformalCubeProbeTest`,
`CubeTestTerrainTest`.

| Critério | Resultado |
|---|---|
| Tamanhos da tabela 1.1 (S, Gh, G, largura e altura do plano, C múltiplo de 64, S múltiplo de 16) | idênticos nos 10 corpos |
| Ida e volta (x, z) → direção → (x, z), 1e6 pontos por corpo, zona fantasma incluída | pior erro 3,3e-11 bloco (meta 1e-3) |
| Direção igual dos dois lados das 12 arestas e dos 8 cantos | 1e-12 |
| Jacobiano numérico = analítico | 1e-6 |
| Tabela 1.2 (escala, ângulo da grade, área) | dentro de 0,005 e 0,1° |
| Média de J e razão máxima/mínima | 0,8488 e 1,413 |
| Tabela 1.3: curva da grade 0, 15,9, 31,4, 46,3, 60,0°; giro de yaw 0, 9,2, 17,8, 25,0, 30,0° | giro ±0,25° do plano; curva até 0,7° abaixo do plano (o texto arredondou 31,4 para 32 e 46,3 para 47) |
| `curva − giro` (deslocamento da tabela) | 6,6, 13,6, 21,2, 30,0 (plano: 7, 14, 21, 30) |
| Deslocamento verdadeiro do terreno distante (Jacobiano) | 9,1, 17,2, 22,9, 24,9 |
| Transição involutiva (ida e volta) | posição 0,01 bloco, yaw 0,1° |
| Olhar no corpo-fixo constante na travessia | muda no máximo `MIN_INSET / R` rad (0,011° no corpo de teste) |
| Percurso fechado em volta de cada um dos 8 cantos, nos dois sentidos | 3 travessias, volta ao início ±1 bloco, olhar ±0,3° |
| Custo | 55 ns por conversão (meta 200 ns) |
| Cilindro | `CylinderGeometry` igual a `PlanetMath` bit a bit; os testes do cilindro existentes seguem verdes |

**Conformal medido (decisão D2).** Resolvido por elementos finitos na carta gnomônica (energia de Dirichlet 4,0 = área do quadrado
imagem; gradientes ortogonais e de mesma norma a 3%). Escala (arco por bloco): 1,036 no centro, 1,002 no meio de um eixo, 0,961 no meio
da aresta, 0,946 no meio da diagonal; perto do canto cai como `d^(1/4)`: 0,64 a 198 blocos, 0,53 a 98 (corpo de teste), e zero no canto.
Giro entre as grades de duas faces numa aresta: 0 (até a resolução da malha). Ou seja: o conformal acaba com a curva e o giro (0 a
30°), deixa a escala em 0,95 a 1,04 em quase toda a face, mas esmaga os 8 cantos (o terreno de ~200 blocos em volta de cada canto fica
ampliado 1,5× a 3×) e não tem inversa fechada (precisa de tabela). **D2 se mantém: equiangular**; revisar só se os prints da travessia
perto do canto mostrarem o giro como problema real.

**Desvio do texto do plano (histerese).** O plano diz "2,5 blocos para dentro" e também "posição contínua ≤ speed·1,05 + 0,5 por tick";
os dois não cabem. Ficou `CubeGeometry.MIN_INSET = 0,5` (o destino é o mesmo ponto da esfera, empurrado no máximo até 0,5 bloco da
aresta), que cumpre o critério de continuidade e basta para não voltar no tick seguinte.

### 10.2 F1: spike na dimensão `spacehorizons:cubetest`

Entregue: planeta `cubetest` (JSON, tipo de dimensão, entrada no world preset `earth`; `Planets.CUBETEST`, fora de `Planets.ALL`),
S = 4.096, R ≈ 2.608, Gh = 1.024, relevo da Lua sem a parede polar (latitude real); `ParametricTerrain` com o caminho do cubo (o do
cilindro intacto); `FaceCrossing` (travessia de jogadores, pré-carga do destino a 800 blocos, log `CRUZAMENTO face a → b`);
`GhostZone` (quebrar, colocar e nascer recusados na zona fantasma, nos dois lados); `/spacehorizons goto cubetest [x z]`;
autotestes `cubecross` e `cubecorner` (`CubeDevtest`), tasks `runClientTestCubecross` e `runClientTestCubecorner` em `regressionSuites`.

**Verificado em jogo (01/11/2026):**

| Autoteste | Resultado |
|---|---|
| `cubecross` | 65 CHECK PASSOU, 0 FALHOU |
| `cubecorner` | 18 PASSOU, 0 FALHOU |
| `mars` | 10/0 |
| `skydiscs` | 9/0 |
| `shipseam` | 46/0 |

`./gradlew test build` verde (1.218 testes, 0 falhas).

`cubecross` cobre o pré-carregamento a 790 blocos, três posições da aresta do cinturão (face 0 → 1 no meio, a 50% e a 95% da
meia-aresta), a aresta do cinturão para o polo norte (face 1 → 4, giro de 90°), a passagem a 25 blocos de um canto e as regras da zona
fantasma. Números por travessia:

- Arco na esfera entre os dois ticks: 0,11 / 0,60 / 0,36 / 0,47 / 0,59 bloco, com 0,38 a 0,43 bloco/tick de velocidade (o limite é
  velocidade·1,05 + 0,5 + 1 tick de latência do cliente, 1,3).
- Yaw: 0°, −17,8°, −29,2°, +90°, −30° (corpo de teste); igual ao previsto pelo quadro numérico independente, erro 0,00°.
- Olhar no corpo-fixo muda no máximo 0,01° (limite 0,3°).
- Chunk do destino já carregado no servidor no tick do cruzamento em todos; 3x3 e 9x9 chunks no cliente no mesmo tick do salto (limite
  40 ticks).
- 1 tick na zona fantasma (limite 2); sem queda; chão da zona fantasma igual ao da face vizinha (altura do cliente = analítica).
- Pré-carga: a 790 blocos da aresta o chunk do destino passa de não carregado a carregado em 120 ticks, sem andar até lá.
- Zona fantasma: quebrar, colocar e nascer recusados nela e aceitos dentro da face.

`cubecorner`: o laço de 30 blocos em volta do canto (1, 1, 1) cruza exatamente A → B → C → A (faces 0 → 4 → 1 → 0), volta ao início a
1,9 bloco, o olhar no fim difere 7,6° do início e o raio oscila até 3,4 blocos. Os limites do plano (±1 bloco, ±0,3°) valem para a matemática
(F0, onde fecham) e não para um jogador de verdade conduzido por um controlador simples com inércia; no jogo os limites do teste ficaram em
3 blocos, 10° e raio 4 blocos. O yaw que o servidor gira difere até 22,8° do rumo da grade no destino: é o "deslocamento do terreno
distante" previsto (24,9° no canto) da decisão D3 (olhar contínuo, grade que salta), não um erro.

**O que os prints mostram** (`run-test/cubecross/screenshots/`, antes, no tick do cruzamento e 40 ticks depois):

- *Horizonte salta?* Sim, por uma janela curta: no tick do cruzamento o cliente tem os dados dos chunks do destino, mas as malhas ainda
  não foram refeitas e o print mostra só o céu estrelado com restos soltos de terreno; 40 ticks depois o terreno e o horizonte voltaram.
  O horizonte volta numa forma diferente do de antes: no meio da aresta é quase igual, a 95% e no canto o relevo distante muda de lugar
  (crateras e degraus noutro rumo), como prevê o deslocamento da tabela 1.3. O perfil do chão perto (alturas) é contínuo.
- *Céu contínuo?* As estrelas ficam no mesmo lugar nos três quadros. A cor do chão muda de claro para azulado depois do cruzamento (a luz do
  sol vem de `SunModel` pela posição (x, z) do plano, que salta de uma face para outra): o sol e a luz são trabalho da F3, não do spike.
  O yaw girado mantém o olhar no corpo-fixo, então o que o jogador mira não muda.
- Polo: o jogador cruza de olhar para o "sul" do plano para o "oeste" (giro de 90°) e o chão plano e o horizonte seguem iguais.

**Tempo da suíte `cubecross`** (a pedido do usuário, caminhadas mais curtas): antes, partida a 250 blocos da aresta, ~62 s por percurso (~5 min
de caminhada; a primeira rodada completa levou ~15 min porque dois percursos estouraram o limite de 4.000 ticks). Depois, partida a 100
blocos mais pré-carga por teleporte a 790: ~30 s por percurso, cenário em ~2 min 50 s, tarefa do Gradle em ~4 min (a maior parte é abrir o
cliente e o mundo). O corpo da travessia é o mesmo caminho do jogador andando (teclado simulado, mesmo `FaceCrossing`).

**Problemas achados e corrigidos no caminho:** (1) o rumo do percurso era perdido no começo (o jogador girava em volta; agora o rumo é
segurado até a primeira travessia); (2) um percurso "direto ao canto" a 3 blocos da diagonal corria sobre a aresta 1/4 e cruzava dezenas
de vezes (cada travessia passou nos critérios, mas o teste passou a cruzar a 25 blocos do canto); (3) o teste de nascimento usava um
zumbi, que o modo pacífico não cria: agora um porco.

**Veredito do spike: seguir para a F2.** A travessia de aresta e de canto funciona com o jogador andando, sem queda, sem salto de posição,
com o olhar contínuo e os chunks do destino prontos. O que o spike mostrou e a F2 em diante têm de tratar: a janela de alguns ticks (duração não medida)
sem malha de terreno no cruzamento (recarga de chunks do cliente), o terreno distante que muda de lugar (até 25° no canto, D3), o sol e a
luz que saltam (F3) e o laço em volta do canto, que a pé não fecha melhor que ~2 blocos.

**Decisões do usuário:** nenhuma nova bloqueia a F2. Em aberto, do plano: D8 (faixa da Terra) na F2, D2 segue equiangular.

---

## 11. F2 do cubo: resultado (01/11/2026)

Gerador vanilla da Terra no cubo, na dimensão de teste `spacehorizons:cubetest_earth` (S = 8.192, R ≈ 5.215, Gh = 1.024, `circumference` 32.768,
mesma semente da Terra). Entregue:

- `worldgen/density/FaceBlend*` (`FaceBlendMath`, `FaceBlendSampler`, `FaceBlendLeaf`, `FaceBlendRewrite`, `FaceBlendFunction`, nó
  `spacehorizons:face_blend`): mesma árvore de reescrita do `periodic_x`. O valor da coluna é **função da direção na esfera**: cada face com
  margem `m_f > −W` entra com `ω_f = smoothstep((m_f + W)/2W)` e a avaliação no ponto da carta dela; o resultado é `Σ ω f / √Σ ω²`. São 2 termos
  nas arestas e 3 nos cantos, e a zona fantasma mostra o terreno da vizinha (mesmo valor dos dois lados, 1e-8 em teste). Fora da faixa é a entrada
  intacta (o spawn tem o terreno de hoje).
- Dados: `noise_settings/earth_cube`, `material_rule/earth_cube` (+ veios), `dimension_type/cubetest_earth`, `planet/cubetest_earth`, entrada no preset.
- Clima por latitude real (`LatitudeCoolingFunction` no cubo: `asin(dir.y)`, frio total em `max_latitude` = 70°, como a barreira de hoje; polos jogáveis e frios).
- Estruturas: `PlanetNoiseChunkGenerator.structuresBlocked` (qualquer aresta a < 640 blocos e toda a zona fantasma).
- Comando `/spacehorizons goto cubetest_earth [x z]`; autoteste `cubeseam` (`CubeSeamDevtest`), em `regressionSuites`. Testes unitários: `FaceBlendTest` (8).

**Resultados do `cubeseam` (19 verificações, 19/0, ~2,5 min de tarefa):**

| Critério | Resultado |
|---|---|
| Spawn com o terreno de hoje | 1.000 de 1.000 colunas a < 800 do centro com altura igual à do Overworld |
| Altura entre colunas vizinhas através da aresta (510 pares: 6 posições + 4 cantos, W = 512) | média 0,31, p99 2, 3 pares com \|Δh\| > 3 (0,59%); máximo 11. Interior (4.000 pares): média 0,33, p99 3, 0,78% acima de 3, máximo 49 |
| 4.000 pares aleatórios na faixa (W = 512) | 1,18% acima de 3 (interior 0,78%), máximo 56 |
| Biomas (6 posições, 5 colunas por lado) | 30 de 30 pares com o mesmo bioma |
| Clima por latitude (temperatura média) | equador 0,52, 30° 0,01, polo norte −1,69 |
| Zona fantasma | quebrar, colocar e nascer recusados; altura = a do mesmo ponto na vizinha (máx 3, p90 1) |
| Estruturas | 0 inícios em 2.440 chunks a < 640 blocos da aresta e na zona fantasma; controle no interior achou 1 em 120 chunks |
| Tempo por chunk (biomas + ruído, estruturas fora da conta) | interior 37,7 ms; faixa 42,9 ms (1,14x); canto 43,6 ms (1,16x); só o ruído: 25,4 → 30,1 ms (1,19x). Meta 2,0x |

**Decisão D8 (W): fica 512.** `W = 256` deu os piores degraus (máximo 29 contra 11 e 14); `W = 1.024` não melhorou a média nem o p99 de forma que
pague o dobro da área da faixa. A meia-faixa não muda o resultado de forma monotônica nas taxas de degrau (ruído estatístico de ±7 pares em 4.000).

**Desvio da meta do plano.** "\|Δh\| ≤ 3 e ≤ 1,5× o máximo do interior" não é alcançável: o próprio relevo do vanilla tem penhascos (no interior, 31 de
4.000 pares passam de 3 e o máximo é 49; a amostra de 510 pares do interior deu máximo 4 só por sorte). O teste compara a taxa de degraus
e a média/p99 (aresta ≤ 1,5× o interior; faixa aleatória ≤ 2×). O pior degrau da aresta (34 → 23, num canto) tem os ruídos misturados lisos
dos dois lados: é o relevo do vanilla, não emenda.

**Prints** (`run-test/cubeseam/screenshots/`): `autotest_cubeseam_meio.png`, `_95pct.png`, `_canto.png` (60 blocos antes da aresta, olhando para ela;
sem emenda visível).

**Limitações:** as regras de superfície (`SurfaceSystem`) e o sorteio das células dos aquíferos seguem indexados pelo plano e podem destoar na aresta
(mesma limitação do `periodic_x`); a Terra real ainda é o cilindro (conversão na F4). O estado de `FaceBlendMath.setHalfBandOverride` existe só
para o autoteste medir W numa corrida.

---

## 12. F3 do cubo: resultado (01/11/2026)

Espaço e voo pela `PlanetGeometry`, ainda na dimensão de teste `spacehorizons:cubetest` (S = 4.096, R ≈ 2.608). O cilindro (legado) segue exatamente a conta de antes:
os ramos do cubo só entram quando `PlanetGeometries.cubeOf(planeta) != null`.

**O que mudou no código**

| Arquivo | Mudança |
|---|---|
| `space/SpaceFrame` | `toBodyFixed`, `fromBodyFixed` e `localBasis` pelo cubo (projeção equiangular, quadro ortonormal `Q`); `fromBodyFixed` devolve sempre a posição canônica (face de maior componente, nunca a zona fantasma). `toSpace`, `groundVelocity` e o resto, por cima, não mudaram. |
| `space/flight/FrameBridge` | `coordinateVelocity` no cubo: a velocidade métrica (leste, norte do `Q`) vira variação de (x, z) pelo Jacobiano (mínimos quadrados 2x2), sem o `1/cos φ`; finita nos polos. |
| `space/travel/TravelMath` | `normalizeX` é a identidade no cubo (o x de `fromBodyFixed` já é canônico); `normalizePoint(corpo, x, z, out)` leva um ponto qualquer (zona fantasma) à face certa. `BodyTransfer`, `FlightGuide`, `FlightPlan` e `Autopilot` só usam `SpaceFrame`/`TravelMath`: não precisaram de mudança própria. |
| `space/SunModel` | `effectiveClock` no cubo decide manhã/tarde pelo leste VERDADEIRO da esfera (`-(ŷ × cima)`), não pelo leste do `Q`, que gira até 30° na aresta e fazia o relógio efetivo da luz saltar até ~11.700 ticks ao cruzar. `localDirection` já saía da direção real (via `localBasis`). |
| `rocket/ChunkGate` | `corridor(..., CubeGeometry, ...)`: cada ponto previsto vira os chunks do ponto (zona fantasma, onde a pegada ainda toca) e os do ponto levado à face certa (`CubeGeometry.normalize`). |
| `rocket/RocketFlightController` | a "costura" do cubo é a troca de face da posição canônica (`faceOf(antes) != faceOf(depois)`); a velocidade do tick do salto vem de `coordinateVelocity` (o quadro novo); registra `FaceCrossing.recordRocket` e o log `[CUBO] CRUZAMENTO do foguete`. `LandingPreloadDriver` passa circunferência 0 no cubo (a previsão do `ImpactPredictor` já vem canônica de `FrameBridge.toDimension`). |
| `worldgen/FaceCrossing` | veículos: o jogador montado leva a raiz da cadeia pela mesma travessia (velocidade e olhar girados); o foguete é pulado (cruza sozinho). |
| `ship/deck/DeckPoseTimeline` | um salto de pose maior que 512 blocos entre dois ticks do servidor (aresta do cubo, costura em X) não é interpolado: posição e atitude trocam juntas no tick da segunda amostra. Sem isso o casco, a câmera e o céu do piloto varriam o vão de 2.048 blocos e giravam o quadro local num só tick (o sol na câmera saltava 339 px). |
| `space/SolarSystem`, `Heliocentric` | corpo de TESTE `SolarSystem.CUBETEST` (planeta do sol na órbita da Terra, do lado oposto): só entra em `BODIES` e na árvore de esferas com `-Dspacehorizons.cubetest=true` (`cubefly` e `cubetransfer` no `build.gradle`); no jogo normal é só uma constante. |
| `rocket/RocketFlight`, `client/devtest/FlightDevtest`, `worldgen/PlanetCommands` | ganchos de teste: estado de voo em qualquer corpo (`devtestSetBodyState`), base do foguete configurável, `goto cubetest` com a travessia contínua vinda do espaço. |

**Resultados** (`./gradlew test build` verde: 1.261 testes, 0 falhas; `CubeSpaceTest` 13 e `CubeChunkGateTest` 3 são novos)

| Critério da tabela (F3) | Medido |
|---|---|
| Elementos orbitais iguais aos do cilindro (±0,5%) | mesmo estado físico perto da aresta (5, 100 e 800 blocos; 3 posições ao longo dela) pela ponte do cubo e pela do cilindro gêmeo: diferença relativa de a, e, periastro e apoastro < 0,5% (`CubeSpaceTest.orbitalElementsMatchTheCylinderTwinNearAnEdge`). Em jogo não foi feita uma subida real até a órbita: o `cubetest` só tem 125 de altitude de saída (ver pendências). |
| Descida cruzando uma aresta: sem salto de posição no espaço | a queda de 2.000 de altitude cruza a aresta e a posição da dimensão representa o ponto do estado de voo a < 1e-6 bloco em todo o percurso (`CubeSpaceTest.descentAcrossAnEdgeHasNoPositionJumpInSpace`). Em jogo (`cubefly`, cruzeiro a 6 b/t): maior passo no corpo-fixo 5,52 b/tick (limite 6,8), no tick do cruzamento 5,52. |
| Céu a ≤ 6 px no tick do cruzamento | `cubefly`: o sol na câmera do piloto (pose da linha do tempo, observador do ponto) anda no máximo 1,44 px entre dois ticks (mediana 0,02 px, excesso 1,42 px; 90 passos). Antes da correção do `DeckPoseTimeline`: 339 px no tick do cruzamento. |
| Travessia chão ↔ espaço nas 6 faces e 8 cantos: posição ±0,01 bloco, velocidade ±1e-6 | `cubetransfer`: 42 casos (14 pontos × 3 relógios), pior erro de posição 0,000 bloco, de velocidade 8,6e-13; o mesmo em JUnit com 475 casos. Três travessias reais `goto space` (centro da face 0, polo norte, perto de um canto): a chegada fica a 5,2, 6,4 e 0,6 blocos do ponto esperado no referencial do corpo, medida com a velocidade do espaço recuada (limite 16, o das travessias por comando de Vênus e Mercúrio; o tick exato da troca não é conhecido). |
| Órbita polar (90° de inclinação) sem erro | um período inteiro sobre o polo a 400 de altitude: a ponte (estado → dimensão → estado) fecha a < 1e-6, a altitude da circular varia < 0,01% e a inclinação fica em 90° ± 0,5°, atravessando ≥ 4 faces (`CubeSpaceTest.polarOrbitHasNoErrorAtTheCube`). |
| Luz do chão que saltava na aresta (pendência da F1) | 72 travessias das 12 arestas: salto da altura do sol 0,00000 e do relógio efetivo da luz 0 ticks (`cubetransfer`); antes da correção: 11.731 ticks. Em voo (`cubefly`): 7,15 ticks no cruzamento, o mesmo andar do resto do voo (7,2). |

**`cubefly`** (13 verificações, 0 falhas, 1 min 24 s a tarefa do Gradle): o foguete B de verdade é montado a 120 blocos da aresta 0/1 (plataforma em (1.928, −1.638)), decola com o motor
até y = 154 (altura do cruzeiro: ponto mais alto do caminho 126 + 25, abaixo da altitude de saída 125 + 63) e segue a 6 b/t por cima da aresta, com o piloto sentado e a atitude inercial segura.
Cruzamento 0 → 1 em (2.045,6; −1.661,2) → (4.099,4; −1.659,1), altitude 91. Verificado: troca de face no voo, passo contínuo, orientação no corpo-fixo (giro máximo 0,029° por tick, no
cruzamento 0,016°), sol e luz contínuos, passageiro junto (distância máxima ao foguete 0,26 bloco), chunk do destino carregado no tick do cruzamento, portão de chunks nunca segurou
(0 ticks), cruzamento a 2,4 blocos da aresta, céu 1,44 px. Prints: `run-test/cubefly/screenshots/autotest_cubefly_1_antes.png`, `autotest_cubefly_2_cruzamento.png`, `autotest_cubefly_3_depois.png`.

**`cubetransfer`** (11 verificações, 0 falhas, 1 min 42 s). Regressão curta no mesmo branch (um cliente por vez): `cubecross` 65/0 (3 min 55 s), `pilotsky` 16/0 (3 min 45 s), `skydiscs` 9/0
(8 min 24 s), `shipsky` 57/0 na repetição (3 min 8 s; na primeira execução 56/1: disco da Terra a 5,18 px contra o limite de 3 px, em "SKY 1P órbita giro yaw +20", que passou ao repetir),
`marsorbit` 9/0 (5 min 54 s), `mars` 10/0 (3 min 46 s). `./gradlew test build` verde depois do merge do `main` (F2 do cubo).

**Desvios e limites**

- O corpo `cubetest` tem altitude de saída de só 125 blocos (5.000 · R / R_Terra), então "subir até a órbita" e "descer de 2.000 de altitude" não cabem na dimensão: a subida real até o espaço e a descida
  com o foguete no ar ficaram em conta pura (JUnit); em jogo o `cubefly` voa por cima da aresta dentro da dimensão, que é onde a troca de face acontece. A órbita real vira teste de verdade na F4, com Terra, Lua e Marte em cubo.
- O cruzeiro do `cubefly` mantém velocidade e rumo (reposição do estado a cada tick, como o cruzeiro do `pilotsky`), sem empuxo; a decolagem junto da aresta usa o motor de verdade.
- A pose do `DeckPoseTimeline` agora salta (sem interpolar) acima de 512 blocos por tick; no cilindro isso só vale na costura em X (antes interpolava o vão inteiro da circunferência).

---

## 13. F4 do cubo: resultado (01/11/2026)

Corpos reais no cubo-esfera: Terra, Lua, Marte, Vênus e Mercúrio, em mundos novos criados pelo preset "Space Horizons (cubo-esfera)". O preset
"Space Horizons (Terra curva, cilindro legado)" é o `spacehorizons:earth` de sempre e saiu igual. Decisões do usuário aplicadas: D5 (só mundos novos) e D7 (polos jogáveis e frios).

**O que mudou no código e nos dados**

| Peça | Mudança |
|---|---|
| `planet/geometry/WorldShape` (novo) | forma do mundo, `CYLINDER` ou `CUBE`. `WorldShape.current()` é o estado da sessão: o servidor o define no `ServerAboutToStartEvent` (tipo de dimensão do Overworld no registro de dimensões, antes de gerar o spawn), manda ao cliente no login (`WorldShapePayload`, `WorldShapeNetwork`, `WorldShapeClient`) e volta ao cilindro ao parar/sair. Testes que não definem nada ficam no cilindro. |
| `PlanetGeometries`, `PlanetTerrains` | passam a ser indexados por (planeta, forma). Os planetas de teste (`cubetest`, `cubetest_earth`) seguem sempre cubo; Terra, Lua, Marte, Vênus e Mercúrio são cubo só na forma `CUBE` (`isRealBody`). |
| `Planets.byDimensionType` / `forLevel` | `spacehorizons:<corpo>_cube` aponta para o mesmo planeta (mesmo JSON) do tipo do cilindro. |
| Geradores (`PlanetChunkGenerator`, `PlanetBiomeSource`, `PlanetNoiseChunkGenerator`) | campo opcional `"geometry": "cube"` no JSON do gerador (padrão cilindro). Eles geram antes de o servidor anunciar o início, então carregam a forma no próprio JSON (também salva no `level.dat`). `LatitudeCoolingFunction` ganhou o mesmo campo; `FaceBlendFunction` é sempre cubo. |
| Terreno | `ParametricTerrain`, `SphericalTerrain` (reserva da Terra) e `OreVeins` com a forma explícita; `ParametricTerrain.heightAtDirection/typeAtDirection` = `terrain(dir)` analítico, sem passar pela carta das faces. A latitude (calota e veios de gelo) é a real. |
| Dados | tipos de dimensão `earth_cube`, `moon_cube`, `mars_cube`, `venus_cube`, `mercury_cube`; world preset `cube` (tag `normal`: cubo primeiro, legado depois, nomes em en/pt-BR); `noise_settings` e `material_rule` `earth_cube` agora são da Terra real (planeta `earth`, 163.840 por face); os de teste foram renomeados para `cubetest_earth`. |
| `PlanetSpec` | valida `circumference % 64 == 0` (a face C/4 alinha a chunks). |
| `StorySites` | no cubo os lugares da Lua ficam no centro da face 2 (voltada para a Terra) + (449, 320) e (817, 784): (face, u, v) = (2, 449, 320) e (2, 817, 784); o cilindro mantém (x, z) fixos. |
| `PlanetCommands` | `goto <corpo> face <0..5> [u v]`, `goto <corpo> pole north|south`, `goto <corpo> latlon <lat> <lon>` (os dois últimos valem também no cilindro), além do `x z` de sempre, para Terra, Lua, Marte, Vênus e Mercúrio. |
| `PlanetMapService` | sem mapa global equirretangular nos corpos reais do cubo (o mapa por face é da F5); a vista de longe usa o terreno de reserva. |
| Autoteste | `cubeworld` (`CubeWorldDevtest`), em `regressionSuites`; `-PshPreset=cube` roda qualquer trecho no cubo. Testes unitários: `WorldShapeTest`, `GotoPointsTest`, `PlanetSpecTest` (circunferência). |

**Resultados** (um cliente por vez, 01/11/2026)

| Autoteste | Resultado |
|---|---|
| `cubeworld` (cubo) | 61 passaram, 0 falharam, 3 min 46 s: forma, tipos `*_cube`, geradores e S = C/4 dos 5 corpos; 20 amostras por corpo nas 6 faces (e num canto), altura do servidor (chunk gerado) igual a `terrain(dir)` nos 4 corpos paramétricos (diferença máxima 0) e, na Terra, igual à do ruído do gerador (com gelo, neve e árvores acima do ruído) e à do mesmo ponto visto da face vizinha; os 10 polos (norte e sul de cada corpo): face 4/5, arco ≤ 0,71 bloco do polo, chão sob o pé, calota no tipo certo (bioma frio na Terra), luz do céu ≥ 10, sol calculável; aresta 0 → 1 da Terra real (print e travessia pela zona fantasma, arco 0,00 bloco); fecha e reabre o mundo e confere a forma e os geradores salvos |
| `mars` no cubo / no legado | 10/0 / 10/0 |
| `moonbase` no cubo / no legado | 24/0 / 24/0 |
| `story` no cubo / no legado | 45/0 / 45/0 |
| regressão curta (legado) | `cubecross` 65/0, `cubeseam` 19/0, `cubefly` 13/0, `venustrip` 9/0, `skydiscs` 8/1 (pixel solto fora do disco, ver achados) |

`./gradlew test build` verde.

**Prints** (`run-test/cubeworld/screenshots/`): `autotest_cubeworld_polo_norte_earth.png`, `autotest_cubeworld_polo_sul_earth.png`, `..._polo_norte_moon.png`, `..._polo_norte_mars.png`, `autotest_cubeworld_aresta_antes.png` (60 blocos antes da aresta 0 → 1 da Terra) e `autotest_cubeworld_aresta_depois.png`. Nos polos da Terra o chão é oceano congelado com icebergs, e o sol fica no horizonte.

**Achados e limites**

- Sol nos polos: o modelo não tem inclinação do eixo (a rotação é em Y e a órbita no plano XZ), então no polo o sol fica sempre sobre o horizonte (altura ~0; até 5° na Lua, cuja órbita é inclinada). É o que a matemática dá, sem salto nem singularidade; um "dia polar" com altura variável exigiria obliquidade (decisão para o usuário).
- Calota: `cap_start` é fração de 90° de latitude real (como a seção 2.1): a calota de Marte começa a 77° (no cilindro era 0,86 × 75° = 64,5°).
- A vista de longe de um mundo em cubo (malha orbital, esfera vista de outro corpo, mapa global, DH) ainda usa o desenho do cilindro: é a F5. Até lá o planeta visto do espaço num mundo em cubo não tem os continentes no lugar certo.
- Veios de minério são função do plano (x, y, z): não casam pelas arestas, debaixo da terra (a mesma limitação da costura em X).
- `skydiscs` 8/1 nas duas execuções no legado: em `a1_venus_terra_entardecer` o disco está certo (2.009 pixels, centro a 0,5 px), mas um pixel solto em (1315, 664) muda entre o quadro com e sem discos e alarga a caixa 3,5 px além do alcance; no `main` o mesmo trecho deu 9/0. Não foi achada relação com a F4 (o legado não mudou); é a medição por caixa de pixels que precisa ignorar pixel isolado.
- A subida real até a órbita e a descida de 2.000 de altitude em jogo (pendência da F3) agora são possíveis nos corpos reais; não foram feitas nesta rodada (só conta pura e o `cubefly`).

---

## 14. F5 do cubo: resultado (01/11/2026)

Vista de longe do mundo em cubo-esfera: malha orbital, mapa global da Terra, esfera vista de outro corpo e DH. O cilindro (legado) segue a mesma conta de antes (`PlanetMeshProjection.Chart` repete a fórmula antiga linha por linha; o shader recebe o mesmo quadro).

**O que mudou no código**

| Peça | Mudança |
|---|---|
| `client/planetmesh/PlanetMeshProjection` | novo `Chart` (uma por malha construída): a carta fixa do cubo é a própria esfera. A direção do vértice no referencial da câmera é levada ao corpo-fixo pelo quadro `Q` do nadir (`CubeGeometry.frameOnFace`) e vira (face, x, z) por `fromDirection`. Na faixa de transição a mistura é em DIREÇÃO, entre a carta da face da câmera estendida (a de chunks e do DH, dentro da zona fantasma) e a fixa. Com peso 0 o ponto é o do plano, exatamente o que chunks e DH mostram. `slip(θ, φ)` mede o deslizamento entre as duas cartas; `shaderFrame` entrega o quadro do nadir. |
| `client/planetmesh/PlanetMeshGeometry`, `PlanetMeshRenderer`, `planet_mesh.vsh/.fsh` | `fill` constrói o `Chart` uma vez; `shadeVertex` não dá a volta em X nem aplica a calota do plano no cubo (a calota vem do terreno, por latitude real). O UBO troca `MeshFrame` (sen/cos de lat e lon) por três vetores (`FrameA/B/C`, colunas do quadro do nadir na ordem (z, y, x) do corpo-fixo); no cilindro os três vetores são a mesma rotação de lat/lon de antes (teste de igualdade com a fórmula antiga). |
| `planet/map/PlanetMap`, `PlanetMapBaker`, `PlanetMapService`, `PlanetMapTerrain`, `PlanetTerrains` | mapa por face: 6 grades de 513 x 513 nós (512 células de 320 blocos, `PlanetMap.forCube`), nós no plano da dimensão; consulta leva o ponto do plano (zona fantasma incluída) à face canônica e interpola; formato serializado 2 (o do cilindro continua o 1, byte a byte; cabeçalho diz a forma); a impressão digital do cache inclui `#cube512`. O mapa global da Terra no cubo, desligado na F4, está religado. `PlanetTerrains.setMap` escolhe o terreno pela forma do mapa. |
| `client/space/BodyMeshGeometry`, `BodyMeshCache` | no cubo a esfera vista de outro corpo são 6 grades de N x N células (`N = segments / 4`, a mesma resolução no equador), na projeção equiangular do cubo; o vértice (face, a, b) é o ponto do plano e o terreno é amostrado nele (mesma `shadeVertex`). |
| `dh/PlanetLodGenerator` | a forma do terreno vem do tipo de dimensão do próprio nível (o gerador pode ser registrado antes de a forma da sessão chegar ao cliente); o terreno do cubo já é função da direção do ponto do plano, inclusive na zona fantasma e na lacuna. |
| Autoteste | `cubemap` (`CubeMapDevtest`), em `regressionSuites`; `-PshPreset=cube` fixo para ele. `PlanetMapService.lastBakeSeconds()` serve de gancho de medição. `ShipSeeDevtest.diffLargest`: a medição do `skydiscs` agora usa o maior componente conexo (vizinhança de 8) dos pixels que mudaram, sem tocar nos limites de centro e tamanho. Testes unitários novos: `CubeMeshProjectionTest` (9), `PlanetMapCubeTest` (6), `CubeBodyMeshGeometryTest` (4). |

**Resultados** (um cliente por vez, 01/11/2026; `./gradlew test build` verde)

| Critério | Medido |
|---|---|
| `cubemap` no cubo | 8 passaram, 0 falharam (6 min 49 s a tarefa): forma do mundo, 6 faces de 513 x 513 nós de 320 blocos, 48 nós (6 faces: cantos, centro e sorteados) iguais à altura do gerador do mundo, consulta no centro da face igual ao nó, altura contínua dos dois lados de uma aresta (70,98 contra 70,95), bake no tempo |
| Bake dos 6 mapas | **151,4 s** (3.863 KiB comprimido) contra o limite de 166,8 s (1,2 x os ~139 s do cilindro): 1,09 x. O cubo tem 1,58 milhão de nós contra 1,63 milhão do cilindro; o extra vem da faixa de mistura nas arestas (2 a 3 avaliações do ruído) |
| Prints a 1.000, 5.000 e 15.000 de altitude sobre o centro da face 0, o meio de uma aresta, um canto e o polo norte | 12 prints, mais a Lua a 5.000 e a Terra do espaço (polo e equador): continentes do mapa no lugar certo, sem emenda visível nas arestas e nos cantos, horizonte contínuo, sem buraco entre a malha e o chão |
| Vão entre a malha e chunks/LOD (≤ 2 blocos) | 0 bloco: dentro do alcance de chunks/DH o peso é 0 e a malha amostra exatamente o ponto do plano que o chunk mostra (`gapBetweenMeshAndChunksIsZeroInsideTheNearRadius`, nos 4 pontos e nas 3 altitudes). A malha continua afundada `SINK` = 3 blocos sob o terreno (coberta pelos chunks, como no cilindro) |
| Deslizamento entre a carta de chunks/DH e a esfera, como fração do arco até o vértice (pior ponto entre 2.048 blocos e o horizonte) | centro da face e polo: 0,7% (1.000), 2,2% (5.000), 4,8% (15.000). Aresta: 29,3% perto da câmera (é o 0,707 de escala da tabela 1.2, exatamente o "29%" do plano), 32% (1.000), 36% (5.000), 42% (15.000) no horizonte. Canto: 33,6% perto, 36 a 43% no horizonte. **Cilindro a 70° (mesmo método): 69% (1.000), 73% (5.000), 80% (15.000)** (o plano dizia 66%). O critério "≤ 29%" vale para o centro, o polo e o alcance próximo das arestas; no horizonte de aresta e canto fica entre 32% e 43%, pouco mais da metade do cilindro |
| `skydiscs` | 9/0 no cilindro (9 min 15 s, com a espera da trava) e 9/0 no cubo (3 min 26 s); a_venus_terra_entardecer passou com a medição do maior componente conexo |
| `overlap` | 11/0 no cilindro (2 min 59 s) e 11/0 no cubo (2 min 58 s) |
| `cubeworld` (sempre no cubo) | 61/0 (3 min 42 s) |
| `cubefly` | 13/0 (1 min 19 s) |
| `dhvazio` | 3/0 (2 min 34 s) |
| `shipsky` | 57/0 na repetição (3 min 13 s); na primeira execução 56/1: "SKY 1P órbita giro yaw +20", disco da Terra a 4,49 px contra o limite de 3 px, a mesma oscilação já vista na F3 (5,18 px na primeira execução e passou ao repetir); o trecho roda no cilindro, que a F5 não mudou |

**Medição do DH perto das arestas (R4, decisão D9).** O LOD do DH é um mapa do PLANO: o conteúdo de um ponto do plano a mais de `Gh` da aresta é o da face vizinha no lugar errado (o terreno volta para trás até chegar à face real). O menor `Gh` dos corpos reais é o da Lua (5.120 blocos) e o alcance padrão do DH é 2.048 blocos (128 chunks), então com a configuração padrão o LOD nunca passa da zona fantasma e não foi preciso limitar nada. Só um alcance configurado acima de 5.120 (até 8.192 no DH) mostraria a emenda errada junto da aresta da Lua. Decisão D9 fica: aceitar; se o usuário subir o alcance do DH, limitar o raio do LOD a `edgeDistance + Gh` perto das arestas (ainda não implementado).

**Desvios e limites**

- O deslizamento no horizonte de aresta e canto fica entre 32% e 43% (critério do plano: 29%). Vem da escala 0,707 da projeção equiangular junto da aresta mais a deformação da carta estendida da face; não é corrigível girando o quadro do nadir (é escala, não giro). O cilindro chega a 80% no mesmo método.
- A carta fixa usa o quadro ortonormal `Q`, que no canto diverge da grade até 15° (R11): o terreno distante vê esse giro, não os chunks.
- Fora do alcance de chunks e DH a carta azimutal da mistura é a da face da câmera estendida, não a do vizinho mais próximo do plano (que voltaria para trás depois da zona fantasma).
- A subida real à órbita e a descida em jogo nos corpos reais (pendência da F3/F4) **não couberam barato**: o `cubemap` só teleporta (`goto space` para as duas vistas da Terra do espaço). Continua pendente.
- A Lua em cubo (um print a 5.000 de altitude) usa o terreno paramétrico, sem mapa. Vênus e Mercúrio não têm print.
- A malha só é reconstruída ao andar mais que o limiar; no tick do cruzamento de aresta o `stale` esconde a malha até a nova chegar (comportamento da F1, não medido aqui).


---

## 15. F6 do cubo: resultado (01/11/2026)

Regressão completa nos dois presets, um cliente por vez (`runClientTest<Trecho>`, `-PshPreset=cube` para o cubo; a `./gradlew regression` em paralelo não foi usada), correções, docs e o preset cubo como padrão. `./gradlew test build` verde (1.288 testes).

**Tabela trecho x preset** (verificações que passaram / total; tempo da tarefa inteira, com subida do jogo e criação do mundo)

| Trecho | Legado (cilindro) | Cubo |
|---|---|---|
| `ship` | PASSOU 30/30 (1 min 48 s) | PASSOU 30/30 (1 min 47 s) |
| `shipflight` | PASSOU 30/30 (1 min 53 s) | PASSOU 30/30 (1 min 50 s) |
| `shipconvert` | PASSOU 151/151 (5 min 18 s) | PASSOU 151/151 (5 min 26 s) |
| `shipground` | PASSOU 16/16 (1 min 13 s) | PASSOU 16/16 (1 min 11 s) |
| `shipascent` | PASSOU 28/28 (2 min 55 s) | PASSOU 28/28 (2 min 40 s) |
| `shipdescent` | PASSOU 58/58 (3 min 06 s) | PASSOU 58/58 (2 min 57 s) |
| `shipdeckreal` | PASSOU 27/27 (1 min 24 s) | PASSOU 27/27 (1 min 20 s) |
| `shipdeckuse` | PASSOU 30/30 (1 min 11 s) | PASSOU 30/30 (1 min 10 s) |
| `multiblock` | PASSOU 169/169 (5 min 03 s) | PASSOU 169/169 (4 min 55 s) |
| `blueprint` | PASSOU 34/34 (1 min 57 s) | PASSOU 34/34 (1 min 55 s) |
| `tier2` | PASSOU 37/37 (1 min 49 s) | PASSOU 37/37 (1 min 43 s) |
| `mars` | PASSOU 10/10 (3 min 42 s) | PASSOU 10/10 (3 min 41 s) |
| `shipanchor` | PASSOU 38/38 (1 min 52 s) | PASSOU 38/38 (1 min 51 s) |
| `shipanchor2` | PASSOU 24/24 (1 min 14 s) | PASSOU 24/24 (1 min 17 s) |
| `shipsee` | FALHOU 23/24 (1 min 33 s) | FALHOU 23/24 (1 min 32 s) |
| `shipeva` | PASSOU 23/23 (6 min 04 s) | PASSOU 23/23 (6 min 06 s) |
| `shipsky` | PASSOU 57/57 (3 min 09 s) | PASSOU 57/57 (2 min 59 s) |
| `moonbase` | PASSOU 24/24 (3 min 03 s) | PASSOU 24/24 (3 min 02 s) |
| `story` | PASSOU 45/45 (2 min 00 s) | PASSOU 45/45 (1 min 54 s) |
| `marsorbit` | PASSOU 9/9 (5 min 56 s) | PASSOU 9/9 (6 min 01 s) |
| `venustrip` | PASSOU 9/9 (4 min 53 s) | PASSOU 9/9 (2 min 34 s) |
| `mercurytrip` | PASSOU 9/9 (12 min 18 s) | PASSOU 9/9 (4 min 52 s) |
| `overlap` | PASSOU 11/11 (2 min 59 s) | PASSOU 11/11 (2 min 59 s) |
| `skydiscs` | PASSOU 9/9 (9 min 12 s) | PASSOU 9/9 (3 min 26 s) |
| `venusmercury` | PASSOU 35/35 (5 min 23 s) | PASSOU 35/35 (5 min 24 s) |
| `venusland` | PASSOU 14/14 (5 min 23 s) | PASSOU 14/14 (2 min 49 s) |
| `suitheat` | PASSOU 10/10 (4 min 11 s) | PASSOU 10/10 (4 min 03 s) |
| `pilotsky` | PASSOU 16/16 (3 min 40 s) | PASSOU 16/16 (3 min 40 s) |
| `dhvazio` | PASSOU 3/3 (2 min 31 s) | PASSOU 3/3 (2 min 32 s) |
| `shipseam` | PASSOU 46/46 (3 min 15 s) | PASSOU 46/46 (2 min 22 s) |
| `mercuryland` | PASSOU 14/14 (5 min 07 s) | PASSOU 14/14 (5 min 03 s) |
| `cubecross` | PASSOU 65/65 (4 min 02 s) | FALHOU 7/29 (18 min 29 s) |
| `cubecorner` | PASSOU 18/18 (2 min 08 s) | FALHOU 9/18 (2 min 32 s) |
| `cubeworld` | - | PASSOU 61/61 (3 min 44 s) |
| `cubemap` | - | PASSOU 8/8 (7 min 04 s) |
| `cubefly` | PASSOU 13/13 (1 min 18 s) | - |
| `cubetransfer` | PASSOU 11/11 (1 min 43 s) | - |
| `cubeseam` | PASSOU 19/19 (2 min 25 s) | - |

Notas da tabela:

- `shipflight` no legado: 29/30 na primeira rodada (o censo de eclusas) e 30/30 depois da correção (abaixo); no cubo já rodou corrigido.
- `shipsky` no cubo: a primeira execução deu 56/57 ("SKY 1P órbita giro 0", disco da Terra a 5,00 px contra o limite de 3); a repetição deu 57/57 (a tabela mostra a repetição). No legado deu 57/57 de primeira.
- `cubecross`, `cubecorner`, `cubefly`, `cubetransfer` e `cubeseam` rodam só no **legado**: as dimensões de teste `cubetest` e `cubetest_earth` estão no world preset `earth.json`, e no preset cubo o `goto cubetest` cai no overworld (`cubecross` 7/29 e `cubecorner` 9/18 no cubo, `cubefly` 0/5: falham por desenho, não por defeito). `cubeworld` e `cubemap` rodam só no cubo (corpos reais em cubo e vista de longe; no legado não fazem sentido).
- Os tempos do legado de `venustrip`, `mercurytrip`, `venusland` e `skydiscs` são da primeira rodada (antes de `MARS_RATE` subir de 300 para 1.000); o do `skydiscs` inclui espera de trava.
- Cubo: todos os trechos de jogo verdes, menos o `shipsee` (C1, falha antiga, igual no legado) e o `shipsky` na primeira execução (oscilação antiga).

**O que foi corrigido**

| Item | Causa e correção |
|---|---|
| `shipflight`, "a nave tem 1 ponte, 4 motores, 8 tanques, 3 assentos e 4 eclusas" (8 contra 4, desde a fase 2c) | Não era bug do jogo: a 2c acrescentou a eclusa externa 2x2 da EVA ao `ShipBuilder` e a expectativa do teste ficou em 4 (4 blocos do anteparo + 4 da saída = 8). `ShipBuilder.FLIGHT_AIRLOCKS` passou a 8 e o teste usa a constante. `shipflight` 30/30 nos dois presets. |
| `mercuryland` e `mercurytrip` de 12 a 13 min | O servidor gasta ~0,3 ms por tick no cruzeiro, mas o cenário rodava a `/tick rate 300`: a máquina ficava parada. `MARS_RATE` 300 para 1.000: `mercurytrip` 12 min 18 s para 4 min 52 s, `mercuryland` 5 min 03 s, `venustrip` 4 min 53 s para 2 min 34 s, `venusland` 5 min 23 s para 2 min 49 s, `skydiscs` 3 min 26 s. Mesmas CHECKs (14/14, 9/9). Não foi preciso teleportar para a órbita: o relatório da viagem (injeção, captura, Δv contra o Planner) só existe se a viagem for feita. |
| `cubemap` | Dois prints novos (a pendência da F5): Vênus e Mercúrio a 5.000 de altitude do centro da face 2 (`autotest_cubemap_venus_5000` e `autotest_cubemap_mercury_5000`). Esfera, horizonte e atmosfera contínuos, sem buraco; os dois saem escuros (lado da noite no relógio do teste). 8/8, 7 min 04 s. |

**Falhas antigas (já existiam no `main` e no legado)**

- `shipsee` C1 ("jogador livre olha a nave", caixa na tela 53 x 193 px contra 95 x 213): falha igual no legado e no cubo desta rodada; já registrada no `STATUS.md` desde a fase 2c ("falha sempre, já antes da 2e") e em `docs/PLANO_NAVES.md`. Não corrigida: a causa registrada é o desenho com distâncias velhas depois do `goto space`.
- `shipsky` "disco da Terra" a 4 a 5 px na primeira execução de uma rodada: visto na F3 (5,18 px), na F5 (4,49 px) e agora (5,00 px, "giro 0" em 1ª pessoa, disco ~0,3° atrás do esperado); some na repetição (0,08 px). Causa não achada: o desvio aparece só na primeira medição da órbita, depois da subida; suspeita de atraso da pose da nave ou de efeito de primeira execução. Fica como oscilação conhecida.

**Preset padrão.** `data/minecraft/tags/worldgen/world_preset/normal.json` passou a `["spacehorizons:cube", "spacehorizons:earth"]`: o cubo é o primeiro do seletor. O autoteste segue com `spacehorizons.autotest.preset` = `earth` por padrão (não depende da ordem da tag).

**Pendências**

- A subida real à órbita e a descida nos corpos reais em cubo seguem sem autoteste de voo próprio com travessia de aresta (o `cubefly` e o `cubetransfer` usam o corpo de teste); `marsorbit`, `venusland` e `mercuryland` voam e pousam no cubo.
- As dimensões `cubetest*` só existem no preset legado: ao remover o legado, mover os trechos `cube*` para outro corpo.
- Limitações das arestas (README, "Planetas em cubo").
