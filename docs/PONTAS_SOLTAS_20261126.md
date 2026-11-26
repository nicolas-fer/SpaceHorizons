# Pontas soltas de Saturno e das luas (26/11/2026)

## goto space além do limite

**Problema:** `/spacehorizons goto space` para um ponto perto de Saturno (a partir de Titã ou Encélado, ou com x y z) teleportava o jogador
para além do limite do mundo (±29.999.984) e derrubava o servidor (`chunk out of bounds`).

**O que mudou:**

- `SpaceDimension.insideWorldLimit(x, z)`: |x| e |z| até 29.999.000 (`SpaceDimension.WORLD_LIMIT`).
- `TravelTransfers.transfer` para a dimensão de espaço (e, por ele, `transferToSpace`) devolve `false` sem teleportar e sem avisar o cliente quando o destino fica fora.
- `PlanetCommands.gotoSpace`: os três caminhos (já no espaço com x y z; de um planeta sem argumentos; de um planeta com x y z) conferem o limite antes de teleportar e respondem que só a nave chega a Saturno e às luas dele.
- Teste novo `SpaceLimitsTest` (dentro, borda, fora; Saturno fora, Júpiter dentro): 4 testes, 0 falhas.
- Cenário `saturnring`: depois da vista de Titã, manda os dois comandos e confere que o jogador continua em Titã.

**Verificação (26/11/2026):** `./gradlew test` verde; `./gradlew runClientTestSaturnring -PshPreset=cube`: **5 SHIPCHECK PASSOU, 0 FALHOU**, chegou ao `FIM`, nenhum `chunk out of bounds` no log.

Linhas da recusa no log (`run-test/saturnring/logs/latest.log`):

```text
[26nov.2026 01:16:40.678] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [System] [CHAT] O ponto (-35078623.4, 15509626.3, 0.5) fica além do limite do mundo (±29.999.984): só a nave chega a Saturno e às luas dele
[26nov.2026 01:16:43.924] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [System] [CHAT] O ponto (38148000.5, 0.0, 0.5) fica além do limite do mundo (±29.999.984): só a nave chega a Saturno e às luas dele
```

**Não coberto:** o teste olha só x e z, como pedido. O y da dimensão de espaço é o eixo x do referencial da Terra
(`(x, y, z) = (sz, sx + Y_BIAS, sy)`): num relógio em que Saturno fique quase alinhado a esse eixo, x e z cabem no limite e o y passa de
30 milhões. Esse caso não foi testado em jogo.

## Júpiter no céu das luas

### Quem chama `TravelMath.facingPoint`

Conferido com `git grep facingPoint` (`TravelMath` não foi alterado):

- `PlanetCommands.gotoBody`: só atende `/spacehorizons goto earth` e `goto moon` (únicos `bodyNode` com `facing = true`).
- `Autopilot.start`: só é chamado por `/spacehorizons fly earth|moon`.
- Testes JUnit (`TravelMathTest`, `FlightPlanTest`, `FlightGuideSpaceModeTest`, `StoryTest`).

**Nenhum caminho de pouso nas luas de Júpiter passa por `facingPoint`.** `goto io|europa|ganymede|callisto` vai para
`gotoSurface(body, 0, 0)` (ou para a travessia contínua, vindo do espaço); `MissionPilot` e `Planner.landingOnly` não chamam o método
(o foguete pousa onde a órbita o leva). A mudança para `body.parent()` não mudou o ponto de pouso nas luas.

### Resultado em jogo (`moonsland`, preset `cube`)

O cenário agora mira Júpiter na plataforma (print `_01b_jupiter_from_pad`, com o check "elevação > 5 graus") e depois do pouso
(print `_07b_jupiter_from_landing`, sem check). A elevação vem de `SkyDiscDevtest.altitude`: dentro do foguete o pitch do jogador é
relativo à nave e fica em 0, então `-pitch` não serve ali (a pé, os dois valores batem).

