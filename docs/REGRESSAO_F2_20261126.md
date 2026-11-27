# Regressão da fase F2, parte 1: luas e planetas (26/11/2026)

Commit da ponta: `37ef623`. Só medição: nenhum código foi alterado.

## Rodada 1

Comando (preset `cube`, 3 clientes em paralelo):

```
./gradlew regression -PshSuites=skydiscs,eclipse,moonsland,jupitermoon,titanland,enceladus,saturnmoon -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela impressa pela tarefa `regression` (cópia fiel; `BUILD FAILED in 11m 4s`, esperado porque um trecho falhou):

```
Regressão dos autotestes:
  trecho           passou   falhou
  skydiscs             19        1  <- FALHOU
  eclipse              11        0
  moonsland            28        0
  jupitermoon          33        0
  titanland             6        0
  enceladus             6        0
  saturnmoon            9        0
```

| trecho | passou | falhou | referência | repetição sozinho (passou/falhou) | linhas `ERROR` no log |
|---|---:|---:|---|---|---:|
| `skydiscs` | 19 | 1 | 20/0 | **20/0** | 0 (0 na repetição) |
| `eclipse` | 11 | 0 | 11/0 | não precisou | 0 |
| `moonsland` | 28 | 0 | 28/0 | não precisou | 0 |
| `jupitermoon` | 33 | 0 | 33/0 | não precisou | 0 |
| `titanland` | 6 | 0 | 6/0 | não precisou | 0 |
| `enceladus` | 6 | 0 | 6/0 | não precisou | 0 |
| `saturnmoon` | 9 | 0 | 9/0 | não precisou | 0 |

### Falha do `skydiscs`

Placares: **19/1** na rodada em paralelo e **20/0** sozinho (`./gradlew runClientTestSkydiscs -PshPreset=cube --console=plain`, `BUILD SUCCESSFUL in 3m 37s`).

Linha da verificação que falhou:

```
[AUTOTEST] SHIPCHECK FALHOU SKYDISC a1_venus_terra_entardecer: o disco está na posição esperada (centro a menos de 19.9 px, dentro do disco com o halo): erro do centro (-5.7, 4.3) px; caixa x 1245..1305 y 658..720 contra o centro (1280, 685) e alcance 31.5 px
```

Medida da mesma visada nas duas execuções:

| execução | centro medido | caixa | pixels | erro do centro |
|---|---|---|---:|---|
| em paralelo (falhou) | (1274.3, 688.8) | 61x63 px | 2600 | (-5.7, 4.3) px |
| sozinho (passou) | (1279.5, 684.3) | 52x51 px | 2071 | (-0.5, -0.2) px |

Antes da linha da falha, o log da rodada em paralelo tem várias linhas `a1_venus_terra_entardecer fora do alcance` (pixels que mudaram longe do centro esperado).
A mesma visada já tinha falhado uma vez e passado na repetição em `SKYDISCS_20261126.md` (erro (-4,8; 3,7) px, 2.479 pixels contra ~2.060), onde foi
classificada como oscilação do teste. O padrão aqui é o mesmo; a causa não foi investigada nesta tarefa.

## Rodada 2

Comando (preset `cube`, 3 clientes em paralelo):

```
./gradlew regression -PshSuites=rochas,planetcontent,paineldest,ceres,saturnring,saturntrip -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela impressa pela tarefa `regression` (cópia fiel; `BUILD SUCCESSFUL in 19m 45s`):

```
Regressão dos autotestes:
  trecho           passou   falhou
  rochas               10        0
  planetcontent        80        0
  paineldest           88        0
  ceres                14        0
  saturnring            7        0
  saturntrip           19        0
```

| trecho | passou | falhou | referência | repetição sozinho (passou/falhou) | linhas `ERROR` no log |
|---|---:|---:|---|---|---:|
| `rochas` | 10 | 0 | 10/0 | não precisou | 0 |
| `planetcontent` | 80 | 0 | 80/0 | não precisou | 0 |
| `paineldest` | 88 | 0 | 88/0 | não precisou | 0 |
| `ceres` | 14 | 0 | 14/0 | não precisou | 0 |
| `saturnring` | 7 | 0 | 7/0 | não precisou | 0 |
| `saturntrip` | 19 | 0 | 19/0 | não precisou | 0 |

## Resultado

