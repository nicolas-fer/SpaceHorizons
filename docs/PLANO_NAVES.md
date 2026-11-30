# Plano das naves do SpaceHorizons (v1)

> **Progressão por tiers** (20/10/2026): as naves andáveis deste plano são o **Tier 3** de `docs/PLANO_TIERS.md`, com voo
> assistido no estilo das naves do No Man's Sky; a fase 3 daqui (dobra) vira o **Tier 4**, com sistemas estelares procedurais
> e um spike de dimensão criada em tempo real antes de comprometer.

Base: `docs/PLANO_SOBREVIVENCIA.md`, `docs/DESIGN_FOGUETE.md` e `docs/pesquisa/foguete-4-dimensao-espaco.md`. Este plano estende o foguete de blocos para **naves grandes, andáveis por dentro**, que operam no espaço. O céu virtual (4.1, 4.2) e o estacionamento do foguete no espaço (seção 4.3) já existem para o `RocketEntity`; o resto não foi implementado. Os números de escala (Terra R ≈ 104.303, Lua R ≈ 26.076 a 600.000 de distância) vêm da escala 10× em andamento.

## 1. Decisões fixas e visão geral

- Naves estilo Star Trek / Star Wars, **sempre construídas livremente com blocos**, com blocos especiais: núcleo/ponte (`ship_bridge`), motor de impulso (`ship_impulse_engine`), janela (`ship_window`), futuros motor de dobra, escudo, porta de hangar.
- O jogador **anda dentro** da nave.
- **Caminho C**: no espaço a nave é feita de **blocos reais parados** numa área própria (estaleiro) e o que se move é a posição/atitude **virtuais** dela na física orbital. O céu é desenhado a partir desse estado virtual.
- Fases: (1) espaço com interior andável e janelas; (2) decolagem e pouso em planetas; (3) dobra, escudos, hangar para atracar o foguete.

### Por que o caminho C (comparação rápida)

| Opção | Interior andável | Colisão do jogador | Custo | Problema para nós |
|---|---|---|---|---|
| A. "Contraption" estilo Create (entidade com retrato, hoje o `RocketEntity`) | Só com colisor de entidade próprio | Create reimplementa colisão jogador × contraption por frame, tem fama de falhar a alta velocidade e com muitos blocos | Baixo para render, alto para colisão | Nossas velocidades orbitais (centenas de blocos/s) e nave grande destroem esse modelo; o foguete atual evita o problema porque o piloto vai sentado |
| B. Estilo Valkyrien Skies 2 / Create Aeronautics (Sable): blocos reais num "plot"/shipyard longe do mundo, transformada mundo↔nave, física própria e colisão por motor de física | Sim | Resolvida por um motor de física (VS2 usa motor próprio; Aeronautics/Sable, motor de "sub-levels" nativo) | Muito alto (motor de física inteiro, mixins profundos) | Dependência enorme e frágil entre versões; não existe para 26.x |
| **C. Nosso caminho** | Sim | **Nenhuma colisão especial**: os blocos estão parados e o jogador anda no mundo normal | Médio | Precisa de região de chunks própria e céu virtual (o que já temos pronto em grande parte) |

Pesquisa na web (limitada: wikis/páginas de mods retornaram pouco detalhe de implementação): VS2 e Sable têm blocos reais armazenados em chunks reservados (os "ship chunks"/plot) e aplicam uma transformada ao desenhar e ao colidir; os complementos "Collision damage" e "Entity damage" do ecossistema mostram que colisão nave×entidade, e nave×mundo, é onde mora a complexidade (cálculo próprio por tick após o passo de física). **A diferença do nosso caso**: a nave nunca precisa colidir com terreno enquanto está no espaço, então podemos manter o benefício central do estaleiro (blocos reais, andar normal) **sem** a transformada nem o motor de colisão. A nave só vira "objeto móvel" (entidade, como o foguete) nas atmosferas, onde o piloto e a tripulação ficam presos/sentados, que é exatamente o regime que já funciona. Fontes consultadas: páginas de mods no CurseForge/Modrinth/modpackindex sobre VS2 e Sable (por exemplo "Aerophysics", "Aeronautics entity damage", "Sable cleanup": o último confirma que desmontar uma sub-nave devolve os blocos ao mundo na posição atual, análogo ao nosso "entidade → blocos"). Confiança média; o código-fonte do VS2 não foi lido.

## 2. Modelo de dados

### 2.1 Identidade e registro

- `ShipId` (UUID). `ShipRecord` (persistido em `ShipRegistry extends SavedData` no Overworld, como o resto do estado do mod): `id`, nome, dono, `Phase` (`ASSEMBLY_GROUND`, `ENTITY_FLIGHT`, `SPACE_YARD`, `LANDED_BLOCKS`), região do estaleiro (se houver), `ShipDimensions` (caixa local em blocos), `RocketCensus`-equivalente (`ShipCensus`), estado orbital, atitude, combustível e tripulação.
- **Dois tipos de verdade por fase**: em `ENTITY_FLIGHT` a verdade é o retrato na entidade (`RocketPortrait`, igual hoje); em `SPACE_YARD` a verdade são os blocos no estaleiro; em `LANDED_BLOCKS` os blocos no chão do planeta (o `ShipRecord` guarda só um marcador, âncora e caixa).

### 2.2 Onde ficam os blocos: dimensão do estaleiro

**Achado importante**: a dimensão `spacehorizons:space` é `height 16, min_y 0` (uma seção só; ver `data/.../dimension_type/space.json`). Ela serve para o foguete voar (entidade em Y ≈ 20.000 não precisa de bloco), mas **não comporta uma nave de 30 blocos de altura**.

Proposta: **nova dimensão `spacehorizons:shipyard`** (tipo próprio, `height 1024`, `min_y 0`, void flat, `has_skylight false`, sem clima, `ambient_light` baixa, sem spawns, sem relógio). Coordenadas de mundo do estaleiro são **só um mapa de células**, sem relação com o espaço virtual. A dimensão `space` continua a existir para foguetes, EVA e entidades (aproveita todo `SpaceDimension`, `FrameBridge`, `Zones`).
Alternativa (decisão aberta D1): aumentar `space` para 384+ de altura e alocar o estaleiro nela, perto de Y baixo. Contra: muda um mundo já criado e o mapeamento `Y_BIAS = 20000`; a dimensão separada é mais limpa e permite luz de interior própria.

### 2.3 Alocação de regiões sem colisão

- Grade de **células** de `CELL = 1024 × 1024` blocos em XZ (64×64 chunks), altura 1024. Tamanho máximo da nave: **128 × 128 × 256 blocos** na fase 1 (cabe com folga e dá margem de 448 blocos de vazio entre naves; protege contra vazamento de luz/atualizações e de ticks de blocos vizinhos).
- `ShipYardAllocator`: índice sequencial em espiral (`cellIndex → (cx, cz)`), `Set<cellIndex>` livres reaproveitáveis ao destruir a nave (com *tombstone* de uma sessão para evitar reutilização com NBT residual). Origem da nave = centro da célula; o **cockpit/ponte é a âncora local (0,0,0)**.
- Mapeamento nave↔yard: `yardPos = cellOrigin + (localPos − anchor)`, apenas translação (**sem rotação**): a nave no estaleiro nunca roda; só o céu roda (ver seção 4).
- Sem rotação no estaleiro também elimina o problema de estados de bloco/NBT rotacionados ao entrar no espaço (só o pouso no planeta rotaciona, igual ao foguete: `state.rotate`, yaw a 90°).

### 2.4 Manter carregado

- Enquanto houver jogador ou entidade de tripulação dentro da nave (ou no "raio de interesse"), ticket `ENDER_PEARL`-like próprio (`ShipChunkTickets`) sobre a **caixa da nave**, raio 0; sem ninguém, os tickets caem após 5 min (tick lento) e a nave "congela" (seu estado orbital continua avançando pelo `ShipRegistry`, ver 2.5).
- Uma nave grande tem muitos chunks: 128×128 = 8×8×(256/16) = 64 chunks-coluna; custo aceitável, mas o plano limita o número de naves ativas e mostra isso no spike (S2).
- O estaleiro é `isAlwaysTicking` só para a entidade de jogadores; block entities (máquinas, baús) ticam enquanto os chunks estiverem carregados, igual a qualquer dimensão.

### 2.5 Estado orbital virtual e atitude

- **Reaproveita o estado do foguete**: `FlightState(body, r, v, fuelMb, heat)` de `space.flight.*`, e o **mesmo** `FlightIntegrator.step`, `SoiTracker`, `Zones`, `Orbit`. A nave no espaço é uma entidade *virtual*: não há entidade no mundo, só `ShipRecord.flight`.
- Atitude: quaternion inercial `Quaternionf` (igual ao `RocketFlight`/`AttitudeMath`), controlada por `AttitudeControl` e SAS. Para o céu usa-se o quaternion sincronizado ao cliente (`ShipStateSyncPayload`).
- Avanço do estado: `ShipFlightTicker` (servidor) integra **todo tick** cada nave `SPACE_YARD` ativa; naves sem ninguém dentro usam passo grosso (n ticks de uma vez, Kepler analítico por `Kepler`/`Orbit` quando sem empuxo) para a física continuar sem custo.
- **Referencial**: a nave está sempre no referencial dela; o **mundo virtual (Terra/Lua/sol) se move em torno** dela do ponto de vista do render. Não há dilatação de coordenadas: o `FlightState` mantém precisão `double` relativa ao corpo dominante (R_Terra ≈ 104 k, bem dentro de `double`) e agora é INERCIAL (referencial I, em que a Terra gira e a Lua orbita em círculo kepleriano, ver `space/InertialFrame`); as dimensões, o render e o estaleiro continuam no referencial preso à Terra (E).

## 3. Transições

Linha do tempo de uma nave: **chão (blocos) → montagem (entidade) → subida → entrada no espaço (entidade → blocos no estaleiro) → voo virtual → descida (blocos → entidade) → pouso (entidade → blocos no chão)**.

### 3.1 Montagem no chão (fase 2; na fase 1 já nasce no estaleiro pelo criativo)

- Estender `RocketAssembler`/`RocketAssembly` para o `ShipAssembler`: BFS a partir do bloco `ship_bridge` (em vez de `rocket_cockpit`), teto maior (decisão D2: 8.192 blocos; o foguete tem 1.024), tag `spacehorizons:ship_parts` aceitando qualquer bloco sólido não proibido (`rocket_forbidden` reaproveitada). Mesmos erros tipados (`RocketException`) e validação antes de remover.
- Limite do pacote de spawn (~1 MiB): o `RocketPortrait` denso não escala para 8.192 blocos com block entities. Para naves grandes o retrato vai **esparso** (só blocos não ar, por seção) e as block entities **não** vão no spawn (só no save); cliente renderiza só o necessário (ver 4.3). **Spike S3.** **Resultado do S3: o retrato denso com block entities cabe no pacote até onde foi medido (117 KB para ~8.000 blocos e 74 baús; limite de ~600 baús cheios), mas o retrato do foguete só aceita 64 de lado; ver "Resultado do S3".**
- Sem criativo de entidade grande no solo: na fase 2 uma nave que não passa pelo teto do pacote pode decolar **pelo caminho "estaleiro direto"** (decisão D5: construir direto no estaleiro e "descer" até um planeta só vira nave-entidade na descida, não na subida).

### 3.2 Subida e entrada no espaço (entidade → blocos no estaleiro)

1. A nave sobe como `RocketEntity` (reuso total: `RocketFlightController`, `FlightMachine`, `ChunkGate`, paraquedas etc.; a tripulação vai presa ao casco por `positionRider` via assentos). A "gravidade artificial" é só o piloto sentado; tripulação extra sentada em assentos (`ShipSeat`, uma entidade invisível por assento, igual aos "seats" do Create).
2. Ao cruzar `ShipAscent.shouldLeave` (`ZoneSwitch.leaveHeight` sobre o terreno, 1.500 na Terra, com `Zones.shouldLeave` a 5.000 como teto absoluto): em vez de teleportar a entidade para a dimensão `space`, o servidor executa `ShipYardEnter`:
   - aloca a célula (2.3) e **escreve os blocos do retrato** no `shipyard` com a mesma rotina de reposição do foguete (dois passes: sólidos, presos), sem rotacionar (a atitude inercial vira atitude do céu, ver 4.2);
   - repõe block entities com NBT (baús, tanques) e **cada** `RocketFuelTankBlockEntity` mantém seu `mB`;
   - reposiciona cada passageiro e entidade de bordo: `local = R⁻¹(rocketAttitudeLocal) · (pos − pivô)` + âncora → posição no estaleiro (`shipyardPos`); a vista do jogador mantém a mesma orientação *relativa à nave* (yaw/pitch relativos à ponte). Uma transferência por `TravelTransferPayload` (existente) sem tela de carregamento;
   - estado orbital: o `FlightState` da entidade vira o `ShipRecord.flight`, **com o mesmo acelerador da subida** (decisão do usuário, 26/11/2026: o piloto corta quando quiser); a entidade é removida;
   - **fluidos e redstone**: fluidos em blocos (água, lava) ficam como estão (são blocos); o ticket de líquidos é agendado normalmente. Redstone: sinal permanece (blocos reais); sinais ligados no instante da conversão podem piscar um tick (aceito; o `UPDATE_SUPPRESS_DROPS` + um passe final de `markAndNotifyBlock` já usados no foguete mitigam). Tanques e baús guardam o inventário no NBT (testado com cada block entity no autoteste, como pede o plano de sobrevivência).
3. Os jogadores **fora** da nave nesse instante (que não estavam sentados): são EVA (3.5).

### 3.3 Voo no espaço

Só o `ShipRecord.flight` muda (3.2, 2.5). Os jogadores andam normal no estaleiro. Nada de teleporte nem de entidades se mexendo; é por isso que não há colisão.

### 3.4 Descida e pouso (blocos → entidade → blocos)

- `Zones.shouldEnter` (e `SoiTracker`) indica a atmosfera de destino. Antes de entrar: aviso "tripulação em assentos" no painel; jogadores sem assento num intervalo de ~60 ticks são **forçados a sentar** no assento livre mais próximo ou, se não houver, ficam como **passageiros "presos"** (sem movimento, sem entrada): decisão D4. Alternativa mais fácil na fase 2: recusar a descida enquanto alguém não estiver sentado/em estação.
- `ShipYardLeave`: lê os blocos da caixa do estaleiro, monta um `RocketPortrait`/retrato esparso, recria a entidade na dimensão do planeta (`FrameBridge.toDimension`), reposiciona tripulação nos assentos, limpa a região do estaleiro (setBlock AIR sem drops, depois libera a célula). **Validar tudo antes de remover** (espaço no destino carregado, tamanho do pacote).
- Pouso: igual ao foguete (`LandingRules.contact`, desmontagem com `RocketAssembler` invertido, pré-verificação do espaço, yaw 90°). Nave grande exige pernas/trem de pouso (`ship_landing_gear`); pouso de **barriga** só em terreno plano (decisão D6).
- **Batida**: como no foguete (blocos viram itens), mas com limite de itens (nave grande: caixas "ShipWreck" em vez de milhares de itens; decisão D7, decidida: ver "Resultado: caixas de destroços (D7)").

### 3.5 EVA (jogador fora da nave no espaço)

**Escolha: referencial da nave primeiro, virtual só ao se afastar.**

- Nos primeiros **N = 48 blocos** do casco o jogador está no estaleiro; sair pela "eclusa" (`ship_airlock`) o leva a uma **plataforma de EVA** (região vazia dentro da célula, em volta da nave, 48 blocos de margem). Ali anda em microgravidade (impulso por jato de capacete do traje, já existe `PlanetGravity = 0` no espaço e o sistema de oxigênio). Como a nave está parada no estaleiro, o EVA próximo é trivial (mundo normal).
- Para além desse raio o jogador **não pode** ir pelo estaleiro (a célula acaba): a "correia de segurança" conduz a uma transferência: o jogador vira **entidade livre na dimensão `space`**, com `FrameBridge` calculando posição e velocidade a partir da nave e do referencial inercial (`spaceDimToSpace`). O céu dele deixa de depender da nave e passa a usar `SkyObserver.forSpace` normal (já existe).
- Para ver a nave de fora (EVA longe) a nave aparece como **modelo** na posição relativa (4.3), e o jogador pode voltar a "entrar" ao se aproximar a menos de N blocos (de volta ao estaleiro).
- Na fase 1 basta o primeiro nível (andar até a eclusa e a plataforma; sem EVA livre). **A EVA livre é fase 2/3.**
- **Decidido na 2c (27/10/2026):** fora da caixa da nave o estaleiro é vácuo e microgravidade de verdade (sem traje toma dano, com traje gasta oxigênio); o movimento em EVA é um jato do traje com inércia (WASD, espaço e Shift dão impulso, o jogador deriva até frear) que gasta o oxigênio do traje.

## 4. Render

### 4.1 O céu pelo observador virtual

- Reaproveita `SkyObserver`: hoje `forPlanet` e `forSpace` com `localToSpace` constante. Novo `SkyObserver.forShip(clock, posVirtual, shipAttitude)` com **`localToSpace = R_atitude · SpaceDimension.LOCAL_TO_SPACE`**, `pos = FlightState` da nave convertido para espaço absoluto em E (`FrameBridge.absoluteInEarthFixed`: o estado é inercial e a posição absoluta vem de I→E no relógio; a Terra, o sol e a Lua de `BodyRenderer` já estão em E). `BodyRenderer`, `BodySky.fromSpacePoint`, `meshToLocal`, `sun()` já recebem tudo daqui, então Terra, Lua, sol e estrelas giram com a atitude sem mexer neles.
- No cliente, em `SpaceSkyClient`, **o quarto estado de dimensão**: quando `level` é `shipyard`, usar `ShipRenderClient.currentObserver()` (último `ShipStateSyncPayload` interpolado), em vez do spawn da Terra.

