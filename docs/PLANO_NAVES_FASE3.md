# Plano da fase 3 das naves (Tier 3)

Só documento. As fases 0 a 2g estão feitas (`docs/PLANO_NAVES.md`, `STATUS.md`). Esta fase acrescenta o que a linha da fase 3 já promete: dobra, escudos, hangar, luz do sol nas janelas (D8), ar selado e voo assistido no estilo No Man's Sky.

Conflito de fontes, resolvido aqui para o plano poder ser escrito: o cabeçalho de `docs/PLANO_NAVES.md` e a etapa 6 de `docs/PLANO_TIERS.md` mandam a dobra interestelar (sistemas procedurais, dimensão criada em tempo de jogo) para o **Tier 4**. A tabela do Tier 3 no `STATUS.md` e a linha da fase 3 em `PLANO_NAVES.md` seção 8 incluem "dobra" nesta fase. Este plano trata a dobra da fase 3 como **salto entre corpos já existentes do sistema solar**, com o bloco e a carga na nave. Sistemas procedurais e dimensão nova continuam no Tier 4, atrás do spike já descrito em `PLANO_TIERS.md` seção 5.

O que já existe e esta fase não refaz: estaleiro `shipyard`, `ShipRegistry` / `ShipYard` / `ShipYardAllocator`, voo virtual `ShipFlight` + `ShipFlightTicker` em cima de `FlightIntegrator`, `SoiTracker`, `Zones` e `AttitudeControl`, censo `ShipCensus` / `ShipSpecs`, blocos `ship_bridge`, `ship_impulse_engine`, `ship_window`, `ship_seat`, `ship_airlock`, subida e descida (`ShipAscent`, `ShipDescent`, `ShipAssembler`, `ShipConversions`), EVA (`ship/eva`), convés (`ship/deck`), âncora (`ShipAnchors`), outras naves no céu (fase 2d). O interior do estaleiro é respirável inteiro e com luz de céu 0 (resultado do S2, decisão D8).

Esforço relativo: P pequeno, M médio, G grande, GG muito grande.

## 3a. Voo assistido (aponta e vai)

**O jogador faz e vê.** Sentado na ponte, escolhe um corpo do sistema solar (ou um ponto da órbita atual) no painel. A nave gira a proa sozinha, queima, corta e corrige. O céu e o painel mostram o alvo, o tempo restante e o combustível. O manche manual (`ShipControlState`, `RocketControlPayload`) continua valendo se o piloto desliga o assistido.

**Como encaixa.** A física não muda: cada tick continua em `ShipFlight.step` / `FlightIntegrator`. O assistido é um piloto automático que escreve o mesmo `ShipFlight.Command` (arfagem, guinada, rolagem, acelerador) que o jogador já manda. A direção da queima reaproveita `HorizontalBurn` e o padrão do `MissionPilot` (já usados na desorbitação da fase 2b). O alvo é um corpo de `SolarSystem` / `PlanetDefinition`. O estado novo cabe em `ShipFlight.State` (modo e alvo), gravado com `ShipFlightData` no `ShipRecord`. O painel é o adaptador já previsto em `client/ship` (`RocketPanel`).

**Riscos e spike.** O risco é prometer um destino que a massa e o Δv da nave (`ShipSpecs.statsFor`) não alcançam, ou uma lei que deixa a altitude cair (o mesmo problema das tentativas de circularização de 28/10/2026). **Spike S7**, antes de ligar no servidor: num teste puro (sem Minecraft), a nave de voo de teste (`ShipBuilder`, órbita a 30.000, Δv 12,2 b/t) parte da Terra, o assistido aponta para a Lua e a trajetória entra na esfera da Lua com periastro acima do chão e combustível restante maior que zero. Critério de aprovação: 0 falhas em 3 relógios de partida (janela aberta, Lua no caminho, combustível no limite); se o Δv não chega, o painel recusa antes de queimar, e o teste prova a recusa. Sem S7, não há etapa 3a no jogo.

**Resultado (F5, 30/11/2026):** passou (`docs/SPIKE_S7_ASSISTIDO.md`). Caminho escolhido: piloto puro em direção prógrada (`orbit.v().unit()`, sem `HorizontalBurn` na TLI) com recusa antes da queima quando falta Δv; a nave padrão de 8 tanques (`12,688 b/t`) é recusada (faltam `9,970 b/t` para `22,658 b/t`) e 32 tanques (`128.000 mB`, `40,342 b/t`) completam os 3 relógios.

**Autoteste.** `shipassist` (`-PshOnly=shipassist`): piloto de teste no servidor, no estilo `shipflight`. Verifica modo ligado, proa dentro de 5° do alvo antes da queima, entrada na esfera, combustível não negativo, e que desligar o modo devolve o comando ao `ShipControlState` (acelerador parado se ninguém segura o manche).

