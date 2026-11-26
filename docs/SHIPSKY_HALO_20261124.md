# Investigação: shipsky 29/1 — halo sai da borda da Terra andando

## Placares

- **Base (`c18ff99`)**: `29/0` (29 passaram, 0 falharam; topo do halo a 45 px parado, desvio máximo andando 3 px, limite 22,5 px).
- **Antes da correção (`HEAD`)**: `29/1` (29 passaram, 1 falhou; topo do halo a 35 px parado, desvio máximo andando 85 px, limite 17,5 px).
- **Depois da correção**: `30/0` (30 passaram, 0 falharam).

## Causa

A regressão não estava no renderizador do céu nem nos anéis de Saturno, mas na própria detecção da borda da Terra em `ShipSkyDevtest.haloGap`:

1. O commit `7eb8604` ("Rodar shipsky depois da saída antecipada da nave") alterou o instante/posição da órbita, fazendo a Terra aparecer pelo lado escuro/crepúsculo no trecho `sky_1P`.
2. Para compensar a Terra mais escura, o limiar de `haloGap` foi reduzido de `(g > b + 8 && g > 40)` para `(g > b + 2 && g > 8)`.
3. Como `haloGap` procurava um pixel mais verde que azul (`g > b + 2`), ao cruzar o oceano escuro da Terra (onde `b >= g`), o detector atravessava o oceano até encontrar algum continente, gerando leituras erráticas entre 25 px e 120 px conforme o jogador andava.
4. A inspeção visual de `autotest_sky_1P_andando_02.png` confirmou que o halo permanece colado à borda da Terra.

## O que mudou

- [`ShipSkyDevtest.java`](../src/main/java/com/spacehorizons/client/devtest/ShipSkyDevtest.java): em `haloGap`, a detecção da borda da Terra voltou a exigir `(g > b + 8 && g > 40)` para terreno iluminado ou `sum < 45` (`r + g + b < 45`) para a entrada na sombra da Terra, evitando atravessar o oceano escuro.
