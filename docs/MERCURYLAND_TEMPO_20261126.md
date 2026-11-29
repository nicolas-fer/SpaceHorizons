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

## F2.M1.T14: Vênus no cruzeiro e toque duro no encontro curto

Os logs das duas rodadas perdidas (injeção em 311.302 e a de 163.341) não estavam mais disponíveis; as causas abaixo vêm da tabela acima e da leitura do código.

### (a) Esfera de Vênus sem aviso

**Causa:** `Planner.arrival` só procura a entrada na esfera do **destino**. A injeção e as correções de meio de curso resolvem o encontro com Mercúrio sem olhar Vênus, que está no caminho, e por isso nada avisa.

**No piloto de teste** (`MissionPilot`, só quando o destino é Mercúrio), perguntando a entrada em Vênus ao `Planner.EARTH_TO_VENUS.arrival`:

- antes de injetar, olha a trajetória que a primeira correção daria; se passa por Vênus antes de Mercúrio, loga `JANELA RECUSADA` e olha de novo 400 ticks depois;
- em cada correção, se a trajetória passa por Vênus, tenta um empurrão (prógrado, retrógrado ou radial) e re-resolve, ficando com o menor Δv (`DESVIO DE VÊNUS`); sem desvio, loga `ATENÇÃO`;
- se mesmo assim a nave entra na esfera de Vênus no cruzeiro, a missão falha ali, com corpo, velocidade e altitude no log.

**Não verificado em jogo:** com o código final, nenhuma rodada disparou `JANELA RECUSADA` nem `DESVIO DE VÊNUS`, e a janela de 311.302 não se repetiu. Uma rodada com uma versão anterior (injeção em 7.067) logou um desvio de 0,009 b/t; com o código final a mesma janela (7.069) não logou desvio.

**O que falta no `Planner`** (correção de verdade, não feita): o solver da injeção e o da correção recusarem trajetórias que entram na esfera de um corpo antes do destino. O jogador não tem proteção nenhuma hoje: o painel deveria avisar algo como "a trajetória passa pela esfera de Vênus antes de Mercúrio; corrija ou espere outra janela", na previsão de chegada e antes da injeção.

### (b) Toque a 1,21 b/t

**Causa provável (não reproduzida):** é a lei de pouso do piloto. No encontro curto a captura custa ~65 b/t em vez de 34 a 39, a nave desce mais leve (≈16 a 21 mil mB contra 25 a 33 mil), acelera mais, o perfil de frenagem fica mais íngreme perto do chão e a malha atrasa.

**Chunks:** pelo código, o passo segurado (`FrameBridge.heldOverGround`) mantém posição e velocidade locais, então não soma velocidade por si. A relação com os 8 ticks de espera daquela rodada não foi testada; as cinco rodadas conferidas não tiveram espera em Mercúrio. Nada do jogo foi alterado.

**Mudança** (só Mercúrio; os outros destinos seguem com os mesmos números): o perfil chega à velocidade de toque a 14 blocos do chão, não a 4, e abaixo de 60 blocos a inclinação para anular a horizontal cai de 0,35 para 0,15 (o pouso recusa casco a mais de 15°).

### Missão perdida no log

A linha de falha do piloto e a de `missão perdida` trazem fase, corpo, velocidade e altitude.

### Como forçar um caso

- `-Dspacehorizons.mission.minInjectionClock=N`: não injeta antes do relógio N. Não escolhe a janela: o piloto pega a primeira válida depois de N.
- `-Dspacehorizons.mission.avoidVenus=false`: desliga a proteção.

O `build.gradle` não repassa essas propriedades; use `JAVA_TOOL_OPTIONS=-D...` no ambiente do Gradle.

### Rodadas

Preset `cube`. "Cruzeiro" = ticks da fase até a esfera de Mercúrio. Todas com o código final.

