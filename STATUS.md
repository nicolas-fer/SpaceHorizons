# Onde estamos (Space Horizons)

Painel único do projeto: o que está pronto, o que está em andamento e o que vem depois. Os detalhes técnicos continuam nos
planos de `docs/`; aqui fica só o estado. **Atualize este arquivo a cada etapa concluída ou começada.**

Última atualização: 02/11/2026 (paleta de rochas e areias nos planetas; retrabalho da arte em 32x32 começado).

Legenda: ✅ concluído e verificado em jogo · 🟡 em andamento · ⬜ planejado · 🧪 pronto em código, falta verificar em jogo · ⛔ bloqueado

## Agora

| | O quê | Onde |
|---|---|---|
| ✅ | **Retrabalho da arte em 32x32 e rochas dos planetas** (02/11/2026): decidido com o usuário: todas as texturas do mod migram para 32x32 com as referências do ATM10 (lotes: blocos dos planetas → itens → máquinas → motores e vidros conectados), e os corpos trocam os blocos da Terra por uma paleta de rocha e areia por cor. **Lote 1 ✅**: 22 blocos novos (`<cor>_rock` e `<cor>_sand` em 11 cores, 32x32, padrão do Gemini escolhido pelo usuário e recolorido por rampa) e os 9 corpos sem blocos da Terra (só gelo e neve onde é gelo de água); autoteste novo `rochas` 9/0 no cubo (topo de 2.401 colunas por corpo, prints) e `./gradlew test` verde. **Lote 1b ✅**: os 10 minérios em 32x32 sobre a rocha do corpo (2 depósitos de gelo novos, nas rochas de Calisto e Ceres), escolhidos pelo usuário; `rochas` 9/0 com print de cada minério na parede da rocha; enxofre, depósito de gelo e gelo de amônia tiveram o fundo trocado pela rocha ou gelo exato e não destoam mais. **Lote 2 ✅** (itens): 18 ícones novos do Gemini em 32x32 e 14 por recolor (galões, placas, gelo lunar, trajes térmico dourado e de radiação cinza-chumbo), escolhidos pelo usuário; 5 itens ficaram como estavam por escolha dele; os modelos do traje térmico apontavam para as texturas do espacial (corrigido). **Lote 2b ✅**: roupas vestidas dos três trajes refeitas (materiais do Gemini escolhidos pelo usuário, térmico dourado com equipment asset próprio, radiação cinza-chumbo), print dos três vestidos no `rochas`. **Lote 3 ✅**: máquinas de faces de cubo, blocos de aço, casco de máquina e regolito marciano em 32x32 (versões acesas derivadas dos lados escolhidos), print no `rochas`. **Lote 4a ✅**: texturas dos blocos com modelo do Blockbench em 32x32 (refinaria, compressor, foguete, nave, terminal, plataforma, RTG), acesas derivadas da frente. Motores ficam como estão (decisão do usuário). **Lote 4b ✅**: tanques conectados e janela em 32x32 (geradores de texturas conectadas generalizados para 32x32, moldura 4), print no `rochas`. Retrabalho concluído (motores ficam como estão, decisão do usuário). Ver `docs/ARTE_32.md`. | `docs/PALETA_ROCHAS.md` |
| `docs/ARTE_32.md` | Retrabalho da arte em 32x32: lotes, o que foi gerado, recolorido ou mantido |
| ✅ | **Arte da F5** (02/11/2026): as 22 texturas de `docs/F5_IDS.md` escolhidas pelo usuário na página de escolha e aplicadas (itens por recolor de vanilla e Gemini; minérios, depósitos e gerador geotérmico pelo Gemini; traje de radiação em cinza-chumbo com equipment asset próprio `radiation_suit`). `planetcontent` 68/0 sem textura faltando; `ContentResourcesTest` e `SuitResourcesTest` verdes. O símbolo de radiação e as faixas amarelas da descrição ficaram de fora (recolor). | `docs/F5_IDS.md`, `art/_work/escolha_f5/` (fora do commit) |
| ✅ | **Energia em FE** (02/11/2026, mesclado): a unidade UE virou FE (1 FE = 1 UE, números e NBT iguais); `Capabilities.Energy.BLOCK` (API nova `EnergyHandler`/`Transaction` do NeoForge 26.3, `MoonEnergyHandler`) em todos os `MoonBlockEntity`: painel e gerador só extraem, bateria e cabo extraem e recebem, máquinas só recebem; painel, gerador, bateria e cabo empurram FE para vizinhos de outros mods. Sem lib externa. Verificado: `gradlew test build` verde, `moonbase` (24 PASSOU) e `planetcontent` (70 PASSOU, 0 FALHOU, com checks da capability FE); JUnit `MoonEnergyHandlerTest` | `moonbase/energy/MoonEnergyHandler.java`, `MoonBlockEntity#pushToForeign` |
| ✅ | **Planetas distantes, F5: conteúdo e painel** (01/11/2026, mesclado): **painel de missão** com Ceres e as luas de Júpiter (`Planner.EARTH_TO_CERES`, arco de queima 150° a 205° medido, injeção 30,64 b/t, voo 118.000 a 162.000 ticks; `Planner.Route`: nas luas a missão encadeia Terra → Júpiter → lua; ordem da tecla N: Marte, Vênus, Mercúrio, Júpiter, Ceres, Io, Europa, Ganimedes, Calisto). **Conteúdo**: enxofre, nióbio, tório, gelo de água, amônia e sais (6 minérios/depósitos nos corpos certos pelo gerador de planetas), bobina de nióbio, barra nuclear de tório, **traje de radiação** (4 peças + placa de radiação), **dano de radiação** (D11: Calisto 1, Ganimedes 2, Io e Europa 3, órbita de Júpiter 4; blindagem do traje e da sala selada), **gerador geotérmico** (16 FE/t, Io), **painel solar pela distância ao sol** (Vênus ~193%, Ceres ~13%, Júpiter ~3,7%; teto de 300%, D26, que segura Mercúrio), temperaturas dos corpos frios e 7 conquistas de primeiro pouso. Autotestes `paineldest` 60/0 em 2 min 24 s e `planetcontent` 64/0 em 3 min 34 s; regressão curta: ship 30/0 (1 min 46 s), shipflight 30/0 (1 min 50 s), tier2 37/0 (1 min 47 s na repetição; na primeira execução 33/1, a desmontagem do nuclear chegou antes do pouso, flutuação de tempo), mars 10/0 (3 min 38 s), marsorbit 9/0 (5 min 55 s), suitheat 10/0 (4 min), ceres 14/0 (2 min 39 s), jupitermoon 33/0 (6 min 25 s), moonbase 24/0 (2 min 54 s); `./gradlew test build` verde (1.327 testes). Arte feita depois (linha "Arte da F5"). Pendências: coletor de hélio-3 da órbita de Júpiter (D12, opcional), trecho da história do sistema externo (o plano não tem texto), voo Terra → Ceres de ponta a ponta em jogo. | `docs/PLANO_PLANETAS_DISTANTES.md` ("F5: resultado"), `docs/F5_IDS.md` |
| ✅ | **Planetas distantes, F4: Ceres** (01/11/2026, mesclado): planeta do sol a 2,77 UA com dimensão nos dois presets, `ceres.json` (argila e calcita, sais de `white_concrete` nos fundos de cratera, gelo de `packed_ice` nas calotas), pouso de gravidade mínima, salto com teto de 7 blocos e queda (D14). `ceres` 14/0 em 2 min 47 s: salto 4,15 blocos, queda de 100 blocos com dano 1,00 e 0,20 b/t, toque do foguete a **0,545 b/t** (decola, circula, desorbita, cai e pousa só no motor). Achados: com a gravidade real (0,029 g) o jogador paira, porque o vanilla zera velocidades abaixo de 0,003 b/t (piso de 0,05 g para quem anda a pé); com o dia real (9.070 ticks) o equador passa da órbita rasante (dia de 24.000, provisório); corrida no gerador vazio do DH (NPE do bioma) corrigida. Pendências: arte (blocos vanilla e disco provisórios). O `Planner` Terra → Ceres e o painel saíram na F5. | `docs/PLANO_PLANETAS_DISTANTES.md` ("F4: resultado") |
| ✅ | **Planetas distantes, F3 parte 2: cruzeiro Júpiter → lua** (01/11/2026, branch `planetas-f3b`): `Planner.moonLeg` (planeta → lua, estilo Terra → Lua) e `MissionPilot.toMoon`; a nave sai da órbita baixa de Júpiter (por teleporte), espera a janela, injeta, corrige o meio do curso, entra na esfera da lua e é capturada. `jupitermoon` 33/0 em 6 min 31 s: Δv de saída **Io 31,79 (plano 32,2), Europa 37,52 (37,6), Ganimedes 41,31 (41,4)**; Calisto 44,32 (44,4) só na física. Decisões fechadas pelo usuário (D18 a D20): captura de Júpiter a ±3 b/t da estimativa do `Planner`, luas nos dois presets, Júpiter sem trava de Tier 2. Bug achado: o voo salvo em órbita de Júpiter voltava pousado (`RocketFlight.bodyByName` sem Júpiter), corrigido. | `docs/PLANO_PLANETAS_DISTANTES.md` ("F3: resultado (parte 2)") |
| ✅ | **Planetas distantes, F3 parte 1: Júpiter e as luas** (01/11/2026, mesclado): árvore sol → Júpiter → lua, `Planner` Terra → Júpiter, dimensões de Io, Europa, Ganimedes e Calisto (cubo e cilindro), Júpiter só no céu e na física. `jupitertrip` 11/0 (injeção 30,78 b/t, captura 55,04 b/t, voo 303.333 ticks) e `moonsland` (4 pousos, toques de 0,56 b/t). Arte (Júpiter e superfícies das luas) provisória. | `docs/PLANO_PLANETAS_DISTANTES.md` ("F3: resultado") |
| ✅ | **Planetas em cubo-esfera, F6 (regressão, docs e padrão)** (01/11/2026, mesclado): regressão completa nos dois presets, um trecho por vez. Legado e cubo verdes nos 31 trechos de jogo, menos o `shipsee` C1 (falha antiga, igual no legado e documentada desde a 2c) e o `shipsky` na primeira execução do cubo (56/57, disco a 5,00 px; 57/57 ao repetir; oscilação antiga da F3 e da F5, causa não achada). `cubeworld` 61/0 e `cubemap` 8/0 no cubo (prints novos de Vênus e Mercúrio); `cubecross` 65/0, `cubecorner` 18/0, `cubefly` 13/0, `cubetransfer` 11/0 e `cubeseam` 19/0 no legado (as dimensões `cubetest*` só existem no preset legado). Corrigido: censo de eclusas do `shipflight` (a expectativa era 4, a nave tem 8 desde a 2c; agora 30/0) e `MARS_RATE` de 300 para 1.000 (`mercurytrip` de 12 min 18 s para 4 min 52 s, `mercuryland` 5 min, mesmas CHECKs). README ganhou "Planetas em cubo" (limitação das arestas), `GERADOR_PLANETAS.md` a seção da forma do mundo, e `normal.json` põe `spacehorizons:cube` em primeiro: o cubo é o padrão. `./gradlew test build` verde (1.288 testes). | `docs/PLANO_CUBO_ESFERA.md` (seção 15) |
| ✅ | **Planetas em cubo-esfera, F5 (vista de longe e DH)** (01/11/2026, mesclado): a malha orbital, o mapa global da Terra (6 mapas de face de 513 x 513 nós de 320 blocos, formato 2; bake 151,4 s = 1,09x os ~139 s do cilindro), a esfera vista de outro corpo (6 grades) e o gerador de LOD do DH passam pela geometria do cubo; o cilindro legado não mudou (quadro do shader igual à fórmula antiga, em teste). Em jogo: `cubemap` 8/0 (mapa igual ao gerador em 48 nós das 6 faces, 12 prints a 1.000, 5.000 e 15.000 de altitude sobre o centro da face 0, o meio de uma aresta, um canto e o polo norte, mais a Lua e a Terra do espaço), `skydiscs` 9/0 e `overlap` 11/0 no cubo e no legado, `cubeworld` 61/0, `cubefly` 13/0, `dhvazio` 3/0, `shipsky` 57/0 na repetição (56/1 na primeira, disco a 4,49 px, a mesma oscilação da F3); `skydiscs` agora mede o maior componente conexo (acaba o falso 8/1 do pixel solto). Deslizamento entre a carta de chunks/DH e a esfera: 0,7% a 4,8% no centro e no polo, 29,3% perto da câmera nas arestas, 32% a 43% no horizonte de aresta e canto (cilindro a 70° no mesmo método: 69% a 80%); o critério de 29% só vale no alcance próximo das arestas. Vão malha/chunks 0 bloco. DH: o `Gh` mínimo (Lua, 5.120) passa do alcance padrão do DH (2.048), então não foi preciso limitar o LOD. Pendências: subida real à órbita e descida em jogo nos corpos reais (não coube barato), limite do LOD do DH só se o usuário subir o alcance acima de 5.120 (D9), prints à espera do olhar do usuário, regressão completa nos dois presets e padrão (F6), merge. | `docs/PLANO_CUBO_ESFERA.md` (seção 14) |
| ✅ | **Planetas em cubo-esfera, F4 (corpos reais)** (01/11/2026, mesclado): Terra, Lua, Marte, Vênus e Mercúrio em cubo, em mundos novos pelo preset "Space Horizons (cubo-esfera)" (o "cilindro legado" é o `earth` de sempre, intacto, e segue como o primeiro do seletor até a F6, porque a vista de longe do cubo só fica certa na F5). `WorldShape` (definido no início do servidor e mandado ao cliente), tipos de dimensão `*_cube`, geradores com `"geometry": "cube"`, `PlanetSpec` (circunferência múltipla de 64), `StorySites` em (face, u, v), calota por latitude real, `goto <corpo> face|pole|latlon`, noise settings da Terra real em cubo (S = 163.840). Em jogo: `cubeworld` 61/0 (20 amostras por corpo = `terrain(dir)`, 10 polos alcançáveis com céu, sol e terreno, aresta da Terra real, fecha e reabre o mundo), `mars` 10/0, `moonbase` 24/0 e `story` 45/0 no cubo e no legado; regressão curta no legado: `cubecross` 65/0, `cubeseam` 19/0, `cubefly` 13/0, `venustrip` 9/0, `skydiscs` 8/1 nas duas execuções (a1_venus_terra_entardecer: o disco certo, 2.009 pixels e centro a 0,5 px; a caixa passa do alcance por UM pixel solto em (1315, 664) que muda entre os dois quadros; no `main` o mesmo trecho deu 9/0 e a medição já tinha o diagnóstico de pixels soltos); `./gradlew test build` verde. Pendências: vista de longe do mundo em cubo (F5), sol sempre no horizonte nos polos (sem inclinação do eixo), subida real à órbita e descida em jogo nos corpos reais, merge. | `docs/PLANO_CUBO_ESFERA.md` (seção 13) |
| ✅ | **Planetas em cubo-esfera, F3 (espaço e voo no cubo)** (01/11/2026, mesclado): `SpaceFrame`, `FrameBridge`, `BodyTransfer`, `FlightGuide`, `FlightPlan` e `Autopilot` pela `PlanetGeometry` (quadro `Q` no céu; sol e luz da direção real, relógio efetivo pelo leste verdadeiro), `ChunkGate`, `LandingPreloadDriver`, `RocketFlightController` e `FaceCrossing` (foguete e veículos) pelo cubo, na dimensão `cubetest`; corpo de teste `SolarSystem.CUBETEST` (só com `-Dspacehorizons.cubetest=true`); `DeckPoseTimeline` não interpola saltos de pose. Em jogo: `cubefly` 13/0 (foguete decola a 120 blocos da aresta e cruza em cruzeiro a 6 b/t: passo 5,52 b/t, sol na câmera 1,44 px, passageiro junto, chunks prontos), `cubetransfer` 11/0 (6 faces e 8 cantos: posição 0,000 bloco, velocidade 8,6e-13; luz do chão sem salto nas 72 travessias das 12 arestas), `cubecross` 65/0, `pilotsky` 16/0, `skydiscs` 9/0, `shipsky` 57/0 (56/1 na primeira execução, disco a 5,18 px; passou ao repetir), `marsorbit` 9/0, `mars` 10/0; `./gradlew test build` verde (1.261 testes). Em conta pura (JUnit): elementos orbitais iguais aos do cilindro (< 0,5%), órbita polar de 90° sem erro, descida cruzando a aresta sem salto no espaço. Pendências: a subida real até a órbita e a descida de 2.000 de altitude no ar só valem de verdade na F4 (o `cubetest` tem 125 de altitude de saída); travessias reais `goto space` a 0,6 a 6,4 blocos do ponto esperado (tick exato da troca desconhecido); `shipsky` 1P órbita oscilou uma vez em 5,18 px. 🧪 até o usuário olhar os prints. | `docs/PLANO_CUBO_ESFERA.md` (seção 12) |
| ✅ | **Cubo-esfera F2: gerador vanilla da Terra no cubo** (01/11/2026): dimensão de teste `cubetest_earth` (S = 8.192), `FaceBlend*` (2 faces nas arestas, 3 nos cantos, valor função da direção), clima por latitude real, margem de estruturas em qualquer aresta, zona fantasma. Em jogo `cubeseam` 19/0 (spawn idêntico em 1.000 colunas; degraus através da aresta 0,59% contra 0,78% no interior; biomas 30/30; estruturas 0 a < 640; chunk na faixa 1,14x o interior); `cubecross` 65/0, `mars` 10/0, `skydiscs` 9/0; `./gradlew test build` verde (1.245 testes). D8: W = 512 (256 piora, 1.024 não ajuda). Desvio: meta literal "\|Δh\| ≤ 3" inalcançável (o vanilla tem penhascos); critério virou taxa de degraus. Marcado 🧪 até o merge com a F3 e a regressão completa. | `docs/PLANO_CUBO_ESFERA.md` (seção 11) |
| ✅ | **Planetas em cubo-esfera, F0 e F1 (spike)** (01/11/2026): F0 (matemática pura, ida e volta 3e-11 bloco, tabelas 1.2 e 1.3 reproduzidas, conformal medido, 55 ns por conversão; D2 equiangular se mantém). F1: dimensão `cubetest` (S = 4.096), `FaceCrossing`, pré-carga, zona fantasma, `goto cubetest`. Em jogo: `cubecross` 65/0, `cubecorner` 18/0 (laço A→B→C→A fecha a 1,9 bloco), `mars` 10/0, `skydiscs` 9/0, `shipseam` 46/0; `./gradlew test build` verde. Veredito: seguir para a F2. Pendências: janela de alguns ticks (não medida) sem malha de terreno no cruzamento, terreno distante que muda de lugar (até 25° no canto), sol e luz que saltam entre faces (F3). Decisões do usuário (31/10/2026): D1 sim, D3 céu contínuo, D5 só mundos novos, D7 polos jogáveis e frios; as demais seguem o plano de forma provisória. | `docs/PLANO_CUBO_ESFERA.md` (seção 10) |
| ✅ | **Céu tremendo ao pilotar no espaço** (31/10/2026, mesclado no `main`): o céu (relógio do mundo) e a câmera (atitude por pacote) andavam em tempos diferentes quando o servidor integrado engasga; a pose do foguete com piloto sentado passou para a linha do tempo do servidor (`POSE_STAMP` com relógio do céu e posição virtual), o céu do piloto lê dela (`PilotSky`), e o olho (1ª pessoa), o pivô (3ª) e o casco leem a mesma pose. Autoteste `pilotsky` 16/0 (antes da correção: 1ª pessoa com engasgos 3,7 px, 3ª 1,4 px; depois 0,000 e 0,008 px); regressão: shipdeckreal 27/0, shipdeckuse 30/0, shipseam 46/0, shipsky 57/0, shipeva 23/0, shipanchor 38/0, shipdescent 58/0, skydiscs 9/0 (na repetição); shipflight 29/1 (o censo de eclusas, 8 contra 4, falha igual no `main`). Pendências: piso de ~0,45 px na 3ª pessoa quando o yaw da câmera passa por 0 (precisão do float do vanilla), 2 ticks de atraso do desenho, dois clientes não testado. | `docs/PLANO_NAVES.md` ("Céu do piloto") |
| ✅ | **Planetas distantes, F2: pouso em Vênus e Mercúrio** (01/11/2026): dimensões `venus` e `mercury` pelo gerador de planetas, zonas de espaço, atmosfera densa de Vênus (densidade 4) na física de voo com paraquedas e calor, pouso a motor em Mercúrio, traje térmico (`ThermalSuit`, dano `spacehorizons:heat`), limite de 1,6 vez no `Planner.correction`. Rodada 1: `venusmercury` 35/0. Rodada 2: `venusland` 14/0 (toque a 0,204 b/t, paraquedas aberto, frenagem 87,15 + descida 11,70 b/t), `mercuryland` 14/0 (toque a 0,855 b/t só com o motor, frenagem 24,99 + descida 16,93 b/t), `suitheat` 10/0 (20 min de dia em Mercúrio e 1 min em Vênus sem dano com o traje térmico; sem ele, dano em ~25 ticks). Regressão: `venustrip` 9/0, `mercurytrip` 9/0, `mars` 10/0, `overlap` 11/0, `skydiscs` 9/0 (nas duas primeiras execuções falhou a caixa de a2, Mercúrio ao entardecer, por pixels soltos; passou na terceira e no `main`); `./gradlew test build` verde (1.237 testes). Pendências: partida para Mercúrio em 60.000, arte do traje térmico, resíduo da volta por comando (seção Pendências). | `docs/PLANO_PLANETAS_DISTANTES.md` ("F2, rodada 2: resultado") |
| 🧪 | **DH sem LOD no espaço e no estaleiro** (31/10/2026): gerador de LOD vazio (colunas de ar) registrado nos levels `spacehorizons:space` e `spacehorizons:shipyard` e quadros do DH cancelados ali (`DhLodPolicy`, `EmptyLodGenerator`, `DhIntegration`); planetas intactos. Autoteste `dhvazio` 3/0 (Terra desenha 1.143 quadros, espaço cancela 1.736 e desenha 0, Lua desenha 2.332). Pendente: o DH ainda faz ~140 pedidos por 15 s ao gerador vazio no espaço (cada um vira coluna de ar na hora); zerar exigiria desligar a geração de longe, opção global do jogador. Rodar `dhvazio` não faz parte da regressão padrão. | `src/main/java/com/spacehorizons/dh/` |
| ✅ | **Planetas distantes, F1 (Vênus e Mercúrio no céu e na física)**: Vênus e Mercúrio como corpos do sol (janela, injeção, correções, captura) e discos no céu (arte provisória, cor chapada); planejador do painel com destino selecionável (tecla N: Marte, Vênus, Mercúrio, com tempo de voo). Autotestes `venustrip` 9/0 (Δv 29,71 + 43,70 b/t), `mercurytrip` 9/0 (29,66 + 36,16 b/t, voo 107.592 ticks), `overlap` 11/0 (troca única Terra↔Vênus nos dois sentidos, sem salto de posição nem de céu), `skydiscs` 9/0 (discos a ≤ 6 px do esperado); Marte sem regressão (`marstrip`, `marsorbit` 9/0, `mars` 10/0). Mercúrio: captura de 36 b/t medida; ida e volta pedem motor melhor que o químico do Tier 1. | `docs/PLANO_PLANETAS_DISTANTES.md` (seções 9 a 12) |
| ✅ | **Naves 2b: desorbitação real e pouso controlado**: queima retrógrada saindo de órbita fechada (e 0,0176), frenagem horizontal com a altura segurada (`MissionPilot.shipBrake`) e pouso no motor a 0,30 b/t, desmontagem sem perda de blocos, NBT e combustível. `shipdescent` 55/0, `shipascent` 25/0, `ship` 30/0, `shipflight` 30/0. Reabastecimento em órbita só no teste. | `docs/PLANO_NAVES.md` |
| ✅ | **Plano dos planetas distantes revisado com o usuário**: Vênus, Mercúrio, luas de Júpiter (Io, Europa, Ganimedes, Calisto) e Ceres; Júpiter com 5 massas e 3 raios da Terra e luas a 1/5 da distância real; Vênus com densidade 4; Ceres no Tier 2; dano de radiação na F5. Em aberto: D16 (luas de Júpiter só com fusão) e D17 (Saturno futuro). | `docs/PLANO_PLANETAS_DISTANTES.md` |
| ✅ | **Naves 2g: trocas sem costura**: entrar e sair do convés, sentar e levantar, ancorar e desancorar, pousar e decolar com a câmera abaixo de 0,05 bloco e 0,4° por quadro (antes: até 11,9 blocos e 117°). Mistura do casco e da câmera nas trocas de fonte; montar agachado pela ponte não derruba mais o piloto no tick seguinte. Autoteste `shipseam` 46/0 (roda sozinho no fim da regressão). | `docs/PLANO_NAVE_ATMOSFERA.md` |
| ✅ | **Naves 2e: convés andável na nave real**: outros clientes veem o tripulante no convés (erro p99 0,0007 bloco a 100 b/t, contra até 96 do vanilla; autoteste de 2 clientes `./gradlew shipdeck2`, A 32/0 e B 20/0); embarque e desembarque automáticos, subida e descida com tripulante em pé (a recusa da D4 caiu), atrito e queda pelo bloco do retrato (`shipdeckreal` 27/0, `shipdescent` 52/0); porta, baú e assento em movimento, mira e contorno no retrato, aviso nas máquinas (`shipdeckuse` 30/0). | `docs/PLANO_NAVE_ATMOSFERA.md` |
| ✅ | **Base lunar**: salas seladas com ar (gerador de oxigênio, até 1.000 blocos), energia por adjacência (painel solar, bateria, cabo), eletrolisador, refinaria lunar, extrator de hélio-3 e gelo lunar em crateras polares. Autoteste `moonbase` 24/0, `tier2` 37/0. Arte provisória. | `docs/PLANO_SOBREVIVENCIA.md` (etapa 4) |
| ✅ | **História (sinal lunar)**: 9 registros (diários e terminais), Observatório Aurora na Terra, Base Selene-1 e sonda Vigia-3 na Lua, 6 conquistas, planta lunar destravada pelo terminal da base, gancho para Marte. Autoteste `story` 45/0. Arte do terminal e do diário provisória. | `docs/PLANO_SOBREVIVENCIA.md` (etapa 5) |
| ✅ | **Naves 2f: âncora completa**: bloco `antigravity_generator` (carga gasta ao ancorar, recarga de 20 s com o bloco no mundo), tecla H e estado no painel, recusa com destaque; limites do S6 corrigidos (exceto o congelamento de fluido só nos blocos da nave). Autoteste `shipanchor2` 24/0; regressão ship* sem falhas. | `docs/PLANO_NAVE_ATMOSFERA.md` |
| ✅ | **Sistema solar centrado no sol**: Sol e Marte na física (SOIs encadeadas, zona de espaço, pouso com paraquedas, planejador no painel). Autotestes `marstrip` (viagem completa, 166,8 b/t, pouso −0,72 b/t) e `marsorbit` (decolar de Marte, órbita e descida, sem pisca de planeta). Saves: a posição virtual no NBT passou de E para I (foguete estacionado em save antigo pode reaparecer deslocado). | `docs/PLANO_TIERS.md` (seção 11) |
| ✅ | **Naves 2d**: outras naves e foguetes vistos de dentro da nave, do foguete e por um jogador livre no espaço, na posição relativa (estado a 5 Hz, casco esparso sob demanda). Autoteste `shipsee` 24/0. | `docs/PLANO_NAVES.md` |
| ✅ | **Documentação limpa**: README sem seções repetidas (com índice), `MISSAO_LUA.md` com os números atuais e as plantas embutidas. Arte da planta: o usuário manteve a atual. | `README.md`, `docs/MISSAO_LUA.md` |
| ✅ | **Spike S6: âncora no ar aprovado**: a nave parada vira blocos reais no ar e volta pela ponte; romaneio 0 perdas, conversão 281–312 ms (4.003 blocos) e 450 ms (7.997), jogador a 0,0000 bloco da posição no convés; areia, água e mobs contidos. Autoteste `shipanchor` 38/0; regressão ship* verde. | `docs/PLANO_NAVE_ATMOSFERA.md` |
| ✅ | **Spike S5: convés andável aprovado**: o jogador anda no convés da entidade a 1, 10, 50 e 100 b/t, com e sem 100 ms de latência: 0 quedas, pé a 0,0000 do piso, 0 correções; a velocidade não importa (A4 sem efeito). Autoteste `shipdeck` (fora da regressão padrão, ~15 min). | `docs/PLANO_NAVE_ATMOSFERA.md` |
| ✅ | **Conteúdo do Tier 2**: motores nuclear, iônico e de fusão (1x1, 2x2x2, 3x3x3), tanques de hidrogênio e xenônio, RTG, materiais de Marte, combustível por tipo com Δv em fases no painel. Autoteste `tier2` 37/37, `multiblock` 169/169, `flight` A–D. | `docs/PLANO_TIERS.md` (seção 9), `docs/TIER2_IDS.md` |
| ✅ | **Arte do Tier 2** escolhida pelo usuário e aplicada; `tier2` 37/0 na regressão de 22/10. | `art/tier2/` |
| ✅ | **Gerador de planetas por parâmetros e Marte** (sol de Marte corrigido no autoteste depois do merge, `mars` 10/0) (planetas em `data/spacehorizons/planet/*.json`; Lua idêntica; Marte por `/spacehorizons goto mars`, fora da órbita até a etapa 3). Autoteste `mars` 10/10. | `docs/GERADOR_PLANETAS.md` |
| ✅ | **Plantas holográficas de montagem**: item `rocket_blueprint` (menu; salto suborbital, orbital e lunar, esta trancada em sobrevivência até a história), holograma na `launch_pad` (falta = fantasma, errado = vermelho), salvar o próprio foguete como planta, progresso e destino no painel. Autoteste `blueprint` 34/0, `multiblock` 169/0. Arte do item provisória. | `docs/PLANO_TIERS.md` (seção 8) |
| ✅ | **Céu da nave: balanço e tranco de dano** (28/10/2026): disco da Terra, Lua, malha orbital e naves distantes não recebiam a matriz de `bobView`/`bobHurt` que o vanilla multiplica à projeção (halo, estrelas, terreno e DH recebiam). `FrameBob` + `GameRendererMixin` levam a mesma matriz aos três renderers. Autoteste `shipsky` com prints a cada tick (dano: desvio disco x halo de até ~56 px antes, ~5 px no ruído depois). Falta só o usuário confirmar em jogo. | `docs/PLANO_NAVES.md` ("Causa e correção") |
| ✅ | **Naves, fase 2c: EVA e jogador livre ligado à nave** (27/10/2026): jato do traje com inércia, saída e volta pela correia, relativo à nave a menos de 512 blocos. Revisão: a entidade do jogador ligado fica numa âncora e a posição virtual (céu e veículos) é a da nave mais a atitude vezes o relativo; a queda do cliente em `shipsee` acabou. Autoteste `shipeva` 23/0 (com EVA ligada de 600 ticks), shipdeckreal 27/0, ship 30/0, shipascent 27/0, shipsee 23/1 (só C1). | `docs/PLANO_NAVES.md` ("Resultado da fase 2c") |
| ✅ | **Naves, fase 2b: descida e pouso** (estaleiro → entidade → pouso no motor → blocos no chão), autoteste `shipdescent` 40/0 na regressão. | `docs/PLANO_NAVES.md` |
| ✅ | **Plano: andar na nave dentro do planeta** decidido: convés andável estilo Create em movimento (máquinas param), âncora em blocos reais parada no ar. | `docs/PLANO_NAVE_ATMOSFERA.md` |

