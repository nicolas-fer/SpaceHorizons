# Spike S7 — Voo Assistido (Terra → Lua)

## O que foi feito

- Criado o piloto automático puro [`AssistedFlightPilot`](../src/main/java/com/spacehorizons/ship/spike/assist/AssistedFlightPilot.java) no pacote `com.spacehorizons.ship.spike.assist`, sem alterar nenhuma classe do jogo (`ShipFlight`, `OxygenSetup`, `Planner`, `Kepler`, blocos ou receitas).
- O piloto recebe o alvo (`SolarSystem.MOON`) e as estatísticas da nave (`RocketStats` via `ShipSpecs.statsFor`), e a cada tick produz apenas `ShipFlight.Command` (arfagem, guinada, rolagem, acelerador), avançando a física exclusivamente por `ShipFlight.step`.
- **Recusa antes de queimar**: antes do primeiro tick de queima, verifica `stats.deltaV(fuelMb)` contra `TransferPlanner.moon(...).tliDeltaV()` + margem de correção (`0,25 b/t`). Se faltar Δv, recusa imediatamente (`Phase.REFUSED`) e informa quanto falta (`refusedMissingDv()`).
- **Aponta e vai**: aguarda a janela via `TransferPlanner.moon`, gira a proa até `5°` da direção prógrada, queima o Δv da TLI, corta o motor e agenda correções de meio de curso com `LunarPlanner.correction` até entrar na esfera de influência da Lua (`SolarSystem.MOON`).

## Números reais de `ShipSpecs.statsFor`

- **Nave de voo de teste padrão** (8 tanques, `32.000 mB`, massa seca `148,95 t`, empuxo `32,0`, Isp `1000`): **Δv = `12,688 b/t`**.
- **Δv necessário para TLI** (órbita circular a `30.000` blocos até a Lua, `TransferPlanner.moon`): **`22,408 b/t`** (+ `0,25 b/t` de margem = `22,658 b/t`).
- **Conclusão sobre a nave de teste**: a nave padrão de 8 tanques (`12,688 b/t`) **não tem Δv suficiente** para alcançar a Lua (faltam `9,970 b/t`), sendo recusada corretamente no caso 4. Para completar a viagem lunar com sobra para correções de meio de curso, os casos 1–3 usaram a mesma nave equipada com 32 tanques (`128.000 mB`, massa seca `156,15 t`, Δv = `40,342 b/t`).

## Resultados dos casos (JUnit `AssistedFlightPilotTest`)

| Caso | Relógio inicial | Combustível inicial (mB) | Δv gasto (b/t) | Tempo (ticks) | Periastro lunar (blocos) | Combustível final (mB) | Resultado |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| **1. Janela aberta** | `10490` | `128000` | `34,720` | `11572` | `731,4` | `14122,1` | **Passou** |
| **2. Lua no caminho** | `5000` | `128000` | `35,716` | `12452` | `717,6` | `11530,2` | **Passou** |
| **3. Combustível no limite** | `10490` | `110000` | `34,787` | `11526` | `713,7` | `2289,5` | **Passou** |
| **4. Combustível insuficiente (nave padrão 8 tanques)** | `10490` | `32000` | `0,000` | `0` | — | `32000,0` | **Passou (recusou antes de queimar, faltam `9,970 b/t`)** |

Tempo de execução da suíte `AssistedFlightPilotTest`: ~8 s (abaixo do limite de 60 s).

## O que muda no plano da etapa 3a

1. **Nave de teste da etapa 3a**: o plano (`docs/PLANO_NAVES_FASE3.md`, seção 3a) assumia que a nave de voo de teste (`ShipBuilder`, Δv ~12,2 b/t — real `12,688 b/t`) chegaria à Lua. O spike provou que a TLI a partir de `30.000` blocos exige `~22,4 b/t` (e `~34,7 b/t` no total com correções de meio de curso para ajuste fino de periastro). Na etapa 3a, a nave de teste para viagem lunar precisa de mais tanques (ex.: 32 tanques / `128.000 mB`), enquanto a nave de 8 tanques serve para testar a **recusa do painel**.
2. **Direção da queima na TLI**: `HorizontalBurn` é adequado para circularização (mantém altitude constante), mas na TLI aponta para baixo quando `vh` sobe; a TLI deve usar direção prógrada pura (`orbit.v().unit()`), como já faz o `MissionPilot`.