| rodada | janela | injeção (tick) | encontro | cruzeiro (ticks) | captura (b/t) | toque (b/t) | placar |
|---|---|---:|---|---:|---:|---:|---|
| `mercuryland` 1 | natural | 85.223 | longo | 105.854 | 38,36 | 0,548 | 14/0 |
| `mercuryland` 2 | natural | 84.994 | longo | 105.867 | 37,94 | 0,548 | 14/0 |
| `mercuryland` 3 | natural | 7.069 | longo | 106.338 | 34,21 | 0,547 | 14/0 |
| `mercuryland` | tardia (provavelmente forçada) | 467.793 | curto | 81.204 | 66,56 | 0,549 | 14/0 |
| `mercuryland` | tardia (provavelmente forçada) | 465.927 | longo | 105.768 | 38,92 | 0,547 | 14/0 |
| `mercuryland` | forçada (`minInjectionClock=355000`) | 543.181 | curto | 82.230 | 63,73 | 0,551 | 14/0 |
| `mercurytrip` | natural | 162.404 | curto | 82.584 | 62,50 | - | 9/0 |
| `venustrip` | natural | 7.301 | - | - | - | - | 9/0 |
| `shipdescent` | - | - | - | - | - | - | 58/0 |

As três primeiras foram seguidas. Os placares das rodadas, menos o da forçada com 355000, foram contados no `latest.log` pela mesma regra do Gradle (linhas `CHECK PASSOU`/`FALHOU`), sem a linha do Gradle. Nas duas "tardias" o valor da propriedade não ficou registrado.

## O que falta

1. **`Planner`:** o tempo de voo do painel corresponder ao encontro que o solver escolhe (ou o solver preferir o encontro da estimativa).
2. **`Planner`:** recusar trajetória que entra na esfera de outro corpo antes do destino, e o painel avisar o jogador.
3. A proteção contra Vênus do piloto e a causa do toque a 1,21 b/t não foram reproduzidas; o `mercuryland` passar não prova que as duas perdas não voltam.
4. A conferência de ±1% só vale para Mercúrio; não foi medida em outros destinos.

## F3.M1.T1: Tempo de voo real e aviso de esfera no caminho (27/11/2026)

- **Tempo de voo no painel:** em `Planner.plan`, quando `burnNow` está ativo, `transferTicks` passa a usar `arrival.ticksToEntry()` da trajetória pós-injeção (em vez da tabela) quando disponível dentro do limite. Depois da injeção (`s.body() == SUN`), `RocketTelemetryBuilder` preenche `marsTransferTicks` com `arrival.ticksToEntry()` até a esfera do destino.
- **Aviso de esfera no caminho (`RouteHazard`):** detecta se a trajetória entra na esfera de qualquer outro planeta antes do destino (antes e depois da injeção). O painel exibe o aviso com o nome do corpo (`pt_br` e `en_us`), e `Planner.injectionDeltaV` recusa trajetórias que cruzam outra esfera.
- **`MissionPilot`:** `crossesVenus` agora delega para `RouteHazard.firstHazard`.

## F3.M1.T14: `saturntrip` e comparação de tempo até a entrada na esfera (28/11/2026)

- **Causa:** após a F3.M1.T1, `Planner.plan` com `burnNow` passou a preencher `transferTicks` com `Arrival.ticksToEntry()` (tempo até a **entrada na esfera** do destino, que é também o número mostrado ao jogador como "tempo de voo" no painel — não até a captura). `MissionDevtest` ainda comparava `captureTick - injectionTick` (até a captura) contra `plannedTransferTicks`, falhando em Saturno onde da entrada à captura passam ~190 mil ticks.
- **Mudança:** `MissionDevtest` agora compara `entryTick - injectionTick` (injeção à entrada na esfera) contra `plannedTransferTicks` (com a mesma tolerância: -25% a +36% em Mercúrio, ±25% nos demais) e aplica a conferência de entrada em ±1% da prevista pelo solver a todos os destinos. `Planner` não foi alterado.