### Nota (28/10/2026): paralaxe entre camadas do céu ao andar e ao levar dano (CORRIGIDO, ver "Causa e correção" abaixo)

Relato: dentro da nave em órbita, ao andar (1ª e 3ª pessoa), a borda da atmosfera da Terra parecia se mover diferente do disco e a Lua diferente das estrelas. Medido no autoteste `shipsky` (`ShipSkyDevtest`, diagnóstico atrás de `BodyClient.diagOn`): no estaleiro o observador é virtual e fixo (`ShipSkyClient`), então andar não muda direção nenhuma; os corpos (`BodyRenderer`, mvp com `camera.viewRotationMatrix`) e o estágio do vanilla (estrelas, halo, `event.getModelViewMatrix`) usam a mesma rotação (desvio máximo 0,0000 grau a cada tick, andando 3 blocos de lado e girando yaw 20/40 e pitch 15); o disco da Terra fica a menos de 1 px do esperado pelo olhar. A análise quadro a quadro do vídeo também não mostrou a Lua deslizando sobre as estrelas (as duas derivam juntas com o giro da nave). Giro contínuo do olhar (6 graus/tick, medido a CADA quadro por `BodyClient.diagMaxLayerDiff`): desvio 0,0000 grau, 1ª e 3ª pessoa; prints a cada tick girando a -4 graus/tick mostram o halo colado ao disco. Hipóteses descartadas: balanço de andar (`bobView` está ligado) (a vista do estágio e a da câmera coincidem), altitude da câmera no limbo (o estaleiro não tem planeta). Não coberto: a nave-entidade com o jogador no convés na Overworld; no estaleiro em órbita o céu muda rápido (a Terra gira vários graus por segundo), então comparar prints de instantes diferentes não serve, só a medida por quadro.


**Causa e correção (28/10/2026).** O usuário confirmou em jogo: com View Bobbing desligado o defeito some ao andar; ao levar dano (Damage Tilt) continua. Não era rotação da câmera nem o DH. O `GameRenderer.renderLevel` do vanilla faz `projeção = cameraRenderState.projectionMatrix × bobHurt × bobView (× efeito de náusea/portal)` e põe essa matriz em `RenderSystem` (terreno, estrelas, o halo do `AtmosphereLimbRenderer`, que lê `getProjectionMatrixBuffer`, e o DH, que recebe a mesma em `mcProjectionMatrix`: medido, o roll da projeção do DH acompanha o do tranco). Já `BodyRenderer` (disco da Terra, Lua, planetas), `PlanetMeshRenderer` (malha orbital) e `VesselRenderer` (outras naves) montavam a própria projeção a partir de `camera.projectionMatrix`, SEM essa matriz: parado coincidem; andando (translação até ~0,05 bloco e roll até ~0,25 grau) ou com o tranco de dano (roll de até ~14 graus) o disco e a malha ficavam parados enquanto o halo e as estrelas balançavam, e o brilho azul se afastava do disco. Correção: `GameRendererMixin` guarda no início de cada `renderLevel` a mesma matriz (`FrameBob`, chamando os mesmos `bobHurt`/`bobView` e o efeito de náusea) e os três renderers fazem `mvp = projeção própria × FrameBob × vista × modelo`. Medida (autoteste `shipsky`, 1ª pessoa, órbita no estaleiro, `/damage @s 1`, prints a cada tick; distância entre a borda do disco e a crista do halo, em pixels, por linha; parado: 33 a 38): antes, durante o tranco, 74/58/39/36/22/1 e 90/68/46/36/15 (desvio de até ~56 px e inclinado, mais de 100 px nas bordas); depois, 33 a 40 em todos os ticks (desvio máximo ~5 px, no ruído da detecção por pixel). A matriz do quadro e o roll recebido pelo DH ficam no log (`balanço do quadro`, `DH recebeu projeção`). Os autotestes do céu rodam com View Bobbing e Damage Tilt ligados (padrão).

### 4.2 Sol e estrelas do vanilla não ficarem fixos

- O `SpaceSkyClient.onExtractRenderState` hoje chama `SpaceSun.update(level, EARTH, 0, 0)` com giro nulo. Para a nave: calcular `sunAngle` e `starAngle` a partir do observador virtual e **aplicar a atitude ao céu**: o vanilla só aceita um ângulo escalar de sol/estrelas, então precisa de um **mixin** (ou evento de render equivalente) que multiplique a matriz do céu por `R_atitude⁻¹` (quaternion completo, não só ângulo). Já existe `SkyRendererMixin` (cancela a lua) e `SpaceSun.clearView`: estender. Spike S1 verifica se o sol/estrelas do vanilla aceitam essa matriz no Blaze3D do 26.3 sem substituir o céu inteiro. **Plano B**: desenhar estrelas e sol por conta própria (esfera de estrelas já é um campo conhecido; o disco do sol já sai de `SunModel`), desligando o céu do vanilla na dimensão do estaleiro.
- `BodyRenderer` (Terra, Lua) ganha a atitude de graça por `localToSpace`.
- **Resultado do S1 (aprovado): o caminho do mixin funcionou, sem plano B.** Implementado: `SkyObserver.forShip(clock, posE, quaternion)` (`localToSpace = R · LOCAL_TO_SPACE`, ortonormal), `SkyObserver.vanillaStarsToLocal` (rotação do referencial do spawn, onde o vanilla desenha o céu, para os eixos locais) e `SpaceSun.updateForObserver`. O céu do vanilla aceita a atitude completa SEM substituir o céu: (a) **estrelas**: o `SkyRendererMixin.renderStars` já multiplicava a pose por `SpaceSun.starRotation()`; agora essa matriz é um quaternion completo (`Mᵀ·LOCAL_TO_SPACE`), identidade na atitude identidade; (b) **sol**: o disco do vanilla só gira em altura (`sunAngle`) + o giro em torno da vertical que o mixin `renderSun` já aplicava (`sunTilt`); qualquer direção cabe nesses dois ângulos (`SunModel.vanillaSkyAngle` + `azimuthTilt`), então o sol cai exatamente na direção de `observer.sun()`, a mesma que ilumina as esferas. Um único valor de atitude por frame (`SkyAttitude.update` na extração; `BodyRenderer` lê o mesmo), em `double`, sem tremor. Comando de dev (op): `/spacehorizons skytest <yaw> <pitch> <roll>` (graus, eixos locais), `skytest spin <graus/s> [x|y|z]`, `skytest off`; estado só no cliente, enviado por `SkyTestPayload`. Arquivos: `client/space/SkyAttitude`, `SkyTestClient`, `space/SkyTestCommand`, `SkyTestPayload`.
- **Verificado** (autoteste `skytest`, `-PshOnly=skytest`): com o sol logo abaixo do horizonte (relógio 22.500) o terminador da Terra fica na calota visível e o lado claro aponta para o sol em identidade, yaw 90, pitch 45, roll 90 e combinação; a posição do disco bate com o `observer.sun()` medida em pixels; prova de equivalência pixel a pixel (atitude yaw 90 com câmera a +90 dá o mesmo quadro que identidade: 1 pixel diferente em 212.000, estrelas, sol e Terra); giro contínuo de 60 graus/s (6 prints em 3 s: ~30 graus a cada 0,5 s no log da atitude) e Terra, estrelas e sol girando juntos; ligar/desligar sem salto (prints idênticos); travessia Terra para espaço com identidade sem tela de carregamento e sem salto. Limitações: (1) o disco do sol é o quadrado do vanilla e seu giro próprio (roll) acompanha o ângulo/tilt, então com algumas atitudes aparece como losango; para a nave final trocar por disco redondo próprio (pequeno: já temos a direção) ou compensar o roll; (2) com atitude não identidade, a troca de dimensão para o planeta mostra o salto inerente (o céu do planeta não leva a atitude da nave); (3) o brilho do nascer/pôr do sol (zerado no espaço) e as estrelas fixas em relação ao sol valem só enquanto o céu do espaço for este; (4) o tremor foi verificado por consistência numérica (teste de passo constante do giro e coincidência dos prints), não por vídeo quadro a quadro.

### 4.3 Outras naves e foguetes

- **Já implementado para o foguete (`RocketEntity`)**: no espaço o foguete fica ESTACIONADO num ponto fixo da dimensão (`rocket/SpaceParking`) e o céu do piloto sai de `SkyObserver.forShip` na posição real do voo (sincronizada à parte, `client/space/ShipView`), com atitude identidade. É o caminho C com o foguete no papel da nave: a posição/atitude virtuais são o estado de voo, a entidade é um objeto parado. Ver `docs/DESIGN_FOGUETE.md`, "Estacionamento no espaço".
- **Limitação atual**: quem não está num foguete na dimensão de espaço (`goto space`, voo criativo) vê o céu da posição real e não vê o foguete estacionado no lugar certo (ele está no ponto fixo, a ~8 milhões de blocos). Desenhar os outros foguetes na posição relativa (abaixo) fica para depois: precisa de um renderer que os posicione em `(r_outro − r_minha)`; o `RocketEntity` já sincroniza a posição real (`VIRTUAL_POS`) de cada um, então a base existe.

- Cada outra nave/foguete visível no espaço (mesma vizinhança orbital) é desenhado como **modelo**: retrato da `RocketEntity` via `RocketMeshCache`/`PortraitMesh` (Tier 1), posicionado na posição relativa `(r_outro − r_minha)` rotacionada para os eixos locais do observador (`spaceToLocal`) e escalada por distância (impostor para > 2 km). Para naves em `SPACE_YARD` de outro dono: `ShipPortraitSync` envia um retrato **esparso/LOD** (casco externo apenas, sem interior) ao cliente quando passam de X blocos de distância virtual.
- Nenhum corpo aparece "dentro" do estaleiro; é só render no céu.

### 4.4 Luz do sol nos blocos da nave (opcional, fase posterior)

- Interior com luz de bloco; janelas deixam passar luz do sol? Fase 3: uma `SunlightMask` calcula por face externa o ângulo com a direção do sol (atitude × `SunModel.directionInSpace`) e alimenta um `sky_light` por seção ou um mixin leve de iluminação. Antes disso, a nave tem `has_skylight false` e o interior depende de lâmpadas (decisão D8).

## 5. Controles e multiplayer

- **Piloto**: `ship_bridge` tem um assento; sentar liga o modo piloto. O cliente reaproveita `RocketKeys`, `RocketPilot`, `RocketThrottle`, `RocketPanel`/`RocketPanelModel` e o SAS por pacote `RocketControlPayload` (renomear para `FlightControlPayload` ou reutilizar com `ShipId`). Teclas: as do foguete (W/S arfagem, A/D guinada, Q/E rolagem, Shift/Ctrl acelerador, T SAS) **mais** controles de translação (RCS/atracação) fase 2.
- **Câmera**: `RocketCamera`/`CockpitCamera` **não** rodam a câmera pela atitude (o jogador está no mundo parado). A atitude vira o rolar do céu (4.1), então é só `SkyObserver`; a câmera continua a normal do jogador (olhar livre). Piloto vê o painel e a janela.
- **Vários jogadores**: um piloto por nave (o que está no assento); os demais andam. Painel de telemetria no console de comando também por estação (fase 2). Atores adicionais (artilheiro, engenheiro) fase 3. O estado de voo vive no servidor e sincroniza por `ShipStateSyncPayload` (≈ a cada 2 ticks, só para quem está dentro/perto).
- **Servidor dedicado**: tudo roda no servidor (sem classes do cliente fora de `client/ship`). A dimensão do estaleiro precisa estar no *world preset* (como a `space`); para mundos existentes sem ela, o comando `/spacehorizons ship` recusa com mensagem (igual ao aviso do foguete).

## 6. Física

- **Massa e empuxo pela contagem de blocos**: `ShipCensus` análogo a `RocketCensus` (ponte, motores de impulso, tanques, casco, estrutura, janelas…), `ShipSpecs.statsFor(census)` devolvendo o mesmo `RocketStats` (massa seca, empuxo, Isp, capacidade de combustível, k de arrasto) para `FlightIntegrator`, `Tsiolkovsky`, TWR, painel. Reutilizar `RocketSpecs` com novos tipos de bloco (motor de impulso: empuxo maior e Isp menor; motor de dobra: fase 3).
- **A nave inteira é um referencial inercial local; a aceleração NÃO é aplicada aos jogadores dentro.** Por quê: (a) a nave no estaleiro está **parada**, então não há como "empurrar" o jogador sem simular impulso por entidade a cada tick, o que reintroduz a colisão que o caminho C evita; (b) jogabilidade: andar numa nave que acelera a centenas de blocos/s² seria inviável; é o "gravidade artificial/compensador inercial" de Star Trek e Star Wars (também de The Expanse sem g). (c) evita enjoo e problemas de rede (nenhum movimento de jogador devido ao empuxo). Custo: não há sensação de aceleração em si; compensar com **câmera shake** e som do motor (`RocketEngineSound`, `RocketEffects` adaptados), luz de painel e os números no painel.
- Gravidade interna: **fixa, para baixo da nave** (`PlanetGravity` do estaleiro = 0,08 b/t², escolha do jogo; decisão D9: ligável/desligável por bloco "gerador de gravidade" mais tarde).
- Atmosfera dentro da nave: o ar da cabine usa o mesmo sistema de oxigênio (`RocketCabinOxygen` é só do foguete; nave grande precisa de **volume selado** real: flood fill de ar a partir de um bloco `ship_life_support`, com vazamento por buraco no casco). Fase 2 (fora de escopo da fase 1; na fase 1 usa-se "o interior inteiro é respirável" por marcação simples).

## 7. Multiplayer, desempenho, riscos e incógnitas

### Desempenho
- Naves no estaleiro custam chunks carregados (64+ por nave grande) e block entities ticando. Limites: nº de naves ativas por servidor, `ShipChunkTickets` com expiração, `ShipFlightTicker` com passo grosso para naves vazias.
- **Medido em 05/11/2026 (`-PshOnly=shipmany`, naves vazias, sem jogador dentro):** o tick do estaleiro foi de 0,010 ms sem naves a 0,014, 0,033 e 0,478 ms com 10, 50 e 200 (máximo 3,4 ms); o tick do servidor continuou entre 4,6 e 6,6 ms, dentro do ruído, com máximo de 33,9 ms em 200. Pelo tick, não há motivo para limite até 200 naves vazias. A memória não foi medida: a rodada foi interrompida pelo sistema, por pouca memória na máquina, logo depois da medida de 200 naves. Sem limite de naves por enquanto.
- **Casco de nave grande (05/11/2026, `-PshOnly=shiphullscan`):** a varredura agora é em lotes (`VesselHullScan`, 20 ms por tick). Numa caixa de 128x256x128: 203,8 ms de trabalho em 10 ticks, maior tick 21,5 ms, 39.944 células de casco (de uma só vez, seriam os ~200 ms num tick). A estimativa antiga, de ~3 s, era exagerada.
- Pacote de conversão grande: gravar a nave em lotes por seção em vários ticks com "porta" de entrada fechada e jogador congelado ("tela de salto", ~1 s) em vez de bloquear o tick; fase 1 aceita um hitch.
- Render de naves alheias: retrato esparso + LOD. Interior da própria nave é mundo normal (sem custo especial).

### Riscos e incógnitas
1. **Céu virtual com rotação completa** no Blaze3D 26.3 (a matriz do sol/estrelas do vanilla): ver S1.
2. **Altura da dimensão e luz**: dimensão separada de altura 1024 e `has_skylight false` pode ter surpresas (heightmaps, luz em seções vazias, `chunk sections` x 64). S2.
3. **Pacote/ NBT de nave grande** na transição entidade↔blocos (limite de 1 MiB). S3: medido (ver "Resultado do S3"); o risco que sobra é o retrato de 64 de lado e os muitos baús cheios.
4. **Perda de itens/entidades** na conversão (mesma classe de bug dos trens do Create).
5. **Servidor dedicado**: tickets de chunk e salvamento do `ShipRegistry` (nunca testado).
6. **Mundos existentes**: precisa do world preset novo; documentar migração (D1).
7. **Escala**: pesquisas anteriores definem altitude de saída 5.000 (Terra); com a escala 10× e raio 104.303, rever `Zones.exitAltitude`, SOI e `TransferPlanner` (fora do escopo deste plano, mas a nave herda).
8. **Jogador desconectado dentro de nave**: ao reconectar na fase `SPACE_YARD` precisa reentrar no estaleiro; se a nave pousou/foi destruída enquanto ele estava fora, reposicionar para `ShipRecord.lastSafePos`.
9. **Duas naves atracadas**: fase 3 (porta de hangar com o foguete): exige que o foguete vire "módulo" da nave (unir regiões).

