# Regressão completa com contagem real (26/11/2026)

Commit da ponta: `6ef0a06`.

## Parte 1

Comando (preset `cube`, 3 clientes em paralelo; o `shipseam` roda sozinho depois dos outros):

```
./gradlew regression -PshSuites=ship,shipflight,shipconvert,shipground,shipascent,shipdescent,shipdeckreal,shipdeckuse,multiblock,blueprint,tier2,mars,shipseam -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela final impressa pela tarefa `regression` (cópia fiel; `BUILD SUCCESSFUL in 17m 20s`):

```
Regressão dos autotestes:
  trecho           passou   falhou
  ship                 30        0
  shipflight           30        0
  shipconvert         151        0
  shipground           16        0
  shipascent           28        0
  shipdescent          58        0
  shipdeckreal         27        0
  shipdeckuse          30        0
  multiblock          169        0
  blueprint            34        0
  tier2                37        0
  mars                 10        0
  shipseam             46        0
```

| trecho | passou | falhou | repetição sozinho (passou/falhou) | observação |
|---|---:|---:|---|---|
| `ship` | 30 | 0 | não precisou | — |
| `shipflight` | 30 | 0 | não precisou | — |
| `shipconvert` | 151 | 0 | não precisou | 1 linha `ERROR` no log: conversão cancelada porque o retrato passou do limite do pacote (24.555 > 10.000 bytes); nenhuma verificação falhou |
| `shipground` | 16 | 0 | não precisou | — |
| `shipascent` | 28 | 0 | não precisou | 25 `SHIPASCENT CHECK` + 3 `SHIPGROUND CHECK` |
| `shipdescent` | 58 | 0 | não precisou | o `RESUMO` do cenário diz 55; os outros 3 são de prefixo diferente, contados pela tarefa |
| `shipdeckreal` | 27 | 0 | não precisou | 24 `SHIPCHECK` + 3 `SHIPGROUND CHECK` |
| `shipdeckuse` | 30 | 0 | não precisou | — |
| `multiblock` | 169 | 0 | não precisou | — |
| `blueprint` | 34 | 0 | não precisou | — |
| `tier2` | 37 | 0 | não precisou | — |
| `mars` | 10 | 0 | não precisou | — |
| `shipseam` | 46 | 0 | não precisou | 43 `SHIPCHECK` + 3 `SHIPGROUND CHECK`; 2 linhas `ERROR` do vanilla no log (`POI data mismatch: never registered` em x=200, y=124, z=10), sem verificação falhada |

Conferências feitas nos logs (`run-test/<trecho>/logs/latest.log`):

- Nenhum trecho teve linha `CHECK FALHOU`, nem ficou com "nenhuma verificação"; por isso não houve repetição isolada.
- Os 13 trechos chegaram à linha de fim do roteiro, sem relatório de crash nem linha de tempo esgotado no `[AUTOTEST]`.
- `ship`, `shipflight`, `shipconvert`, `shipground`, `shipascent` (25), `shipdescent` (55), `shipseam` (43) e `tier2` repetem os placares das rodadas anteriores registradas no `STATUS.md` e em `REGRESSAO_LIVRE_20261123.md`.
- No começo da rodada havia na máquina um cliente de autoteste de outra worktree (T66); não houve falha por carga.

## Parte 2

Commit da ponta: `6a8f00f` (a parte 1 mediu `6ef0a06`; entre os dois, a única mudança de código é no `AutoTest.java`, da F1.M1.T66, `moonsland`).

Comando (preset `cube`, 3 clientes em paralelo):

```
./gradlew regression -PshSuites=shipanchor,shipanchor2,shipsee,shipeva,shipsky,moonbase,story,marsorbit,venustrip,mercurytrip,overlap,skydiscs,saturnring -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela final impressa pela tarefa `regression` (cópia fiel; `BUILD SUCCESSFUL in 17m 42s`):

```
Regressão dos autotestes:
  trecho           passou   falhou
  shipanchor           38        0
  shipanchor2          24        0
  shipsee              24        0
  shipeva              23        0
  shipsky              59        0
  moonbase             24        0
  story                45        0
  marsorbit             9        0
  venustrip             9        0
  mercurytrip           9        0
  overlap              11        0
  skydiscs             16        0
  saturnring            5        0
```

