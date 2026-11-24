# Plano da separação de estágios (Tier 1, etapa 6)

> Documento de planejamento da etapa 6 de `docs/PLANO_SOBREVIVENCIA.md` (separação de estágios do foguete). Hoje o foguete sobe inteiro, como um estágio único.

---

## 1. Como o foguete é representado hoje

Hoje toda a cadeia — da plataforma de lançamento até o voo e o pouso — assume um único conjunto contínuo de blocos e um único `RocketStats`:

- **Montagem e retrato (`RocketAssembly`, `RocketAssembler`, `RocketPortrait`)**:
  - `RocketAssembly.analyze` faz uma busca em largura (BFS) por faces a partir do `rocket_cockpit` (usando `RocketBlockKind` e a tag `spacehorizons:rocket_parts`), parando no `launch_pad`, no ar e recusando blocos de `spacehorizons:rocket_forbidden`.
  - Os blocos coletados viram um `RocketPortrait` denso (dimensões X·Y·Z, paleta de `BlockState`, NBT de block entities sem x/y/z). `RocketAssembler` remove os blocos do mundo em dois passes e instancia `RocketEntity`.
  - A desmontagem (`RocketDismount`) faz o inverso: recoloca o `RocketPortrait` no mundo em dois passes com `yaw` arredondado a 90°.
- **Censo, multiblocos, massa e Δv (`RocketCensus`, `Multiblocks`, `TankStructures`, `EngineForming`, `RocketSpecs`, `RocketStats`)**:
  - `RocketCensus` percorre o retrato/grade, identifica estruturas formadas (`Multiblocks`: colunas de tanque em `TankStructures`, cubos 2x2x2 e 3x3x3 de motor em `EngineForming`) e conta blocos avulsos.
  - `RocketSpecs.statsOf(RocketCensus)` calcula um único `RocketStats` (massa seca total `dryMassT`, lista de `EngineGroup` por tipo/tamanho de motor, capacidades por `Propellant`, `dragK0`, `parachuteK0`, contagens de motores/tanques/paraquedas/pernas).
  - O Δv é calculado sobre esse conjunto único pela equação de Tsiolkovsky (`Tsiolkovsky` / `RocketStats.deltaV`), assumindo que toda a massa seca permanece até o fim da queima.
- **Entidade e voo (`RocketEntity`, `RocketFlight`, `RocketFlightController`, `FlightMachine`)**:
  - `RocketEntity` guarda um único `RocketPortrait`, um único `RocketStats`, um único `RocketFlight` (com `FlightMachine.Snapshot` contendo `FlightState` inercial, combustível atual por propelente, atitude inercial, modo de voo `LANDED` / `FLIGHT` / `PARACHUTE` e SAS).
  - `RocketFlightController.tick` lê os comandos (`RocketControlPayload`), gerencia chunks (`ChunkGate`, `LandingPreloadDriver`), avança a `FlightMachine` e sincroniza posição, atitude, combustível e telemetria (`RocketTelemetryBuilder` / `RocketTelemetryPayload`).
- **Painel de projeto (`RocketDesign`, `DesignReport`, `MissionBudget`)**:
  - `RocketDesign.analyze` usa a mesma busca de `RocketAssembly` a partir das plataformas (`launch_pad`) para gerar um `DesignReport` com massa seca, massa cheia, empuxo, TWR, Δv total e comparação com `MissionBudget`.
- **Piloto automático (`FlightMachine`, `Autopilot`, `MissionPilot` em testes)**:
  - Opera sobre o foguete inteiro; não há conceito de corte por esgotamento de estágio nem de acionamento sequencial.

---

## 2. Proposta: definição de estágios pelo jogador e impacto no painel

### 2.1. Como o jogador define os estágios
1. **Bloco desacoplador (`rocket_decoupler`)**:
   - Novo bloco na tag `spacehorizons:rocket_parts`, colocado entre duas seções do foguete (tipicamente abaixo do motor do estágio superior e acima do tanque/estrutura do estágio inferior).
   - O desacoplador tem orientação vertical (ou eixo principal do foguete, separando o lado "acima/cockpit" do lado "abaixo/descartado").
   - Na BFS de `RocketAssembly`, o desacoplador **não bloqueia** a busca: todos os blocos continuam entrando no mesmo `RocketPortrait` inicial para que o foguete decole inteiro.
   - Porém, o grafo de conectividade passa a registrar **arestas de corte** nos desacopladores: removendo os desacopladores, o foguete se divide em componentes conexos. O componente que contém o `rocket_cockpit` é o **estágio superior (final)**; os demais são ordenados topologicamente da base (primeiro a ser descartado) até o topo (estágio do cockpit).
   - **Validação na montagem**: recusar configurações ambíguas na primeira versão (ex.: desacoplador que não separa o grafo em dois componentes distintos, ou dois cockpits em estágios diferentes).