### Spikes antes de comprometer (nesta ordem)
- **S1 (céu virtual):** na dimensão `space` atual, um comando `/spacehorizons skytest <yaw> <pitch> <roll>` fixa uma atitude falsa e gira sol/estrelas/Terra/Lua; critério: Terra e sol giram juntos de forma coerente, sem tremor, sem salto na troca de dimensão. Sem isso, o caminho C não existe. **Resultado: APROVADO** (mixin, sem plano B; detalhes e limitações na seção 4.2).
- **S2 (estaleiro):** criar a dimensão `shipyard` e uma nave de 64×64×64 colada por comando em duas células distantes; jogar, andar, acender luz, fechar e abrir o mundo; checar chunks, tickets, luz, desempenho de 2 naves. **Resultado: APROVADO** (54 verificações, 0 falhas; detalhes abaixo).

#### Resultado do S2 (estaleiro)

**Implementado** (pacote `com.spacehorizons.ship`, cliente em `client/ship`, teste em `client/devtest/ShipDevtest` + `AutoTest.shipYardScenario`):
- Dimensão `spacehorizons:shipyard` (`dimension_type/shipyard.json`: `min_y 0`, **`height 384`** em vez dos 1024 do rascunho, pois a nave máxima (256) + 32 de vão embaixo + 96 em cima cabe; `has_skylight false`, `has_ceiling false`, sem clima; gerador flat vazio; bioma `spacehorizons:space`, sem spawns) registrada no world preset `earth`. Só mundos novos a têm; nos antigos `ship ...` recusa com mensagem.
- `ShipYardAllocator` (pura, testada): espiral quadrada de células de 1024×1024; liberada → quarentena até a sessão seguinte (tombstone). `ShipYard`: caixa centrada na célula e alinhada a chunks, piso em Y=32. `ShipRegistry` (SavedData no Overworld, id `spacehorizons:ships`): naves (`ShipRecord`, id inteiro sequencial), alocador e ponto de retorno por jogador. `ShipChunkTickets`: um ticket (tipo próprio, sem expiração, não persistido) de raio 1 por coluna de chunk da caixa, enquanto houver jogador na célula e por 5 min depois (`DEFAULT_RELEASE_TICKS = 6000`; o teste reduz para 100). `ShipBuilder`: nave de teste (casco oco, faixa de janelas em volta, janela no teto 17×17, vidro no piso 9×9, lanternas do mar no piso e no teto, cabine com porta, baú, fornalha acesa, lâmpada de redstone com alavanca). Comandos (op) `/spacehorizons ship create [40..128] | list | goto <id> | leave | info`.
- Céu: `SkyObserver.of` ganhou o ramo do estaleiro (`ShipSkyClient.observer`: posição virtual fixa de teste a 30.000 de altitude sobre o spawn da Terra, atitude identidade ou a do `skytest`), e `SpaceSkyClient` trata o estaleiro como espaço (sol/estrelas do vanilla, sem névoa, sem lua do vanilla). Reaproveitou o S1 sem mudanças.

**Decisões confirmadas:** D1 dimensão nova `shipyard` (funciona; com `has_skylight false` não houve surpresa de heightmap ou luz); D2 limites 128×128×256 (a folga mínima entre caixas é de 448 blocos, coberta por teste); D8 interior só com luz de bloco (luz de céu 0 dentro, no servidor e no cliente, mesmo olhando o espaço pelas janelas); D9 gravidade normal (atributo 0,08: `PlanetGravity` devolve 1 fora de planeta e de `space`, então não precisou de código; o jogador subiu 8 blocos e caiu no piso em 14 ticks); o interior é respirável porque o `OxygenSetup` só considera vácuo planeta e `space`.

**Medições** (autoteste `-PshOnly=shipyard`, mundo novo, cliente + servidor integrado na mesma JVM, outros clientes de Minecraft rodando na máquina: números são ordem de grandeza; ver "Problemas" para o que foi e o que não foi medido):
- Criar uma nave de 64³ (24.099 blocos, 16 colunas de chunk): 92 a 396 ms (a primeira inclui o aquecimento); duas ficam a 960 blocos de vazio uma da outra (células 0 e 1).
- Chunks carregados no estaleiro: 784 depois da nave 1, 1.568 com as duas seguradas sem ninguém (784 por nave: 16 colunas da caixa com tick de bloco + anel de raio 1; os 24 níveis de seção vazios são baratos), 2.601 a 3.385 com o jogador dentro (o raio de visão dele soma). Com os tickets soltos: 0.
- Tempo de tick do servidor (média de 100 ticks): Terra sem naves 5,5 ms (overworld 5,0); jogador dentro de uma nave com as duas seguradas 2,7 ms total, dos quais 2,1 ms são da dimensão estaleiro (a Terra descarrega quando ninguém está nela); jogador na Terra com as duas naves seguradas e vazias 9,1 ms, estaleiro só 0,11 ms (o resto é a Terra e o ruído da máquina, a diferença contra a linha de base de 5,5 ms não foi atribuída às naves). Custo de uma nave vazia segurada: ~0,05 a 0,1 ms/tick.
- Memória (heap após GC): 1.035 MB antes, 1.043 MB depois de criar as duas naves, 1.136 MB com as duas seguradas, 1.124 MB soltas: variação dentro do ruído (os chunks do estaleiro são quase só ar). Não é uma medida de custo por nave confiável.
- Fechar (salvando, com o jogador dentro da nave 1) e reabrir o mundo: 1,6 a 2,5 s para fechar e ~5 s para o jogador voltar (a abertura para no aviso padrão "Worlds using Experimental Settings", que o teste confirma com o 2º botão; é comportamento do preset do mod, não das naves).

**Verificado** (todas no log como `SHIPCHECK PASSOU`): dimensão presente no mundo novo; 2 naves, células distintas, folga de 960; entrar (`goto`), andar até a porta e para dentro da cabine com movimento de verdade, abrir a porta e o baú (tela com os 115 itens), lâmpada de redstone ligada/desligada pela alavanca três vezes (luz de bloco 0 → 13 no servidor e no cliente); fornalha acesa e queimando (lingotes saindo); gravidade; céu pelo vidro do piso (Terra de 51 graus de raio), pelas janelas (sol e Lua, achados por varredura do relógio e conferidos por raio de visão que atravessa o vidro) e prints; nave 2 independente (lâmpada apagada, baú intacto) com a 1 ainda segurada; `ship leave` volta ao ponto de origem (2,5 blocos de erro: o ponto é salvo com a posição de quando se entrou); depois de 100 ticks sem ninguém os tickets caem e os chunks descarregam (1.568 → 0); reentrar carrega do disco com baú (54 diamantes após tirar 10), lâmpada, alavanca, porta e fornalha como ficaram; fechar e reabrir o mundo com o jogador dentro: continua na nave 1, as 2 naves, o ticket volta sozinho, itens e blocos idênticos, `ship leave` ainda leva à Terra (o ponto de retorno também persiste). Testes unitários: `ShipYardAllocatorTest`, `ShipYardTest`, `ShipRegistryTest` (espiral única e adjacente em 5.000 índices, quarentena entre sessões, ida e volta do codec, caixa dentro da célula).

**Problemas e limitações:**
1. Uma das 4 execuções do autoteste (a 2ª) mostrou blocos da cabine e do vidro do piso ausentes no servidor (baú, fornalha, lâmpada, alavanca e o vidro do piso viraram ar com a nave carregada), seguida de falha ao reabrir ("Lock is no longer valid"). A 1ª (todas as verificações da nave passaram; o roteiro de recarga ainda tinha um bug do teste, corrigido depois), a 3ª e a 4ª (54 de 54) não mostraram a perda; a verificação de integridade (`SHIPINTEGRIDADE`: 24.099 blocos não-ar e marcadores presentes) só existe a partir da 3ª e foi idêntica em todos os passos dela e da 4ª. A 2ª coincidiu com um cliente anterior encerrado à força que pode ter continuado a escrever no mesmo `run/saves`; não foi possível provar isso nem reproduzir a perda. **Fica registrado como risco aberto**: se aparecer de novo, investigar a escrita de chunks do estaleiro.
2. O céu do estaleiro usa uma posição virtual FIXA de teste; ligar ao estado de voo da nave (sincronização) é a fase 1c/1d.
3. As janelas deixam ver o espaço mas o interior é escuro de propósito (sem luz de céu, D8): uma nave grande precisará de bastante iluminação; o teste só põe lanternas no piso e no teto.
4. `ship create` constrói no tick do servidor (92 a 396 ms para 64³); para naves grandes ou conversão (S3) é preciso lotes.
5. O `ShipChunkTickets` não persiste: depois de reiniciar o servidor a nave só volta a ser segurada quando alguém entra na célula dela (confirmado com o jogador dentro; uma nave vazia fica descarregada, como projetado).
6. Não verificado: servidor dedicado, mais de um jogador, jogador que se desconecta dentro da nave (o teste de recarga cobre só o jogador único voltando ao mesmo lugar), naves de 128×128×256, tempo de criação e chunks com várias naves acima de 2, e o custo de memória por nave de forma isolada.
- **S3 (conversão):** `RocketEntity` com retrato de ~4.000 blocos ↔ blocos no `shipyard`: inventários intactos, NBT íntegro, tempo da conversão, tamanho do pacote. **Resultado: APROVADO** (151 verificações, 0 falhas; detalhes e limites abaixo).

#### Resultado do S3 (conversão entidade ↔ blocos)

**Implementado** (pacote `com.spacehorizons.ship`; teste em `client/devtest/ShipConvertDevtest` + `AutoTest.shipConvertScenario`, `-PshOnly=shipconvert`):
- `ShipConversions` (fila e laço, um job por vez, roda no fim de cada tick do servidor) com `ConversionBudget` (orçamento por tick: **blocos por tick e teto de ms por tick**, padrão 1.500 e 20 ms, `/spacehorizons ship budget <blocos> [ms]`). Jobs em lotes (D10): `RocketToYardJob` (entidade → estaleiro: aloca a célula, carrega as colunas, coloca os blocos com sólidos antes dos presos, carrega cada block entity com o NBT e confere NBT ao carregar, avisa os vizinhos, confere tudo contra o romaneio e só então leva os passageiros e remove a entidade), `YardToRocketJob` (estaleiro → entidade: lê a caixa por seções de chunk, monta o retrato e a entidade num tick só, leva os jogadores — o primeiro senta no cockpit —, remove os blocos em lotes e libera a célula) e `ClearBoxJob` (limpa a caixa e esquece a nave: recuperação e cancelamento).
- O foguete fica **congelado** durante a conversão (`RocketEntity.tick` não roda o voo; uma linha em `RocketEntity`). A entidade continua sendo a verdade até o último passo: se algo falha ou há perda, a caixa é limpa e nada se perde.
- `ShipFlightSnapshot` no `ShipRecord` (com `Phase` READY/FILLING/EMPTYING/REMOVING): dimensão e centro de onde o foguete veio, **o NBT inteiro da entidade sem o retrato** (voo, atitude, acelerador, SAS, aquecimento, combustível, posição virtual), tamanho do retrato, cockpit, passageiros e o romaneio de entrada.
- `ShipManifest` (o romaneio, puro e testado): blocos e block entities, hash dos estados e hash dos NBT (somas de misturas por posição, independentes da ordem), blocos por tipo, itens por id (recursivo no NBT, inclusive dentro de itens), combustível. O relatório de perdas diz o que sumiu (`item minecraft:diamond: 67 -> 64 (perdeu 3)`) e, com os hashes por posição, ONDE. Fornalhas (progresso de cozimento) ficam fora do hash e da contagem (mudam sozinhas): são conferidas de forma estrita na colocação, no mesmo tick, e contadas à parte.
- Combustível: a conversão reparte o combustível da entidade pelos tanques (como o pouso) e a volta soma os tanques (o componente de cada tanque, `fuel_mb`/`rocket_tank_mb`, sobrevive).
- Passageiros: `ShipFrames` (posição `R⁻¹·(pos − centro) + pivô`, vista girada por R⁻¹); o piloto aparece em pé no chão livre mais perto do cockpit (que é um bloco cheio) e a volta o senta no foguete.
- Comandos (op): `ship fromrocket` (o foguete que o jogador olha, ou o mais perto a menos de 64 blocos), `ship torocket <id>`, `ship genrocket <blocos>` (gera o foguete de teste), `ship budget`, `ship convstatus`.
- Foguete de teste (`ShipTestRocket`): casco oco de aço com piso, janelas e lanternas, cockpit, motores, tanques com cargas diferentes, fornalha acesa com progresso, barril e baús cheios (27 pilhas: nome, durabilidade, o item do tanque com o componente do mod) nas paredes. A montagem do jogo recusa mais de 1.024 blocos, então o retrato é montado por código.
- Guarda do pacote: a volta a foguete **recusa** se o retrato passar de 1 MiB no pacote de spawn (`ShipConversions.maxPacketBytes`), a nave fica no estaleiro.

**Medidas** (autoteste, mundo novo, cliente + servidor integrado na mesma JVM com outros clientes de Minecraft rodando na máquina: o tick de linha de base variou de 5 a 9,5 ms; os números são ordem de grandeza e variam muito de uma execução para a outra, daí as faixas; a primeira conversão de cada execução paga o aquecimento do JIT):

| Retrato | Blocos / block entities / itens | Pacote do retrato | Entidade → blocos (1.500/tick, teto 20 ms) | Blocos → entidade |
|---|---|---|---|---|
| pequeno | 501 / 18 / 10.851 | 24.555 B (2,3% de 1 MiB) | início síncrono 5–77 ms, 3 ticks, job 57–115 ms (máx 33–54 ms num tick), 0,20–0,32 s de relógio | 1–2 ticks, job 5–17 ms, 0,10–0,12 s |
| médio | 4.003 / 50 / 33.969 | 77.918 B (7,4%) | início 11–15 ms, 10 ticks, job 54–124 ms (máx 35–53 ms), 0,54 s | 5 ticks, job 37–68 ms (máx 16–56 ms), 0,29–0,51 s |
| grande | 7.997 / 74 / 50.559 | 117.163 B (11,2%) | início 46 ms, 18 ticks, job 149 ms (máx 99 ms no primeiro tick), 0,99 s | 11 ticks, job 54 ms (máx 22 ms), 0,61 s |

- **Pacote de sincronização**: o retrato de ~4.000 blocos com 50 block entities ocupa **77.918 bytes** e o de ~8.000 com 74 ocupa **117.163 bytes**; os dois chegaram ao cliente inteiros (blocos conferidos na entidade do cliente) pelo `writeSpawnData` normal, **sem precisar de envio em partes**. Pelos três pontos medidos o custo é de ~1,65 KB por block entity de baú cheio (extrapolação: o teto de 1 MiB cairia em ~600 baús cheios; os blocos em si custam pouco porque a grade vai em repetições). Acima do teto o `YardToRocketJob` recusa (guarda testada com o teto baixado a 10.000 B: a conversão falha com a mensagem, a nave segue intacta no estaleiro, nenhuma entidade aparece; com o teto normal volta sem perdas).
- **Tick do servidor durante a conversão** (média do tick completo, amostrado nos ticks do job): 6,9–9,6 ms entidade → blocos e 4,0–9,3 ms blocos → entidade (um tick isolado de 16,6 ms), contra a linha de base de 5–9,5 ms; picos de 10 a 23 ms. Com o piloto, a volta teve média de 60 ms e **pico de 271 ms: é a troca de dimensão do jogador (carregar o Overworld e enviar os chunks), não a conversão** (sem piloto o pico foi de 14,5 ms). O orçamento de 20 ms por tick não é um teto rígido: um tick de job chegou a 54 ms (fases indivisíveis: carregar uma coluna de chunk, o passo `BUILD` que monta o retrato e a entidade e teleporta o jogador, aquecimento).
- **Sem lotes (um tick só)** para comparar com a D10: 4.003 blocos entidade → blocos levaram **24 a 245 ms num tick só** (duas execuções) e 7.997 blocos **130 a 213 ms** (0,5 a 5 ticks de atraso); a volta, 17 a 32 ms (4.003) e 44 a 68 ms (7.997). Em lotes: 400 blocos/tick gastam 32 ticks (1,6 s) com no máximo 32 ms por tick e média do servidor 8,1 ms; 100 blocos/tick, 123 ticks (6,2 s, de uma execução anterior); o padrão (1.500/tick + 20 ms), 10 ticks (0,54 s) para 4.003 blocos.
- **D10**: o hitch de ~1 s que o plano temia **não existe**: a conversão inteira de 8.000 blocos com dezenas de baús cheios leva 0,6 a 1 s de relógio em lotes sem que o tick do servidor saia da faixa normal, e mesmo num tick só custa de meio a cinco ticks. Recomendação: manter os lotes (padrão 1.500 blocos e 20 ms por tick) e dispensar a "tela de salto" de 1 s por causa da conversão; o único hitch real é o da troca de dimensão do jogador.