| trecho | passou | falhou | repetição sozinho (passou/falhou) | observação |
|---|---:|---:|---|---|
| `shipanchor` | 38 | 0 | não precisou | 38 `SHIPCHECK`; 2 linhas `ERROR` do vanilla (`POI data mismatch: never registered` em x=0 e x=100, y=124, z=10), sem verificação falhada |
| `shipanchor2` | 24 | 0 | não precisou | 24 `SHIPCHECK`; 1 linha `ERROR` do vanilla (`POI data mismatch` em x=0, y=124, z=0), sem verificação falhada |
| `shipsee` | 24 | 0 | não precisou | 24 `SHIPCHECK` |
| `shipeva` | 23 | 0 | não precisou | 23 `SHIPCHECK` |
| `shipsky` | 59 | 0 | não precisou | 30 `SHIPCHECK SKY` (o `RESUMO` do cenário diz 30) + 26 `SHIPASCENT CHECK` + 3 `SHIPGROUND CHECK`; o log tem bytes nulos (use `grep -a`) |
| `moonbase` | 24 | 0 | não precisou | 24 `MOONBASE CHECK` |
| `story` | 45 | 0 | não precisou | 45 `STORY CHECK` |
| `marsorbit` | 9 | 0 | não precisou | 9 `CHECK` |
| `venustrip` | 9 | 0 | não precisou | 9 `MISSION CHECK` |
| `mercurytrip` | 9 | 0 | não precisou | 9 `MISSION CHECK` |
| `overlap` | 11 | 0 | não precisou | 11 `SHIPCHECK` |
| `skydiscs` | 16 | 0 | não precisou | 16 `SHIPCHECK` |
| `saturnring` | 5 | 0 | não precisou | 5 `SHIPCHECK`: Terra, Júpiter e Titã com anéis visíveis e duas recusas de `goto space` |

Total da parte 2: 296 passaram, 0 falharam.

Conferências feitas nos logs (`run-test/<trecho>/logs/latest.log`):

- `grep -a -c PASSOU` bate com a tabela nos 13 trechos e `grep -a -c FALHOU` dá 0 em todos.
- Nenhum trecho ficou com "nenhuma verificação"; por isso não houve repetição isolada.
- Os 13 trechos chegaram à linha de fim do roteiro (`FIM`), sem linha de tempo esgotado no `[AUTOTEST]`.

## Parte 3

Commit da ponta: `27933d9`.

Comando (preset `cube`, 3 clientes em paralelo):

```
./gradlew regression -PshSuites=venusmercury,venusland,mercuryland,suitheat,pilotsky,cubecross,cubecorner,cubefly,cubetransfer,cubeseam,cubeworld,cubemap,jupitertrip -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela final impressa pela tarefa `regression` (cópia fiel; `BUILD FAILED in 28m 1s`):

```
Regressão dos autotestes:
  trecho           passou   falhou
  venusmercury         35        0
  venusland            14        0
  mercuryland          13        1  <- FALHOU
  suitheat             10        0
  pilotsky             16        0
  cubecross             7       22  <- FALHOU
  cubecorner            9        9  <- FALHOU
  cubefly               3        2  <- FALHOU
  cubetransfer          8        3  <- FALHOU
  cubeseam              1        1  <- FALHOU
  cubeworld            61        0
  cubemap               8        0
  jupitertrip          11        0
