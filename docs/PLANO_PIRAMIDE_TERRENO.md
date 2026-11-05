# Plano: pirâmide de dados do terreno (vista de longe nítida na Terra)

Decidido com o usuário em 05/11/2026: seguir rumo ao melhor resultado final, sem pressa, na ordem recomendada. Substitui as etapas do gerador híbrido de `PLANO_LOD_PLANETA.md`, que
foi descartado pelas medições do spike S1 (seção "Spike S1" daquele arquivo e "Medições" abaixo).

## Problema

De longe, a Terra é a malha orbital sobre um mapa global de 320 blocos. Em voo rápido é só isso que aparece (o DH não acompanha, nem deve), e parado o trecho nítido do DH termina numa
borda reta contra a malha borrada, com cores que não batem. As costas ficam serrilhadas.

## Medições (04/11/2026, autoteste `-PshOnly=lod`, um ponto da Terra, no cilindro legado: ver "Correção" em Resultados)

| Medida | Resultado |
|---|---|
| Erro de altura do DH contra o gerador de chunks | mediana 0, p90 1 (perto) a 4 (longe); extremos -11 a +59 |
| Erro de altura do mapa de 320 blocos | mediana 1, p90 12 (perto) a 23 (longe); extremos -70 a +56 |
| Tick do servidor parado, em 3 altitudes | 6,1 a 8,0 ms, nenhum "Can't keep up" |
| Tick do servidor a 100 blocos/tick, sem a pausa do foguete | 6,2 a 7,6 ms, nenhum "Can't keep up" |
| Vista a 100 blocos/tick | só a malha borrada; 10 s depois de parar, o trecho do DH ainda não veio |
| Taxa do bake do mapa | ~11.000 nós/s somando 14 threads, ~800 nós/s por thread (dos tempos do mapa; ver F0 e F1 em "Resultados") |

Conclusões: o gerador próprio do DH não tem erro nem lentidão para consertar e fica fora. A CPU do servidor sobra. O que falta é dado de terreno com mais resolução.

## Ideia

A malha orbital já é adaptativa (células de ~1,5 pixel na tela) e lê o terreno por `PlanetTerrain`. O gargalo é o dado, não a geometria. Em vez de seis quadtrees de malhas, uma
**pirâmide de dados**: blocos de dados (tiles) de `N x N` nós por face do cubo, com célula de 160, 80, 40, 20 e 10 blocos, calculados sob demanda perto da câmera. `PlanetMapTerrain` responde pelo
tile mais fino pronto naquele ponto e cai para o mapa de 320 blocos, que continua sendo a base. Quem lê o terreno (malha, esfera do corpo) ganha sem mudar de desenho.

- **Quem calcula:** o servidor, com o gerador real, como o bake do mapa (o cliente não tem o gerador em servidor dedicado). O cliente pede, o servidor responde por pacote.
- **Cache em disco** no mundo, por tile, para só calcular uma vez.
- **Outros planetas:** os por parâmetros já são analíticos e a malha já os amostra direto: nada a fazer na malha. A pirâmide vale para quem tem gerador vanilla, com um mapa por planeta, inclusive
  um procedural desse tipo. O código não pode ter nada específico da Terra.

## Fases

Cada fase termina verificada em jogo e commitada; o `STATUS.md` acompanha.

- **F0, custo (spike):** medir nós/s do gerador real em 1 e 4 threads, com altura só e com altura e bioma. Decide `N` e quantos níveis cabem. Critério para seguir: um tile perto da câmera em menos de ~2 s.
- **F1, prova visual:** só em integrado, sem rede nem disco: calcular os tiles em volta do jogador e consultá-los em `PlanetMapTerrain`. Prints a 1.000, 2.500 e 4.900 contra a linha de base
  do `lod`. Critério: as costas deixam de ser serrilhadas e o erro de altura cai (p90 abaixo de 5 em volta da câmera). Se não melhorar o que se vê, o plano para aqui.
