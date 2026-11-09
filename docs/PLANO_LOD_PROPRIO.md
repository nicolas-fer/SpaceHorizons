# Plano: gerador de LOD próprio e saída mais cedo para o espaço

> **Decisão do usuário em 06/11/2026:** o DH será removido, em favor de um LOD só do mod. A **F3 está cancelada** e a **F4 passa a ser a regressão do LOD novo**, comparada com os números do DH. O estudo abaixo fica como referência. O plano do LOD novo depende do ok do usuário.

Pedido do usuário em 05/11/2026: ainda demora muito para carregar ao sair do planeta, principalmente em Marte, e isso trava. Decisões dele: criar o gerador de LOD próprio, diminuir a altitude de troca para o espaço e, acima de
1.000 a 1.500 de altitude, usar LODs muito grandes. Retoma a ideia de `PLANO_LOD_PLANETA.md`, descartada antes pelas medições da Terra parada no ar: elas não mediam o foguete subindo nem os outros corpos.

## O que o estudo do DH 3.3.4 mostrou

Lido no bytecode descompilado (`WorldGenerationQueue`, `DhWorldGenerator`, `DhRoughSurfaceGenerator`, `LodQuadTree`, `GeneratedFullDataSourceProvider`) e na API 7.2.0.

- **Como o DH pede:** `LodQuadTree` calcula o detalhe esperado pela distância e pede seções. Cada tarefa preenche 64 x 64 colunas, com coluna de `2^detalhe` blocos, então uma tarefa custa o mesmo em qualquer detalhe.
- **`getLargestDataDetailLevel` manda em tudo:** se o pedido é mais grosso que esse valor, `canGenerateDetailLevel` falha, o resultado volta `REQUIRES_SPLITTING` e `LodQuadTree` repete o pedido nos 4 filhos, até caber.
- **O nosso gerador nunca sobrescreveu esse valor.** O padrão da API é 0 (1 bloco); o gerador do próprio DH declara 12. Por leitura do código, `PlanetLodGenerator` (Lua, Marte e os demais corpos) recebe tudo em resolução de bloco: uma seção de
  4.096 blocos vira 4.096 tarefas de 4.096 colunas. Nos 256 chunks de alcance do autoteste, são ~16 mil tarefas e ~67 milhões de colunas de terreno, em 14 threads. A conferir em jogo (F1).
- **Validação ligada:** `runApiValidation` é true por padrão e o javadoc manda desligar em produção. O gerador do DH só liga em build de desenvolvimento.
- **A Terra usa o gerador do DH:** `DhRoughSurfaceGenerator` amostra 1 coluna a cada 2 em cada eixo, procura a superfície no ruído real e interpola o resto. Bate com os chunks (erro mediano 0), mas ocupa as threads: o mapa da Terra leva
  83 s sem DH, ~140 s com o foguete no espaço (DH cancelado) e de 241 a 427 s com ele gerando.
- **Um gerador registrado substitui o do DH por inteiro:** a API não delega. O nosso tem de responder todos os níveis.
- **Ajustes pela API:** `threadCount`, `threadRuntimeRatio`, `GeneratorPlan` e `chunkGeneratorMode`. A prioridade das threads só existe no arquivo de configuração.

## O que trava ao sair do planeta

- **Chunks reais no trajeto, não LOD:** quem para o foguete são os chunks do corredor (`ChunkGate`). Em Marte, 882 ticks (44 s) de espera entre 817 e 2.715 de altitude; antes da correção do portão, os mesmos 44 s apareciam como `Can't keep up` de 43,7 s.
- **Altitude de saída:** 5.000 na Terra, ~2.700 em Marte. A saída antecipada exige mais de 40 b/t na horizontal, e o foguete sobe a 12 a 35 b/t: ele fica na dimensão do planeta até o fim.
- **A descida já é baixa:** entra na dimensão do planeta a 1.200 sobre o terreno na Terra e ~640 em Marte. Acima disso a dimensão de espaço desenha a esfera e a calota de tiles (`BodyCap`), sem chunk nenhum.
- **Disputa de CPU:** corredor, DH (14 threads) e mapa (14 threads) competem em 28 núcleos lógicos.

## Fases

Cada fase termina medida em jogo, com o antes e o depois, e commitada. O `STATUS.md` acompanha.

- **F0, base:** corrigir o portão de chunks (`ChunkReady`) e prender a espera ao chão (`FrameBridge.heldOverGround`). Sem isto o foguete não espera de verdade ou salta ao ser solto.
  **Resultado (05/11/2026):** feita; números no `STATUS.md`. Média dos ticks na subida de 57 a 72 ms para 8 a 12 ms, sem `Can't keep up` de 2 s; em troca, paradas no ar (até 59 ticks na Terra e 82 em Marte), que a F2 deve tirar.