```

| trecho | passou | falhou | repetição sozinho (passou/falhou) | observação |
|---|---:|---:|---|---|
| `venusmercury` | 35 | 0 | não precisou | — |
| `venusland` | 14 | 0 | não precisou | — |
| `mercuryland` | 13 | 1 | 14 / 0 | carga (passa sozinho), mas no limite de ±25%: o tempo real quase não muda entre as rodadas, o que muda é o plano. Em paralelo: "tempo da injeção à captura contra o Planner: real 106918 ticks, plano 84678" (+26,3%); sozinho: real 107591, plano 88119 (+22,1%) |
| `suitheat` | 10 | 0 | não precisou | — |
| `pilotsky` | 16 | 0 | não precisou | — |
| `cubecross` | 7 | 22 | **não repetido** (falta de tempo) | falha esperada no preset `cube` (ver abaixo): `dim=minecraft:overworld`, gravidade 0,08, pé em y=43,62 (chão 123), nenhuma travessia |
| `cubecorner` | 9 | 9 | 9 / 9 | falha esperada no preset `cube`; repete sozinho (não é carga): `dim=minecraft:overworld`, gravidade 0,08, pé fora do chão (y=37,00; sozinho 38,56; chão 123), 4 `fantasma_*`, 0 travessias, laço A→B→C→A vazio |
| `cubefly` | 3 | 2 | 3 / 2 | falha igual sozinho (não é carga): `cruzamento_do_foguete` travessias=0; `ceu_no_cruzamento` sem travessia (amostras=910; sozinho 911) |
| `cubetransfer` | 8 | 3 | 8 / 3 | falha igual sozinho (não é carga): `goto_space_*_mesmo_ponto` com distância no referencial do corpo de 7.893.126 blocos (face 0) e 7.768.886 (polo e canto), limite 16; sozinho 7.893.132 e 7.768.892; saída em y≈41 a 44 |
| `cubeseam` | 1 | 1 | 1 / 1 | falha esperada no preset `cube`; repete sozinho: `dimensao: dim=minecraft:overworld`; além disso 12 linhas `ERROR` "passo N falhou" ("falha ao consultar o servidor"), nas duas rodadas, então o resto do trecho não chega a verificar nada |
| `cubeworld` | 61 | 0 | não precisou | 20 linhas `ERROR` do vanilla (`Unprimed heightmap: OCEAN_FLOOR_WG`), sem verificação falhada |
| `cubemap` | 8 | 0 | não precisou | — |
| `jupitertrip` | 11 | 0 | não precisou | — |

Total da parte 3 (rodada em paralelo): 196 passaram, 38 falharam; 7 trechos sem falha e 6 com falha.

Sobre os cinco trechos `cube*` com falha:

- Eles usam as dimensões de teste `cubetest` e `cubetest_earth`, que continuam só no world preset `earth.json` (o `cube.json` não as tem). `docs/PLANO_CUBO_ESFERA.md` (seção 15) e o `STATUS.md` registram que esses trechos rodam **só no legado** e que no preset `cube` falham por desenho. O comando desta parte força `-PshPreset=cube` em todos.
- `cubecross` (7 de 29) e `cubecorner` (9 de 18) repetem os placares registrados na seção 15 para o preset `cube`. O `cubefly` deu 3 / 2 aqui, e a seção 15 cita 0 / 5.
- Esta parte **não mediu** os cinco no preset legado, onde eles valem como regressão. Portanto não há resultado válido deles para o commit `27933d9`; falta rodar `cubecross`, `cubecorner`, `cubefly`, `cubetransfer` e `cubeseam` sem `-PshPreset=cube`.

Conferências:

- `grep -a -c PASSOU` e `grep -a -c FALHOU` batem com a tabela nos 6 trechos com falha e nos 7 verdes.
- Os 13 trechos chegaram à linha de fim do roteiro, sem relatório de crash nem tempo esgotado no `[AUTOTEST]`; nenhum ficou com "nenhuma verificação".
- Cada repetição foi um `./gradlew runClientTest<Trecho> -PshPreset=cube` por vez, sem outro cliente desta worktree. O `cubecross` ficou de fora porque leva cerca de 18 min e passaria do limite de 50 min da tarefa.

## Parte 4

Commit da ponta: `32dfb8a`.

Comando (preset `cube`, 3 clientes em paralelo):

```
./gradlew regression -PshSuites=saturntrip,moonsland,jupitermoon,ceres,paineldest,planetcontent,helium3collector,rochas,stages,titanland,saturnmoon,enceladus,eclipse -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela final impressa pela tarefa `regression` (cópia fiel; `BUILD FAILED in 27m 21s`):

```
Regressão dos autotestes:
  trecho           passou   falhou
  saturntrip           10        0
  moonsland            28        0
  jupitermoon          33        0
  ceres                14        0
  paineldest           88        0
  planetcontent        80        0
  helium3collector       24        0
  rochas               10        0
  stages                0        0  <- nenhuma verificação (o cliente caiu ou o trecho não existe)
  titanland             6        0
  saturnmoon            9        0
  enceladus             6        0
  eclipse              11        0
```

| trecho | passou | falhou | repetição sozinho (passou/falhou) | observação |
|---|---:|---:|---|---|
| `saturntrip` | 10 | 0 | não precisou | 9 `MISSION CHECK` + 1 `SHIPCHECK` |
| `moonsland` | 28 | 0 | não precisou | 24 `MISSION CHECK` + 4 `VENUSMERCURY CHECK` |
| `jupitermoon` | 33 | 0 | não precisou | 33 `MISSION CHECK` |
| `ceres` | 14 | 0 | não precisou | 6 `MISSION CHECK` + 8 `VENUSMERCURY CHECK` |
| `paineldest` | 88 | 0 | não precisou | 77 `PAINELDEST CHECK` + 11 `MISSION CHECK` |
| `planetcontent` | 80 | 0 | não precisou | 78 `PLANETCONTENT CHECK` + 2 `SUITHEAT CHECK` |
| `helium3collector` | 24 | 0 | não precisou | 24 `HELIUM3COLLECTOR CHECK` |
| `rochas` | 10 | 0 | não precisou | 10 `ROCHAS CHECK` |
| `stages` | 0 (log: 15) | 0 (log: 0) | 15 / 0 | a tabela do Gradle diz "nenhuma verificação", mas não é queda nem carga: o cenário escreve `STAGES PASSOU:`, sem a palavra `CHECK` que a tarefa `regression` procura. O log tem `STAGES RESUMO: 15 passou, 0 falhou` nas duas rodadas e nenhuma linha `FALHOU` |
| `titanland` | 6 | 0 | não precisou | 6 `MISSION CHECK` |
| `saturnmoon` | 9 | 0 | não precisou | 9 `MISSION CHECK` |
| `enceladus` | 6 | 0 | não precisou | 6 `MISSION CHECK` |
| `eclipse` | 11 | 0 | não precisou | 11 `ECLIPSE CHECK` |

