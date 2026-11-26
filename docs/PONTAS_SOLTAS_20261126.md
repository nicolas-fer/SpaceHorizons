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

## Júpiter no céu das luas

### Quem chama `TravelMath.facingPoint`

Conferido com `git grep facingPoint` (`TravelMath` não foi alterado):

- `PlanetCommands.gotoBody`: só atende `/spacehorizons goto earth` e `goto moon` (únicos `bodyNode` com `facing = true`).
- `Autopilot.start`: só é chamado por `/spacehorizons fly earth|moon`.
- Testes JUnit (`TravelMathTest`, `FlightPlanTest`, `FlightGuideSpaceModeTest`, `StoryTest`).

**Nenhum caminho de pouso nas luas de Júpiter passa por `facingPoint`.** `goto io|europa|ganymede|callisto` vai para
`gotoSurface(body, 0, 0)` (ou para a travessia contínua, vindo do espaço); `MissionPilot` e `Planner.landingOnly` não chamam o método
(o foguete pousa onde a órbita o leva). A mudança para `body.parent()` não mudou o ponto de pouso nas luas.

### Resultado em jogo (`moonsland`, preset `cube`)

O cenário agora mira Júpiter na plataforma (print `_01b_jupiter_from_pad`, com o check "elevação > 5 graus") e depois do pouso
(print `_07b_jupiter_from_landing`, sem check). A elevação vem de `SkyDiscDevtest.altitude`: dentro do foguete o pitch do jogador é
relativo à nave e fica em 0, então `-pitch` não serve ali (a pé, os dois valores batem).

| lua | elevação na plataforma | elevação no pouso | Júpiter visível no print |
|---|---|---|---|
| Io | -58,3° | -85,4° | plataforma: não; pouso: não (foguete destruído, câmera no chão) |
| Europa | +37,5° | +12,0° | plataforma: **sim**, disco de ~280 px (diâmetro aparente 16,5°); pouso: não (o casco do foguete tapa a vista) |
| Ganimedes | +55,3° | +78,5° | plataforma: **sim**, disco de ~175 px (10,4°); pouso: **sim**, mesmo tamanho |
| Calisto | -33,7° | -11,8° | plataforma: não (há um disco pequeno fora do centro, que não é Júpiter; não identificado); pouso: não |

Tamanhos em pixels estimados nos prints de 2560x1369 (vistos reduzidos a 640 px de largura).

Em Io e Calisto o ponto (0, 0) da plataforma tem Júpiter abaixo do horizonte. Fica para decidir se `goto` nas luas deve levar à face
voltada para Júpiter; não foi conferido se `facingPoint` daria o ponto certo para elas.

### Placar

Duas rodadas com a mudança, com os mesmos resultados:

- Júpiter acima do horizonte na plataforma: **2 passaram, 2 falharam** (Io e Calisto).
- Missão: `RESUMO 12 passaram, 0 falharam`, **mas só Europa e Ganimedes concluem o voo**.

**Defeito anterior a esta mudança:** em Io e Calisto o foguete bate na descida (5,67 e 4,95 blocos/tick), vira itens e a missão é dada
como perdida (`o jogador não está mais montado no foguete (fase MARS_DESCENT)`). Essas missões não emitem nenhum `CHECK`, por isso o
`RESUMO` fica em 12/0 em vez de acusar a falha (cada missão concluída soma 6). Uma rodada com o `AutoTest.java` sem alteração deu o
mesmo: mesmas duas quedas, mesmas velocidades, `12/0`. Em Io o log mostra antes `chunks à frente não carregaram em 200 ticks`; a
causa da queda não foi investigada.