**Verificado** (todas no log como `SHIPCHECK PASSOU`; 151 passaram, 0 falharam), para ~500, ~8.000 e ~4.000 blocos (este com o piloto sentado), e ~4.000 de novo com 400 blocos/tick e num tick só: o retrato chegou ao cliente inteiro; entidade → blocos sem perdas (romaneio) e sem erros; a entidade removida; no estaleiro os **itens dos baús e do barril exatos** (contagem calculada à parte na geração: 10.851, 33.969 e 50.559 itens, por id), **todas as células iguais ao retrato** estado a estado e o combustível dos tanques igual (4.400, 14.560 e 27.360 mB, o piso do combustível da entidade); o piloto levado para dentro da nave, em pé perto do cockpit; **anda de verdade** dentro dela (mais de 5 blocos, 9,85 na primeira execução) e **abre um baú** (tela com as 27 pilhas, soma igual à do servidor, print do baú com o item do tanque do mod); **fecha e reabre o mundo com a nave no estaleiro** (jogador no estaleiro, nave READY com snapshot, itens, células e combustível idênticos); blocos → entidade sem perdas em relação à entrada, na posição original, com o combustível da entidade igual à soma dos tanques, o retrato de novo no cliente, o piloto de volta **sentado** no foguete, a nave fora do registro, a célula liberada, tickets 0 e a caixa do estaleiro vazia; o foguete **desmonta no chão** (`RocketLanding`) com os blocos todos iguais ao retrato original, os itens exatos e o combustível igual. **Recarga no meio da conversão** (nave em FILLING com blocos pela metade): ao reabrir, a recuperação limpou 2.000 blocos e a nave, a entidade seguiu inteira (4.003 blocos) e uma conversão nova fez a ida, a volta e o pouso sem perdas. Testes unitários: `ShipManifestTest` (itens no NBT, hashes sem ordem, fornalhas, perdas e posições), `ConversionBudgetTest` (um trabalho se divide em ticks sem perder nem repetir), `ShipFramesTest` (referencial e vista), `ShipRecordSnapshotTest` (snapshot, fase e registros antigos).

**Problemas e limitações:**
1. **O retrato do foguete só aceita 64 de lado e 64³ células** (`RocketAssembly.MAX_EXTENT`, `PortraitGrid.MAX_VOLUME`, paleta de até 1.025 estados, até 1.024 block entities na leitura): a nave da D2 (128×128×256, 8.192 blocos) não volta a entidade com a estrutura de hoje. Os casos testados cabem porque são cascos ocos. Para naves maiores é preciso o retrato esparso do 3.1; não foi mexido (fora do escopo, e o limite de pacote pesa mais com muitos baús do que com a quantidade de blocos).
2. Sem envio em partes: com ~600 block entities de baús cheios o retrato estoura 1 MiB (extrapolação) e a volta a foguete é recusada pela guarda; o envio em partes (como `PlanetMapChunks`) fica para quando alguma nave real precisar.
3. A conversão só foi exercitada com o foguete pousado (`LANDED`) e atitude identidade; o estado de voo em órbita viaja no NBT da entidade (restaurado pelo mesmo `load` da troca de dimensão), mas o caso espacial e a rotação do passageiro com atitude qualquer só têm teste unitário da matemática.
4. Só passageiros e jogadores dentro da caixa são levados; entidades soltas (itens no chão, mobs) dentro da nave não viajam. Mais de um jogador: o primeiro senta, os outros ficam ao lado (não testado com dois clientes).
5. A recuperação depois de um fechamento no meio foi testada em `FILLING`; `REMOVING` (blocos → entidade, depois de criar a entidade) e `EMPTYING` têm o mesmo caminho de código mas não foram exercitados em jogo.
6. Uma nave editada no estaleiro volta com as edições (o retrato sai dos blocos da caixa); o relatório lista as diferenças em relação à entrada, que nesse caso são esperadas.
7. O foguete de teste é um casco oco com poucos tipos de bloco; uma nave densa (milhares de blocos sólidos e de tipos variados, redstone ativa, fluidos) não foi medida. O custo de um tick só variou muito entre execuções com a mesma configuração (4.003 blocos: 24 ms numa, 245 ms noutra): a causa não foi isolada (a luz dos blocos emissores e as outras JVMs na máquina são os suspeitos).
8. Servidor dedicado, mais de um jogador, e o jogador que se desconecta no meio de uma conversão não foram verificados.

## Resultado da fase 1 (1b a 1e)

**Implementado** (pacote `com.spacehorizons.ship`, blocos em `ship.block`, cliente em `client/ship`; testes `ShipSpecsTest`, `ShipFlightTest`, `ShipControlStateTest`; autotestes `-PshOnly=shipflight` e `-PshOnly=ship`):

- **1b, blocos e especificação.** `ship_bridge`, `ship_impulse_engine`, `ship_window`, `ship_seat` e `ship_airlock` (arte final escolhida pelo usuário, vinda do main), com item, aba do criativo, lang en_us/pt_br, loot, receitas (ponte = 4 placas, 4 circuitos e um cockpit de foguete; motor = um motor de foguete mais placas; janelas, assento e eclusas com placas, vidro, lã e lingotes), conquistas de receita e informação no JEI. `ShipCensus`/`ShipSpecs` espelham `RocketCensus`/`RocketSpecs` e devolvem o mesmo `RocketStats`: ponte 2 t, motor 1,5 t (empuxo 8 t·b/t², Isp 1.000 ticks, ve = 80 b/t), tanque 0,3 t (o mesmo `rocket_fuel_tank`, 4.000 mB), janela 0,02 t, assento 0,05 t, eclusa 0,1 t, qualquer outro bloco 0,02 t. O censo (`ShipCensusScanner`) varre as SEÇÕES da caixa em lotes (mesmo orçamento das conversões) contando por `PalettedContainer.count`, e lê os tanques como block entities; `scanNow` faz tudo de uma vez. Na nave de teste (7.236 blocos) a contagem por paleta é idêntica à contagem célula a célula, e `ship census` leva poucos ms com os chunks carregados.
- **1c, estado virtual.** `ShipFlight` (física pura): `FlightIntegrator.step` (Tsiolkovsky exato no tick, gravidade em kick-drift-kick), `AttitudeControl` com SAS, `SoiTracker`; nenhuma gravidade nem empuxo é aplicada a quem está dentro. Os eixos da nave são os do estaleiro (proa = norte, -Z); a atitude guardada é a de estilo foguete `p` (nariz = proa) e a dos eixos do estaleiro, que o céu usa, é `q = p · Rx(+90°)`; arfagem e guinada entram com o sinal trocado (W baixa a proa, D vira para leste, E rola no sentido horário). Chão da fase 1: abaixo da altitude de entrada na dimensão do corpo (4.000 na Terra) a nave é segurada. `ShipFlightTicker` integra TODA nave que voa a cada tick (um passo custa poucas dezenas de operações; não implementei o passo grosso do plano para naves vazias), mantém o combustível dos tanques de blocos de acordo com o do voo (reparte por igual; mudança por fora, como um galão despejado, entra no voo), grava `ShipFlightData` no `ShipRecord` (100 em 100 ticks e ao parar o servidor) e manda `ShipStatePayload` (a cada 2 ticks, só a quem está na célula) e a telemetria ao piloto (a cada 4). O comando do piloto vai em `ShipControlPayload`; o acelerador é alavanca (como a correção recente do foguete) e fica ligado 30 s depois que o piloto se levanta (`ShipControlState`).
- **1d, render.** `SkyAttitude` ganhou uma fonte externa; `ShipRenderClient` guarda o último estado e o extrapola por quadro com um relógio de servidor estimado pelos ticks dos pacotes (a chegada de cada pacote não faz o céu tremer); `ShipSkyClient.observer` usa a posição virtual (inercial → E) e `SkyObserver.forShip` com a atitude, então Terra, Lua, sol redondo e estrelas giram juntos (o mixin do S1 não mudou). Sem estado de nave (as naves do S2) o comportamento antigo (posição de teste, skytest) continua.
- **1e, pilotar.** `ShipSeatBlock` + `ShipSeatEntity` (entidade minúscula e parada sobre o bloco, não salva, some com o bloco): sentar não teletransporta. `ShipPilot` (cliente) reaproveita `RocketKeys` (o contexto agora vale também sentado), `RocketControlLink` (acelerador em alavanca) e `ThrottleWatch`; Shift e sprint são mascarados (Shift subiria o acelerador e o vanilla desmontaria o jogador). G levanta do assento (o bit "desmontar" do pacote). `ShipPanel` desenha o mesmo painel do foguete com a telemetria da nave (apoastro, periastro, Δv, combustível, SAS). Um piloto por nave (o primeiro sentado); os outros andam livres.

**Criativo:** `/spacehorizons ship create flight` cria a nave de voo (32x20x56: ponte, 3 assentos, 4 motores, 8 tanques de 4.000 mB, janelas na proa e nos lados, anteparo com 4 eclusas) já em órbita circular da Terra a 30.000 blocos de altitude (v = 80,5 b/t, período ~10.480 ticks) com a Terra à direita; `ship goto <id>` entra na sala da ponte. Massa seca 155,27 t, empuxo 32, Δv 12,2 b/t (244 b/s) com 32.000 mB, TWR 3,7 na órbita.

**Verificado** (`SHIPCHECK PASSOU`): `shipflight` 20 de 20: censo por paleta = contagem célula a célula; órbita circular estável por 300 ticks (raio varia 0,0003 bloco, apoastro = periastro = 30.000); arfagem de 20 ticks gira a proa 40°; SAS estabilizar zera o giro; SAS prógrado leva a proa de 51,3° para 0,03° do prógrado; queima prógrada de 40 ticks a 100%: apoastro 30.000 → 94.058, periastro 30.001, gasto exatamente 20.000 mB (= vazão x ticks), Δv medido 7,408 contra 7,410 de Tsiolkovsky; tanques de blocos = combustível do voo; +1.000 mB despejados num tanque entram no voo; estado gravado no registro. `ship` 28 de 28 (jogo de verdade, um cliente): o cliente recebe o estado virtual (pacotes) e o céu usa a atitude da nave; olhando a proa a Terra está a 96° do olhar (raio angular 51°, à direita), olhando o leste está de frente (8°); a proa e o leste têm janela (linha de visão por vidro da nave dá no espaço); anda até o assento, clica e senta (sem teletransporte, a 0,00 bloco do centro do assento); a telemetria chega e o painel mostra a órbita circular a 30.000 e o combustível 32.000/32.000; a tecla T chega ao servidor (SAS estabilizar); segurando A a proa gira 94° em ~38 ticks e a Terra sai da janela da proa (160,9° do olhar, disco todo fora do quadro); a velocidade angular do céu quadro a quadro fica em 45,8 graus/s com 0,0% de desvio na janela de giro constante (32 quadros de ~33 ms); Shift sobe o acelerador a 14% e o jogador continua sentado; apoastro 30.000 → 39.394 em ~50 ticks e o painel mostra 38.846 (telemetria com até 4 ticks de atraso); G levanta o jogador com a queima ligada; parado durante a queima a deriva é 0,00 bloco em 30 ticks; abre a eclusa e anda pelo anteparo até a sala dos motores (z +25 blocos) com o motor ligado, o apoastro chegando a 101.925 e o combustível caindo de 24.020 para 12.330 mB. Prints examinados em `run/screenshots/autotest_ship_*.png`: o hall com os três assentos olhando a proa; a Terra (azul e areia) pelo vidro do leste; o painel com a órbita circular (Ap/Pe 30,0k); depois do giro a mesma janela só com estrelas e o sol/Lua fora do lugar; o painel queimando (acelerador 26% na primeira execução, 14% na final; Ap 49,4k; combustível caindo); a sala dos motores.

**Problemas e limitações:**
1. **Um cliente só.** O critério de 1e pede dois clientes; o ambiente tem um. O segundo jogador foi o mesmo, depois de G: parado e andando durante a queima sem ser empurrado (o servidor não aplica nada aos jogadores). Não foi testado com dois clientes reais nem em servidor dedicado; o piloto único por nave (o primeiro sentado) e a validação do servidor (o comando só vale de quem está sentado) têm lógica, mas só o caminho de um jogador foi exercitado em jogo.
2. **Sem tremor, com uma ressalva.** O céu gira a 45,8 graus/s sem variação no meio do giro; nas rampas de aceleração e freada o máximo medido foi de ~99 graus/s em algum quadro (a extrapolação usa o giro constante do último pacote e a rampa muda a cada tick). Não é perceptível a olho nos prints, mas não foi medido por vídeo.
3. **A eclusa tem o mesmo modelo aberta e fechada** (a arte final tem um modelo só); aberta, só perde a colisão. A eclusa não veda ar nem pressão (o interior inteiro é respirável na fase 1).
4. **Interior escuro (resolvido em 20/10/2026)**: só a luz de bloco (D8) e as lanternas do teto ficam a 18 blocos do piso, então a sala dos motores quase não se via. A nave de teste agora tem também uma lanterna do mar embutida no piso a cada 6 blocos (`ShipBuilder.FLIGHT_FLOOR_LIGHT_STEP`, 45 lanternas, sem o anteparo), além das do teto: a ponte, o compartimento de carga e a sala dos motores aparecem claros nos prints (`autotest_ship_02`, `_08`, `_09`), sem luz de céu dentro (D8 mantida). Uma nave real precisa do mesmo cuidado: a luz de bloco cai 1 por bloco, então lâmpadas só no teto de um pé-direito alto não bastam.
5. **Chão da fase 1**: a nave não desce a um planeta; abaixo da altitude de entrada ela é segurada (a descida é a fase 2b). Não há colisão com a Lua nem entrada na dimensão do corpo.
6. A nave é integrada a cada tick mesmo vazia (sem passo grosso por Kepler); o custo medido de uma nave é desprezível, mas muitas naves não foram testadas. O censo roda em lotes só quando pedido (comando, ponte, 600 ticks com a nave carregada); uma edição da nave pode levar até 30 s para entrar na massa e no empuxo.
7. (Resolvido em "Motores e proa", abaixo.) Antes: motores todos pela proa e proa fixa no norte.
8. Não verificado: reabrir o mundo com a nave em voo (a gravação periódica e a carga do estado são cobertas por teste unitário do codec e pela leitura do registro no autoteste, não por fechar e reabrir), servidor dedicado, naves de 128x128x256 no censo em lotes, o painel com telemetria atrasada em rede ruim.

## Motores e proa (20/10/2026)

**Regra.** A PROA é o lado oposto ao `facing` da ponte (`ship_bridge`: a ponte olha para quem pilota, que olha para a proa; na nave de teste
a ponte tem facing sul, a proa é o norte). Cada `ship_impulse_engine` empurra a nave para o lado OPOSTO ao bocal (`facing` é para onde o bocal
aponta). A soma vetorial dos empuxos (T = 8 por motor) é o empuxo da nave; o censo lê as duas coisas pela paleta das seções
(`ShipCensusScanner.countState`: pontes por lado e motores por lado do bocal) e guarda em `ShipCensusResult.arrangement`
(`ShipArrangement`: proa e quatro contagens N/L/S/O; gravada em `ShipFlightData.arrangement`, campo opcional: naves antigas valem proa norte
e todos os motores pela proa). Vários motores horizontais; o `facing` do motor é horizontal (4 lados), então o empuxo líquido é sempre
horizontal nos eixos do estaleiro.

**Física.** A física continua numa nave CANÔNICA (proa -Z, direita +X): `ShipArrangement.yaw` liga os eixos do estaleiro aos canônicos
(rotação em Y), então atitude, SAS, controles (W/S, A/D, Q/E) e painel não mudaram. Mudou: (a) o empuxo sai em `thrustAxis` (soma dos
motores nos eixos canônicos) em vez de sempre pela proa (`ShipFlight.step` com o eixo; a antiga assinatura usa a proa); (b) o céu usa
`ShipFlight.yardAttitude(p, bow)` = atitude canônica x rotação estaleiro→canônico (`ShipStatePayload.bow`, um byte novo); (c) estatísticas:
`ShipSpecs.statsFor(census, arrangement)` dá empuxo = |Σ T·dᵢ| e Isp efetivo = Isp·|Σ|/(n·T), que mantém a vazão de massa de n motores
(motores que se opõem gastam combustível sem empurrar; se se anulam exatamente o empuxo é 0 e nada queima). O SAS continua alinhando a PROA
(o que a ponte define como frente); empurrar de lado exige girar a nave. **Sem torque**: o empuxo atua no centro de massa, a atitude só
muda pelos controles e pelo SAS, que continua estável (a atitude não depende da disposição dos motores). Um torque simples (braço entre o
motor e o centro de massa) fica para depois e exigiria incluir o centro de massa no censo.

**Verificado.** `ShipArrangementTest` (9 testes: rotação da proa, soma vetorial, anulação, Isp efetivo, vazão, passo de voo para o lado,
atitude do céu, codec e registro antigo) e `-PshOnly=shipflight`: com 2 motores com o bocal para o sul e 2 para o oeste (empurram para a
proa e para a direita) o Δv de um tick sai a 0,000° da soma dos bocais lida dos blocos, com módulo F/m (0,13544 contra 0,13527 esperado);
virando a ponte (facing leste, proa oeste) o censo e o voo adotam a proa e a queima sai para a direita e para trás, outra vez a 0,000°.
`-PshOnly=ship`: depois de virar 2 motores a queima sobe o apoastro de 103.550 para 129.030 e o periastro muda de 30.039 para 30.306.

## 8. Fases, entregas e critérios de aceite

Esforço relativo: P pequeno, M médio, G grande, GG muito grande.