## Próximos passos (em ordem)

1. Arte pendente de etapas anteriores, pela skill `minecraft-entity`: Júpiter, discos dos corpos no céu (`docs/F5_IDS.md`, "Arte que já estava pendente").
2. Opcionais da F5: coletor de hélio-3 em órbita de Júpiter (D12) e o trecho da história do sistema externo (precisa de texto do usuário).
3. Saturno e além (D17), eclipses de Júpiter (D15), oceano de Europa (D8).

## Mapa geral

### Tier 1: foguetes reais (órbita, Lua, Marte), `docs/PLANO_TIERS.md` e `docs/PLANO_SOBREVIVENCIA.md`

| Status | Etapa | Observação |
|---|---|---|
| ✅ | Planeta curvo e finito, integrado ao Distant Horizons | Fases 1 a 4 do README |
| ✅ | Terra idêntica ao Overworld, 10× maior (R ≈ 104.304) | Limitações no README, "Escala" |
| ✅ | Lua física em órbita kepleriana, Terra girando na física | |
| ✅ | Fundação, materiais, refinaria e combustível | Etapas 0 e 1 da sobrevivência |
| ✅ | Traje, oxigênio, vácuo e compressor | Etapa 2 |
| ✅ | Foguete de blocos, voo pilotável estilo KSP, dimensão de espaço, pouso | Etapas 3a, 3b, 3c; `docs/DESIGN_FOGUETE.md` |
| ✅ | Missão Terra → Lua → Terra provada em jogo (263 b/t de Δv) | `docs/MISSAO_LUA.md` |
| ✅ | Reentrada sem travadas, foguete estacionado no espaço, piloto automático criativo | |
| ✅ | Multiblocos de tanque e motor, foguetes grandes (até 8.192 blocos), painel de projeto | Etapa 1 dos tiers |
| ✅ | SAS horizontal (circularizar) no foguete e na nave | 21/10/2026 |
| ✅ | Plantas holográficas de montagem | Autoteste `blueprint` 34/0 (22/10/2026); arte do item provisória |
| ✅ | Gerador de planetas por parâmetros e Marte | Autoteste `mars` 10/10 (22/10/2026); Marte fora da órbita até a etapa 3 |
| ✅ | Sistema solar centrado no sol (viagem a Marte) | Autotestes `marstrip` e `marsorbit` (22/10/2026) |
| ✅ | Base lunar (salas seladas, energia, recursos lunares, combustível na Lua) | Autoteste `moonbase` 24/0 (22/10/2026); arte provisória |
| ✅ | História (estruturas abandonadas, diários, sinal lunar) | Autoteste `story` 45/0 (22/10/2026); arte provisória |
| ⬜ | Separação de estágios | Sobrevivência, etapa 6 |
| ⬜ | LODs do planeta inteiro com gerador próprio | `docs/PLANO_LOD_PLANETA.md` (polimento) |
| 🟡 | Planetas em cubo-esfera (polos, sem costura em X) | `docs/PLANO_CUBO_ESFERA.md` (plano escrito em 31/10/2026; F0 a F5 feitas, F6 por fazer) |