**Dependências.** Nenhuma das outras etapas. Escudos, hangar e dobra usam o mesmo estado de voo depois.

**Esforço.** G.

## 3b. Ar selado

**O jogador faz e vê.** Coloca um bloco de suporte de vida, fecha o casco (eclusa fechada conta como parede) e respira sem traje. Abre um buraco ou a eclusa para o vácuo e o ar acaba: o medidor cai, o jogador passa a gastar o tanque do traje como no vácuo. Do lado de fora da nave, no estaleiro, também é vácuo (hoje o estaleiro inteiro é respirável).

**Como encaixa.** O oxigênio do mod já consulta `PressurizedRooms.breathableAt` (`moonbase/room/PressurizedRooms`): gerador registra células e pressão, e some ao descarregar. O plano original (seção 6 de `PLANO_NAVES.md`) pede flood fill a partir de `ship_life_support`, com vazamento por buraco. A varredura da base lunar é o modelo; a nave limita o flood à caixa do `ShipYard` daquela nave. `ShipCensus` ganha a contagem do bloco novo (hoje os tipos são ponte, motor, tanque, janela, assento, eclusa, estrutura). `OxygenSetup` hoje só trata planeta e a dimensão `space` como vácuo (S2): a mudança é o estaleiro passar a ser vácuo fora das salas registradas. A eclusa (`ShipAirlockBlock`, EVA em `ship/eva`) é a comporta: fechada entra no volume, aberta liga o volume ao vácuo.

**Riscos e spike.** Flood fill numa caixa de até 128×128×256 pode estourar o tick, e marcar o estaleiro como vácuo deixa jogadores sem sala sem ar no mesmo dia em que o bloco entrar. **Spike S8**: numa nave de teste oca, com um furo de um bloco, a sala não fica respirável; tapado o furo, fica; o tempo da varredura cabe num orçamento de lote igual ao do `ShipCensusScanner`. Critério: sala furada com pressão abaixo do mínimo respirável, sala fechada acima, varredura da nave de 64³ abaixo de 50 ms no tick de teste. Sem isso, a etapa fica no bloco e no teste puro, sem mudar `OxygenSetup`.

**Resultado (F5, 30/11/2026):** passou (`docs/SPIKE_S8_AR.md`). Caminho escolhido: BFS direto sobre `ShipAirSpace` limitado à caixa do `ShipYard` (64³ em < 50 ms num tick, registrando em `PressurizedRooms` sem alterar `moonbase/room/`), com opção de fatiar por orçamento se houver caixas maiores (128×128×256).

**Autoteste.** `shipair`: entrar na cabine fechada sem traje e não perder ar; quebrar uma janela e o ponto dos olhos deixar de ser `breathableAt`; repor o bloco e voltar a ser. Fora do casco, no piso do estaleiro, não é respirável.

**Dependências.** Nenhuma. A eclusa da EVA (2c) precisa continuar abrindo para fora; o volume só observa o estado do bloco.

**Esforço.** M.

## 3c. Luz do sol nas janelas (D8)

**O jogador faz e vê.** Com o sol na frente de uma `ship_window`, o chão atrás dela clareia. Gira a nave (ou o relógio leva o sol para o outro lado) e essa faixa escurece; a janela oposta clareia. Lâmpada de bloco continua independente. Sem janela voltada para o sol, o interior volta ao escuro do S2.

**Como encaixa.** `PLANO_NAVES.md` seção 4.4: `SunlightMask` por face externa, ângulo entre a normal da face e a direção do sol (`SkyObserver` / `SunModel.directionInSpace`, atitude `ShipFlight` que o céu já usa em `SkyAttitude`). A dimensão continua com `has_skylight false` (D1/D8): não se liga o céu vanilla do estaleiro. A máscara escreve luz de céu só nas seções que têm janela, no servidor, e o cliente lê essa luz. `ShipWindowBlock` já é `TransparentBlock`; o censo já conta janelas. A nave de teste em `ShipBuilder` (faixa de janelas, janela no teto) serve de cenário.

**Riscos e spike.** Luz de seção no Minecraft propaga e pode vazar para a célula vizinha do estaleiro ou custar relight da caixa inteira. **Spike S9**: uma janela, sol a 0° da normal, luz de céu maior que zero no bloco interno adjacente e zero a 16 blocos para dentro sem outras janelas; sol a 90° ou mais, luz zero; a célula ao lado (outra nave ou vazio do alocador) permanece em 0. Critério de aprovação: essas três leituras no servidor e no cliente, sem relight fora da caixa da nave. Se o mixin de luz não isolar a caixa, plano B: luz de bloco falsa nas posições internas da janela (não é `sky_light`, mas o jogador vê o ciclo). O spike diz qual caminho passou.