| Fase | Entrega | Esforço | Critério de aceite |
|---|---|---|---|
| 0 | Spikes S1, S2, S3 | M | Cada spike passa seu critério; decisões D1, D2, D5 fechadas |
| 1a | Dimensão `shipyard`, `ShipRegistry`, `ShipYardAllocator`, `ShipChunkTickets`, comando de criativo `/spacehorizons ship create|enter|leave` | M | Duas naves em células diferentes; salvar e carregar mantém o estado; teste unitário do alocador (sem colisão, reaproveitamento) |
| 1b | Blocos: `ship_bridge`, `ship_impulse_engine`, `ship_window`, `ship_seat`, `ship_airlock`; `ShipCensus`/`ShipSpecs` | M | Teste unitário `ShipSpecsTest` (massa/empuxo/Δv por contagem) igual a `RocketSpecsTest` |
| 1c | Estado virtual: `ShipFlight`, `ShipFlightTicker` reaproveitando `FlightIntegrator`, atitude, SAS (`AttitudeControl`), pacote de estado, `SkyObserver.forShip` | G | Órbita circular estável 100 ticks na Terra (teste da física pura); autoteste de piloto de teste no servidor, estilo `FlightDevtest` |
| 1d | Render: céu pelo observador virtual com atitude (resultado do S1), janelas, `SpaceSkyClient` para a dimensão do estaleiro | G | Print do autoteste: Terra à direita, depois girar a atitude 90° e a Terra sai da janela; nenhuma estrela fixa |
| 1e | Pilotar: assento da ponte, `RocketKeys`/`RocketPilot`/`RocketPanel` adaptados, vários jogadores (um piloto, outros andam) | M | Dois clientes: um pilota e o outro anda no interior sem teletransporte; painel mostra apoastro/periastro |
| 2a | Montagem no chão e subida: `ShipAssembler`, entidade com retrato, reuso do voo do foguete, entrada no espaço (entidade → estaleiro, `ShipYardEnter`) | GG | Autoteste: monta, decola, cruza 5.000 blocos, chega ao estaleiro com inventários e tanques idênticos |
| 2b | Descida e pouso (`ShipYardLeave`, desmontagem no chão), trem de pouso, batida simplificada | G | Autoteste de missão: órbita → descida → pouso suave e desmontagem sem perder blocos |
| 2c | EVA próxima ao casco (plataforma) e jogador livre no `space` com volta (feito: ver "Resultado da fase 2c") | G | Sair pela eclusa, flutuar 40 blocos e voltar; fora do raio, o jogador vira entidade livre na dimensão `space` |
| 2d | Outras naves/foguetes como modelo no céu (LOD) (feito: ver "Resultado da fase 2d") | M | Print: foguete a 300 blocos aparece pela janela, na posição relativa certa |
| 3 | Dobra, escudos, hangar para atracar o foguete, luz do sol por orientação, volume de ar selado | GG | Por funcionalidade, cada uma com seu cenário |

Autotestes (estilo `AutoTest`, cenários com `-PshOnly=`): `ship` (fase 1: cria nave, entra, olha o céu, gira a atitude, tira prints), `shipflight` (piloto de teste no servidor, estilo `FlightDevtest`, órbita e SAS), `shipconvert` (entidade ↔ blocos com inventários), `shipmission` (missão completa). Testes unitários puros: alocador, `ShipSpecs`, mapeamento local↔estaleiro, composição da atitude do céu (`SkyObserver.forShip` com `localToSpace` ortonormal, coincide com `forSpace` com atitude identidade).

### Arquivos e pacotes novos sugeridos

- `com.spacehorizons.ship` (comum): `ShipId`, `ShipRecord`, `ShipRegistry` (SavedData), `ShipYardAllocator`, `ShipChunkTickets`, `ShipYardEnter`, `ShipYardLeave`, `ShipAssembler`, `ShipCensus`, `ShipSpecs`, `ShipFlight`, `ShipFlightTicker`, `ShipSeatEntity`, `ShipStateSyncPayload`, `ShipCommands`, `ShipBlockKind`.
- `com.spacehorizons.ship.block`: `ShipBridgeBlock`, `ShipImpulseEngineBlock`, `ShipWindowBlock`, `ShipAirlockBlock`, `ShipSeatBlock`.
- `com.spacehorizons.client.ship`: `ShipRenderClient` (estado interpolado), `ShipSkyClient` (céu virtual e mixin de matriz), `ShipModelRenderer` (outras naves), `ShipPilot` (adaptador de `RocketPilot`), `ShipPanel`.
- `data/spacehorizons/dimension_type/shipyard.json`, `dimension/shipyard.json` e entrada no *world preset*.
- Testes: `src/test/java/com/spacehorizons/ship/*` e `client/devtest/ShipDevtest.java`.
- Reutilizados sem mudança conceitual: `space.flight.*` (inteiro), `rocket.RocketAssembler`/`RocketPortrait`, `RocketFuelTankBlockEntity`, `AttitudeControl`, `ChunkGate` (descida), `RocketKeys`/`RocketPilot`/`RocketPanelModel`, `SkyObserver`, `BodyRenderer`, `SpaceSun`/`SpaceSkyClient`, `PortraitMesh`/`RocketMeshCache`.

## 9. Decisões em aberto (para o usuário)

- **D1**: dimensão nova `shipyard` (recomendada) ou aumentar a altura de `space`? (afeta mundos existentes).
- **D2**: tamanho máximo da nave (proposta 128×128×256 blocos e até 8.192 blocos).
- **D3**: a nave começa já no estaleiro por criativo (fase 1) ou obrigamos montar no chão antes?
- **D4**: tripulação sem assento na descida: forçar assento, recusar a descida, ou presa no lugar?
  - **Decidido na fase 2e, frente 2 (26/10/2026)**: nem forçar assento nem recusar: quem está em pé desce JUNTO, em pé, na mesma posição relativa à nave (o convés andável, `ship/deck/`). A recusa (`ShipDescent.mayDescend`, `descent_refused`, a nave segurada em `ShipFlight.floor`) foi removida; ver `docs/PLANO_NAVE_ATMOSFERA.md`, "Resultado da fase 2e, frente 2".
- **D5**: naves grandes decolam como entidade (exige retrato esparso) ou só se constroem no estaleiro e só descem?
- **D6**: pouso de barriga permitido?
- **D7 (decidida em 26/11/2026)**: batida de nave grande: o que acontece com os blocos? Até 64 pilhas de itens, ficam soltos no chão, como no
  foguete; acima de 64 pilhas, todas vão para caixas de destroços (`ship_wreck`, 54 espaços). Ver "Resultado: caixas de destroços (D7)".
- **D8**: luz do sol nas janelas e `skylight` na nave.
- **D9 (decidida em 19/10/2026)**: gravidade interna sempre ligada na fase 1; o bloco gerador de gravidade (sem ele,
  gravidade zero) entra depois como opção.
- **D10**: aceita-se o hitch de ~1 s na conversão entidade → blocos na fase 2 (versus lote em vários ticks)? **S3 mediu: em lotes não há hitch (8.000 blocos em 0,6 a 1 s sem sair da faixa normal do tick); recomendação: lotes.**

## Resultado da fase 2a-i (21/10/2026)

**Feito** (pacote `com.spacehorizons.ship`, testes `ShipAssemblyTest`):

- **Regras da montagem parametrizadas.** `RocketAssembly` ganhou `Rules(needEngine, needTank)` (padrão `ROCKET_RULES`, o comportamento do foguete não mudou) e os `scan`/`analyze` com regras. A nave usa `ShipAssembly.RULES = Rules(false, false)`: não exige motor nem tanque. O resto (BFS por face, teto de 8.192 blocos, caixa 128 x 256 x 128, recusa de terreno, proibido, chunk não carregado, pontes extras, falta de plataforma) é o mesmo código do foguete, sem cópia.
- **Adaptador do mundo.** `ShipKinds.assemblyKind`: a ponte (`ship_bridge`) entra como `COCKPIT`; o resto usa `RocketKinds.classify` (sólidos não proibidos entram como estrutura, a tag `rocket_terrain` recusa o chão).
- **Testes.** `ShipAssemblyTest` (11 casos): nave só com ponte e plataforma é achada sem motor nem tanque; o foguete continua recusando a mesma nave por `NO_ENGINE`; sem plataforma, ponte que não é cockpit, duas pontes, terreno, proibido, chunk não carregado, caixa de 257 de altura e o teto de blocos.

**Feito na segunda rodada da fase 2a-i** (testes `ShipLiftoffTest`):

- **Gatilho.** Clique agachado, de mão vazia, na `ship_bridge` fora do estaleiro (`spacehorizons:shipyard`) monta a nave no chão (`ShipAssembler.assembleFor`) e senta o jogador. Sem agachar, ou dentro do estaleiro, a ponte mantém o relatório de antes. Como a ponte fora do estaleiro nunca está numa nave registrada (o registro vive na célula do estaleiro), a checagem de "nave já registrada" já está coberta pelo estaleiro.
- **Montagem compartilhada.** `RocketAssembler.assemble(level, cockpit, player, found, ship)` recebe a busca pronta; o foguete e a nave usam a mesma validação e a mesma remoção (sem drops, block entities no retrato com NBT, cada tanque com seu mB, multiblocos). `RocketAssembler.worldGrid(level, classifier)` aceita o papel da nave (`ShipKinds.assemblyKind`).
- **Empuxo de decolagem.** `ShipLiftoff`: soma os `ship_impulse_engine` com o bocal para BAIXO (`ShipSpecs.ENGINE_THRUST`) mais o empuxo dos `rocket_engine` pelo censo do foguete (avulsos e formados 2x2/3x3, via `RocketSpecs.thrustOf`). Bocal para cima e horizontal não contam. Sem bocal para baixo e sem motor de foguete: `RocketException.Reason.NO_LIFTOFF_ENGINE` ("sem motor para decolar", en_us e pt_br), antes de qualquer bloco sair. Massa e combustível da entidade seguem o censo do foguete.
- **Modo nave na entidade.** `RocketEntity.isShip()` / `setShip()`, salvo no NBT (`Ship`). Não é sincronizado com o cliente (a parte 2 decide se a HUD precisa). Com a nave, `RocketFlightController` faz `hasSpace()` falso: a nave não passa para a dimensão de espaço na altitude de saída e o voo segue na do corpo, como num teto. Não foi verificado no jogo o que acontece acima do teto de construção nesse caso.
- **Testes.** `ShipLiftoffTest` (5 casos): só bocais para baixo somam; motor de foguete avulso e formado entram; sem bocal para baixo e sem motor de foguete a recusa é tipada; bocal para cima e horizontal não decolam.

**Terceira rodada da fase 2a-i** (autoteste `-PshOnly=shipground`, `ShipGroundDevtest`):

- **Empuxo na física.** `ShipLiftoff.stats(bocaisParaBaixo, censo)`: a entidade da nave (`RocketEntity.setNozzlesDown`, salvo no NBT `NozzlesDown`) usa os `ship_impulse_engine` com bocal para baixo (8,0 cada, Isp 1.000) somados aos motores de foguete do censo; o Isp é `ΣF / Σ(F/Isp)`. Massa, tanques e arrasto seguem o censo do retrato. Sem bocal para baixo, as estatísticas são as do foguete.
- **Autoteste `shipground`** (16 verificações, 0 falhas): nave de 43 blocos no chão (4 bocais para baixo, 1 horizontal, coluna de tanques 2x2x4 formada, assento, baú com diamantes); a ponte sozinha é recusada com `NO_LIFTOFF_ENGINE` e continua no mundo; a montagem tira os 43 blocos do mundo; o retrato tem 43 blocos, 64.000 mB e o NBT do baú; `isShip`; empuxo de 32; o piloto senta; a nave sobe 504,7 blocos em 45 ticks, continua inteira e o piloto segue sentado.
- **Sentar o piloto.** `startRiding(nave)` sem forçar não senta na nave logo após a montagem (o caminho do clique tinha esse problema); agora `ShipAssembler.assembleFor` usa `startRiding(nave, true, true)`, como o multibloco.
- **Acima da altitude de saída (parte 2a-i, item 2).** Com `hasSpace` falso, a nave não sai para o espaço e segue na dimensão do corpo: no autoteste ela chegou a 1.105 blocos de altitude, em voo, sem sumir nem travar. Não há teto nem conversão ainda; a conversão para o estaleiro na altitude de saída fica para a parte 2.
- **Orientação dos bocais.** Os prints (`art/_work/shipground_prints/`) não mostram os bocais por baixo com clareza, então a orientação do modelo de bocal para baixo **não está confirmada** visualmente.

**Não feito** (fica para as próximas rodadas desta fase):

1. **Orientação visual dos bocais.** Confirmar no print que o bocal para baixo aparece por baixo (ver acima).
2. **Tripulação extra.** Só o piloto senta. Assentos extras (`ship_seat`) ficam para depois.
3. **Conversão para o estaleiro na altitude de saída** (parte 2): a nave segurada precisa virar blocos no estaleiro.
**Verificado:** `./gradlew build` passa; a suíte de testes unitários inteira passa (0 falhas), incluindo `ShipLiftoffTest` e `ShipAssemblyTest`. Autoteste `shipground`: 16 passaram, 0 falharam.

## Resultado da fase 2a-ii (21/10/2026)

**Feito** (pacote `com.spacehorizons.ship`, teste `ShipAscentTest`, autoteste `-PshOnly=shipascent`):

- **Gatilho.** Quando a nave voando cruza `ShipAscent.shouldLeave` (`ZoneSwitch.leaveHeight` sobre o terreno, 1.500 na Terra, ou `Zones.shouldLeave` a 5.000), `RocketFlightController` chama `ShipConversions.startRocketToYard(level, rocket, flight)` uma vez só (`RocketFlight.yardRequested`, testado em `ShipAscent.shouldConvert`). A entidade fica congelada até o fim do job; o piloto continua sentado. Não há mais o aviso de "sem dimensão de espaço" para a nave, que nunca vai para `space`.
- **Estado de voo.** `ShipAscent.flightState` copia o `FlightState` (posição e velocidade inerciais, o mesmo referencial do voo virtual da fase 1), a atitude de estilo foguete, o spin, o SAS e o acelerador do instante da troca. `ShipFlightTicker.startWith` liga o voo virtual com esse estado e o censo do estaleiro, em vez da órbita de teste.
- **Piloto.** Ao cruzar, o piloto da subida vai para a ponte (`ShipSpots.nearCockpit`) e senta num assento invisível (`ShipAscent.sitPilot`), que é o que `ShipPilots.pilotOf` procura. Os outros passageiros ficam em pé, como no S3.
- **Reuso.** `RocketToYardJob` continua fazendo a conversão (blocos, NBT, mB, romaneio, perdas). O overload sem estado (`flight == null`) é o da conversão de teste do S3, sem mudança de comportamento.
- **Testes.** `ShipAscentTest`: o gatilho dispara uma vez só e só para nave voando; o estado de voo copia posição, velocidade, atitude, spin e acelerador (0, meio e cheio) sem mudar de referencial.

**Acelerador e SAS na troca** (decisão do usuário, 26/11/2026; substitui a anterior, de chegar com o acelerador em 0). A nave chega ao
estaleiro com o MESMO acelerador da subida e o piloto corta (X) quando quiser: com a saída a 1.500 de altura, chegar sem empuxo deixava só
~28 s para religar antes de cair de volta (docs/PLANO_LOD_PROPRIO.md, item 3b).

- **Cliente.** A alavanca do piloto no assento novo começa no acelerador do estado da nave; se o assento chega antes do primeiro estado,
  `ShipPilot` não manda comando até ele chegar (teto de 40 ticks, para a nave sem voo), senão o primeiro pacote zeraria o motor.
- **Sem piloto no assento** vale a regra de `ShipControlState`: os giros caem depois de 20 ticks e o motor é cortado depois de 600 (30 s).
- **Durante o job** (entidade → blocos) a entidade fica congelada: sem empuxo, sem gravidade, sem gasto; o voo virtual parte do estado do
  instante da troca no mesmo tick em que o job termina. Um comando dado nessa janela se perde.
- **Combustível.** Os mB dos tanques são iguais aos da entidade no instante da troca e baixam daí em diante enquanto o motor estiver ligado.

**SAS horizontal** (`AttitudeMath.SasMode.HORIZONTAL`, no fim do enum para não mudar os números já gravados; ciclo da tecla T: desligado →
estabilizar → prógrado → retrógrado → horizontal). O nariz vai para a horizontal local no sentido do movimento (`v − (v·û)û`, com `û` radial
para fora do corpo dominante); na subida vertical, sem componente horizontal, segura a atitude. Vale para o foguete (`FlightMachine`) e para a
nave (`ShipFlight`). É o modo de circularizar: o prógrado, numa queima longa longe da órbita circular, sobe o apoastro e abre a órbita.

**Autoteste `shipascent`** (19 verificações, 0 falhas sozinho; 22 na regressão): a nave de teste tem uma coluna extra de tanques (59 blocos,
32 tanques). A conversão começa em ~5.000 blocos; no estaleiro: blocos, baú e mB iguais, coluna formada, entidade removida, piloto sentado na
ponte, voo virtual ligado com o acelerador da subida (desde 26/11/2026; antes, 0) e estado coerente com a entidade. Depois, a circularização no voo virtual, com o SAS horizontal e o
acelerador cheio a partir de metade da duração estimada antes do apoastro, até a periapse passar da altitude de entrada + 300 blocos:

| | apoapse (altitude) | periapse (altitude) | velocidade |
|---|---|---|---|
| depois da troca | 6.044 | −51.935 | 71,7 b/t |
| depois da queima | 43.449 | 4.335 | 94,9 b/t |

A queima gastou 17.500 dos 37.000 mB. A órbita fica excêntrica porque cada tick de queima cheia muda ~1 b/t; um corte
proporcional perto do alvo deixaria a órbita mais redonda. Apoapse e periapse de `Orbit` são distância ao centro; o teste e os logs mostram
altitude (menos o raio).