### Tier 2: motores além da realidade

| Status | Etapa |
|---|---|
| ✅ | Conteúdo: materiais de Marte, combustíveis, motores nucleares, iônicos e de fusão (autoteste `tier2` 37/37, arte final aplicada) |
| ✅ | Planetas distantes do sistema solar, Vênus e Mercúrio (Tiers, etapa 4): F1 ✅ (Vênus e Mercúrio: `venustrip`, `mercurytrip`, `overlap`, `skydiscs`); F2 ✅ (dimensões, atmosfera, zonas, pousos `venusland` e `mercuryland`, traje térmico `suitheat`) |
| ✅ | Planetas distantes, F3 (Júpiter, luas, cruzeiro `jupitermoon`) e F4 (Ceres, `ceres`) no branch `planetas-f3b`; falta a F5 (conteúdo e radiação) |

### Tier 3: naves andáveis, `docs/PLANO_NAVES.md`

| Status | Fase | Entrega |
|---|---|---|
| ✅ | 0 | Spikes: céu virtual (S1), estaleiro (S2), conversão entidade ↔ blocos (S3) |
| ✅ | 1a a 1e | Estaleiro, blocos da nave, voo virtual, céu pela atitude, pilotar andando por dentro |
| ✅ | Polimento | Vidro conectado, motores pela direção do bocal, luz na nave de teste |
| ✅ | 2a-i | Montar no chão (agachado + mão vazia na ponte) e decolar como entidade |
| ✅ | 2a-ii | Subir até 5.000 e virar blocos no estaleiro; acelerador 0 na troca; circularizar com SAS horizontal |
| ✅ | 2b | Descida (critério de entrada do foguete), pouso no motor e desmontagem no chão sem perder blocos, NBT nem combustível |
| ✅ | 2c | EVA perto do casco e jogador livre ligado à nave (27/10/2026): `shipeva` 23/0 |
| ✅ | 2d | Outras naves e foguetes vistos de dentro (22/10/2026) |
| ✅ | S5 | Spike do convés andável aprovado (22/10/2026) |
| ✅ | S6 | Spike da âncora aprovado (22/10/2026) |
| ✅ | 2f | Âncora completa (22/10/2026) |
| ✅ | 2e | Convés andável na nave real: rede e 2 clientes, embarque automático, subida e descida em pé, porta, baú e assento em movimento (26/10/2026) |
| ✅ | 2g | Trocas sem costura: convés, assento, âncora, pouso e decolagem sem salto (27/10/2026) |
| ⬜ | 3 | Dobra, escudos, hangar, luz do sol, ar selado; voo assistido estilo No Man's Sky |

