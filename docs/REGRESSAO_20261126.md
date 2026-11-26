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