| lua | elevação na plataforma | elevação no pouso | Júpiter visível no print |
|---|---|---|---|
| Io | -58,3° | -85,4° | plataforma: não; pouso: não (foguete destruído, câmera no chão) |
| Europa | +37,5° | +12,0° | plataforma: **sim**, disco de ~280 px (diâmetro aparente 16,5°); pouso: não (o casco do foguete tapa a vista) |
| Ganimedes | +55,3° | +78,5° | plataforma: **sim**, disco de ~175 px (10,4°); pouso: **sim**, mesmo tamanho |
| Calisto | -33,7° | -11,8° | plataforma: não (há um disco pequeno fora do centro, que não é Júpiter; não identificado); pouso: não |

Tamanhos em pixels estimados nos prints de 2560x1369 (vistos reduzidos a 640 px de largura).

Em Io e Calisto o ponto (0, 0) da plataforma tem Júpiter abaixo do horizonte. Fica para decidir se `goto` nas luas deve levar à face
voltada para Júpiter; não foi conferido se `facingPoint` daria o ponto certo para elas.

### Placar

Duas rodadas com a mudança, com os mesmos resultados:

- Júpiter acima do horizonte na plataforma: **2 passaram, 2 falharam** (Io e Calisto).
- Missão: `RESUMO 12 passaram, 0 falharam`, **mas só Europa e Ganimedes concluem o voo**.

**Defeito anterior a esta mudança:** em Io e Calisto o foguete bate na descida (5,67 e 4,95 blocos/tick), vira itens e a missão é dada
como perdida (`o jogador não está mais montado no foguete (fase MARS_DESCENT)`). Essas missões não emitem nenhum `CHECK`, por isso o
`RESUMO` fica em 12/0 em vez de acusar a falha (cada missão concluída soma 6). Uma rodada com o `AutoTest.java` sem alteração deu o
mesmo: mesmas duas quedas, mesmas velocidades, `12/0`. Em Io o log mostra antes `chunks à frente não carregaram em 200 ticks`; a
causa da queda não foi investigada.

## Anéis de perto

Data: 26/11/2026. Primeira vez que o desenho de perto (`RingRenderer` + `RingMesh`) foi visto em jogo. **Ele funciona: não houve
correção de desenho.** O que entrou foi só teste: o interruptor `RingRenderer.setEnabled`, a varredura em `SaturnRingDevtest` e o passo no
fim do `saturntrip`.

### Varredura

Nave em órbita de Saturno (observador = espaço, dimensão `spacehorizons:space`), com `tick freeze`. Yaw de -150 a 180 (passo 30) e pitch de
-60 a 60 (passo 30), em primeira e em terceira pessoa (120 visadas). Conta: pixels que mudam com os anéis e não mudam entre dois quadros sem
eles. A câmera montada obedeceu ao yaw/pitch (o ângulo medido até Saturno varia de 0,3° a 179,7° na primeira rodada).

| rodada | lado | altitude | melhor visada | pixels | % do quadro |
|---|---|---|---|---|---|
| 1 | noite (como a captura deixa a nave) | 5.656 | 1ª pessoa, yaw -150, pitch -60 | 693.181 de 3.504.640 | 19,78% |
| 2 | dia (cosseno sol-nave 0,71) | 4.238 | 1ª pessoa, yaw 150, pitch -60 | 1.570.295 de 3.504.640 | 44,81% |

Na rodada 1 os anéis estavam na sombra de Saturno: o print saiu quase preto, só visível clareando a imagem. Por isso o roteiro agora espera a
órbita chegar ao lado do dia (`tick rate 300`, 754 ticks do cliente) antes de varrer. A rodada 2 é a do código entregue.