### Tier 4: dobra e sistemas procedurais

| Status | Etapa |
|---|---|
| ⬜ | Spike de dimensão em tempo real; se passar, motor de dobra e sistemas estelares procedurais |

## Pendências e riscos conhecidos

- **2c (27/10/2026)**: maré não integrada (3,7e-4 b/t² a 512 blocos: ~7 blocos em 200 ticks sem jato). Decisão: deriva linear, com o número documentado em `docs/PLANO_NAVES.md`.
- **2c**: precisão do cliente com empuxo não medida (estimada: metade da aceleração do motor vezes k², com k de 0 a 1 tick).
- **2c**: margem de 48 blocos sem tickets de chunk próprios (usa os da eclusa); sem teste de dois clientes em EVA nem de servidor dedicado.
- **shipsee (27/10/2026)**: C roda até o fim (a queda do `LongAVLTreeSet` acabou com a posição virtual da EVA ligada). Só C1 falha (caixa do foguete na tela, visto da nave livre), pendência antiga.
- **2c (27/10/2026)**: a entidade do jogador ligado fica na âncora; a posição virtual (céu e veículos) é a da nave mais a atitude vezes o relativo. Teletransporte ligado solta a ligação. Ver `docs/PLANO_NAVES.md`.

- **Nave**: só o piloto senta (passageiros extras em pé); estaleiro escuro por dentro (sem luz do céu, D8); `ship torocket` depois da subida
  não testado; a órbita da subida de teste fecha em e 0,0176 (critério da nave < 0,02; < 0,01 não atingido) e a proa chega a 35,8 graus de erro no giro (lag, registrado); SAS horizontal não testado por jogador.
