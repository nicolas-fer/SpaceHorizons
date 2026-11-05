# Plano: pirâmide de dados do terreno (vista de longe nítida na Terra)

Decidido com o usuário em 05/11/2026: seguir rumo ao melhor resultado final, sem pressa, na ordem recomendada. Substitui as etapas do gerador híbrido de `PLANO_LOD_PLANETA.md`, que
foi descartado pelas medições do spike S1 (seção "Spike S1" daquele arquivo e "Medições" abaixo).

## Problema

De longe, a Terra é a malha orbital sobre um mapa global de 320 blocos. Em voo rápido é só isso que aparece (o DH não acompanha, nem deve), e parado o trecho nítido do DH termina numa
borda reta contra a malha borrada, com cores que não batem. As costas ficam serrilhadas.

## Medições (04/11/2026, autoteste `-PshOnly=lod`, cubo, um ponto da Terra)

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
- **F5, esfera do corpo:** decidir se a esfera vista do espaço (`BodyMeshGeometry`, até 2.048 segmentos) também precisa de detalhe adaptativo; ela é fixa no corpo, então pede outra solução.
- **F6, regressão e documentação:** nos dois presets (no cilindro os tiles são por faixa de latitude ou a pirâmide fica só no cubo: decidir em F2).

## Resultados

**F0 (05/11/2026, `-PshOnly=lodrate`):** 850 a 910 nós/s numa thread, no gerador ainda frio: 1,2 a 1,3 s por tile de 33x33, dentro do critério. A linha de 4 threads desse teste não vale (950 a 1.532 nós/s): o stream paralelo não escalou; F1 mediu com pool explícito.

**F1 (05/11/2026, `-PshOnly=lodtiles`, com e sem `-PshDh=false`, cubo, latitude 20, longitude 15):** 256 tiles (8 x 8 de cada célula: 160, 80, 40 e 20).

| | Antes | Depois |
|---|---|---|
| Erro de altura do terreno de longe, grade de 2,7 km | mediana 3, p90 24, de -58 a 46 | mediana 1, p90 3, de -14 a 10 |
| Erro de altura do terreno de longe, grade de 10,7 km | mediana 4, p90 25, de -56 a 49 | mediana 1, p90 6, de -31 a 51 |

- **Custo:** 11,3 s sem DH (24.603 nós/s com 8 threads, 354 ms por tile numa thread) e 19,4 s com o DH gerando ao mesmo tempo (14.390 nós/s, 605 ms). Nenhum "Can't keep up". Bem mais barato que a estimativa pelo bake.
- **O que se vê sem DH (o voo rápido):** manchas borradas viram costas, ilhas, lagos e relevo. Critério da fase cumprido: o plano segue.
- **O que continua com DH:** a borda reta do trecho do DH a 2.500 e 4.900, com o DH mais escuro e a malha mais viva: é cor, não resolução (F3).
- **Sem conclusão:** a área azul lisa a 1.000 só aparece no print de antes, mas o de depois é bem mais tarde, com o DH completo. Riscos brancos a 1.000 sem DH aparecem antes e depois (parecem nuvens; não confirmado).
- **Limite:** tiles só em autoteste, entregues de uma vez, sem mistura na borda entre níveis.

**F2 (05/11/2026, `-PshOnly=lod`, cubo):** de verdade, por pacote. `TerrainTileClient` pede a cada meio segundo o que falta (`TerrainTilePlanner`: nível mais grosso primeiro, do perto ao longe, 8 x 8 tiles de 160, 80, 40 e 20 blocos), e cada lista substitui a anterior. `TerrainTileService` responde do disco (`data/spacehorizons/tiles_<planeta>/<impressão digital>/`) ou do gerador, em até 4 threads de baixa prioridade. Até 2.000 tiles na memória do cliente. A malha orbital tem versão própria (`detailVersion`) e reconstrói no máximo uma vez por segundo; as esferas do céu não refazem.

- Erro de altura da vista de longe: mediana 1, p90 2 perto e 5 longe, de -30 a 50.
- Tick do servidor de 4,8 a 8,3 ms, nenhum "Can't keep up", a 100 blocos/tick inclusive. Malha em ~40 ms por reconstrução.
- Depois de esquecer tudo na memória: 256 do disco, 0 calculados (verificação no `lod`).
- Pedidos repetidos corrigidos: 401 recebidos para 256 queridos antes, 279 para 279 depois.
- **Limites:** só no cubo em jogo (o cilindro passa pelo mesmo código, sem teste); servidor dedicado e dois jogadores não testados; sem mistura na borda entre níveis; em voo a 2 km/s só chegam os níveis grossos.

**F3 (05/11/2026), a borda com o DH:**

- **Área azul lisa:** abaixo de 2.000 de altitude a malha abria um buraco até o alcance do DH, contando com ele antes de chegar, e o céu aparecia ali. Agora só conta com os chunks. Sumiu do print a 1.000 de altitude aos 20 s. Era também por esse buraco que Júpiter aparecia abaixo do horizonte de Io nas visadas antigas do `skydiscs`, que mudavam o relógio depois de escolher o lugar: o teste foi corrigido (relógio primeiro, 8 longitudes, Júpiter a 82 graus).
- **Cor:** a tinta do bioma é a cor pura, e o bloco é a textura vezes ela. Medido dos dois lados da borda, em `BiomeColors` entram `WATER_TEXTURE = 0,67` e `VEGETATION_TEXTURE = 0,75`, e a água rasa dos dois shaders ganhou o mesmo fator (versão do gerador 2: mapas e tiles recalculam uma vez). Vegetação: malha (82, 120, 68) contra DH (75, 108, 59), antes (104, 150, 74). Água: (50, 94, 171) contra (40, 71, 128), antes (58, 107, 200): melhorou, mas segue uns 25% mais clara. Neve, areia e rocha não foram medidas nem mudadas.
- **Efeito colateral:** a Terra vista de longe fica mais escura também da órbita. Pendente de o usuário olhar.

Regressão depois de F2 e F3 (cubo, um cliente por vez): `cubemap` 8/0, `cubeworld` 61/0, `overlap` 11/0, `skydiscs` 16/0, `shipsky` 58/0, `marsorbit` 9/0, `./gradlew test` verde.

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
