# Pontas soltas de Saturno e das luas (26/11/2026)

## goto space além do limite

**Problema:** `/spacehorizons goto space` para um ponto perto de Saturno (a partir de Titã ou Encélado, ou com x y z) teleportava o jogador
para além do limite do mundo (±29.999.984) e derrubava o servidor (`chunk out of bounds`).

**O que mudou:**

- `SpaceDimension.insideWorldLimit(x, z)`: |x| e |z| até 29.999.000 (`SpaceDimension.WORLD_LIMIT`).
- `TravelTransfers.transfer` para a dimensão de espaço (e, por ele, `transferToSpace`) devolve `false` sem teleportar e sem avisar o cliente quando o destino fica fora.
- `PlanetCommands.gotoSpace`: os três caminhos (já no espaço com x y z; de um planeta sem argumentos; de um planeta com x y z) conferem o limite antes de teleportar e respondem que só a nave chega a Saturno e às luas dele.
- Teste novo `SpaceLimitsTest` (dentro, borda, fora; Saturno fora, Júpiter dentro): 4 testes, 0 falhas.
- Cenário `saturnring`: depois da vista de Titã, manda os dois comandos e confere que o jogador continua em Titã.

**Verificação (26/11/2026):** `./gradlew test` verde; `./gradlew runClientTestSaturnring -PshPreset=cube`: **5 SHIPCHECK PASSOU, 0 FALHOU**, chegou ao `FIM`, nenhum `chunk out of bounds` no log.

Linhas da recusa no log (`run-test/saturnring/logs/latest.log`):

```text
[26nov.2026 01:16:40.678] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [System] [CHAT] O ponto (-35078623.4, 15509626.3, 0.5) fica além do limite do mundo (±29.999.984): só a nave chega a Saturno e às luas dele
[26nov.2026 01:16:43.924] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [System] [CHAT] O ponto (38148000.5, 0.0, 0.5) fica além do limite do mundo (±29.999.984): só a nave chega a Saturno e às luas dele
```

**Não coberto:** o teste olha só x e z, como pedido. O y da dimensão de espaço é o eixo x do referencial da Terra
(`(x, y, z) = (sz, sx + Y_BIAS, sy)`): num relógio em que Saturno fique quase alinhado a esse eixo, x e z cabem no limite e o y passa de
30 milhões. Esse caso não foi testado em jogo.
