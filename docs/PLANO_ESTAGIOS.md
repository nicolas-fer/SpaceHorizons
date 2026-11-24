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
| **E1** | **Bloco `rocket_decoupler`, grafo de estágios na montagem e painel de projeto** | Registrar `rocket_decoupler`, atualizar `RocketAssembly` para particionar o grafo em estágios e validar casos inválidos, e atualizar `RocketDesign` / `DesignReport` para exibir Δv e TWR por estágio. **Verificação**: JUnit de particionamento de grafo + painel de projeto mostrando estágios corretamente. |
| **E2** | **Separação em voo no foguete ativo** | Adicionar tecla/flag `FLAG_STAGE` (`RocketKeys`, `RocketControlPayload`), implementar o corte do `RocketPortrait` e recálculo de `RocketStats` e `FlightState` (combustível restante apenas do estágio ativo) em `RocketFlightController`, bloqueando em `LANDED`. **Verificação**: autoteste de voo suborbital/orbital com 2 estágios trocando de estágio em voo sem perda de controle ou crash. |
| **E3** | **Entidade do estágio solto nas três situações** | Criar a entidade do estágio descartado com impulso de separação, física na atmosfera (queda e `RocketCrash` no impacto) e deriva no espaço (`spacehorizons:space`), com limpeza por distância/TTL. **Verificação**: autoteste verificando separação na atmosfera (estágio cai e vira itens) e em órbita (estágio se afasta no espaço). |