2. **Ordem de acionamento e comando em voo**:
   - Acionamento sequencial **de baixo para cima** (do estágio mais distante do cockpit para o mais próximo), acionado por uma tecla dedicada no cliente (`RocketKeys` / `RocketPilot`, sugestão: **Espaço** ou **B** com confirmação/cooldown para evitar disparo acidental, configurável nos keybinds) enviada via nova flag em `RocketControlPayload` (`FLAG_STAGE`).
   - Ao acionar o estágio atual:
     - O desacoplador correspondente se solta (fica com o estágio descartado ou é consumido na separação).
     - Os motores e tanques que pertenciam ao estágio descartado deixam de fazer parte do foguete ativo.
     - Os motores do novo estágio ativo (agora na base do foguete restante) passam a responder ao acelerador imediatamente.
   - **Nota sobre foguetes sem desacoplador**: funcionam exatamente como hoje (1 estágio só), sem nenhuma mudança de fluxo para o jogador.

### 2.2. Como massa e Δv por estágio entram no painel
- **Modelo de cálculo (`StagePlan` / `StageStats`)**:
  - Para cada estágio `i` (de `0` = primeiro a queimar/descartar até `N-1` = estágio do cockpit):
    - `dryMassT(i)`: massa seca dos blocos do estágio `i`.
    - `fuelMassT(i)`: massa do combustível nos tanques do estágio `i`.
    - **Massa inicial na queima do estágio `i`**: soma das massas (seca + combustível) dos estágios `i .. N-1`.
    - **Massa final na queima do estágio `i`**: massa inicial menos `fuelMassT(i)` (antes de descartar o estágio `i`).
    - `deltaV(i)` = `ve(i) * ln(m_inicial(i) / m_final(i))`, onde `ve(i)` usa apenas os motores ativos no estágio `i`.
    - `TWR(i)` = `empuxo(i) / (m_inicial(i) * g_superficie)`.
  - **Δv total do foguete**: `Σ deltaV(i)` para `i = 0 .. N-1`.
- **Painel de projeto (`RocketDesign` / `DesignReport`)**:
  - `DesignReport` passa a incluir a lista de estágios (`StageReport`: índice, massa seca, massa cheia, empuxo, TWR, Δv do estágio) além dos totais já existentes.
  - O HUD na plataforma mostra o resumo por estágio (ex.: `E1: 112 b/t (TWR 1,8) | E2: 218 b/t (TWR 1,4) | Total: 330 b/t`) e alimenta `MissionBudget` com o Δv total somado dos estágios.
- **HUD de voo (`RocketPanel` / `RocketTelemetryBuilder`)**:
  - Mostra o estágio atual (ex.: `Estágio 1/2`), o combustível e Δv do estágio atual e o Δv total restante dos estágios seguintes.

---

## 3. O que acontece com o estágio solto (3 situações)

Quando `RocketFlightController` executa a separação em voo, o sub-retrato descartado recebe um pequeno impulso relativo de separação para trás (ao longo do eixo do foguete) e vira uma entidade separada (`SpentStageEntity` ou `RocketEntity` não-pilotável em modo passivo, sem cockpit). O comportamento depende de onde a separação ocorreu:

1. **Na atmosfera (dimensão do planeta, em voo ou descendo)**:
   - A entidade do estágio solto continua sendo integrada pela física simplificada (gravidade do corpo + arrasto atmosférico `AtmosphereModel.density`), sem empuxo.
   - Se tiver **paraquedas** (`rocket_parachute`) ou regra de recuperação futura, pode desacelerar; sem paraquedas, cai até tocar o terreno.
   - Ao tocar o chão (`GroundContact`): se a velocidade for de batida, **vira itens/destroços** no ponto de impacto (mesma regra de `RocketCrash`, sem explosão de terreno); se cair fora da área carregada ou longe demais do jogador/foguete ativo, é descartada com segurança após sair do alcance de simulação.