- **F1, LOD grande nos corpos:** `PlanetLodGenerator` declara `getLargestDataDetailLevel` 12 e desliga a validação. Medir colunas calculadas e histograma de detalhe antes e depois, esperas em `marsorbit` e prints do horizonte em Marte. Critério: o
  horizonte fica pronto mais depressa, sem piorar a imagem, e as esperas caem.
  **Resultado (06/11/2026):** feita; números no `STATUS.md`. A hipótese de reduzir a espera no voo não se confirmou: o gerador de Marte gasta menos de 0,5 núcleo.
- **F2, sair mais cedo:** o foguete sai ao passar de `ZoneSwitch.leaveHeight` sobre o terreno (Terra 1.500, Marte ~800, Lua ~375), qualquer que seja a velocidade, com a histerese que já existe contra a entrada. Física e calor não dependem da dimensão. Medir
  esperas, tempo da decolagem à troca e a imagem na troca. Critério: nenhuma espera longa na subida em Marte e na Terra, e sem salto visível na troca. A nave entra na fase seguinte a esta só se o foguete ficar bom.
  **Situação (06/11/2026):** implementada, sem commit, a fechar depois do plano L. A reprovação do `cubefly` foi engano: ele roda no preset legado, e nele dá 13/0. Sobra o pisca do `marsorbit`, que depende do relógio: passou (9/0) nas últimas rodadas sem DH e reprovou (8/1) na última com DH.
- **F3, gerador próprio da Terra (CANCELADA em 06/11/2026):** `PlanetLodGenerator` também para os planetas de estilo Terra, escolhendo a fonte pelo detalhe da coluna: mapa global acima de ~256 blocos (sem ruído), tiles da pirâmide de ~32 a ~256 (calculados uma vez, em cache no mundo) e
  gerador real abaixo disso, amostrando 1 coluna a cada 2, como o DH. Começa por um spike: custo por tarefa, erro de altura e cor contra o gerador do DH. Critério: erro perto da câmera igual ao atual e o mapa de novo perto de ~140 s com o DH ligado. Se a
  imagem piorar perto da câmera, o detalhe fino fica mais tempo no gerador real.
- **F4, regressão do LOD novo (substitui a anterior):** nos dois presets, contra os números do DH: FPS, memória, tempo de geração, esperas na subida e prints no chão, a 300, 800 e 1.500 de altitude e na troca de dimensão.

## Riscos

- O DH grava o que gerou no banco do mundo: mundos que já têm LOD no detalhe antigo não regeneram sozinhos.
- Sair mais cedo muda o relógio dos voos: testes que dependem de marcos de altitude podem precisar de ajuste. A troca a 1.500 na subida ainda não foi vista; na descida, a ~1.270, já acontece.
- Uma espera longa continua sendo o foguete parado no ar. A fase F2 é o que deve eliminá-la, não a espera em si.
- O mixin da parede (`ColumnBoxEdgeWallMixin`) e estas premissas ficam presos ao DH 3.3.4.

## LOD só do mod (L0 a L5, aprovado pelo usuário em 06/11/2026)

**Como é:** uma faixa de blocos de 33 x 33 nós, ancorada no plano da dimensão, entre os chunks e a malha orbital, no lugar que era do DH (`client/planetmesh/Lod*`). Usa `spaceHorizonsCurve`, a mesma curva dos chunks, então encaixa neles pela fórmula, e `PlanetMeshGeometry.shadeVertex`, a mesma fonte de altura e cor da malha e da esfera. É desenhada antes dos chunks, com a profundidade da malha: qualquer chunk carregado a cobre. Desde a L4 o DH não existe mais no mod.