- **F2, de verdade:** pedidos por pacote, fila com prioridade por distância e direção do movimento, cancelamento, cache em disco, limite de memória, invalidação por `version()` sem reconstruir a malha a cada tile.
- **F3, a borda com o DH:** cor da malha igual à do DH (hoje a cor é a média do bioma, o DH usa o bloco e a tinta) e a área azul lisa a 1.000 de altitude nos primeiros 20 s.
- **F4, voo:** em voo rápido, pedir só níveis grossos à frente da trajetória; medir com o foguete de verdade, com a pausa de geração do DH.
- **F5, esfera do corpo:** a esfera vista do espaço (`BodyMeshGeometry`) ganha uma calota adaptativa perto da câmera (`BodyCap`).
- **F6, regressão e documentação:** nos dois presets (no cilindro os tiles são por faixa de latitude ou a pirâmide fica só no cubo: decidir em F2).

## Resultados

**F0 (05/11/2026, `-PshOnly=lodrate`):** 850 a 910 nós/s numa thread, no gerador ainda frio: 1,2 a 1,3 s por tile de 33x33, dentro do critério. A linha de 4 threads desse teste não vale (950 a 1.532 nós/s): o stream paralelo não escalou; F1 mediu com pool explícito.

**F1 (05/11/2026, `-PshOnly=lodtiles`, com e sem `-PshDh=false`, cilindro legado, latitude 20, longitude 15):** 256 tiles (8 x 8 de cada célula: 160, 80, 40 e 20).

| | Antes | Depois |
|---|---|---|
| Erro de altura do terreno de longe, grade de 2,7 km | mediana 3, p90 24, de -58 a 46 | mediana 1, p90 3, de -14 a 10 |
| Erro de altura do terreno de longe, grade de 10,7 km | mediana 4, p90 25, de -56 a 49 | mediana 1, p90 6, de -31 a 51 |

- **Custo:** 11,3 s sem DH (24.603 nós/s com 8 threads, 354 ms por tile numa thread) e 19,4 s com o DH gerando ao mesmo tempo (14.390 nós/s, 605 ms). Nenhum "Can't keep up". Bem mais barato que a estimativa pelo bake.
- **O que se vê sem DH (o voo rápido):** manchas borradas viram costas, ilhas, lagos e relevo. Critério da fase cumprido: o plano segue.
- **O que continua com DH:** a borda reta do trecho do DH a 2.500 e 4.900, com o DH mais escuro e a malha mais viva: é cor, não resolução (F3).
- **Sem conclusão:** a área azul lisa a 1.000 só aparece no print de antes, mas o de depois é bem mais tarde, com o DH completo. Riscos brancos a 1.000 sem DH aparecem antes e depois (parecem nuvens; não confirmado).
- **Limite:** tiles só em autoteste, entregues de uma vez, sem mistura na borda entre níveis.

**F2 (05/11/2026, `-PshOnly=lod`, cilindro legado):** de verdade, por pacote. `TerrainTileClient` pede a cada meio segundo o que falta (`TerrainTilePlanner`: nível mais grosso primeiro, do perto ao longe, 8 x 8 tiles de 160, 80, 40 e 20 blocos), e cada lista substitui a anterior. `TerrainTileService` responde do disco (`data/spacehorizons/tiles_<planeta>/<impressão digital>/`) ou do gerador, em até 4 threads de baixa prioridade. Até 2.000 tiles na memória do cliente. A malha orbital tem versão própria (`detailVersion`) e reconstrói no máximo uma vez por segundo; as esferas do céu não refazem.

- Erro de altura da vista de longe: mediana 1, p90 2 perto e 5 longe, de -30 a 50.
- Tick do servidor de 4,8 a 8,3 ms, nenhum "Can't keep up", a 100 blocos/tick inclusive. Malha em ~40 ms por reconstrução.
- Depois de esquecer tudo na memória: 256 do disco, 0 calculados (verificação no `lod`).
- Pedidos repetidos corrigidos: 401 recebidos para 256 queridos antes, 279 para 279 depois.
- **Limites:** servidor dedicado e dois jogadores não testados; sem mistura na borda entre níveis; em voo a 2 km/s só chegam os níveis grossos.

**F3 (05/11/2026), a borda com o DH:**

