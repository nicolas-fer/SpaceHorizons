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
