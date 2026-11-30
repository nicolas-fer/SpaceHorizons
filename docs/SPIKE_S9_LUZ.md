# Spike S9: Luz do sol pelas janelas da nave (Etapa 3c / D8)

**Data:** 2026-11-30  
**Trecho de autoteste:** `sunwindow` (`SunWindowSpikeDevtest`, código do spike em `com.spacehorizons.ship.spike.sunlight.SunWindowSpike`)  
**Placar:** `Autoteste sunwindow: 12 passaram, 0 falharam`

## 1. Qual caminho passou

- **Caminho A (`sky_light`):** **Falhou.** A dimensão `spacehorizons:shipyard` tem `hasSkyLight = false` no `DimensionType`. Por isso, `LightLayer.SKY` usa o listener dummy do vanilla e retorna `0` tanto no servidor quanto no cliente mesmo após `queueSectionData(LightLayer.SKY, ...)`.
- **Caminho B (luz de bloco falsa atrás da janela):** **Passou.** Colocar `minecraft:light` (`Blocks.LIGHT`) na posição interna adjacente à `ship_window`, com nível `round(15 * cos(ângulo))` quando `cos > 0` e `Blocks.AIR` quando `cos <= 0`, reproduz o ciclo solar sem nenhum mixin novo e sem alterar o jogo normal.

## 2. Leituras medidas (servidor e cliente)

Nave de teste (`ShipBuilder.MIN_SIZE = 40`) no estaleiro, `ship_window` na parede `+X` (normal `EAST`), sem outras fontes de luz internas.

| Cenário | Posição | Servidor (`BLOCK`) | Cliente (`BLOCK`) | Critério |
| :--- | :--- | :---: | :---: | :--- |
| Sol a 0° (`clock = 6000`) | `inside1` (1 bloco dentro) | `15` | `15` | `> 0` |
| Sol a 0° (`clock = 6000`) | `inside16` (16 blocos dentro) | `0` | `0` | `= 0` |
| Sol a 0° (`clock = 6000`) | `neighborCell` (16 blocos fora, célula vizinha) | `0` | `0` | `= 0` |
| Sol a >= 90° (`clock = 18000`) | `inside1` (1 bloco dentro) | `0` | `0` | `= 0` |
| Sol a >= 90° (`clock = 18000`) | `inside16` (16 blocos dentro) | `0` | `0` | `= 0` |
| Sol a >= 90° (`clock = 18000`) | `neighborCell` (16 blocos fora, célula vizinha) | `0` | `0` | `= 0` |

**Relight fora da caixa:** Não houve relight fora da caixa da nave; a célula vizinha do alocador permaneceu em `0` em todos os cenários.  
**Mixins:** Nenhum mixin novo adicionado a `spacehorizons.mixins.json`.

**Prints:**  
- `run-test/sunwindow/screenshots/autotest_sunwindow_0deg.png`  
- `run-test/sunwindow/screenshots/autotest_sunwindow_90deg.png`

## 3. Custo

- Cálculo por janela: 1 chamada a `SunModel.directionInSpace` + produto escalar (O(1)).
- Atualização no mundo: `ServerLevel.setBlock` apenas quando o nível inteiro (`0..15`) muda, evitando atualizações redundantes por tick.
- Relight: restrito ao alcance natural da `minecraft:light` (máximo 15 blocos), sem relight global de seção/caixa.

## 4. O que muda no plano da etapa 3c (`docs/PLANO_NAVES_FASE3.md`)

1. Adotar oficialmente o **Plano B** (luz de bloco via `minecraft:light` nas posições internas adjacentes às `ship_window`), conforme decisão do usuário de 30/11/2026.
2. Não é necessário mixin de `sky_light` nem ativar `hasSkyLight` no estaleiro.
3. Na implementação da etapa 3c, atualizar os blocos `minecraft:light` das janelas apenas quando o nível quantizado (`0..15`) mudar (por exemplo, a cada poucos ticks ou quando `|Δcos| >= 1/15`), e restaurar `AIR` ao remover a janela.