- **Descida da nave** (fase 2b): a saída de órbita é testada (queima retrógrada, frenagem horizontal e pouso, reabastecida em órbita só no teste); na desmontagem girada, colunas de tanques vizinhas podem se reagrupar de outro jeito (mesmos blocos e
  combustível); pouso e desmontagem pela tecla, por um jogador, não testados.
- **Motor de impulso com bocal para cima/baixo**: a orientação do modelo não foi vista em print.
- **Foguete gigante** (34 de largura): desmontagem recusada em terreno irregular (`SPACE_OCCUPIED`).
- **Risco aberto do S2**: uma perda de blocos no estaleiro numa rodada, não reproduzida (`docs/PLANO_NAVES.md`, resultado do S2).
- **Documentação**: a tabela por fase do `docs/MISSAO_LUA.md` ainda é da primeira rodada (foguete antigo); `MissionSim.ROCKET_M` usa tanques
  avulsos (Δv 292,6) e não o foguete atual.
- **Plantas holográficas**: a planta não gira; baús e blocos sem modelo não ganham fantasma (contam no progresso); a planta lunar trancada em
  sobrevivência não foi testada (autoteste em criativo); plantas muito grandes, Sodium e Iris não medidos.
- **Tier 2**: destinos do painel para foguetes do Tier 2 vêm do orçamento de Δv (sem voo simulado); naves ignoram peças do Tier 2 e a conversão
  para o estaleiro só atualiza o combustível químico; hélio-3 (clique na Lua) não testado em jogo; carga do motor não aparece no painel.