- **Área azul lisa:** abaixo de 2.000 de altitude a malha abria um buraco até o alcance do DH, contando com ele antes de chegar, e o céu aparecia ali. Agora só conta com os chunks. Sumiu do print a 1.000 de altitude aos 20 s. Era também por esse buraco que Júpiter aparecia abaixo do horizonte de Io nas visadas antigas do `skydiscs`, que mudavam o relógio depois de escolher o lugar: o teste foi corrigido (relógio primeiro, 8 longitudes, Júpiter a 82 graus).
- **Cor da vegetação:** a tinta do bioma é a cor pura, e o bloco é a textura vezes ela. `BiomeColors.VEGETATION_TEXTURE = 0,75`, medido dos dois lados da borda: malha (82, 120, 68) contra DH (75, 108, 59), antes (104, 150, 74). Neve, areia e rocha não foram medidas nem mudadas.
- **Cor da água:** a malha ignorava o bioma e usava a paleta fixa do planeta, então o DH aparecia como retângulos azul-marinho no oceano fundo. Com mapa ou tile, a água agora usa a tinta do bioma vezes `WATER_TEXTURE = 0,65` (o DH mostra de 0,62 a 0,67 dela, descontada a luz da malha), e `PlanetMap` e os tiles só interpolam a cor entre nós da mesma classe, terra ou água, sem franja na costa (`ColorBlend`). Os retângulos sumiram; sobra uma linha fina em alguns pontos da borda. A paleta do planeta fica só para quem não tem mapa.
- **Efeito colateral:** a Terra vista de longe fica mais escura também da órbita. O usuário olhou e aprovou em 05/11/2026, antes da correção da água, que escureceu um pouco mais o mar.

Regressão depois de F2 e F3 (cubo, um cliente por vez): `cubemap` 8/0, `cubeworld` 61/0, `overlap` 11/0, `skydiscs` 16/0, `shipsky` 58/0, `marsorbit` 9/0, `./gradlew test` verde.

**Correção (05/11/2026).** Até aqui escrevi "cubo" para as rodadas de `runClientTest -PshOnly=...`, mas elas saíam no cilindro legado: `-PshPreset=cube` só valia nas tarefas por trecho (o log mostrava `calculando 2048x798`, contra `6 faces de 512x512` no cubo). Corrigido no `build.gradle`. Os números das seções F1 e F2 são do cilindro; `cubemap`, `cubeworld`, `overlap`, `skydiscs`, `shipsky` e `marsorbit` já rodavam no cubo, mas sem medir o ganho. A medida no cubo está abaixo.

**F3 e F5 no cubo de verdade (05/11/2026, `lod` e `lodcap` com `-PshPreset=cube`, log com `6 faces de 512x512`):** erro de altura da vista de longe com mediana 1, p90 2 perto e 6 longe (de -95 a 55); DH com mediana 0, p90 até 5. Tick do servidor de 6,4 a 8,2 ms, nenhum "Can't keep up", a 100 blocos/tick inclusive. Malha em ~67 ms por reconstrução (~40 no cilindro), fora da thread de desenho. 256 tiles voltam do disco sem recalcular. Um tile ocupa ~2 KiB em disco.

**F4, voo de foguete (05/11/2026, cilindro legado; a rodada no cubo é o último item):**

- `TerrainTilePlanner` pede 5 s à frente da trajetória, sem deixar o observador de fora, e só até o nível que ainda se vê da altitude. `PlanetMeshRenderer` não apaga mais a malha em voo rápido (o limite de "teletransporte" era 256 blocos; agora 2.048).
- O foguete desce pela dimensão de espaço até ~1.270 de altitude: até ali quem desenha é a esfera, daí a F5.
- **Travamento ao entrar na Terra:** em mundo novo, o servidor parou ~2 s esperando chunk logo depois da troca (`getChunk`, `Can't keep up` de 2,3 a 3,4 s) com os tiles ligados. O cálculo dos mapas, em 14 threads, estava rodando junto. Com os mapas já prontos (`-PshOnly=lodflight`), com e sem tiles dão o mesmo voo: 1.142 para 628 e 1.131 para 680 de altitude em 2 s, nenhum "Can't keep up". A rodada com tiles foi interrompida pelo sistema por pouca memória um pouco depois disso, já perto do pouso. **Em aberto:** nos primeiros minutos de um mundo novo o travamento ainda pode ocorrer.
- As dimensões de teste do cubo, que só existem em mundo legado, não calculam mais o mapa antes de alguém entrar nelas.
- **No cubo (`-PshOnly=lodflight -PshPreset=cube`, com e sem `SH_NOTILES=1`, mapas prontos):** os dois voos completam decolagem, órbita, reentrada e pouso, praticamente iguais (pouso nos ticks 5.129 e 5.131, a 0,44 b/t). Com e sem tiles: média dos ticks 200 a 400 da subida, 55,8 e 47,6 ms; maior tick na janela da troca para o espaço, 992 e 511 ms; maior tick na reentrada, 412 e 249 ms; um `Can't keep up` de 2,1 s na subida só com tiles, o limite cruzado por pouco (os dois voos atrasam quase o mesmo nesse trecho). Nenhuma parada na troca para a Terra. Na descida, de 59 a 117 tiles faltando dos ~250 pedidos.