**Resultado (F5, 30/11/2026):** passou pelo **plano B** (`docs/SPIKE_S9_LUZ.md`, `sunwindow` 12/0). Caminho A (`sky_light`) falhou porque `spacehorizons:shipyard` tem `hasSkyLight = false`; caminho B (`minecraft:light` na posição interna adjacente à `ship_window`, sem mixin novo) atendeu às leituras no servidor e no cliente.

**Autoteste.** `shipsun`: cria a nave de voo, fixa atitude com o sol na proa, lê luz atrás da janela da proa e nas laterais; gira 180° e os valores trocam. Print pela janela com o chão claro.

**Dependências.** Nenhuma de jogo. Usa a atitude que 3a também usa; pode entrar em paralelo.

**Esforço.** M.

## 3d. Escudos

**O jogador faz e vê.** Coloca blocos de escudo no casco. No painel, uma barra enche devagar e cai quando algo atinge a nave (entrada quente, impacto, ou um tiro futuro). Com a barra acima de zero, o calor e o dano de impacto vão para a barra antes do casco. Em zero, o comportamento de hoje volta (calor em `FlightState`, batida da fase 2b e destroços D7).

**Como encaixa.** Bloco novo contado em `ShipCensus` / `ShipSpecs` (massa, e um número de capacidade de escudo por bloco, no mesmo estilo do empuxo por motor). O estado da barra vive ao lado de `ShipFlight.State` e desce no mesmo pacote de estado (`ShipStateSyncPayload` / dados de `ShipFlightData`). Quem aplica calor hoje é o `FlightIntegrator` (`FlightState.heat`); o escudo é uma camada antes de gravar esse calor e antes de `ShipDescent` decidir a batida. Não há arma no mod: o "acerto" do autoteste é uma chamada direta que subtrai carga.

**Riscos e spike.** Escudo que absorve calor sem limite muda o pouso já verde (fase 2b). Sem spike separado: a regra é explícita no teste puro. Capacidade zerada reproduz o calor e a batida atuais byte a byte num cenário da descida. Se isso falhar, a etapa para.

**Autoteste.** `shipshield` (unitário mais um cenário curto): carga sobe com o bloco presente e motor de impulso desligado; um impacto de teste zera a carga antes de aumentar `heat`; sem bloco, o mesmo impacto aumenta `heat` como hoje.

**Dependências.** Depois de 3a só se o painel do assistido for o mesmo widget; o escudo em si só precisa do voo atual. Atracar (3e) exige escudo baixo ou desligado, então 3d antes de 3e evita refazer a porta.

**Esforço.** M.

## 3e. Hangar (atracar o foguete)

**O jogador faz e vê.** Encosta um foguete (`RocketEntity` estacionado no espaço, fase 2d) na porta de hangar, a uma distância curta e quase parado (a âncora já exige nave parada: `ShipAnchors`). A porta abre, o foguete some do céu e os blocos dele aparecem numa vaga dentro da caixa da nave. O jogador anda do hangar até a ponte. Soltar devolve o `RocketEntity` com inventário, tanques e o mesmo retrato.

**Como encaixa.** A porta é bloco novo (`ship_hangar_door`), contado no censo. O foguete já vira retrato e volta a blocos por `ShipConversions` / `RocketPortrait` (S3: retrato denso cabe no pacote até o limite medido; o retrato do foguete aceita 64 de lado). A vaga é um retângulo livre dentro da caixa do `ShipYard`, não uma segunda célula do `ShipYardAllocator` (o risco 9 de `PLANO_NAVES.md` fala em unir regiões para duas naves; para o foguete basta uma sub-região da mesma caixa). A posição no céu some porque o foguete deixa `SpaceParking`. Tripulação do foguete entra no estaleiro como em `ShipTransit`.

**Riscos e spike.** O retrato de 64 de lado e o orçamento de conversão (S3) limitam o que cabe no hangar. Duas naves andáveis atracadas (unir células) ficam fora: só foguete. **Spike S10**: um foguete de teste menor que a vaga converte para blocos na vaga, NBT e combustível iguais aos do S3, e o caminho inverso devolve uma `RocketEntity` com a mesma soma de controle do retrato. Critério: inventários idênticos, tempo de conversão dentro do lote já aceito no S3, e a caixa da nave não cresce além do limite D2. Se a vaga não couber na caixa atual sem aumentar D2, parar e deixar a decisão para o usuário.

**Autoteste.** `shiphangar`: foguete a poucas dezenas de blocos virtuais da nave, porta presente, atracar, jogador caminha da vaga até a ponte, soltar, foguete visível de novo no céu (fase 2d) com os baús iguais.

**Dependências.** Conversão e céu de outras naves já prontos (2a, 2d). Escudo (3d) deve estar desligado para a porta aceitar. Não depende de 3a, 3b ou 3c.