2. **Em órbita / no espaço (`spacehorizons:space`)**:
   - A entidade do estágio solto recebe o estado inercial (`FlightState` em **I**) no momento da separação mais o pequeno Δv de afastamento do desacoplador.
   - Ela **fica no espaço** seguindo sua própria trajetória kepleriana/inercial (sem consumo de chunks, pois o espaço é vazio).
   - Para evitar acúmulo infinito de entidades em saves longos, aplicamos uma regra simples de limpeza: se ficar sem piloto e se afastar além de um raio máximo do foguete ativo (ou após um TTL longo configurável quando fora de vista), pode ser removida silenciosamente; enquanto próxima, permanece visível como detrito orbital.
3. **No chão (`LANDED`, antes da decolagem ou após o pouso)**:
   - Se o jogador acionar a separação com o foguete **pousado** (`FlightMode.LANDED`):
     - **Recusar** a separação em `LANDED` (com aviso no HUD: *"Separação disponível apenas em voo"*), pois no chão o jogador pode simplesmente desmontar o foguete (`G`) ou editar os blocos diretamente na plataforma. Isso evita casos de borda com colisão de blocos e `RocketDismount` parcial no solo.

---

## 4. Fases pequenas e verificáveis

| Fase | Escopo | Critério de verificação |
|---|---|---|
| **E0** | **Contrato, tipos e cálculo de Δv por estágio (física pura)** | Criar `StageStats` / `StagePlan` em `space.flight` (ou `rocket`) com o cálculo de massa inicial/final, TWR e Δv por estágio. **Verificação**: testes JUnit cobrindo 1 estágio (igual ao atual), 2 estágios e 3 estágios, conferindo que a soma de Δv bate com Tsiolkovsky encadeado. |
| **E1** | **Bloco `rocket_decoupler`, grafo de estágios na montagem e painel de projeto** | Registrar `rocket_decoupler`, atualizar `RocketAssembly` para particionar o grafo em estágios e validar casos inválidos, e atualizar `RocketDesign` / `DesignReport` para exibir Δv e TWR por estágio. **Verificação**: JUnit de particionamento de grafo + painel de projeto mostrando estágios corretamente. **Resultado (23/11/2026): 🧪 código pronto.** `StageGraph` (rocket.stage) parte os blocos da busca; `RocketAssembly.Result.stages()` guarda o estágio de cada bloco e `RocketPortrait.stageOf(x,y,z)` refaz a mesma partição sobre o retrato (E2 corta por ela, sem NBT novo). `./gradlew test` verde (StageAssemblyTest: 1, 2 e 3 estágios, placa de desacopladores, recusas, Δv e rede); autoteste `tier2` verde. Painel em jogo com foguete de 2 estágios ainda não visto (fica para o E4). |
| **E2** | **Separação em voo no foguete ativo** | Adicionar tecla/flag `FLAG_STAGE` (`RocketKeys`, `RocketControlPayload`), implementar o corte do `RocketPortrait` e recálculo de `RocketStats` e `FlightState` (combustível restante apenas do estágio ativo) em `RocketFlightController`, bloqueando em `LANDED`. **Verificação**: autoteste de voo suborbital/orbital com 2 estágios trocando de estágio em voo sem perda de controle ou crash. **Resultado (24/11/2026): 🧪 código pronto (revisão E2b).** Tecla `B` (`RocketKeys.STAGE`) e `FLAG_STAGE` em `RocketControlPayload`; recusa em `LANDED` com aviso no HUD; `StageSeparation` + `RocketEntity.separateStage()` cortam o estágio inferior via `changePortrait` (mantendo o pivô/cockpit sem saltar e sincronizando ao cliente via `PortraitDeltaPayload`, persistido no NBT), recalculam `RocketStats` e limitam o combustível ao estágio ativo; `RocketPortrait.stats()` usa apenas os motores (`engines`, empuxo, Isp e consumo) do estágio ativo (índice 0 restante) quando há mais de 1 estágio (1 estágio mantém o comportamento anterior); modelo de reservatório único com corte (`setFuel`) comprovado em JUnit (`StageSeparationTest`) equivalente a `StagePlan` dentro de 0,5 b/t para 2 e 3 estágios (combustível excedente do estágio inferior vai embora no corte); HUD (`RocketPanel`) mostra `Estágio 1/N`; `Autopilot`/`FlightMachine` lê `rocket.stats()` a cada tick (separação manual). JUnit `StageSeparationTest` verde. |
| **E3** | **Entidade do estágio solto nas três situações** | Criar a entidade do estágio descartado com impulso de separação, física na atmosfera (queda e `RocketCrash` no impacto) e deriva no espaço (`spacehorizons:space`), com limpeza por distância/TTL. **Verificação**: autoteste verificando separação na atmosfera (estágio cai e vira itens) e em órbita (estágio se afasta no espaço). **Resultado (24/11/2026): 🧪 código pronto (revisão E3b).** `SpentStageEntity` (`ModEntities.SPENT_STAGE`) com `SpentStageRenderer` no cliente (`RocketRenderer.MESHES`, mesma atitude e pivô), NBT (`Portrait`, `Attitude`, `AgeTicks`, `OwnerRocket`, `VirtualX/Y/Z`, `VirtualVx/Vy/Vz`) e `IEntityWithComplexSpawn`. Na separação (`RocketFlightController`), `StageSeparation.extractBottomStagePortrait` extrai o estágio 0 (com o desacoplador), `StageSeparation.separationSpawnPosition` desloca o nascimento para trás pela atitude (`DEFAULT_SPAWN_OFFSET = 0.5`) sem sobrepor o casco restante, e `StageSeparation.worldVelocityFromState` converte a velocidade do `FlightState` para o referencial da dimensão (ou inercial `I` no espaço) somando `separationImpulse`. Na atmosfera: gravidade e arrasto do corpo, `RocketCrash.crashPortrait` no impacto (sem explodir terreno) e descarte seguro fora da área carregada. No espaço (`spacehorizons:space`): o detrito fica estacionado no mesmo ponto de `SpaceParking` do foguete ativo (no mesmo chunk já carregado) e integra `virtualPos`/`virtualVel` em `I`, mantendo a distância contra `virtualSpacePosition` do foguete ativo para limpeza (`MAX_SPACE_DISTANCE` / `MAX_SPACE_AGE_TICKS`). JUnit `SpentStageTest`, `RocketControlPayloadTest` e `RocketFlightControlTest` verdes. |
| **E4** | **Autoteste completo em jogo (`stages`)** | Novo trecho `stages` (`StagesDevtest` + registro em `AutoTest`), rodando em `run-test/` com `./gradlew runClientTestStages -PshPreset=cube`. **Montagem**: foguete de 2 estágios na `launch_pad` com `rocket_decoupler` entre o estágio inferior (tanque + motor) e o superior (`rocket_cockpit` + tanque + motor + paraquedas). **Voos**: (1) decolagem na Terra, separação em voo atmosférico (~500 de altitude), verificação de que o estágio superior segue subindo e o inferior cai e vira itens no impacto (`RocketCrash`); (2) voo até `spacehorizons:space`, separação em órbita e verificação de deriva do estágio solto. **Verificação com números**: Δv por estágio no `DesignReport` igual ao esperado (±0,5 b/t), massa seca reduzida após o corte, distância entre foguete ativo e estágio solto > 5 blocos após 40 ticks no espaço, 0 crashes/NPEs no servidor. **Resultado (24/11/2026): ✅ verificado em jogo.** `StagesDevtest` + `runClientTestStages -PshPreset=cube`: **14/0** em 1 min 39 s (`DesignReport` 2 estágios, Δv 56,239 e 135,502 b/t; 1 motor antes do corte; separação na Terra a ~500 de altitude, massa seca `2,60 -> 1,70 t`, estágio inferior nasceu abaixo sem sobreposição `563,66 < 576,50`, caiu e virou 4 pilhas de itens em `(0, 64, 0)`; separação no espaço com deriva > 5 blocos após 40 ticks). Defeito real corrigido na E3: `SpentStageEntity.tickAtmosphere` usava `level.isLoaded(blockPosition())`, que retorna `false` acima de `y=320` e descartava o estágio solto no tick 1; trocado para `level.hasChunk(...)`. |