- 12 dos 13 trechos bateram com a referência já na rodada em paralelo; o `skydiscs` deu 19/1 em paralelo e 20/0 (a referência) sozinho.
- Soma das rodadas em paralelo: 330 verificações passaram e 1 falhou.
- Linhas `ERROR`: **0** em todos os trechos (contadas por `/ERROR]` em `run-test/<trecho>/logs/latest.log`; também 0 linhas `FATAL`). Não há erro inesperado a listar.
  No `skydiscs`, o log da rodada em paralelo foi contado antes de a repetição o sobrescrever.
- Nenhum trecho deixou relatório de crash nem linha de "tempo esgotado".
- `./gradlew test --rerun --console=plain`: `BUILD SUCCESSFUL`, 1465 testes em 198 classes, 0 falhas, 0 erros, 0 pulados.

## Não verificado

- Os outros trechos de autoteste, fora dos 13 pedidos (entre eles os de nave, foguete e `mercuryland`), não foram rodados: o acelerador na troca para o
  estaleiro, as caixas de destroços e o toque no pouso de Mercúrio não têm medida em jogo aqui.
- Os prints dos autotestes não foram conferidos a olho; vale só o placar.
- A causa da oscilação do `skydiscs` não foi investigada, e o trecho foi repetido sozinho uma vez só.

# Regressão da fase F2, parte 2: naves, cubo e Mercúrio (26/11/2026)

Commit da ponta: `ae9721c`. Só medição: nenhum código foi alterado.

## Rodada 3 (naves)

Comando (preset `cube`, 3 clientes em paralelo):

```
./gradlew regression -PshSuites=shipascent,shipdescent,shipsky,shipflight,ship,shipconvert,shipwreck -PshPreset=cube -PshParallel=3 --console=plain
```

Tabela impressa pela tarefa `regression` (cópia fiel; ``):

```
Regressão dos autotestes:
  trecho           passou   falhou
  shipascent           28        0
  shipdescent          46        2  <- FALHOU
  shipsky              59        0
  shipflight           30        0
  ship                 30        0
  shipconvert         151        0
  shipwreck            14        0
```

## Rodada 4 (estágios, cubo e planetas internos)

```
./gradlew regression -PshSuites=stages,cubeworld,mercurytrip,mercuryland,marsorbit,venustrip -PshPreset=cube -PshParallel=3 --console=plain
```

```
Regressão dos autotestes:
  trecho           passou   falhou
  stages               15        0
  cubeworld            61        0
  mercurytrip           9        0
  mercuryland          14        0
  marsorbit             9        0
  venustrip             9        0
```

`BUILD SUCCESSFUL in 13m 57s`

## Rodada 5 (sozinhos, um por vez)

| trecho | comando | passou | falhou | referência |
|---|---|---:|---:|---|
| `shipseam` | `./gradlew runClientTestShipseam -PshPreset=cube --console=plain` | 45 | 1 | 46/0 |
| `shipseam` (repetição) | o mesmo | 46 | 0 | 46/0 |
| `cubecross` | `./gradlew runClientTestCubecross --console=plain` (preset legado) | 65 | 0 | 65/0 |

## Placar da parte 2

| trecho | passou | falhou | referência | repetição sozinho (passou/falhou) | linhas `ERROR` no log |
|---|---:|---:|---|---|---:|
| `shipascent` | 28 | 0 | 28/0 | não precisou | 0 |
| `shipdescent` | 46 | 2 | 58/0 | **58/0** | 0 (0 na repetição) |
| `shipsky` | 59 | 0 | 59/0 | não precisou | 0 |
| `shipflight` | 30 | 0 | 30/0 | não precisou | 0 |
| `ship` | 30 | 0 | 30/0 | não precisou | 0 |
| `shipconvert` | 151 | 0 | 151/0 | não precisou | 1 (esperada) |
| `shipwreck` | 14 | 0 | 14/0 | não precisou | 0 |
| `stages` | 15 | 0 | 15/0 | não precisou | 0 |
| `cubeworld` | 61 | 0 | 61/0 | não precisou | 20 (conhecidas) |
| `mercurytrip` | 9 | 0 | 9/0 | não precisou | 0 |
| `mercuryland` | 14 | 0 | 14/0 | não precisou | 0 |
| `marsorbit` | 9 | 0 | 9/0 | não precisou | 0 |
| `venustrip` | 9 | 0 | 9/0 | não precisou | 0 |
| `shipseam` | 45 | 1 | 46/0 | **46/0** | 2 na repetição, 2 na primeira (conhecidas) |
| `cubecross` | 65 | 0 | 65/0 | não precisou | 0 |