**Tremor do céu** (`ship`, "sem tremor no giro", limite de 15% mantido): a medida descarta quadros com intervalo acima de 3× a mediana
(quadros que o sistema atrasou) e registra os intervalos. Sob a carga da regressão: mínimo 4,2 ms, mediano 8,5 ms, máximo 67,0 ms, 7 quadros
descartados, desvio máximo 0,3%. Antes, um quadro atrasado bastava para dar 30,9% e falhar.

**Regressão** (`./gradlew regression`, 3 clientes em paralelo, 8 min e 27 s, `BUILD SUCCESSFUL`):

| trecho | passou | falhou |
|---|---|---|
| ship | 30 | 0 |
| shipflight | 30 | 0 |
| shipconvert | 151 | 0 |
| shipground | 16 | 0 |
| shipascent | 22 | 0 |
| multiblock | 169 | 0 |

**Prints** (`art/_work/shipascent_prints/`): `sa_1_chao`, `sa_1b_montada`, `sa_2_subindo`, `sa_3_estaleiro`, `sa_4_ceu_virtual`. O estaleiro
é escuro por dentro (sem luz do céu, item 4.4) e o `sa_4` não mostra o céu virtual com clareza.

**Não verificado / limitações**

- Só o piloto senta; os passageiros extras ficam em pé. O assento do piloto é uma entidade invisível criada na hora, não um bloco `ship_seat`.
- A volta estaleiro → foguete (`ship torocket`) usa o snapshot de antes da subida; não testado depois da subida.
- Caminho de falha da subida (job cancelado no meio) não exercitado.
- O SAS horizontal no foguete só tem teste unitário; a missão Terra→Lua→Terra (`-PshOnly=mission`) continuou completa depois da mudança (Δv total 264 b/t, pouso suave), mas não usa o modo novo. Não testado por um jogador em jogo.

## Resultado da fase 2b (parte 1, descida e pouso: só código e testes unitários)

**Feito** (pacote `com.spacehorizons.ship`, teste `ShipDescentTest`; o autoteste fica para a parte 2):

- **Gatilho da descida** (`ShipDescent.decide`, `ShipFlightTicker.descent`). A nave do voo virtual, abaixo da altitude de entrada (`Zones.enterAltitude`, 4.000 na Terra) e descendo, vira entidade na dimensão do corpo quando a dimensão consegue receber: o MESMO critério do foguete, `ZoneSwitch.canEnter` (até 1.200 blocos sobre o terreno com horizontal até 25 b/t, ou à força abaixo de 600). Vale uma vez só (`Live.descentStarted`).
- **Conversão do estado** (`ShipDescent.plan`): posição e velocidade de coordenadas pelo `FrameBridge.toDimension` e `coordinateVelocity`, o voo (`FlightMachine.Snapshot`, com a atitude de estilo foguete, o giro, o SAS, o acelerador e o combustível do instante) entra na entidade por `RocketFlight.setSnapshot`. A entidade nasce com `isShip()` e `nozzlesDown` do NBT do estaleiro.
- **Estaleiro**: `YardToRocketJob(…, descending = true)` lê a caixa, monta o retrato, confere o romaneio e só então cria a entidade, como na volta normal; depois leva os jogadores, remove os blocos em lotes e destrói o registro (libera a célula). `startDescent` entra na fila de `ShipConversions`.
- **Tripulação** (D4): ~~com alguém em pé dentro da célula a nave NÃO desce~~ (REMOVIDO na fase 2e, frente 2: quem está em pé desce junto, em pé, e entra no convés da entidade na mesma posição relativa; `YardToRocketJob.movePeople`, `pendingDeck`). Sem dimensão do corpo no mundo: aviso `descent_no_body` e segura.
- **Física**: `ShipFlight.advance` é o passo sem o chão; `step` continua com o chão (os testes da fase 1 não mudaram). O voo do servidor usa `advance` e segura a nave só nos casos acima.
- **Testes** (`ShipDescentTest`, 4 casos): decisão do tick (uma vez só, recusa com tripulante, espera de dimensão, START), `mayDescend`, o critério de descer (abaixo da entrada, descendo, `canEnter`), e a ida e volta virtual → dimensão → virtual sem perda.

**Decisões**

- O gatilho é o critério de entrada do foguete (`canEnter`), e não só a altitude de 4.000 do enunciado: a 4.000 com 70 b/t de horizontal a dimensão do corpo não carrega o terreno (a regra que o foguete já segue). A nave voa no espaço freando até cumprir o critério, e a descida começa ao cruzá-lo.
- *(Obsoleto desde a fase 2e, frente 2: a recusa por tripulante em pé caiu.)* A nave só é segurada quando há tripulante em pé. Sem tripulante ela nunca é segurada no chão da fase 1, senão nunca desceria.
- Enquanto a caixa é lida (estado `EMPTYING`), a nave continua voando: o estado da entidade é o do instante da escrita, e não o do disparo (senão o atraso de leitura, alguns ticks a 70 b/t, deslocaria a nave centenas de blocos).
- A nova entidade NÃO é congelada na fase de remoção dos blocos: o voo dela segue (o mesmo tempo de leitura e remoção não pode atrasar a queda).
- Se a conversão falha antes de tirar a nave do estaleiro, `descentCancelled` solta a descida e a nave tenta de novo (ticks seguintes).
- **Pouso e desmontagem**: reaproveitados sem código novo. O pouso é o do foguete (`FlightMachine` → `LandingRules.contact`, pouso suave ou batida). A desmontagem é `RocketLanding.land` (acionada pelo controle de foguete, `FLAG_DISASSEMBLE`, ou pelo comando `rocket disassemble`), que usa o retrato da entidade, então os blocos, block entities e o combustível da nave voltam como no foguete. Como o piloto, ao descer, senta na entidade do foguete (não no `ShipSeatEntity`), os comandos dele passam pelo caminho do foguete. NÃO verificado no jogo.

**Limitações (ficam para depois)**

- D6 (pouso de barriga ou trem de pouso) e D7 (caixas de destroços na batida) não entraram na fase 2b: a batida era a do foguete (blocos viram itens). *(D7 entrou depois: ver "Resultado: caixas de destroços (D7)".)*
- O tripulante só é checado no gatilho e no tick de voo: quem entra em pé durante a leitura da caixa é levado para a entidade (`movePeople`), não recusado.
- Enquanto faltam chunks no ponto de chegada, a nave é segurada sem andar (com ticket de carga repetido a cada tick); o tempo de espera depende da geração da dimensão do corpo.
- O retrato da descida tem os limites do retrato do foguete depois dos multiblocos (até 8.192 blocos numa caixa de 128×256×128); naves maiores que isso não descem.
- O relógio do ponto de chegada é o do início do tick da descida, com um tick de erro no máximo.

**Ganchos para o autoteste (parte 2)**

- Forçar a descida: `ShipFlightTicker.devtestSetState(shipId, state)` pode pôr uma órbita baixa e descendente (altitude abaixo de 4.000, `v` apontando para o centro, horizontal até 25 b/t, ou abaixo de 600 de altura); com `ShipFlightTicker.applyControl` o piloto pode frear.
- Saber que virou entidade: `ShipRegistry.byId(id) == null` (a nave saiu do registro e a célula foi liberada) e uma `RocketEntity` com `isShip()` na dimensão do corpo (`ShipDescent.plan` tem o destino); o `YardToRocketJob` loga `[ship-conv] … foguete recriado em …`.
- Pouso e desmontagem: `RocketEntity.flight().mode() == LANDED` depois de `SOFT_LANDING` (log `Foguete pousou suave em …`); desmontar com `RocketLanding.land(level, rocket)` ou o comando `rocket disassemble`.
- *(Obsoleto desde a fase 2e, frente 2: a recusa por tripulante em pé caiu.)* Tripulante em pé: um jogador dentro da célula sem `getVehicle() instanceof ShipSeatEntity` recusa a descida (chat `descent_refused`), e o voo da nave fica acima de 4.000.

**Verificado**: `./gradlew build` passa (compilação, testes unitários e demais tarefas). O jogo não foi aberto nesta parte.

**Falta testar no jogo**: a descida inteira (estaleiro → entidade → pouso → desmontagem → remontagem pela ponte), o caminho do piloto sentado na entidade (controles e a saída pelo `FLAG_DISASSEMBLE`), a recusa com tripulante em pé, e o tempo de espera de chunks em outra velocidade.
## Resultado da fase 2b (parte 2, autoteste órbita → descida → pouso → blocos no chão)

**Autoteste `-PshOnly=shipdescent`** (`client/devtest/ShipDescentDevtest`, na regressão padrão): a nave de teste do `shipascent` (com
a coluna extra de tanques) é montada no chão, sobe, entra no estaleiro e circulariza; uma "foto" do retrato no chão (estado de cada bloco,
NBT do baú, mB) fica guardada. Depois a nave virtual é posta a 1.000 blocos de altitude, descendo a 5 b/t, sem horizontal em relação ao
chão e com o nariz para cima (`ShipFlightTicker.devtestSetState`; a desorbitação de verdade, uma queima retrógrada saindo da órbita,
ainda não é exercitada). O piloto da missão do foguete assume na fase `EARTH_LANDING` (`MissionDevtest.goFrom`). Última rodada, dentro
da regressão paralela: **40 verificações, 0 falhas**:

- descida única; nave fora do `ShipRegistry`; `RocketEntity` com `isShip()` na `minecraft:overworld` a 18 blocos do ponto esperado
  (o estado avança no tempo da leitura da caixa); piloto sentado nela; caixa do estaleiro vazia;
- retrato da entidade: 59 blocos, a mesma grade, as mesmas 33 entidades de bloco (NBT igual tirando o combustível dos tanques) e
  os mB iguais ao combustível da nave no começo da descida (20.125 mB);
- pouso no motor: contato a −0,80 b/t na vertical, 0,00 na horizontal, 0,02° de inclinação (limites 1, 0,5 e 15°);
- desmontagem (`RocketLanding.land`, girada 1 quarto de volta): os 59 blocos de volta, cada um igual à foto girada; baú com os 30
  itens; mB dos tanques iguais ao combustível da nave no pouso (15.771 mB); nenhum item solto em volta; nenhuma nave no registro.

**Bugs achados e corrigidos no caminho**

- **Assento do piloto na ponte** (da fase 2a-ii): o assento invisível posto ao lado da ponte na subida conferia o bloco `ship_seat`
  embaixo e sumia em 5 ticks; o piloto ficava em pé e a descida era recusada (D4). Agora é um assento "livre" (`ShipSeatEntity.free`),
  que só some vazio; o `shipascent` confere o piloto sentado 100 ticks depois da troca.
- **Taxa do relógio**: o autoteste roda com `advance_time` desligado, relógio parado, e o voo usa então taxa 0 (o chão não gira na
  física). A descida (`ShipDescent.local`, critério e posição de chegada), o piloto da missão (pouso no motor) e o **arrasto do ar no
  `FlightIntegrator`** usavam taxa 1 fixa: o ar "girava" com o chão parado e empurrava o veículo ~18 b/t para o lado. Agora todos usam
  a taxa medida pelo voo (`ShipFlightTicker.Live.rate`, `FlightIntegrator.step(…, clockRate)`). Com o relógio andando a taxa é 1 e
  nada muda.
- **Menu de pausa no autoteste**: em um jogador a pausa para o servidor; a espera de um marco do voo agora fecha o menu.
- **Acelerador depois do piloto de teste**: ao terminar, o piloto da missão deixava o último acelerador na entidade, e a nave, com
  empuxo de sobra, decolava de novo do chão e batia. O laço do teste zera o acelerador.
- **Log da descida**: mostrava o ponto da subida em vez de onde a entidade nasce.

**Piloto do pouso sem paraquedas** (`MissionPilot`): sem paraquedas e abaixo de 3.000 blocos, a descida da Terra usa o pouso no motor
da Lua, com frenagem planejada a 20% do empuxo máximo (45% na Lua) e toque mirado a 0,3 b/t (0,55 na Lua). A missão Terra→Lua→Terra
continua igual (Δv total 263,9 b/t, pouso de paraquedas).

**Regressão** (`./gradlew regression`, 3 clientes, 9,3 min): ship 30/0, shipflight 30/0, shipconvert 151/0, shipground 16/0,
shipascent 23/0, shipdescent 40/0, multiblock 169/0.

**Limitações**

- A desorbitação real (queima retrógrada saindo de órbita fechada até a atmosfera) não é testada: a descida começa de um estado posto.
- A nave chega à atmosfera com a atitude da órbita; o teste põe o nariz para cima, porque a nave gira devagar.
- Na desmontagem girada, colunas de tanques vizinhas podem se reagrupar de outro jeito (duas 2x2x4 viram uma 2x3x4 e uma 2x1x4): os
  blocos e o combustível total são os mesmos, mas a divisão das estruturas muda.
- O pouso no jogo de verdade (jogador pilotando, tecla de desmontar) não foi testado; os passageiros extras continuam fora.

## Resultado da fase 2d (22/10/2026): outras naves e foguetes vistos de dentro e do espaço

**Feito** (lógica pura em `space/vessel`, servidor em `ship/Vessel*`, cliente em `client/space/Vessel*`; testes `Vessel*Test`):

- **Rede.** `VesselSync` (servidor) manda a cada 4 ticks (5 Hz) a quem está na dimensão de espaço, num foguete estacionado nela ou numa nave do estaleiro o estado dos OUTROS veículos (`VesselStatePayload`): id, tipo, versão do casco, raio, posição absoluta em E (double), atitude local, velocidade e giro. Escolha por distância (`VesselSelector`): os 8 mais próximos dentro de 20 km (a ponta do casco decide), sem o veículo do próprio observador. Veículos: naves com voo vivo (`ShipFlightTicker`) e foguetes `isVirtual` na dimensão de espaço. Quem olha de onde: dentro da nave, a posição virtual dela; no foguete, `RocketFlight.spacePosition`; livre, a posição do jogador.
- **Casco sob demanda.** Dentro de 5 km o cliente pede o casco (`VesselHullRequestPayload`); o servidor só responde sobre veículos que mandou àquele jogador, um por tick, e envia em partes (`VesselHullPartPayload`, `PortraitParts.split` e `Receiver`). O casco é ESPARSO (`VesselHull`/`VesselHullBuilder`): só as células que tocam o ar exterior (enchente a partir da borda; interior fechado some), cor por célula pela cor de mapa do bloco, deflate; passa de 60.000 células, a grade engrossa (células de 2, 4 ou 8). Casco da nave: lido dos blocos do estaleiro (só com a caixa carregada), refeito se tiver mais de 5 min quando pedido; do foguete: do retrato.
- **Desenho.** `VesselRenderer`, depois dos corpos (`AfterSky`), com pipeline e shader próprios (`space/vessel`): cor chapada por bloco, luz do sol único (normal da face por derivadas), profundidade própria. Posição relativa em double: `VesselPose.relative` leva `r_outro - r_meu` para os eixos locais do observador (`M_Oᵀ·Δ`) e a rotação do modelo é `M_Oᵀ·M_V` (atitude composta; `M = LOCAL_TO_SPACE·R(ql)` vale para o observador de nave e para o veículo). Entre pacotes: ajuste quadrático das três últimas posições e giro constante. Sem casco ou longe, impostor (caixa do tamanho do veículo, nunca menor que 2 pixels).
- **Testes unitários** (`space/vessel`, 30 casos): transformação relativa e atitude composta (coincide com `SkyObserver.forShip`), extrapolação, seleção por distância e raio, casco (enchente, furo, grade grossa, codec, recusa de entrada ruim e de pacote que se expande), malha, pacotes.

**Autoteste `-PshOnly=shipsee`** (`ShipSeeDevtest`, `AutoTest.shipSeeScenario`): nave de teste em órbita; foguete de 4.003 blocos (26x28x26) estacionado perto dela na mesma órbita (`/spacehorizons vessel rocketboard 1 0 60 -300`, comandos de dev `vessel freeze|yaw|list`; o `freeze` zera a velocidade dos veículos a cada tick para a geometria não andar entre os dois quadros). Cada visada: um quadro sem os veículos e um com eles; a caixa do que mudou, em pixels, contra a caixa calculada projetando todos os vértices do casco do alvo com a MESMA câmera do quadro e o estado do servidor. **24 verificações, 0 falhas.** Números (largura x altura em px, 2560x1369, FOV 90):

| visada | ângulo ao centro do olhar esperado / medido | caixa esperada | caixa medida | erro do centro |
|---|---|---|---|---|
| B1 do foguete, vê a nave (3ª pessoa) | 36,37 / 36,42 graus | 172,5 x 138,1 | 172 x 137 | (1,4; 2,4) |
| B2 idem, outro lado | 40,81 / 40,88 | 198,8 x 149,8 | 198 x 149 | (-2,4; 2,5) |
| C1 livre, vê a nave (192 blocos) | 0,53 / 0,59 | 96,0 x 200,9 | 95 x 200 | (0,4; -1,3) |
| C2 livre, vê o foguete (199) | 0,08 / 0,07 | 118,8 x 135,1 | 118 x 134 | (-0,4; 1,4) |
| C3 livre, foguete fora do centro | 14,70 / 14,41 | 125,2 x 134,7 | 124 x 134 | (-3,3; 1,2) |
| A1 da nave, foguete pela janela da proa (228) | 0,18 / 0,45 | 85,1 x 103,4 | 84 x 103 | (-0,7; -3,2) |
| A2 idem, olhar 6,5 graus ao lado | 6,52 / 6,42 | 87,5 x 105,5 | 86 x 105 | (0,0; -3,1) |
| A3 nave girada 90 graus: foguete no leste (janela lateral) | 0,18 / 0,42 | 85,1 x 103,4 | 84 x 103 | (-0,4; -2,8) |
| A4 girada mais -50: nordeste | 0,18 / 0,45 | 85,1 x 103,4 | 84 x 103 | (-0,4; -3,2) |

