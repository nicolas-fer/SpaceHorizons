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

## Parte 2 — parte 2a

| Trecho | Resultado | Tempo | Observação |
|---|---|---|---|
| `stages` | ✅ **15/0** | 1 min 49 s | `BUILD SUCCESSFUL` |
| `shipflight` | ✅ **30/0** | 1 min 45 s | `BUILD SUCCESSFUL` |
| `tier2` | ✅ **37/0** | 1 min 43 s | `BUILD SUCCESSFUL` |
| `shipsee` | ✅ **24/0** | 1 min 25 s | `BUILD SUCCESSFUL` |
| `shipsky` | ❌ **29/1** | 5 min 37 s | Repetido 1x (1ª: 5 min 38 s, 29/1; 2ª: 5 min 37 s, 29/1). Falhou `SKY 1P órbita: andando, o halo não sai da borda da Terra` (desvio máximo andando 51 px, limite 24.5000). Causa provável: desalinhamento/bobbing do halo em relação à borda da Terra durante movimento em 1ª pessoa em órbita. |

## Parte 2 — parte 2b

| Trecho | Resultado | Tempo | Observação |
|---|---|---|---|
| `planetcontent` | ✅ **78/0** | 4 min 13 s | `BUILD SUCCESSFUL` |
| `paineldest` | ✅ **77/0** | 2 min 34 s | `BUILD SUCCESSFUL` |
| `ceres` | ✅ **8/0** | 2 min 57 s | `BUILD SUCCESSFUL` |
| `skydiscs` | ✅ `BUILD SUCCESSFUL` | 4 min 9 s | Sem resumo numérico no log; `SHIPCHECK PASSOU` |
| `marsorbit` | ✅ `BUILD SUCCESSFUL` | 5 min 29 s | Sem resumo numérico no log; `CHECK PASSOU pouso de volta em Marte: fase DONE` |

## Parte 2 — parte 2c

| Trecho | Resultado | Tempo | Observação |
|---|---|---|---|
| `venustrip` | ✅ **9/0** | 2 min 32 s | `BUILD SUCCESSFUL` |
| `jupitertrip` | ✅ **11/0** | 6 min 53 s | `BUILD SUCCESSFUL` |
| `jupitermoon` | ✅ **33/0** | 6 min 28 s | `BUILD SUCCESSFUL` (prints até `*_07_moon_orbit_end.png`; trecho orbital sem pouso) |
| `moonsland` | ✅ **12/0** | 3 min 28 s | `BUILD SUCCESSFUL`. Print `autotest_ml_callisto_07_landed_first_person.png`: apenas estrelas no céu, Júpiter não aparece no quadro após o pouso. |
| `rochas` | ✅ **10/0** | 4 min 8 s | `BUILD SUCCESSFUL` |