### Falha do `shipdescent`

Placares: **46/2** na rodada em paralelo e **58/0** sozinho (`./gradlew runClientTestShipdescent -PshPreset=cube --console=plain`, `BUILD SUCCESSFUL in 5m 43s`).
A nave se espatifou na descida, e o roteiro parou ali: por isso o total caiu de 58 para 48 verificações.

Linhas das verificações que falharam (no log, a palavra no lugar de `FALHOU` é literalmente `[REDACTED]`; por isso um grep por `FALHOU` não as acha):

```
[AUTOTEST] SHIPASCENT CHECK [REDACTED] a nave foi destruída na descida: última posição (34312.11700448924, 114.83772533266165, 0.5000324843139274), altura 51.838, velocidade 1.252
[AUTOTEST] SHIPASCENT CHECK [REDACTED] nave pousada com o piloto sentado (ou o tripulante em pé): veículo null
```

Linha do jogo imediatamente antes da primeira:

```
Foguete bateu a 1.17 blocos/tick em (34312.0239518144, 113.64544684175034, 0.5000325046423785): 59 blocos viraram 6 pilhas de itens (0 caixas de destroços, 6 pilhas soltas), dano ao piloto=5.6 PV
```

A batida veio depois do `FREIO HORIZONTAL feito` (altura 302), na fase `DESCIDA LUNAR`. A causa não foi investigada.

### Falha do `shipseam`

Placares: **45/1** na primeira execução (já sozinho nesta worktree, `BUILD FAILED in 2m 14s`) e **46/0** na repetição (`BUILD SUCCESSFUL in 2m 12s`).

```
[AUTOTEST] SHIPCHECK FALHOU SEAM entrar pisando (nave a 0,15 b/t): câmera sem salto (< 0,1 bloco e < 1°): posição 0.1160 bloco, rotação 0.0090°
```

Na repetição a mesma medida deu 0.0924 bloco (limite 0.1), ou seja, passa com pouca folga.

### Linhas `ERROR`

Contadas por `/ERROR]` em `run-test/<trecho>/logs/latest.log`; nenhuma linha `FATAL` em nenhum trecho.

- `shipconvert`, 1 linha, **esperada** (caso `guarda_pacote`): `[ship-conv] conversão blocos -> entidade da nave 2 cancelada: o retrato da nave tem 24555 bytes no pacote do retrato, acima do limite de 10000 [...]`.
- `cubeworld`, 20 linhas do vanilla `Unprimed heightmap: OCEAN_FLOOR_WG`: mesma contagem já registrada em `REGRESSAO_20261126.md`.
- `shipseam`, 2 linhas do vanilla `POI data mismatch: never registered at BlockPos{x=200, y=124, z=10}`: já registradas em `REGRESSAO_20261126.md`.
- Não há linha `ERROR` nova a listar. No `shipdescent`, o log da rodada em paralelo foi contado antes de a repetição o sobrescrever.

### "Faixa de LOD desligada"

**Não apareceu**: 0 ocorrências no log do `cubeworld` e no do `cubecross`.

## Resultado da parte 2

- 13 dos 15 trechos bateram com a referência na primeira execução; `shipdescent` (46/2) e `shipseam` (45/1) bateram na repetição.
- O `mercuryland` deu 14/0, sem perder o foguete; não houve o que comparar com `MERCURYLAND_TEMPO_20261126.md`.
- Nenhum trecho deixou relatório de crash nas pastas conferidas das rodadas 3 e 4.
- `./gradlew test --rerun --console=plain`: `BUILD SUCCESSFUL in 3m 44s`, 1465 testes em 198 classes, 0 falhas, 0 erros, 0 pulados.

## Não verificado na parte 2

- A causa da batida no `shipdescent` e da folga curta no `shipseam`; cada um foi repetido uma vez só, então não há frequência medida.
- A carga dos outros agentes na máquina durante as execuções não foi medida.
- Os prints dos autotestes não foram conferidos a olho; vale só o placar.
- Os trechos de autoteste fora das partes 1 e 2 não foram rodados.