**Ressalva da contagem:** o `tick freeze` não para o foguete com o jogador dentro, então a nave continua andando entre os quadros. Várias
visadas têm ruído alto (até 2,6 milhões de pixels), e nelas o número não prova anel (sobretudo as que olham para o planeta). A melhor visada
teve ruído de 207.819 pixels, fora da conta, e foi conferida nos prints: recontagem no par salvo de 1.691.089 pixels (48,25%).

### Print `autotest_st_11_rings_close.png` (par sem anéis: `..._off.png`)

- Uma faixa larga em arco cruza o quadro em diagonal, do canto inferior esquerdo ao superior direito.
- De dentro para fora: anel C escuro, castanho e translúcido (as estrelas aparecem através dele); anel B largo, bege claro, com listras;
  divisão de Cassini escura; anel A mais estreito, cinza-bege, com listras finas.
- O planeta (castanho-avermelhado) fica no canto superior esquerdo. Nesta vista o anel **não cruza o disco** do planeta.
- Não há sombra do planeta reconhecível no anel, nem falha visual (sem serrilhado de segmentos, buraco ou piscada no quadro salvo).
- Sem anéis, a mesma vista mostra só o planeta e as estrelas. O HUD diz "No telemetry" por causa do `tick freeze`.

`autotest_st_12_rings_close_lit.png` é a visada com mais pixels de anel iluminados; nesta rodada coincidiu com a do `st_11`.

**Não conferido:** a oclusão do anel quando ele passa atrás do limbo do planeta (nenhum print mostra o anel cruzando o planeta) e a vista do
outro lado do plano dos anéis.

### Placar

- `runClientTestSaturntrip -PshPreset=cube`: `BUILD SUCCESSFUL`, `MISSION RESUMO: 9 verificações passaram, 0 falharam`,
  `SHIPCHECK RESUMO: 1 passaram, 0 falharam` ("SATURNRING perto visível"). Passou nas duas rodadas.
- `runClientTestSaturnring -PshPreset=cube`: 5 `SHIPCHECK PASSOU`, 0 falhas, chegou ao `FIM` (anel de longe: Terra 1.150, Júpiter 620,
  Titã 166.794 pixels).

## moonsland: quedas em Io e Calisto

Data: 26/11/2026. Preset `cube`. **O placar foi corrigido; as quedas não**: a causa está num dado do jogo, fora dos arquivos desta tarefa.

### Causa

Falta a tag `data/minecraft/tags/block/blocks_motion_in_heightmap_no_leaves.json` no mod.

- O heightmap `MOTION_BLOCKING_NO_LEAVES` conta só os blocos da tag `minecraft:blocks_motion_in_heightmap_no_leaves` (e fluidos). O vanilla
  a preenche com `#minecraft:blocks_motion_no_leaves`.
- O mod adiciona as rochas, areias e máquinas só em `src/main/resources/data/minecraft/tags/block/blocks_motion_in_heightmap.json`, que vale
  para `MOTION_BLOCKING` e `OCEAN_FLOOR`.
- Nas colunas de bloco do mod o `MOTION_BLOCKING_NO_LEAVES` fica vazio, com o chunk já pronto. Medido em Io (16003..16017, 0) com log
  temporário: `MOTION_BLOCKING_NO_LEAVES` = -64, `WORLD_SURFACE` = 189, terreno analítico = 189.
- `MissionDevtest.surfaceY` lê `level.getHeight(MOTION_BLOCKING_NO_LEAVES, ...)` e recebe -63: o piloto acha o chão 252 blocos abaixo do
  real, planeja a frenagem para lá e bate no meio dela.
- Europa e Ganimedes concluem; a explicação provável é o chão do ponto de descida ser de gelo vanilla, que está na tag (não conferido bloco a bloco).

Não é a frenagem do piloto nem a espera por chunks. Na rodada final Io esperou só 18 ticks e bateu, Calisto bateu sem espera e Ganimedes
esperou os 200 ticks (`chunks à frente não carregaram`) e pousou. O estouro de 200 ticks visto em Io em rodada antiga não é a causa.