---

## 5. Riscos

1. **Sincronização cliente/servidor do retrato cortado**: ao cortar o `RocketPortrait` em voo, o cliente precisa receber o novo retrato (`RocketPortraitPartPayload` / dados sincronizados da `RocketEntity`) sem piscar o modelo nem dessincronizar a caixa de colisão e a posição do piloto sentado.
2. **Piloto automático e `MissionPilot` com vários estágios**: `FlightMachine` e `Autopilot` hoje assumem um único conjunto de motores e propelentes; sem suporte explícito a troca de estágio, o piloto automático pode parar de queimar ao esgotar o estágio 0 ou calcular mal a aceleração restante.
3. **Salvar e reabrir o mundo com foguete de vários estágios em voo**: `RocketFlight` e a `RocketEntity` precisam persistir em NBT o retrato já cortado, o índice do estágio atual e os estágios restantes, para que ao recarregar o save o foguete não volte com blocos fantasmas ou massa errada.
4. **Acúmulo de entidades soltas**: estágios descartados que fiquem em órbita ou caiam em chunks descarregados podem se acumular em saves longos se a limpeza por distância máxima ou TTL falhar.
5. **Troca de dimensão com estágio solto por perto**: ao cruzar `ZoneSwitch` (planeta ↔ `spacehorizons:space`), o estágio solto não deve travar a transição do foguete ativo nem ser duplicado/perdido na borda da dimensão.
6. **Naves (estaleiro ignora estágios?)**: `ShipConvert` / estaleiro não usa estágios de foguete; é preciso garantir que `rocket_decoupler` seja ignorado ou recusado na montagem de naves para não quebrar a conversão entidade ↔ blocos.
7. **Painel de missão e Δv (`MissionBudget`)**: `RocketDesign` e `MissionBudget` precisam somar corretamente o Δv por estágio (e não o Δv de um único estágio com toda a massa seca), senão o painel indicará falta ou excesso de Δv para a Lua e Marte.