Também verificados: cada observador recebe só os OUTROS (o piloto do foguete só a nave, a nave só o foguete, o livre os dois); casco da nave (6.680 células, caixa 32x20x56) com 189 bytes, varredura de 27 ms; 27 pacotes de estado em 111 ticks (5 Hz). A posição relativa vem dos eixos da nave: com o foguete posto a (0, 60, -300) no estaleiro e a nave girada de 90 graus, ele aparece no lado leste e a caixa na tela bate. `ship` 30/0, `shipflight` 30/0, `shipconvert` 151/0.
- Em 27/11/2026 (`F3.M1.T10`), `shipsee` rodado 2x sozinho deu `24/0` nas duas (C1 largura `82.0` contra `71.0` px e `82.0` contra `74.5` px), sem reproduzir a falha de `87.0` contra `70.3` px.
- Em 27/11/2026 (`F3.M1.T12`), na ponta atual o `shipsee` falhou `23/1` (C1 largura `83.0` contra `71.8` px, limite `82.98` px) e em `dba32e2` deu `24/0` (`80.0` contra `72.6` px). Causa: `ShipSeeDevtest.evaluate` usava `diff(...)` em vez de `diffLargest(...)`, incluindo pixels isolados (estrelas que tremem/andam entre o quadro base e o quadro com a nave dentro da margem de 8 px). Trocado para `diffLargest(...)` (maior componente conexo); `shipsee` deu `24/0` 3x seguidas (C1 largura `74.0` vs `74.5`, `69.0` vs `70.2`, `75.0` vs `74.5` px).

**Decisões e limites**

- O casco é de cor chapada por bloco (cor de mapa), não o `PortraitMesh` com textura do atlas: o `PortraitMesh` precisa do pipeline de entidades do vanilla (`submitCustomGeometry`), que não roda no estágio do céu, e longe a textura não se distingue. Foguetes e naves usam o mesmo casco esparso; o `RocketMeshCache` não é usado para os outros veículos.
- Sem paralaxe da câmera: o céu todo é visto do ponto virtual do veículo (o pivô: centro da caixa), como já era o dos corpos. Um observador a 10 blocos do pivô vê um veículo a 300 blocos deslocado até ~2 graus em relação à posição física.
- O foguete só é desenhado para os outros enquanto `isVirtual`; o piloto automático do jogador (`fly`) não recebe os outros veículos. Os veículos aparecem por cima dos corpos sem teste de profundidade contra eles (a 20 km da Terra nunca fica atrás dela).
- Não verificado: servidor dedicado e vários jogadores; tremor entre pacotes com o veículo em órbita real (o autoteste congela os veículos para medir a geometria; o ajuste quadrático só tem teste da conta, não medida de quadro a quadro); impostor além de 5 km e a inclusão do estado a 20 km só por leitura de código.
- No autoteste a distância entre nave e foguete, pedida a 306 blocos, saiu 228: a nave anda 60 blocos por tick até o `freeze` pegar e o foguete fica retido na chegada. A conta usa as posições reais do servidor.

## Resultado da fase 2c (27/10/2026): EVA perto do casco e jogador livre ligado à nave

**Feito** (núcleo puro em `ship/eva/EvaLink`, correia em `EvaTransfers`, rede em `EvaSetup`, cliente em `client/eva/EvaClient`; testes em `EvaBridgeTest`):

- Estaleiro: a EVA vale fora das caixas, com gravidade zero e o jato do traje (`EvaJet`: impulso com inércia, sem atrito, limite de 0,5 b/t, 1 unidade de oxigênio do tanque por tick com impulso). Saída a mais de 48 blocos do casco (`EvaZones.RADIUS`), volta a menos de 44 (histerese), com 20 ticks mínimos entre trocas.
- **Jogador livre ligado à nave**: no espaço, a menos de 512 blocos do centro da caixa (`EvaZones.FREE_RADIUS`), a posição e a velocidade do jogador são relativas à nave, nos eixos do estaleiro (`rel`, `relVel`). A posição no espaço é `pose da nave + atitude·rel` (`EvaLink.Frame.at`), e a volta é a inversa exata (`Frame.relative`). A correia usa o mesmo par nos dois sentidos: estaleiro→espaço leva o `rel` do estaleiro sem passar por velocidade absoluta; espaço→estaleiro devolve o `rel` guardado.
- **Quem manda**: o cliente integra o jato e a deriva em `rel` a cada tick e põe o jogador na pose da nave extrapolada ao tick atual. O servidor guarda o `rel` que o cliente manda (`EvaJetPayload`, a cada tick ligado), confere com `EvaLink.accept` (a velocidade relativa sobe no máximo pelo jato por tick, e o deslocamento do tick é a velocidade que ainda pode dar; acima do limite corta, não recusa) e põe o jogador em `pose + atitude·rel` no fim do tick. O pacote de movimento de quem está ligado é descartado (como no convés, `mixin/travel`).
- **Pose no cliente**: o servidor manda a pose inteira (órbita, relógio, taxa, atitude, giro, proa) a cada tick ligado (`EvaLinkPayload`). O cliente extrapola `k` ticks (`k` = ticks desde o pacote, em geral 0 ou 1) pela propagação analítica (`Kepler`, sem empuxo) e gira a atitude pelo giro, como o controle de atitude faz.
- Ordem no tick: a correia roda por último (`EvaSetup`, prioridade `LOWEST`). Sem isso, a posição do jogador saía da pose do tick anterior, e a nave (80 b/t) ficava dezenas de blocos à frente na leitura seguinte.
- Comando do jato: as teclas são do mundo, e o jato é nos eixos do estaleiro. `EvaLink.Frame.worldToYard` faz a conversão (a parte linear da conversão é uma rotação, então a inversa é a transposta). Antes disso o WASD empurrava o relativo no eixo errado.

**Números medidos** (`./gradlew runClientTestShipeva`, final: 22 verificações, 0 falhas):

- Deriva solta no espaço, 60 ticks: erro de posição relativa 0,0000 bloco, variação da velocidade relativa 0,00000 b/t.
- Correia, chegada no espaço (mesmo tick): distância ao centro da nave 67,498 contra 67,383 do estaleiro (erro 0,115 bloco); distância ao centro igual a `|rel|` (erro 0,000); velocidade relativa 0,1004 contra 0,1000 b/t.
- Correia, volta ao estaleiro: distância ao centro 60,127 no espaço contra 59,874 no estaleiro (erro 0,253 bloco).
- Cliente contra servidor (uma amostra, com o relativo em 69 blocos): `|rel|` do cliente 69,31 contra 69,23 do servidor (diferença de um tick de deriva, ~0,1 b/t).
- Teste unitário: o relativo vai ao espaço e volta com erro menor que 0,01 bloco e 1e-6 b/t; a conversão é isométrica com o relógio parado (taxa 0) e em outro relógio; a extrapolação do cliente bate com a nave propagada (erro 0 sem empuxo, em 5 e em 200 ticks).

**Posição virtual da EVA ligada (revisão da 2c, 27/10/2026)**: a versão anterior punha a ENTIDADE do jogador em `pose da nave + atitude·rel`. A nave anda ~80 b/t na dimensão de espaço, que gira, e o jogador ligado andava junto: em segundos chegava a centenas de milhares de blocos, e o cliente caía com `IllegalArgumentException` em `LongAVLTreeSet.subSet` (`Entity.collide`). Agora segue o foguete estacionado (`RocketEntity.virtualSpacePosition`):

- **Entidade** na âncora da ligação (`EvaLink.Anchor`): `origem + ex·x + ey·y + ez·z`, onde `(x, y, z)` é o relativo e `ex, ey, ez` a imagem dos eixos do estaleiro na dimensão, tomada na ligação e fixa dali. Assim a entidade anda só o que o jogador anda em relação à nave.
- **Posição virtual** (céu, desenho dos veículos e observador do `VesselSync`): `pose da nave + atitude·rel` (`EvaLink.Frame.virtualAt`), com a pose extrapolada ao tick (`EvaClient.virtualPosition`, `ShipView.positionInSpace`, `EvaTransfers.virtualPosition`).
- **Solto** (fora de 512 blocos, ou a nave parou de voar): o jogador fica parado na posição da entidade, com velocidade zero no espaço. A velocidade da órbita não é herdada. Volta ao estaleiro usa `rel` direto, como antes.
- **Teletransporte enquanto ligado** (comando, outro sistema): salto de posição maior que 1 bloco solta a ligação; e salto maior que o limite do jato num tick não entra como velocidade (senão o relativo nascia com centenas de milhares de blocos por tick).

Números: `shipeva` F2 (600 ticks ligado, solto no espaço, nave andou 48.199 blocos na dimensão): entidade a 64,95 blocos da âncora (limite 600), 0,11 bloco do ponto que o relativo manda, distância virtual 139,898 contra `|rel|` 140,003 (erro 0,105). Teste unitário `ancoraMaisRelMantemAEntidadeLimitadaEAVirtualEAPoseMaisAtitude`: a entidade anda só `|rel − rel0|` em 200 e 2.000 ticks; `virtual − nave = yardToWorld(rel, rel)` com erro menor que 0,01 bloco.

**Maré (linearizada, não integrada)**: o jogador a `d` do centro sente `2·GM·d/r³` a mais que a nave. Medido na órbita de teste da Terra (30 mil blocos de altitude): 3,7e-4 b/t² a 512 blocos (deriva de ~7 blocos em 200 ticks sem jato) e 3,4e-5 b/t² a 48 (~0,7 bloco em 200 ticks). Decisão: a deriva fica linear no relativo, como jogabilidade pede.

**Limitações e não verificado**:

- Margem de 48 blocos sem tickets de chunk próprios: a EVA no estaleiro usa os tickets que já existiam; não medi carregamento de chunks na margem.
- Raio de ligação de 512 blocos: a maré acima (7 blocos em 200 ticks a 512; 0,7 a 48). Fora do raio o jogador é o livre de sempre (velocidade absoluta), sem compensação.
- Precisão do cliente com empuxo: não medida. Sem empuxo a extrapolação é exata; com empuxo, o erro esperado é da ordem de metade da aceleração do motor vezes `k²` (com `k` de 0 a 1), estimado e não medido.
- Só um jogador: sem teste de servidor dedicado nem de dois clientes em EVA.
- O autoteste `shipsee` falhava em C1 antes desta fase. Com a posição virtual, C roda até o fim (sem a exceção do `LongAVLTreeSet`); só C1 (a caixa do foguete na tela, visto da nave livre) segue falhando, a pendência de antes.

## Fase 2b, parte 2 (28/10/2026): corte proporcional e desorbitação. Resultado parcial

- **Feito e testado**: a lei do corte proporcional (ProportionalBurn: acelerador = Δv restante / (aceleração cheia × folga), sem passar do
  alvo, convergência e estimativa de duração). ProportionalBurnTest 6/6. Ainda não ligada a nenhum roteiro.
- **Não feito**: a circularização com o corte proporcional NÃO fecha a órbita no shipascent. Medido (3 rodadas): a queima começa no
  apoastro, mas o apoastro se afasta (6.060 -> 9.600 -> 62.000 blocos em 50 ticks) e a órbita abre (excentricidade 1,01 contra 0,26
  antes). A lei mira circ(apoastro) - v(apoastro) com o apoastro corrente, que foge enquanto a queima está ligada. Folga de 10 e de 3
  ticks: mesmo resultado. O código de integração ficou fora do commit (WIP em desorbita-wip.patch, na pasta de trabalho do agente).
- **Desorbitação**: não implementada nem medida; depende da circularização, que ainda não fecha.
- **Mantido**: o shipascent e o shipdescent seguem como antes (partem do estado posto a 1.000 blocos).

### Tentativas de circularização (28/10/2026, depois do commit da lei)

- Apoastro como alvo (vcirc(ra) - v(ra)), queima começando 34 ticks antes do apoastro: o apoastro salta (6.060 -> 3,9 milhões).
- Mesmo alvo, queima começando no apoastro: o apoastro ainda foge (6.100 -> 62.000 em 50 ticks), excentricidade 1,01.
- Alvo no raio atual (vcirc(r) - h/r), folga 3 ticks, parada com v radial pequena: a órbita fica ligada e a excentricidade cai de 0,26 para
  0,037 (apoastro 10.192, periastro 2.090 blocos de altitude), mas a queima para antes de fechar; critério < 0,01 não atingido. Parada
  por |Δv| pequeno ainda termina em 0,037 (ver log do shipascent). O código dessa rodada ficou em
  circ-raio-atual-wip.patch (pasta de trabalho do agente), fora do commit, porque o shipascent falharia.
- Desorbitação: não medida.

### Tentativa com a lei do periastro (28/10/2026, depois do commit da lei)

- Feito e testado sem o jogo: `HorizontalBurn` (direção horizontal que segura a altitude, compartilhada com o `MissionPilot`) e o acelerador `clamp((alvo − periastro)/escala, 0,15, 1)`. `HorizontalBurnTest` integra a queima no apoastro com `FlightIntegrator` (e 0,26 cai abaixo de 0,008 sem a altitude cair mais de 2%).
- Medido no `shipascent` (2 rodadas com o SAS em estabilizar e o empuxo manual): o erro de proa no coasto ficou em 0,11 grau com o sinal certo do comando (com o sinal trocado ia a 180 graus). Mas a queima não fecha a órbita: no começo o periastro está 45 mil blocos abaixo do apoastro (a órbita da subida passa dentro do planeta), o acelerador fica cheio, a excentricidade cai a 0,034 e depois sobe; o apoastro foge (6.000 -> 364.000 blocos) e a órbita abre (e 1,05). Com escala de 400 e de 30.000 blocos, o resultado é o mesmo. Critério e < 0,01 não atingido; `runClientTestShipascent` com 4 falhas, não commitado.
- Desorbitação: não implementada nesta rodada (depende de uma órbita fechada que a circularização ainda não entrega). O rascunho do retrógrado e da queima até a entrada ficou fora do commit.
- Próximo passo sugerido: a queima começar com o periastro já acima da superfície (por exemplo, circularizar com a lei de Δv do primeiro corte, ou checar a órbita da subida antes da troca).

### Alvo congelado da queima (28/10/2026, depois da tentativa acima)

- `CircularBurn` (puro, com teste): o alvo do periastro é o apoastro do começo da queima menos 0,5%, congelado; o acelerador é clamp((alvo − periastro)/escala, 0,15, 1), com a escala = distância inicial ao alvo; para por e < 0,008, por e subir 0,002 acima do menor visto, ou pelo periastro no raio atual menos a margem. `HorizontalBurnTest` 2/2 (queima passando do circular para com o motor e e < 0,01 + altitude).
- Com a lei no shipascent (sinal do comando corrigido, SAS em estabilizar): e 0,26 -> 0,0176 (apoastro 9.299, periastro 5.375 blocos de altitude), a queima para pela subida de e. Critério e < 0,01 NÃO atingido: a proa fica até 35 graus do empuxo durante a queima (o empuxo muda rápido com a velocidade radial do periastro interno). Patch (fora do commit): scratchpad ascent-circularlaw.patch.
- O recálculo do alvo a cada tick NÃO reproduz a fuga do apoastro no teste puro (e cai a 0,0079); a causa no jogo não foi confirmada.
- Desorbitação: não implementada (sem órbita fechada abaixo de 0,01).

### Desorbitação a partir da órbita fechada da subida (28/10/2026)

- Ponto de partida: a órbita que a circularização deixa (e 0,0176, apoastro 9.299 e periastro 5.375 blocos de altitude, 21.225 mB de combustível). Nenhuma troca de órbita feita.
- Queima retrógrada no apoastro, com o alvo do momento angular recalculado a cada tick (periastro em 0,8 da altitude de entrada): 56 ticks, periastro 5.375 -> 1.005 blocos, 1.005 mB gastos. O periastro entra no alvo, mas a velocidade horizontal ainda é alta: a nave bate a 19,6 b/t (dano 2.404 PV, 59 blocos viram itens). Não passa do critério de entrada (horizontal até 25 b/t na altitude de entrada), que é o que a descida exige.
- Com o alvo do rascunho (horizontal de 20 b/t ao cruzar a altitude de entrada), a queima gasta todo o combustível (21.225 mB) em 35 ticks sem chegar lá: a nave não tem Δv para descer desta órbita com o combustível que sobra da subida.
- Corrigido no caminho (não commitado): a conversão de nave para a entidade perdia a flag de nave (`setShip(true)` no `YardToRocketJob`); com ela a entidade chega no ponto previsto (desvio 0,0 bloco).
- Não verificado: pouso e desmontagem (a batida interrompe a descida). Patch fora do commit: scratchpad desorbita-wip-3.patch.
- Decisão pendente: combustível cheio no começo da desorbitação (teste), órbita mais baixa antes da queima, ou outro alvo de entrada.

### Desorbitação com reabastecimento e piloto de descida (28/10/2026, rodada seguinte)