**Ceres também bate, pelo mesmo motivo** (3,85 blocos/tick, fase `MARS_DESCENT`), e o placar escondia: `MISSION RESUMO: 0 passaram, 0 falharam`.

### Correção proposta (não aplicada)

1. Criar `src/main/resources/data/minecraft/tags/block/blocks_motion_in_heightmap_no_leaves.json` com o mesmo conteúdo de
   `blocks_motion_in_heightmap.json` (`"replace": false` e a mesma lista).
2. Estender `src/test/java/com/spacehorizons/content/BlocksMotionInHeightmapTagTest.java` para conferir também a tag nova (hoje só confere a
   primeira, por isso passou).

Testada só numa worktree temporária fora do repositório: as 4 luas e Ceres concluem (placares abaixo).

Outros leitores do mesmo heightmap, **efeito não verificado em jogo**: `PlanetMapService.java` (linha ~262, `level.getHeight`) e
`PlanetHeightmapFix.java` (linha ~31: com o heightmap vazio, a condição `motion > minY + 1` não barra e ele refaz os mapas a cada carga do chunk).
Chunks já salvos em mundos existentes devem ser refeitos por esse mesmo `PlanetHeightmapFix` depois da correção (não verificado).

### O que mudou (só autoteste)

- `MissionDevtest`: toda missão perdida emite `MISSION CHECK FALHOU <destino>land|trip: missão perdida` com o motivo e a fase (foguete sumiu,
  piloto desistiu em `FAILED`, ou o jogador não estava no foguete na partida). Os pedidos de conferência de uma missão perdida não passam para a
  seguinte.
- `MissionDevtest.timedOut` + as quatro esperas de marco do `AutoTest`: tempo esgotado com missão em voo emite
  `CHECK FALHOU ... missão dentro do tempo` (marco e fase), uma vez por missão.
- `MissionPilot.failure()`: guarda a fase e o motivo da desistência.
- Missões que concluem têm as mesmas verificações de antes. O limite de toque (1,0 bloco/tick) e a guiagem não mudaram.

### Placares

| trecho | código | missões concluídas | `MISSION RESUMO` |
|---|---|---|---|
| moonsland | base `c18ff99` | 2 de 4 (Io 5,67 e Calisto 4,95 b/t) | 12 / 0 (escondia) |
| moonsland | `341be3b` + placar novo (entregue) | 2 de 4 (mesmas quedas) | **12 / 2** |
| moonsland | entregue + tag proposta (temporário) | **4 de 4** (toques de 0,56 a 0,57 b/t) | 24 / 0 |
| ceres | base `c18ff99` | 0 de 1 (3,85 b/t) | 0 / 0 (escondia) |
| ceres | `341be3b` sem mudança | 0 de 1 (3,85 b/t) | 0 / 0 (escondia) |
| ceres | entregue (duas rodadas iguais) | 0 de 1 | **0 / 1** |
| ceres | entregue + tag proposta (temporário) | **1 de 1** (toque 0,597 b/t) | 6 / 0 |
| titanland | entregue | 1 de 1 | 6 / 0 |

(passaram / falharam)

- A base é anterior a esta iniciativa: as quedas **não são regressão** dela.
- No `moonsland` seguem as 2 falhas `VENUSMERCURY CHECK` de "Júpiter acima do horizonte" em Io e Calisto (seção "Júpiter no céu das luas").
- Ceres no `VENUSMERCURY RESUMO`: 8 / 0 em todas as rodadas.
- Tempo esgotado exercitado à força (espera de `phase_MARS_ORBIT` com 0 ticks em Io, só na worktree temporária, com a tag): saiu
  `ioland: missão dentro do tempo ... na fase ASCENT`, a missão concluiu e o resumo foi 24 / 1.
- `./gradlew test`: `BUILD SUCCESSFUL`.

**Para quem consolidar:** Ceres e as luas de Io e Calisto não pousam hoje, e a regressão passa a acusar isso até a tag entrar. O `STATUS.md` não
foi editado.