- **Convés (S5/2e)**: câmera em 3ª pessoa atravessa o casco; tela de congelamento (gelo nas bordas) a bordo no print; tremor medido sensível a
  carga da máquina; servidor dedicado, mais de um observador, vários tripulantes na subida e na descida, baú duplo e dois clientes reais no mesmo
  baú não testados; porta não toca som; o autoteste `shipdeck2` liga `setUsesAuthentication(false)` no servidor LAN do teste (só localhost).
- **Âncora (S6/2f)**: o gerador não recarrega em voo (falta RTG); textura do gerador provisória; o congelamento de fluidos vale para a caixa inteira (inclusive água do jogador); a âncora fica registrada se a nave for quebrada;
  giro de 1 a 3 quartos, 2 clientes, reabrir o mundo com nave ancorada e jogador andando na troca não testados.
- **Naves 2d**: casco de cor chapada (sem textura); sem paralaxe da câmera (até ~2° a 300 blocos); tremor em órbita real, naves grandes e
  impostor além de 5 km não medidos; o piloto automático não recebe os outros veículos.
- **Voo a partir de Marte (vídeo do usuário, 22/10)**: o pisca de Marte e o acelerador "real 0%" foram corrigidos (`marsorbit`); a física que
  explode com combustível 0 e a câmera em geometria gigante NÃO foram reproduzidas nos autotestes (causa desconhecida).