**Esforço.** G.

## 3f. Dobra (salto no sistema solar)

**O jogador faz e vê.** Com um `ship_warp_engine` e carga cheia, escolhe outro planeta já do sistema e segura a dobra. A nave fica alguns segundos no "túnel" (céu substituído, interior normal) e reaparece na esfera do destino, em órbita segura, com a carga gasta. Sem carga, ou com destino fora do sistema, o painel recusa. Não há mapa de galáxia nem planeta novo.

**Como encaixa.** Bloco novo no censo, no lugar do "motor de dobra" que `PLANO_NAVES.md` seção 6 deixa para a fase 3 (não entra em `RocketStats.thrust`: não é empuxo do `FlightIntegrator`). A carga é um número no `ShipFlight.State`, separado do combustível químico (`fuelMb`). O salto escreve um `FlightState` novo: posição na borda da esfera do destino (`SoiTracker` / `Zones`), velocidade de órbita circular baixa, atitude mantida. O assistido (3a) continua sendo o modo de viajar sem salto. O Tier 4, depois, reutiliza o mesmo bloco para o salto entre sistemas, quando o spike de dimensão em tempo real passar; esta etapa não cria dimensão.

**Riscos e spike.** Teleporte de `FlightState` pode nascer dentro de um planeta ou em cima de outra nave. **Spike S11** (puro): a partir da órbita da Terra, o salto para Marte (e para a Lua) produz periastro acima da atmosfera e distância maior que zero de qualquer outra nave de teste. Critério: 20 sementes de relógio, zero interseções, carga zerada depois do salto, `SoiTracker` no corpo de destino. Sem S11 aprovado, o bloco existe e o painel mostra "indisponível".

**Autoteste.** `shipwarp`: carga cheia, salto Terra para a esfera da Lua, céu do piloto mostra a Lua grande, combustível químico inalterado, carga gasta; segundo salto recusado com carga vazia.

**Dependências.** 3a pronta (o jogador já chega aos planetas sem dobra; a dobra é atalho). Não espera o Tier 4.

**Esforço.** M (com o recorte acima). GG se alguém puxar sistemas procedurais para cá: isso é a etapa 6 de `PLANO_TIERS.md`, fora desta fase.

## Ordem proposta

| Etapa | Entrega | Esforço | Por quê nesta ordem |
|---|---|---|---|
| 3a | Voo assistido | G | É o modo de pilotar do Tier 3 (`PLANO_TIERS.md`). Não pede bloco novo. |
| 3b | Ar selado | M | Troca a regra do estaleiro (hoje respirável por inteiro). Isolada do voo. |
| 3c | Luz do sol (D8) | M | Isolada; o S2 deixou o interior escuro de propósito. |
| 3d | Escudos | M | Camada em cima do calor e da batida atuais. |
| 3e | Hangar do foguete | G | Depende da conversão pronta e do escudo desligado na porta. |
| 3f | Dobra no sistema solar | M | Atalho depois do assistido. Interestelar fica no Tier 4. |

3b e 3c podem ser feitas em paralelo com 3a. 3d antes de 3e. 3f depois de 3a.

## Decisões (tomadas pelo usuário em 30/11/2026)

1. **Dobra desta fase — decidida:** salto só entre corpos que o jogo já tem; sistemas procedurais ficam no Tier 4.
2. **Estaleiro vira vácuo (3b) — decidida:** sim, o estaleiro vira vácuo e só a bolha fechada com suporte de vida é respirável.
3. **Plano B da luz (3c) — decidida:** aceito o plano B (luz de bloco nas janelas) se o spike S9 não isolar `sky_light` na caixa.
4. **O que o hangar aceita — decidida:** só foguetes (`RocketEntity`), dentro do limite de 64 de lado do retrato.
5. **Assistido e o manche — decidida:** mexer no manche ou no acelerador desliga o voo assistido sozinho.
6. **Escudo e calor de reentrada — decidida:** o escudo gasta carga no lugar do calor e do impacto, e com carga zero o pouso de hoje volta igual.
7. **Início da fase 3 — decidida:** a fase 3 começa pelos spikes S7, S8 e S9.

## Resumo

Ordem: 3a voo assistido, 3b ar selado, 3c luz do sol nas janelas, 3d escudos, 3e hangar do foguete, 3f dobra entre corpos do sistema solar. Spikes S7 (assistido), S8 (volume), S9 (luz), S10 (hangar), S11 (salto) antes de ligar cada um no jogo. Decisões: dobra interestelar fica no Tier 4; estaleiro vira vácuo; luz de bloco se o céu não isolar; hangar só para foguete; manche cancela o assistido; escudo não muda o pouso quando a carga acaba.