## Tag blocks_motion_in_heightmap_no_leaves

Data: 26/11/2026. Preset `cube`. **Io, Calisto e Ceres voltam a pousar.** Aplica a correção proposta na seção anterior.

### O que mudou

- Novo `src/main/resources/data/minecraft/tags/block/blocks_motion_in_heightmap_no_leaves.json`: `"replace": false` e a mesma lista de
  `blocks_motion_in_heightmap.json`.
- `BlocksMotionInHeightmapTagTest`: confere as pedras dos planetas nas duas tags e falha se as listas `values` divergirem (3 testes).
- Bloco do mod novo que bloqueie movimento precisa entrar **nas duas** listas.

### Placares

`./gradlew test`: `BUILD SUCCESSFUL` (`BlocksMotionInHeightmapTagTest`: 3 testes, 0 falhas). Autotestes um por vez, uma rodada cada, sem repetição.
"Linhas" é o `grep -c` de "PASSOU" / "FALHOU" em `run-test/<trecho>/logs/latest.log`.

| trecho | linhas PASSOU / FALHOU | resumos (passaram / falharam) | resultado |
|---|---|---|---|
| moonsland | 26 / 2 | `MISSION` 24 / 0; `VENUSMERCURY` 2 / 2 | 4 de 4 missões; toques de 0,558 (Io), 0,563 (Europa), 0,562 (Ganimedes) e 0,568 b/t (Calisto) |
| ceres | 14 / 0 | `MISSION` 6 / 0; `VENUSMERCURY` 8 / 0 | 1 de 1; toque 0,572 b/t (vertical 0,304, horizontal 0,484), inclinação 6,77° |
| titanland | 6 / 0 | `MISSION` 6 / 0 | pousou |
| enceladus | 6 / 0 | `MISSION` 6 / 0 | pousou |
| planetcontent | 80 / 0 | `PLANETCONTENT` 78 / 0 | verde |

- As 2 falhas do `moonsland` são "Júpiter acima do horizonte na plataforma" de Io (-58,31°) e Calisto (-33,71°). São de outra tarefa e foram
  ignoradas.
- No `ceres` e no `titanland` o log traz `chunks à frente não carregaram em 200 ticks; seguindo mesmo assim`; os dois pousaram.

### `PlanetHeightmapFix` e `PlanetMapService` (só leitura, nada alterado)

Conclusões de leitura do código (mod e fontes do Minecraft 26.3), **não verificadas em jogo** com um mundo salvo antes da tag.

- **Chunks novos:** `PlanetChunkGenerator` chama `Heightmap.primeHeightmaps` para o `MOTION_BLOCKING_NO_LEAVES`; com a tag ele já sai certo e o
  `PlanetHeightmapFix` não tem o que fazer.
- **Chunks já salvos:** o heightmap é gravado no chunk (`Heightmaps`) e, na carga, o jogo usa o dado gravado; só recalcula o que falta. A tag
  sozinha não conserta o valor antigo. O `PlanetHeightmapFix` **continua necessário** para mundos criados antes da tag.
- **Refazer a cada carga:** antes, a reconstrução usava o mesmo predicado sem os blocos do mod, o mapa continuava no fundo e ele refazia (e
  marcava o chunk como não salvo) em toda carga. Com a tag, a primeira carga corrige, o chunk é salvo e a condição `motion > minY + 1` passa a
  barrar: **deixa de refazer**.
- **Limite:** a condição olha só a coluna local (0, 0). Se o valor gravado dessa coluna já estiver acima de `minY + 1` (há nela um bloco que a
  tag vanilla cobre, como gelo), o chunk antigo não é refeito, mesmo que outras colunas estejam erradas. Essas colunas só se corrigem quando um
  bloco muda nelas. Não foi conferido se há chunks assim em mundos existentes.
