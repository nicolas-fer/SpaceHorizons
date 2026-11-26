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