- **Base lunar**: menus das máquinas, JEI e a conquista `sealed_room` não vistos em jogo; salas de laje/vidraça vazam por regra; energia some ao quebrar máquina.
- **História**: o Observatório só nasce com "gerar estruturas" ligado; mundos antigos não ganham os lugares; reabrir o mundo com progresso e 2 jogadores não testados.
- **Arte provisória a fazer pela skill**: blocos da base lunar, terminal e diário da história, gerador antigravidade.
- **Regressão instável sob carga**: com 3 clientes em paralelo (ou outra sessão rodando clientes), `ship` (tremor no giro), `tier2` (galão de
  hidrogênio na coluna), `shipdeckreal` (queda no slime) e `shipsee` (caixas B1, B2, C2), `blueprint` (planta em branco) já falharam e passaram ao rodar de novo ou sozinhos.
- **Trocas sem costura (2g)**: a troca de dimensão (subida ao estaleiro e descida) tem a tela de carregamento do vanilla (3 a 6 ticks) e a
  câmera quadro a quadro não foi medida nela; com o servidor 40+ ticks atrasado a linha do tempo da nave treme 0,1 a 0,35 bloco, com ou sem
  troca (por isso o `shipseam` roda sozinho); a 2,5 b/t o casco do vanilla treme até 0,45 bloco; servidor dedicado e jogador real não testados.
- **`shipsee` C1 (jogador livre olha a nave)**: falha sempre, já antes da 2e: depois do `goto space` o desenho usa as distâncias velhas do
  trecho anterior (estado do `VesselRenderer` ou do cliente).
- **Marte (visual)**: vão escuro entre os chunks e a malha orbital enquanto o DH gera.
- **Não testado**: servidor dedicado, dois jogadores reais, reabrir o mundo com nave em voo.

- **Planetas distantes (F2, travessia por comando)**: ao ir do chão ao espaço o jogador chega com a velocidade do chão do corpo no referencial E (Marte, Vênus 478 b/t, Mercúrio 639 b/t) e deriva; a conversão é exata (teste offline) e a ida mede 0,05 bloco no referencial do corpo, mas a volta (espaço para o chão) deixa 8 a 12 blocos de resíduo em Vênus e Mercúrio (~0,02 tick de relógio); a checagem da volta tem limite de 16 blocos. Não foi investigada na rodada 2 (o `venusmercury` segue 35/0, dentro do limite); fica para quando a travessia por comando importar (o jogo normal faz a volta pelo voo, não por comando).
- **Planetas distantes (F1/F2)**: o piloto de Mercúrio ainda falha na partida em 60.000 (a queima finita da correção 1 erra o encontro e a correção 2 já não acha a esfera; `MercurySimTest` medido de novo em 01/11/2026, a assertiva de fase DONE falha). Com o limite de 1,6 vez no `Planner.correction` a partida em 20.000 passou a chegar (teste `departureClock20000ReachesMercury`); passam também 0, 10.000, 30.000, 40.000, 50.000 e 70.000. O passo do tick da troca de esfera Terra↔Vênus é ~10% menor que o normal (~30 blocos). Discos de Vênus e Mercúrio em cor chapada (arte final é de outra etapa, skill `minecraft-entity`).
- **Planetas distantes (F3)**: arte provisória (Júpiter em bandas por código, discos e blocos vanilla nas luas; arte final pela skill `minecraft-entity`, com escolha do usuário); Júpiter libra até ~13° no céu das luas (curva de céu do vanilla no dia síncrono); o cruzeiro Júpiter → lua agora tem piloto e `jupitermoon` (a lua ainda não é destino do painel); sem prints de Júpiter visto das luas (o log do `moonsland` traz os diâmetros: 25,6° em Io, 16,5° em Europa, 10,4° em Ganimedes, 5,8° em Calisto); `Planner.arrival` recusa chegada ligada (v∞ < 2 b/t).
- **Arte provisória do traje térmico (F2)**: as quatro peças (`thermal_helmet`, `thermal_chestplate`, `thermal_leggings`, `thermal_boots`) usam texturas provisórias; a arte final será feita depois pela skill `minecraft-entity` (sem desenho à mão). `mercuryland` leva ~12,5 min porque refaz a viagem inteira a 300 ticks/s; dá para encurtar começando em órbita de Mercúrio se o tempo incomodar.

- **Cubo-esfera, (a) costura com mistura de ruído dos dois lados, cancelamento de estruturas perto da emenda e pré-carga do destino**: o mod já tem tudo isso na costura em X (`periodic_x`, margem de 640 blocos, chunks espelhados); falta generalizar para 12 arestas e 8 cantos (mistura de 3 faces). Vem do No Mine's Sky (faixa de 256 blocos, estruturas a menos de 160 canceladas, ticket do destino a 800 blocos). Fases F1 e F2 do `docs/PLANO_CUBO_ESFERA.md`.
- **Cubo-esfera, (b) gerador vazio do Distant Horizons nas dimensões próprias (espaço, estaleiro)**: registrar por `DhApi.worldGenOverrides` um gerador que devolve colunas vazias, para o DH não gerar LOD nelas (hoje `DhIntegration` só trata planetas). Independe do cubo; cabe na F5 do plano ou antes.
- **Cubo-esfera, (c) LOD do planeta visto da órbita com relevo real**: esfera de blocos de terreno com níveis de detalhe (seis quadtrees por face no cubo), montados fora da thread principal; substituiria a malha orbital e o mapa de 320 blocos. Fora da etapa do cubo; ver `docs/PLANO_LOD_PLANETA.md`.

## Decisões em aberto

| | Decisão | Onde |
|---|---|---|
| F5 temperaturas | Provisório: Io −150, Europa −160, Ganimedes −160, Calisto −190, Ceres −100 °C (iguais de dia e de noite; o plano dá só um número por corpo) | `data/spacehorizons/planet/*.json` |
| D6 | Pouso de barriga permitido? Trem de pouso obrigatório para nave grande? | `docs/PLANO_NAVES.md` |
| D7 | Batida de nave grande: o que acontece com os blocos (caixas de destroços)? | `docs/PLANO_NAVES.md` |
| D8 | Luz do sol nas janelas e luz do céu dentro da nave | `docs/PLANO_NAVES.md` |
| A2 a A4 | Nave andável no planeta: interações em movimento, custo da âncora, limite de velocidade do convés | `docs/PLANO_NAVE_ATMOSFERA.md` |
| Cubo D2 | Provisório, segue a recomendação até o usuário dizer outra coisa: Projeção (recomendo equiangular; conformal só medido na F0) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D4 | Provisório, segue a recomendação até o usuário dizer outra coisa: Disposição das faces (recomendo lacuna uniforme, 12 arestas por teletransporte, em vez da faixa contígua do NMS) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D6 | Provisório, segue a recomendação até o usuário dizer outra coisa: Lado da face S = C/4 múltiplo de 16 e ajustar Io, Europa, Ganimedes e Ceres para C múltiplo de 64 (recomendo sim) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D8 | Provisório, segue a recomendação até o usuário dizer outra coisa: Faixa de mistura de ruído na aresta da Terra (recomendo 512, medido no `cubeseam`) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D9 | Provisório, segue a recomendação até o usuário dizer outra coisa: Alcance do LOD do DH perto das arestas (recomendo aceitar e medir na F5) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D10 | Provisório, segue a recomendação até o usuário dizer outra coisa: Ordem com os planetas distantes (recomendo em paralelo: F0 a F3 já; F4 depois da F2 de Vênus/Mercúrio e antes de Júpiter, luas e Ceres) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D11 | Provisório, segue a recomendação até o usuário dizer outra coisa: Presets (recomendo dois itens no seletor: cubo, padrão, e cilindro legado) | `docs/PLANO_CUBO_ESFERA.md` |
| Cubo D12 | Provisório, segue a recomendação até o usuário dizer outra coisa: Zona fantasma (recomendo bloquear quebrar, colocar, nascer e estruturas) | `docs/PLANO_CUBO_ESFERA.md` |