- **`PlanetMapService.landingY`:** lê o mesmo heightmap nos chunks prontos; com a tag recebe o chão real em chunks novos e refeitos. Nos chunks
  do limite acima ainda pode receber um valor baixo.

## Plataforma do moonsland na face voltada para Júpiter

Data: 26/11/2026. Preset `cube`. **Júpiter está no zênite da plataforma nas 4 luas** (elevação ~90°). Só o autoteste mudou (`AutoTest.java`).

| lua | ponto (x, z) | elevação na plataforma | Júpiter visível no print `_01b_jupiter_from_pad` |
|---|---|---|---|
| Io | (133904, 0) | 89,89° | **sim**, disco de ~460 px; a parte de baixo fica coberta por blocos escuros em primeiro plano |
| Europa | (-33220, 0) | 89,97° | **sim**, inteiro, ~280 px; quase todo no lado noite, com um crescente iluminado |
| Ganimedes | (25786, 0) | 90,00° | **sim**, ~180 px; só um crescente fino iluminado (o sol aparece ao lado) |
| Calisto | (100479, 0) | 90,00° | **sim**, inteiro e quase todo iluminado, ~100 px |

Tamanhos estimados, em pixels do print original (2560x1369).

### `TravelMath.facingPoint` não serve para as luas de Júpiter

No cubo, em jogo, ele devolve **(0,5; 0,5) nas quatro**, e ali Júpiter mede:

| lua | elevação no ponto do `facingPoint` |
|---|---|
| Io | -58,3° |
| Europa | +37,5° |
| Ganimedes | +55,3° |
| Calisto | -33,7° |

- Causa (leitura do código): o método compara `parent.x()` com a pose de referência da lua, mas em `SolarSystem` a referência das luas é relativa
  ao pai (`(raio da órbita, 0, 0)`) e a de Júpiter é relativa à Terra. A direção sai sempre +X.
- `TravelMathTest` passa porque confere com as mesmas posições de referência.
- Titã e Encélado são criados pela mesma função `moon(...)`, então devem ter o mesmo defeito (**não medido**).
- `TravelMath` e o comando `goto` não foram alterados. Fica pendente corrigir o `facingPoint` para os satélites.

### O que o cenário faz no lugar

- O ponto é o de Júpiter no zênite pela pose real: `SpaceFrame.fromSpace(lua, 6000, posição de Júpiter em 6000)`, onde 6000 é o relógio do
  `time set` do cenário. É conta direta, no lugar da busca por longitude. Depois, `goto <lua> <x> <z>`.
- A conta roda dentro de um passo: na montagem do cenário o `WorldShape` do mundo ainda não vale e o ponto sai no mapeamento do cilindro
  (numa rodada assim, Io e Calisto ficaram em 67° e Europa caiu na zona fantasma).
- **Trocar só o `goto` não bastava:** `FlightDevtest.build` monta sempre em `FlightDevtest.base`, que é (0, 150, 0), e leva o jogador para lá.
  O cenário agora chama `FlightDevtest.setBase` com o mesmo (x, z) e restaura a base no fim.

### Placar

`./gradlew runClientTestMoonsland -PshPreset=cube`, rodada com o código final:

| | antes | depois |
|---|---|---|
| missões concluídas | 4 de 4 | 4 de 4 |
| `MISSION RESUMO` | 24 / 0 | 24 / 0 |
| `VENUSMERCURY RESUMO` (Júpiter na plataforma) | 2 / 2 | **4 / 0** |

(passaram / falharam)

- Toques: 0,559 (Io), 0,558 (Europa), 0,572 (Ganimedes) e 0,560 b/t (Calisto).
- Em Calisto saiu `chunks à frente não carregaram em 200 ticks`; a missão concluiu. Sem repetição por falha.
- Elevação depois do pouso (sem check): 61,6° (Io), 64,4° (Europa), 66,8° (Ganimedes) e 67,9° (Calisto). Os prints `_07b` não foram abertos.
