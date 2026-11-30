# Spike S8 — Ar selado na nave (volume e vazamento)

## Resultado: PASSOU

Todos os critérios do spike S8 (`docs/PLANO_NAVES_FASE3.md`, seção 3b) foram atendidos nos testes JUnit em `src/test/java/com/spacehorizons/ship/spike/air/ShipAirFloodFillTest.java`:

1. **Furo no casco → não respirável (`LEAK`):** nave oca de teste com 1 bloco aberto vaza ao atingir a borda da caixa/vácuo.
2. **Furo tapado → respirável (`SEALED`):** com o bloco recolocado, o flood fill fecha o volume interno (125 células) sem atingir o vácuo.
3. **Eclusa (`ShipAirlockBlock`) e janela (`ShipWindowBlock`):** janela conta como parede (`WALL`); eclusa aberta (`OPEN = true`) vaza (`LEAK`), eclusa fechada (`OPEN = false`) sela (`SEALED`).
4. **Custo em nave 64×64×64 (casco oco, 238.328 células de ar internas):** varredura completa em uma única passada levou **< 50 ms** (passou no critério de `< 50 ms` no tick de teste, sem necessidade de fatiar em múltiplos ticks no `ShipCensusScanner` para 64³).
   - Caso na fase 3b seja necessário suportar caixas maiores (até 128×128×256) sem picos de tick, a mesma fila BFS (`LongArrayFIFOQueue` + `LongOpenHashSet`) pode ser pausada por orçamento de células por tick (ex.: seguindo o padrão de `ConversionBudget` do `ShipCensusScanner`).

## Como registrar em `PressurizedRooms` (sem alterar `moonbase/room/`)

O `PressurizedRooms` (`src/main/java/com/spacehorizons/moonbase/room/PressurizedRooms.java`) já expõe:
- `PressurizedRooms.put(Level level, BlockPos generator, LongOpenHashSet cells, int pressure)`
- `PressurizedRooms.remove(Level level, BlockPos generator)`
- `PressurizedRooms.breathableAt(Level level, BlockPos pos)` (retorna `true` quando `room.pressure() >= RoomPressure.BREATHABLE_MIN` e `room.cells().contains(pos.asLong())`).

Na etapa **3b**, o bloco de suporte de vida da nave (`ship_life_support`) pode:
1. Executar `ShipAirFloodFill.scan(ShipAirSpace.fromServerLevel(level, box), bounds, sx, sy, sz)` a partir de uma célula de ar adjacente ao suporte de vida (limitado à `ShipYard.Box` daquela nave).
2. Se `result.sealed()` for verdadeiro e houver energia/oxigênio, calcular a pressão (ou usar `RoomPressure.MAX_PRESSURE` / `RoomPressure.step(...)`) e chamar `PressurizedRooms.put(level, generatorPos, result.cells(), pressure)`.
3. Se `result.status() != SEALED` (vazamento ou bloqueado), chamar `PressurizedRooms.remove(level, generatorPos)` (ou reduzir pressão abaixo de `RoomPressure.BREATHABLE_MIN`).

Nenhuma alteração em `PressurizedRooms`, `RoomScan` ou `RoomPressure` é necessária.

## O que muda no plano da etapa 3b

- **Nada bloqueia a etapa 3b:** o flood fill puro sobre `ShipAirSpace` é rápido o suficiente para rodar em 1 tick em naves de até 64³.
- **Para caixas maiores (até 128×128×256):** manter em mente que o pior caso (casco oco gigante) pode ser fatiado por orçamento de células por tick se necessário, mas para o tamanho padrão de naves o algoritmo direto já atende.
- **Integração pendente para 3b (fora deste spike):** registrar `ship_life_support`, atualizar `ShipCensus` e mudar `OxygenSetup` para tratar o estaleiro como vácuo fora das salas registradas em `PressurizedRooms`.
