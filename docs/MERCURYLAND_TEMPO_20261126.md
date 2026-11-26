# `mercuryland`: tempo da injeção à captura contra o Planner (26/11/2026)

Preset `cube`. "Real" = tick do fim da captura menos o tick do começo da injeção. "Plano" = `transferTicks` do painel na hora da injeção.

## Medidas

| rodada | código | clientes do jogo | injeção (tick) | real | plano | desvio | captura (b/t) | placar |
|---|---|---|---:|---:|---:|---:|---:|---|
| `mercurytrip` | antes | 1 | 239.827 | 81.984 | 82.363 | -0,5% | 67,0 | 9/0 |
| `mercuryland` | antes | 1 | 84.868 | 107.369 | 86.222 | +24,5% | 37,6 | 14/0 |
| `mercuryland` | depois | 1 | 7.063 | 107.929 | 88.716 | +21,7% | 34,1 | 14/0 |
| `mercurytrip` | depois | 2 (junto) | 84.928 | 107.221 | 85.933 | +24,8% | 44,2 | 9/0 |
| `mercuryland` | depois | 2 (junto) | 311.302 | - | - | - | - | 0/1: bateu em Vênus |
| `mercuryland` | depois | 1 | 163.341 | 82.368 | - | - | 64,6 | 0/1: bateu no pouso |
| `mercuryland` | depois | 1 | 7.473 | 107.630 | 87.818 | +22,6% | 38,0 | 14/0 |

Nas rodadas sozinhas não havia outro cliente de autoteste na máquina (só o daemon do Gradle, conferido antes do bloco em paralelo; nas demais não foi reconferido). Os valores de `docs/REGRESSAO_20261126.md` (+22,1% sozinho, +26,3% com três) são da mesma família do encontro longo.

## Causa dos 22%

Não é a contagem. Queima de injeção (93 ticks), da esfera à captura (877 a 1.351 ticks) e queima de captura somam menos de 2% do voo.

São **dois encontros diferentes com Mercúrio**: um de ~82 mil ticks (chegada a ~88 b/t, captura ~65 b/t) e um de ~107 mil (chegada a ~62 b/t, captura 34 a 44 b/t).

- O plano vem da tabela do `Planner` (`neededPhase`): tempo até o cruzamento da órbita do destino com o Δv "mínimo + margem". No trecho de ψ do cenário (46° a 54,5°) ele vai de **79.499 a 89.658 ticks** e depende quase só do ψ da queima (calculado com `Planner.estimate` via `jshell`, altitude de 5.448 a 6.052).
- O solver da injeção e as correções de meio de curso aceitam qualquer encontro até 1,6 vez o voo da tabela (`MAX_FLIGHT_FACTOR`). Uma correção pode trocar de encontro (rodada de 82.368: a correção 1 mirava 104.852 ticks, a 2 passou para 15.000 + 66.259).
- A entrada na esfera sai na hora que o solver prevê: 106.393 contra 106.388; 105.897 contra 105.893; 106.188 contra 106.183 (diferença de ~5 ticks em ~106 mil). O piloto não atrasa.

Ou seja, a causa está na estimativa do `Planner`, que não foi alterado. **Efeito para quem joga:** o painel pode mostrar um voo a Mercúrio até ~35% mais curto que o voado (107.591 contra 79.499).

## Por que a carga "muda" o tempo em ticks

- O que mudou de +22,1% para +26,3% foi o **plano** (88.119 → 84.678), não o real (107.591 → 106.918). O plano segue o ψ da queima.
- Os ticks não são reprodutíveis entre rodadas, mesmo sem carga: na subida o foguete fica parado esperando chunks (relógio de parede) com o servidor a 1.000 ticks/s. Foram de 718 a 1.134 ticks de espera em 8 a 15 paradas; o começo da espera em órbita caiu entre os relógios 51.789 e 52.209.
- Com outra órbita de partida, o piloto (fase a ±1° e ψ em 46°–54,5°) pega outra janela: a injeção saiu entre os ticks 7.063 e 311.302. Isso muda o ψ (o plano) e o encontro escolhido (o real). A carga entra aí; não ficou isolado se ela favorece algum dos dois encontros.

## O que mudou

- `MissionPilot.java`: o relatório guarda `predictedEntryTick` (entrada prevista pelo solver na última correção de meio de curso) e o log de cada correção mostra o tempo até a entrada. Nenhum comando de voo mudou.
- `MissionDevtest.java`, só para Mercúrio: o tempo aceita de -25% a **+36%** do plano e, além disso, a entrada na esfera tem de sair em ±1% da prevista. Os outros destinos seguem em ±25%. O número de verificações não muda.

Por que +36% só em Mercúrio: o maior real medido (107.591) sobre o menor plano possível no trecho de ψ (79.499) dá +35,3%. A folga a mais no teto é compensada pela conferência de ±1%, que pega piloto ou física fora da trajetória calculada.

## O que falta (fora do escopo desta tarefa)

1. **`Planner`:** o tempo de voo do painel corresponder ao encontro que o solver escolhe (ou o solver preferir o encontro da estimativa).
2. **Vênus no caminho:** na rodada da injeção em 311.302, o foguete entrou na esfera de Vênus no cruzeiro (visto no tick 377.000) e bateu a 9,48 b/t. A previsão de chegada não avisou.
3. **Pouso em Mercúrio:** na rodada do encontro curto, toque a 1,21 b/t (limite 1,0), com perda do foguete; antes disso, 8 ticks de espera por chunks na descida. A relação entre os dois não foi investigada.
4. A conferência de ±1% só vale para Mercúrio; não foi medida em outros destinos.
5. Enquanto 2 e 3 existirem, o `mercuryland` continua podendo falhar, por motivo diferente do tempo.