**F5, esfera vista de perto (05/11/2026, `-PshOnly=lodcap`, cilindro e cubo):** `BodyCap` desenha sobre a esfera, a partir de onde a célula dela passa de 3 pixels embaixo da câmera, uma calota com a grade adaptativa da malha, fixa no corpo, com a mesma cor e o mesmo shader (`BodyCapGeometry`). `TileFocus` pede tiles também do espaço e da nave. A 5.200 e a 1.300 de altitude as manchas viram costas recortadas; a 30.000 o ganho é pequeno. Na mesma altitude, no espaço e na Terra, terreno e cores batem (só o DH é diferente, porque só existe na Terra).

**Memória (o "Bug 5" antigo):** com a calota cuidando do perto, a esfera baixou de 2.048 para 1.024 segmentos (de ~84 MB para ~21 MB por corpo) e o cache solta os níveis maiores sem uso há 30 s. Medido: 16 a 20 MB no total das esferas no `lodcap`. Ainda não medido: o uso total de memória do jogo.

**Parede do DH sobre a malha (05/11/2026, `-PshOnly=lodedge`, cubo; pedido do usuário):**

- **Causa:** o desnível real entre o DH e a malha é o `SINK`, de 3 blocos (5 a 16 km, pela diferença de raio do `earthCurvatureRatio`), de 1 a 2 px. O que parecia degrau era a face que o DH levanta até o fundo da coluna quando o vizinho não tem dado, em `ColumnBox.makeAdjVerticalQuad`. A malha é desenhada antes do DH, com profundidade só dela, então a face aparece inteira, embora quase toda fique abaixo da superfície da malha.
- **Correção:** `ColumnBoxEdgeWallMixin` corta essa face nos planetas. A primeira versão mirava o ramo de vizinho nulo de `addBoxQuadsToBuilder`, apontado pela leitura do bytecode, e os contadores do autoteste mostraram que ele nunca roda: `makeLodRenderData` sempre passa colunas do pool, vazias quando o vizinho não chegou.
- **Medida:** cerca de 4 milhões de faces cortadas, nenhuma mantida (com `SH_DHWALLS=1`, o contrário). Olhando do centro do que carregou, as bordas ficam de costas e a parede não aparece; por isso o `lodedge` também salta 6.000 blocos e olha de volta. A 1.000 de altitude, o paredão marrom, de ~35 px numa tela de 2.560, some.
- **O que sobra:** nas bordas de costas, uma faixa de água mais clara, igual com e sem a parede (hipótese: a água do DH sem o fundo do mar atrás); com a borda de frente, pontos pretos e duas lascas finas. O DH continua sem ver a profundidade da malha: desenhar a malha depois dele resolveria o caso de vez, mas muda a cor do oceano aprovada e custa um passe novo.

## Verificação

- `lod` ganha os mesmos prints e a medida de erro de altura do mapa, antes e depois.
- Regressão de quem lê o terreno: `cubemap`, `cubeworld`, `overlap`, `skydiscs`, `shipsky`, `marsorbit`.
- JUnit da pirâmide sem Minecraft: escolha do tile, volta da face, interpolação na borda entre níveis (sem degrau).

## Riscos

- Custo do gerador real: se F0 der muito caro, menos níveis ou tiles menores.
- Degrau visual entre níveis e entre tiles de faces diferentes (interpolar nas bordas; é o mesmo problema da aresta do cubo).
- Reconstruir a malha a cada tile que chega (limite já existe: `MIN_REBUILD_NANOS`).
- O mapa carrega a cor por média de bioma: mais resolução não resolve sozinha a diferença de cor com o DH (por isso F3).

## Decisões provisórias (seguem até o usuário dizer outra coisa)

| | Decisão |
|---|---|
| P1 | Pirâmide de dados em vez de quadtrees de malhas, pelas medições acima |
| P2 | Gerador próprio do DH fora; volta só se uma medição futura mostrar erro ou lentidão |
| P3 | Sem mudar o alcance do DH nesta etapa |