---

## 6. Decisões para o usuário

- **S1 — Tecla de separação de estágio**
  - *Opções*: tecla dedicada configurável em `RocketKeys` (ex.: `B`) vs. usar `Espaço`.
  - *Recomendação*: **tecla dedicada (ex.: `B`, configurável nos controles)**. *Por quê*: `Espaço` já é usado para pulo/ações padrão do Minecraft e pode causar separação acidental durante o voo ou ao sair do assento.

- **S2 — Separação no chão (`LANDED`)**
  - *Opções*: recusar a separação quando pousado vs. permitir desmontar apenas o estágio inferior.
  - *Recomendação*: **recusar em `LANDED` com aviso no HUD**. *Por quê*: no chão o jogador pode usar `G` (`RocketDismount`) e editar os blocos diretamente na plataforma, evitando bugs de colisão e desmontagem parcial no solo.

- **S3 — Destino do estágio solto na atmosfera**
  - *Opções*: virar itens/destroços no impacto (`RocketCrash`) vs. virar blocos no terreno vs. sumir no ar.
  - *Recomendação*: **virar itens/destroços no ponto de impacto** (com descarte silencioso se sair do alcance carregado). *Por quê*: reaproveita a regra existente de `RocketCrash`, dá feedback visual realista sem poluir o terreno com blocos soltos.

- **S4 — Destino do estágio solto no espaço (`spacehorizons:space`)**
  - *Opções*: permanecer como detrito orbital com limpeza por distância/TTL vs. sumir imediatamente após a separação.
  - *Recomendação*: **permanecer como detrito orbital enquanto próximo, com remoção silenciosa por distância/TTL**. *Por quê*: mantém a imersão de ver o estágio se afastando em órbita sem comprometer a performance do save a longo prazo.

- **S5 — O que acontece com o bloco desacoplador (`rocket_decoupler`) na separação**
  - *Opções*: fica preso no estágio descartado (de baixo) vs. some/é consumido na separação.
  - *Recomendação*: **fica com o estágio de baixo (descartado)**. *Por quê*: mantém o visual limpo na base do motor do estágio superior e evita ter que remover um bloco extra do retrato ativo.

- **S6 — Estágios laterais (boosters) na primeira versão**
  - *Opções*: suportar apenas empilhamento linear (de baixo para cima) na v1 vs. já suportar boosters radiais.
  - *Recomendação*: **apenas empilhamento linear na v1**. *Por quê*: simplifica drasticamente a validação de grafo na `RocketAssembly`, o cálculo de `StagePlan` e a física de separação; boosters laterais podem entrar em uma etapa futura.

- **S7 — Acionamento automático ao esgotar o combustível do estágio**
  - *Opções*: separação estritamente manual pela tecla vs. separação automática ao zerar o tanque do estágio.
  - *Recomendação*: **manual na v1**. *Por quê*: evita que o jogo descarte um estágio automaticamente no meio de uma manobra delicada ou quando o jogador ainda quer aproveitar a inércia antes de soltar o estágio.

---

## 7. Pedido de textura (arte provisória do `rocket_decoupler`)

O bloco usa hoje `block/rocket_hull` (lados) e `block/rocket_fuel_tank_frame_end` (topo e base) em `cube_column`, sem PNG novo. Pedido para a skill `minecraft-entity` (com escolha do usuário): textura própria do desacoplador, 16x16, faixa de junta com parafusos explosivos/anel de separação em aço escuro com listra de aviso amarela, topo e base lisos de aço, no estilo do casco.

Estado: E1 implementada em 23/11/2026 (decisões S1 a S7 aceitas pelo usuário); faltam E2 a E4