## Como verificar

```bash
./gradlew build
```

```bash
./gradlew regression --console=plain
```

Última rodada verde (01/11/2026, F6 do cubo, um cliente por vez, legado e cubo): ver a tabela trecho x preset em `docs/PLANO_CUBO_ESFERA.md`, seção 15. Todos verdes nos dois presets, exceto `shipsee` C1 (antigo) e a oscilação antiga do `shipsky` na primeira execução do cubo. Para o cubo: `./gradlew runClientTest<Trecho> -PshPreset=cube`; os trechos `cube*` com dimensão de teste (`cubecross`, `cubecorner`, `cubeseam`, `cubefly`, `cubetransfer`) rodam no legado, `cubeworld` e `cubemap` no cubo.

Branch `planetas-f5` (01/11/2026, um cliente por vez; ship, shipflight e tier2 no preset legado, o resto no cubo): ship 30/0 (1 min 46 s), shipflight 30/0 (1 min 50 s), tier2 37/0 (1 min 47 s na repetição; na primeira execução 33/1, a desmontagem do nuclear chegou antes do pouso, flutuação de tempo), mars 10/0 (3 min 38 s), marsorbit 9/0 (5 min 55 s), suitheat 10/0 (4 min), ceres 14/0 (2 min 39 s), jupitermoon 33/0 (6 min 25 s), moonbase 24/0 (2 min 54 s); `./gradlew test build` verde (1.327 testes, 4 min 27 s).

Branch `planetas-f3b` (01/11/2026, cubo, um cliente por vez): ceres 14 (2 min 47 s), jupitermoon 33 (6 min 26 s), jupitertrip 11 (6 min 58 s), moonsland 24 (3 min 28 s), venustrip 9 (2 min 48 s), mercurytrip 9 (4 min 50 s), marsorbit 9 (6 min 5 s), mars 10 (3 min 42 s), overlap 11 (3 min), skydiscs 9 (3 min 10 s), cubeworld 61 (3 min 49 s), todos com 0 falhas (os tempos incluem subir e fechar o cliente); `./gradlew test build` verde. Prints em `run-test/planetas-f4-prints/`.

Branch `planetas-f3` (01/11/2026, cubo, um cliente por vez): jupitertrip 11 (6 min 54 s), moonsland (3 min 29 s, 4 pousos), venustrip 9, mercurytrip 9, overlap 11, skydiscs 9, marsorbit 9, mars 10, cubeworld 61, todos com 0 falhas; `./gradlew test build` verde (1.298 testes). Ver o resultado em `docs/PLANO_PLANETAS_DISTANTES.md` ("F3: resultado").

Branch `planetas-f2` (01/11/2026, depois de mesclar o `main`, um cliente por vez): venusmercury 35, venusland 14, mercuryland 14, suitheat 10, venustrip 9, mercurytrip 9, mars 10, overlap 11, skydiscs 9, todos com 0 falhas.

A regressão roda os autotestes das naves e dos multiblocos em paralelo (3 clientes, ~8 min) em `run-test/<trecho>/` e imprime
passou/falhou por trecho. Última rodada (27/10/2026, `main` depois do merge da 2e e da 2g, 19 trechos, 24 min): 0 falhas em ship 30,
shipflight 30, shipconvert 151, shipground 16, shipascent 27, shipdescent 52, shipdeckuse 30, shipseam 46, multiblock 169, mars 10,
shipanchor 38, shipanchor2 24, moonbase 24, story 45, marsorbit 9 (agora com verificações); sob carga falharam `shipdeckreal` (atrito do ferro),
`blueprint` (planta em branco) e `tier2` (galão de hidrogênio), que passaram sozinhos (24/0, 34/0, 37/0); `shipsee` 23/1 (C1, pendência
conhecida, falha também no commit anterior ao merge). Um trecho sozinho, na sua pasta: `./gradlew runClientTest<Trecho>` (por exemplo
`runClientTestShipsee`); `runClientTest -PshOnly=<trecho>` grava em `run-test/logs/`. Os autotestes nunca tocam em `run/` (mundos de quem joga).

## Mapa da documentação

| Arquivo | Conteúdo |
|---|---|
| `README.md` | Como jogar, controles, como rodar e testar, limitações por fase |
| `docs/PLANO_TIERS.md` | Progressão inteira em 4 tiers e a ordem das etapas |
| `docs/PLANO_SOBREVIVENCIA.md` | Tier 1: materiais, oxigênio, foguete, base, história |
| `docs/DESIGN_FOGUETE.md` | Física e contratos do foguete, reentrada, multiblocos |
| `docs/MISSAO_LUA.md` | Missão Terra → Lua → Terra com orçamento de Δv |
| `docs/PLANO_NAVES.md` | Naves andáveis: arquitetura, fases e resultados |
| `docs/PLANO_NAVE_ATMOSFERA.md` | Andar na nave dentro do planeta (estudo e plano) |
| `docs/PLANO_LOD_PLANETA.md` | LODs do planeta inteiro |
| `docs/TEXTURAS_CONECTADAS.md` | Texturas conectadas (vidro, tanques) |
| `docs/GERADOR_PLANETAS.md` | Planetas por parâmetros (formato JSON) e Marte |
| `docs/F5_IDS.md` | Ids do conteúdo da F5 dos planetas distantes (contrato entre código e arte; 22 texturas pedidas) |
| `docs/PALETA_ROCHAS.md` | Paleta de rochas e areias dos planetas (11 cores), mapeamento por corpo e minérios pendentes |
| `docs/TIER2_IDS.md` | Ids do conteúdo do Tier 2 (contrato entre código e arte) |
| `docs/PLANO_PLANETAS_DISTANTES.md` | Planetas distantes (etapa 4 dos tiers): Vênus, Mercúrio, Júpiter e luas, Ceres; escala, Δv, fases e decisões |
| `docs/PLANO_CUBO_ESFERA.md` | Planetas em cubo-esfera: faces, projeção, arestas e cantos, geração (mistura de ruído), física e travessias, mundos existentes, riscos, fases F0 a F6 e decisões D1 a D12 |
