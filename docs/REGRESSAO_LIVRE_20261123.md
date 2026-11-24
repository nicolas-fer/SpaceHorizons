# Regressão final — Saturno e iniciativa (24/11/2026)

Execução sequencial (um cliente por vez) no preset `cube` (`-PshPreset=cube`), sem alterações de código necessárias.

## Testes unitários

- `./gradlew test`: **verde** (`BUILD SUCCESSFUL`).

## Autotestes em jogo (`run-test/`)

| Trecho | Resultado | Tempo | Observações |
|---|---|---|---|
| `saturnring` | ✅ `BUILD SUCCESSFUL` | 1 min 56 s | Anéis em cubo/esfera e medição de quadros (`118.7 fps`, `p50 8.3 ms`, `desenho 0.4 ms`) |
| `titanland` | ✅ **6/0** | 1 min 39 s | Subida, órbita, frenagem e pouso com paraquedas em Titã |
| `enceladus` | ✅ **6/0** | 1 min 44 s | Pouso em Encélado |
| `helium3collector` | ✅ **24/0** | 1 min 13 s | Coletor de hélio-3 |
| `overlap` | ✅ `BUILD SUCCESSFUL` | 2 min 56 s | Troca Terra↔Vênus sem salto de velocidade/céu e histerese validada |
| `saturnmoon` | ✅ **9/0** | 5 min 59 s | Cruzeiro Saturno → Titã via `Planner.moonLeg(SolarSystem.TITAN)` |
| `saturntrip` | ✅ **9/0** | 13 min 15 s | Cruzeiro Terra → Saturno e captura + print `st_10_rings_first_person` (S2d) |

## Pendências

- Nenhuma pendência bloqueante nos autotestes executados; `STATUS.md` não foi editado conforme regra da tarefa.