- **L0, referência ✅:** autoteste `lodbase` (`-PshOnly=lodbasemars`, `lodbaseearth`, com `-PshDh=false` para tirar o DH). Em Marte, com DH: 99 a 175 FPS, mapa em 171 s. Sem DH: 248 a 279 FPS, mapa em 43 s. Na Terra, com DH: 107 a 136 FPS, mapa em 129 s. Sem DH: 264 a 279 FPS, mapa em 41 s. Os números de "troca" desta rodada não valem: depois da travessia o cenário virava a câmera com `tp`, e nos eixos da dimensão de espaço ela olhava para longe do planeta.
- **L1, Marte ✅:** 223 a 247 FPS do chão a 1.500, heap de 1,2 a 1,8 GB e 12 a 13 MB de memória direta. Sem emenda a 1.500; a 300, uma transição leve na borda dos chunks. A cor do regolito no JSON de Marte passou à média da textura, antes mais laranja. As linhas escuras dos degraus existem nos chunks reais: o DH era fiel ao mundo, e a faixa as suaviza.
- **L2, Marte ✅:** a troca no voo real (`marsorbit`, prints `mo_troca_*`) ficou contínua, em cor, composição e câmera, com a mesma esfera e calota no espaço. Quatro correções: a chegada do veículo não conta como troca de fonte da câmera (`CameraSeam`; era um giro de 159°); o mesmo foguete noutro mundo não é um embarque (`RocketPilot`; voltava à primeira pessoa e repetia a dica); esferas e calota ficam prontas antes da troca, a 70% da altura de saída (`BodyCap`, `BodyRenderer`); e o céu já sabe de onde olhar, com o último quadro segurado até o foguete estar pronto, no máximo 0,5 s (`ShipView`, `GameRendererMixin`). No trecho, ~116 FPS com e sem DH (quadro p50 de 8,4 ms, que parece um limite do cenário; não confirmado). A Terra entra na L3.
- **L3, Terra ✅, com ressalvas:** 246 a 278 FPS do chão a 1.500, contra 107 a 136 com o DH; mapa pronto em 37 s, contra 129 s; erro de altura com mediana 1, p90 1 perto e 6 longe (DH: mediana 0, p90 até 5). `cubemap` 8/0, `cubeworld` 61/0, `venustrip` 9/0, `overlap` 11/0, `skydiscs` 16/0. Tiles até célula de 10 blocos perto do chão; tile novo refaz os blocos aos poucos, sem abrir buraco; sem a neblina de distância do vanilla nos planetas; nuvens encolhem acima da camada; visto de baixo, o mar do LOD não existe. **Ressalvas:** a Terra perto fica mais lisa que no DH, que tinha colunas de até 1 bloco, árvores e penhascos; no primeiro quadro da troca na Terra aparece preto por até ~40 ms, em vez do quadro segurado de Marte (causa não achada); `venustrip` ainda espera ~795 ticks por chunks na subida; `shipsky` não carrega sem o DH (diagnóstico do DH, sai na L4).
- **L4, remoção do DH ✅ (08/11/2026):** commit próprio e reversível. Saíram `dh/*`, `client/planetmesh/dh/*`, o mixin da parede da borda, o JSON de mixins do DH, o autoteste `dhvazio` (e `lodedge`, `lodmars`), a dependência no `neoforge.mods.toml` e no `build.gradle` (`-PshDh` não existe mais). A malha orbital toma o raio da faixa como alcance perto (`PlanetMeshRenderer.innerRadius`). Bateria sem o DH, um cliente por vez, no cubo salvo onde indicado: `./gradlew test build` verde; `shipsky` 58/0 (antes, sem o DH instalado, parava em `NoClassDefFoundError IDhApiEvent`); `marsorbit` 9/0, `mars` 10/0, `moonsland` 12/0, `cubeworld` 61/0, `cubemap` 8/0, `shipflight` 30/0, `shipdescent` 58/0, `cubefly` 13/0 e `cubetransfer` 11/0 (legado), `lod` passou; `pilotsky` 13/3 numa rodada e 16/0 em duas repetições (intermitente, ver o STATUS). Números: Marte 207 a 279 FPS (cubo e cilindro), mapa em 37 s (cubo) e 67 s (cilindro); Terra 235 a 271 FPS no cubo e 220 a 275 no cilindro, mapa em 48 e 67 s; `fps` de 227 a 280 do chão ao espaço, voo a 100 b/tick com 251 FPS e 14 quadros acima de 33 ms; `flightd` com 251 a 278 FPS e, na troca de dimensão, 2 quadros acima de 33 ms e nenhum acima de 100 ms; heap até 2,6 GB. Uma rodada da Terra com outros processos pesados na máquina deu 89 a 193 FPS; repetida com a máquina livre, a queda sumiu.
- **L5, comparação com o DH ✅ (08/11/2026):** mesmo cenário `lodbase`, cubo. Pior FPS de cada altitude contra o pior do DH: Marte ×1,8 a ×2,3 (175 a 279 contra 87 a 180), Terra ×1,9 a ×2,2 (230 a 274 contra 107 a 168); p99 de quadro de 5 a 11 ms contra 16 a 33 ms. Heap de 0,8 a 2,0 GB contra 1,7 a 2,8 GB; memória direta de 12 a 29 MB contra 61 MB. Mapa pronto: Marte 37 s contra 171 s, Terra 48 s contra 129 s. Esperas na subida: `flightd` sem nenhuma (DH: 123 e 144 ticks), `marsorbit` 36 ticks (DH: 882), `shipdescent` 846 (DH: 1.026); parte disso vem da F1 e da F2, não só do LOD. Única piora medida: a Terra de perto mais lisa (erro de altura mediano 1 contra 0). Prints lado a lado na página entregue ao usuário (artifact "LOD próprio contra o DH").