- Reabastecida em órbita, como um jogador faria (só no teste): 128.000 mB no começo da desorbitação. A queima retrógrada gastou 3.593 mB em 56 ticks (periastro 5.375 -> 1.005 blocos, alvo 960).
- Piloto de descida (`MissionPilot.earthEntry`, fase EARTH_ENTRY, a mesma do pouso da Terra) ligado à nave convertida: não rodou. O autoteste não viu a nave na overworld depois da conversão (a checagem ficou com nenhuma nave em 20 mil ticks); a nave bateu a 24,5 b/t no ponto previsto (dano 3.744 PV). O motivo (tempo entre a conversão e a entidade aparecer na lista da overworld) não foi achado.
- Não verificado: pouso, desmontagem, NBT e combustível da descida.
- Patch fora do commit: scratchpad desorbita-wip-4.patch.

### Desorbitação real: resultado final (28/10/2026)

- **Diagnóstico do "nave não vista"**: a entidade existia. A conversão estaleiro -> entidade cria a nave na overworld cerca de 100 ticks de job ANTES de a nave sair do `ShipRegistry`; o autoteste só procurava depois da saída do registro e, nesse intervalo, a nave (sem comando) já tinha batido a 24 b/t e sumido. O piloto também nunca rodava porque o cenário religava o `MissionDevtest` só depois do `sd_done`. Correção: o piloto da descida (`ShipDescentDevtest.startPilot`) começa na primeira vez que a entidade `isShip()` aparece na overworld, com `setDevtestPilot(true)`; o desvio de posição é o medido nesse instante; o cenário só espera o marco `end` (pouso).
- **Por que o pouso no motor existente não bastava**: a nave entra na atmosfera (altitude 580) com 35 b/t de velocidade horizontal ao chão e só 0,3 b/t² de empuxo. A descida no motor (`lunarDescent`) limita a frenagem horizontal ao que sobra do empuxo vertical (quase nada) e o nariz ainda precisava girar para cima; a nave bateu.
- **Solução** (`MissionPilot.shipBrake`, só para naves sem paraquedas): prioridade invertida. O empuxo vertical segura uma descida lenta (alvo de 0,5 a 3 b/t conforme a altura) e todo o resto freia a velocidade horizontal ao chão; abaixo de 2,5 b/t a descida no motor assume.
- **Medido** (`shipdescent`, 55 verificações, 0 falhas): queima retrógrada 56 ticks, 3.593 mB, periastro 5.375 -> 1.005 blocos; frenagem horizontal 35 -> 2,4 b/t em ~110 ticks (altura 591 -> 298); pouso em ~218 ticks com velocidade vertical de toque -0,30 b/t, horizontal 0,00, inclinação 0,75 graus; 59 blocos de volta, cada um igual à foto, 30 itens do baú, tanques 67.949 mB iguais ao da nave, nenhum item solto, tripulante no lugar relativo certo (diferença 0,000) e sem dano.
- **Limites**: reabastecimento em órbita só no teste (128.000 mB); a circularização fecha em e 0,0176 (critério da nave < 0,02; < 0,01 não atingido) e o erro de proa chega a 35,8 graus no giro (registrado, não falha); a frenagem horizontal gasta ~46.000 mB (a nave sem paraquedas depende do motor).
- **Batida no pouso (26/11/2026, 46/2 na regressão)**: o chão do piloto de teste (`ShipDescentDevtest.groundY`) só olhava 9 colunas em x, na linha do z da nave, e sem folhas; o casco colide com a copa. No ponto da batida (x 34312) a pegada real era 111 (folhas de selva em z −2) e o piloto usava 99 com os chunks carregados, ou 92 pelo gerador (medido depois, no mesmo mundo; o log da falha não existe mais). Agora vale o topo de todas as colunas a ±48 em x e ±16 em z, com folhas; sem o chunk, o gerador mais 32 blocos. Só o teste mudou. O piloto pode superestimar o chão em dezenas de blocos (33 numa rodada, árvore alta ao lado) e descer esse trecho a 0,3 b/t.

## Céu do piloto: tremor ao pilotar no espaço (31/10/2026)

**Relato** (vídeo do usuário, 876 quadros a 30 por segundo): foguete em voo no espaço, câmera em 3ª pessoa, SAS em Stabilize. O foguete anda suave na tela (menos de 1 px por quadro); estrelas, Terra e Lua tremem JUNTAS 2 a 3 px em relação a ele, com idas e voltas, sobre uma deriva lenta (posição acumulada do céu (-6, 6), (-4, 3), (-5, 4) em quadros seguidos). Como o céu inteiro se move junto, é a rotação (câmera x relógio do céu), não o desenho das camadas.

**Causa confirmada.** Duas fontes de tempo diferentes para a mesma imagem, cada uma com o seu tranco quando o servidor integrado engasga (Distant Horizons, geração de terreno) e recupera os ticks atrasados de uma vez:

1. A câmera gira pela atitude do foguete (`RocketEntity.orientation`). Sem tripulação a pé o cliente não usava a linha do tempo (`POSE_STAMP`, `DeckPoseTimeline`): a cada tick do cliente `attitudePrev = attitudeCur; attitudeCur = attitudeTarget`, o último valor recebido. Medido: o cliente vê 0, 1 ou mais passos de atitude por tick (até 0,157 grau num tick, contra 0,011 grau por tick do servidor).
2. O céu (estrelas, Terra, Lua) é desenhado com o relógio do mundo do cliente (`SpaceSun.clock`), que o servidor corrige a cada segundo. Medido logo depois de uma travessia com o servidor 41 a 473 ticks atrasado: o relógio do mundo saltou +39 ticks num quadro, e a diferença entre o relógio do mundo e o do tick da atitude mostrada chegou a 87 ticks. Com a Terra girando a ~0,011 grau por tick, cada tick de erro é ~0,19 px a 1080p; 10 ticks de erro são os 2 a 3 px do vídeo.

A atitude e o relógio têm de andar juntos (a estrela fica parada na tela quando o SAS segura a atitude inercial: o giro da atitude no referencial da Terra cancela o giro do relógio), e andavam em tempos diferentes.

Hipótese descartada: o SAS oscilando no servidor. A atitude do servidor, registrada a cada tick no `pilotsky`, anda 0,011 grau por tick constante (mínimo e máximo iguais em 700 ticks).

**Correção.**

- Servidor (`DeckCrew.afterRocketTick`): a pose também é marcada (`POSE_STAMP`) quando há alguém SENTADO na nave, não só tripulação a pé. A marca leva o relógio do céu do tick (`POSE_CLOCK`, em milésimos de tick, `RocketFlight.poseClock`).
- Cliente (`DeckPoseTimeline`): cada amostra guarda também a posição real no espaço (em I) e o relógio do céu; `sampleSky` os lê no mesmo instante da atitude. `STALE_TICKS` foi de 10 para 40 (2 s): com 10 ticks, um engasgo do servidor de 0,6 s desligava a linha do tempo, e o céu e o casco trocavam de fonte a cada engasgo (medido: 2,0 px no `pilotsky` com 600 ms de engasgo a cada 80 ticks, 1ª pessoa); segurando a última pose, o foguete e o céu param juntos e voltam juntos.
- Céu (`client/space/PilotSky`, usado por `SpaceSun.clock` e `ShipView.positionInSpace`): com o piloto sentado e a linha do tempo valendo, o relógio e a posição virtual do céu saem dela, do mesmo tick do servidor da atitude desenhada. Ao ligar, o casco mistura da atitude do vanilla à da linha do tempo (`PoseBlend`, 20 ticks); o céu mistura do relógio dessa atitude (`RocketEntity.latestPoseClock`) ao dela com a mesma curva, e a estrela fica no lugar durante a mistura.
- Casco, câmera e olho da mesma fonte: `RocketCamera.firstPersonEye` usa `deckFrameAt` (pose do casco do quadro); em 3ª pessoa `RocketCamera.thirdPersonShift` desloca a câmera (já recuada pelo vanilla) do assento do jogador interpolado pelo vanilla para o assento da pose do casco (`CameraMixin`). A 85 blocos por tick, dois ticks de diferença seriam 170 blocos de tranco de translação.

**Autoteste `pilotsky`** (`PilotSkyDevtest`, `./gradlew runClientTestPilotsky`, na regressão). Mede, por quadro a ~30 por segundo, onde uma estrela fixa no espaço cai na tela (direção inercial levada ao referencial da Terra com o relógio do quadro, aos eixos da dimensão e à vista do estágio do céu); o que sobra de uma reta por trechos de 2 s é o tremor. Três séries separam a causa: completa, só a vista (atitude), só o relógio. Fases: (a) na Terra, foguete a 85 blocos por tick, a distância da câmera ao centro do casco desenhado tem de ser constante (variação máxima 0,1 bloco); (b) no espaço, SAS Stabilize, 85 blocos por tick, 3ª pessoa sem carga; (c) servidor engasgando de propósito (600 ms a cada 80 ticks, o jogo real sob carga) em 3ª e 1ª pessoa. A medida só começa com a linha do tempo assentada (40 ticks seguidos ligada, sem mistura e sem o servidor recuperando ticks): depois de uma travessia o servidor passa dezenas a centenas de ticks atrasado (gera terreno) e o céu é corrigido de uma vez na chegada, uma única vez, o que não é o tremor de quem pilota.

Critérios, em pixels de uma janela de 1080 de altura: tremor máximo até 1,0 px, p99 até 0,5 px, passo entre quadros até 0,8 px. Justificativa: o usuário mediu 2 a 3 px, e o foguete anda menos de 1 px por quadro na tela; abaixo de 1 px o céu não passa o movimento do próprio foguete. O p99 mais apertado separa ruído constante de tranco isolado; o passo é o salto de um quadro para o outro.

| Fase | Antes (`SH_NOPILOTLINE=1`) máx / p99 / passo | Depois máx / p99 / passo |
|---|---|---|
| 3ª pessoa, sem carga | 0,004 / 0,003 / 0,006 | 0,43 / 0,26 / 0,62 (ver "Piso") |
| 3ª pessoa, engasgos | 1,42 / 1,15 / 1,14 | 0,008 / 0,006 / 0,013 |
| 1ª pessoa, engasgos | 3,68 / 2,58 / 2,98 | 0,000 / 0,000 / 0,000 |
| Terra, câmera x casco (3ª e 1ª pessoa) | sem linha do tempo para quem senta, mesma fonte | variação 0,000 bloco |

Nas fases com engasgo as séries "só a vista" e "só o relógio" chegam a 0,9 a 2,0 px depois da correção, e a completa fica em 0,000: a atitude e o céu se movem juntos, que era o objetivo. A variável de ambiente `SH_NOPILOTLINE=1` (só autoteste) desliga a linha do tempo de quem está sentado e reproduz o comportamento anterior, para o `pilotsky` provar que pega o bug.

**Piso na 3ª pessoa sem carga (pendência).** Na janela sem carga o tremor vai a ~0,45 px (passo 0,6), por causa do vanilla e não da linha do tempo: `Camera.setRotation(yaw, pitch, roll)` monta a rotação em `float` com `rotationYXZ(π - yaw, ...)`, e o JOML calcula o cosseno do meio ângulo por `sqrt(1 - sen²)`, que perde a precisão quando o ângulo fica perto de π (yaw da câmera perto de 0, frente para o sul). A rotação então anda em degraus de ~0,02 grau (~0,5 px a 1080p) mesmo com yaw, pitch e roll de entrada contínuos (medido: `Camera.yRot()` igual ao yaw do evento, suave, e `Camera.rotation()` parada por 7 a 23 quadros). Depende de onde a atitude está no ciclo do relógio: a janela da linha de base, 1150 ticks mais tarde, tinha o yaw em 358 graus e não mostrou os degraus. Abaixo de 1 px, não corrigido; uma saída é entregar ao evento a representação equivalente (yaw + 180, pitch e roll espelhados), mas ela passa de 90 graus de pitch e o resto do jogo lê `Camera.xRot()`.

**Outras pendências.** (1) A linha do tempo atrasa o desenho em ~2 ticks (`DELAY_TICKS`), então o foguete responde ao comando do piloto ~100 ms mais tarde do que antes. (2) O salto de correção na chegada à dimensão de espaço (o céu, desenhado pelo relógio do mundo até a linha do tempo ligar, é corrigido de uma vez quando ela liga: medido 4,2 px num quadro com o servidor 87 ticks atrasado) continua; a mistura de 20 ticks cobre só a diferença entre as fontes que a linha do tempo conhece. (3) Não testado com dois clientes (outro jogador vendo o piloto): o piloto sentado agora também publica `POSE_STAMP`, e o observador (`DeckObserver`) só lê o estado dos tripulantes a pé.

## Resultado: caixas de destroços (D7, 26/11/2026)

**Regra** (`rocket/wreck/WreckRule`, usada por `rocket/RocketCrash`, a batida do foguete, da nave que desceu e do estágio solto):

- Limite: **64 pilhas de itens**. Até o limite tudo cai solto; acima dele TODAS as pilhas vão para caixas de destroços de 54 espaços. 64 pilhas
  cheias são 4.096 blocos de um mesmo tipo.
- As caixas só ocupam ar ou bloco substituível, num raio de 6 blocos do impacto (o centro desce até o chão). O que não couber cai solto.
- A caixa não tem receita, abre como baú duplo e, quebrada, solta o conteúdo e a própria caixa.
- O que está dentro de baús e máquinas com inventário (`Items` no NBT, lido via `ContainerHelper.loadAllItems`) entra na mesma lista de
  pilhas da batida, antes da regra das caixas (conta para o limite de 64 e vai para as caixas ou solto como o resto). Fluidos e energia
  (tanques de combustível, mB e FE) se perdem; NBT de contêiner inválido é ignorado com log DEBUG.

**Verificado em jogo** (autoteste `shipwreck`, `ShipWreckDevtest`, em 27/11/2026; 14 passaram, 0 falharam, no preset `cube`; `stages` 15/0):
- Grande (com 60 baús, 1 barril e 1 fornalha com itens): 33 caixas, soma por item igual à dos blocos e itens dos contêineres (58.664 itens no total), nenhum item solto.
- Pequena (com 1 baú contendo 3 diamantes): itens dos blocos e do baú saíram soltos, nenhuma caixa criada.

**Verificado em jogo** (autoteste `shipwreck`, `ShipWreckDevtest`, na regressão; 14 passaram, 0 falharam, nos presets `cube` e `earth`). As
duas batidas são pelo voo de verdade do foguete (queda até o evento de batida, sem piloto, 3,22 blocos/tick), sobre uma plataforma de grama com
pedregulho, vidro, tochas e grama curta em volta do impacto:

- Grande (37x38x37, 7.997 blocos com item, 131 pilhas): 3 caixas, nenhuma entidade de item, soma por item das caixas igual à dos blocos do
  veículo, nenhum bloco da região (49x56x49) mudado fora das 3 caixas.
- Menu de 6 fileiras aberto pelo uso do bloco, com o conteúdo da caixa; outra caixa quebrada em sobrevivência com picareta de ferro: caíram os
  1.216 itens dela e a própria caixa.
- Pequena (9x12x9, 501 blocos, 16 pilhas): 16 entidades de item somando os 501, nenhuma caixa.
- Maior tick da batida grande: **36,8 ms** (cube) e **34,2 ms** (earth), dentro do orçamento de 50 ms; média antes 4,8 a 5,9 ms; batida pequena
  7,1 a 12,2 ms. Uma máquina, com outros clientes possivelmente rodando.
- Print do local conferido: as 3 caixas com textura no ponto do impacto, obstáculos intactos.
- Regressão: `stages` 15/0; voo B (`flightb`, sem linhas CHECK, conferido pelo log) bateu e soltou 3 pilhas, sem caixa.

Nenhuma falha apareceu na regra nem no bloco; nada mudou no código do jogo nesta parte.

**Casos difíceis verificados em jogo** (`ShipWreckDevtest`, `shipwreck` no preset `cube`):
- **Água e lava**: água pode ser substituída pela caixa apoiada no fundo firme; lava é recusada por `RocketCrash.takesWreck`. Sem chão firme fora da lava no raio de `WreckSpots`, a caixa fica sobre a lava trocando o bloco de lava logo abaixo por basalto; nenhuma caixa fica dentro de lava e nenhum item some.
- **Encosta**: `WreckSpots.find` desce cada caixa até o primeiro apoio firme (ou outra caixa já colocada) dentro de `maxDrop`; se passar do limite, procura outra coluna. Todas as caixas ficam apoiadas e nenhum item some.
- **Vazio** (sem chão até `getMinY()`): não trava nem quebra o servidor; sem chão nem lava no raio de busca, `RocketCrash` mantém o fallback de `WreckSpots` no ponto de impacto, criando as caixas no ar e preservando todos os itens.
- **Pouco espaço** (cercado de pedra no raio completo, apenas 1 bloco livre): `WreckSpots` coloca 1 caixa no espaço livre e o restante cai como `ItemEntity` solto; nada some (58.664/58.664).
- **Salvar e recarregar**: `server.saveEverything` + serialização/desserialização NBT da `ShipWreckBlockEntity` preserva todo o conteúdo (1.731/1.731 itens). (Não foi feito fechamento/reabertura completa do mundo no autoteste.)

**Não verificado**: batida com piloto numa
nave grande; descida de nave montada no estaleiro terminando em batida; zona fantasma e borda do mundo; dois clientes; fechamento e reabertura completa do mundo. No voo B o relatório do autoteste contou no chão só 1 dos itens soltos (o piloto cai ao lado e pode tê-los recolhido;
não conferido).