Total da parte 4, contado nos logs da rodada em paralelo: 334 passaram, 0 falharam (319 na tabela do Gradle + 15 do `stages`).

Conferências:

- `grep -a -c PASSOU` bate com a tabela nos 12 trechos que ela contou, e `grep -a -c FALHOU` dá 0 nos 13.
- Os 13 trechos chegaram à linha de fim do roteiro (`FIM`), sem linha `ERROR`, relatório de crash nem tempo esgotado no `[AUTOTEST]`.
- A repetição do `stages` foi `./gradlew runClientTestStages -PshPreset=cube`, sozinho (`BUILD SUCCESSFUL in 1m 43s`): `grep -a -c PASSOU` = 15, `grep -a -c FALHOU` = 0.

Pendência (não corrigida, tarefa só de medição): enquanto o `stages` não usar o formato `STAGES CHECK PASSOU` / `STAGES CHECK FALHOU`, ou a expressão da tarefa `regression` (`build.gradle`) não o aceitar, toda regressão que o inclua termina em `BUILD FAILED`, e a tabela não mostra o placar dele.

## Parte 3b — cubo de teste no preset legado

Commit medido: `93588d8` (`git rev-parse --short HEAD`).

Comando (sem `-PshPreset`, ou seja, preset legado `earth`; 3 clientes em paralelo):

```
./gradlew regression -PshSuites=cubecross,cubecorner,cubefly,cubetransfer,cubeseam -PshParallel=3 --console=plain
```

Tabela final impressa pela tarefa `regression` (cópia fiel; `BUILD FAILED in 5m 53s`):

```
Regressão dos autotestes:
  trecho           passou   falhou
  cubecross            65        0
  cubecorner           18        0
  cubefly              13        0
  cubetransfer         11        0
  cubeseam             18        1  <- FALHOU
```

| trecho | passou | falhou | repetição sozinho (passou/falhou) | observação |
|---|---:|---:|---|---|
| `cubecross` | 65 | 0 | não precisou | igual à seção 15 (65/65); 1 linha `ERROR` no log (`Faixa de LOD desligada por erro de renderização`, `IllegalArgumentException: Buffer source must not be empty`), sem verificação falhada |
| `cubecorner` | 18 | 0 | não precisou | igual à seção 15 (18/18) |
| `cubefly` | 13 | 0 | não precisou | igual à seção 15 (13/13) |
| `cubetransfer` | 11 | 0 | não precisou | igual à seção 15 (11/11); o `RESUMO` dele sai com o prefixo `CUBEFLY` |
| `cubeseam` | 18 | 1 | 19 / 0 | carga (passa sozinho); sozinho é igual à seção 15 (19/19) |

Linha `FALHOU` do `cubeseam` na rodada em paralelo:

```
CUBESEAM CHECK FALHOU tempo_chunk_faixa: mediana por chunk (biomas + ruído): interior 65.69 ms (biomas 32.59, ruído 33.11), faixa a ~190 blocos da aresta 111.61 ms (1.70x; biomas 33.38, ruído 78.23), canto 146.35 ms (2.23x; ruído 99.61); meta ≤ 2,0x
```

A mesma verificação na repetição sozinho (`./gradlew runClientTestCubeseam --console=plain`, `BUILD SUCCESSFUL in 2m 19s`):

```
CUBESEAM CHECK PASSOU tempo_chunk_faixa: mediana por chunk (biomas + ruído): interior 37.13 ms (biomas 16.09, ruído 21.04), faixa a ~190 blocos da aresta 44.51 ms (1.20x; biomas 16.29, ruído 28.22), canto 47.68 ms (1.28x; ruído 37.97); meta ≤ 2,0x
```

Total da parte 3b (rodada em paralelo): 125 passaram, 1 falhou. Com a repetição do `cubeseam`, os cinco trechos ficam sem falha e repetem os placares do legado da seção 15 de `docs/PLANO_CUBO_ESFERA.md`. Este é o resultado válido que faltava na parte 3; o commit medido aqui (`93588d8`) é posterior ao da parte 3 (`27933d9`).

Conferências:

- `grep -a -c PASSOU` e `grep -a -c FALHOU` nos `latest.log` da rodada em paralelo batem com a tabela nos 5 trechos.
- Os 5 trechos chegaram à linha de fim do roteiro (`FIM`); nenhum ficou com "nenhuma verificação".
- O `cubecross` levou cerca de 4 min no legado (os cerca de 18 min registrados na seção 15 são do preset `cube`).
