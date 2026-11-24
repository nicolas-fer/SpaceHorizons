# Eclipses de Júpiter nas luas (D15)

A decisão D15 de `PLANO_PLANETAS_DISTANTES.md` deixou os eclipses de Júpiter em Io, Europa, Ganimedes e Calisto fora da etapa; agora
entram. Este plano tem a geometria, a tabela de frequência e duração, o efeito no jogo e as fases K1 a K3.

## 1. Geometria

- Posições vêm de `SolarSystem` (`Body.heliocentricPositionAt`, em H, com o sol na origem): sol → Júpiter → lua. Nenhum número é copiado.
- Raios: sol `Heliocentric.SUN_RADIUS` (400.000), Júpiter `SolarSystem.JUPITER.planet().radius()` (~312.911). Júpiter está a 20.812.000 do
  sol (5,2 vezes a Terra), as luas a 1,38 a 6,17 milhões dele.
- **Disco contra disco**, não cone: da lua o sol tem raio angular `rs = asin(R_sol / d_sol)` (~1°) e Júpiter `ro = asin(R_J / d_J)`
  (13° em Io, 2,9° em Calisto). A fração visível é `1 − área da sobreposição / área do disco do sol`:
  - **1** = sol pleno (os discos não se tocam);
  - **0** = umbra (`ro − rs ≥ separação`: o disco de Júpiter cobre o sol inteiro);
  - **entre 0 e 1** = penumbra (`ro − rs < separação < ro + rs`).
- A sombra de Júpiter, um cone de umbra, teria ~74,8 milhões de comprimento (`R_J · d / (R_sol − R_J)`), mais que o raio de órbita de
  qualquer lua: o cone cilíndrico daria o mesmo veredito de umbra, mas sem a penumbra. A conta de discos dá a penumbra de graça e é a mesma que o
  céu vai desenhar na K2.
- As quatro órbitas e a de Júpiter são coplanares (plano XZ de H), então o eclipse é **central**: o centro de Júpiter cruza o centro do sol.
  Há um eclipse por intervalo sinódico de cada lua (seção 2).

## 2. Frequência e duração (períodos do mod)

Períodos de Kepler com o μ de Júpiter (5 massas da Terra); 1 dia do jogo = 24.000 ticks; 20 ticks = 1 s. Dois detalhes mudam a conta ingênua
`2 (ro + rs) / n`, e a simulação pelas posições reais mostrou os dois:

- **A linha sol-Júpiter também gira** (Júpiter dá a volta no sol em ~2,85 milhões de ticks), então a lua tem de alcançá-la: o intervalo entre
  eclipses é o período **sinódico** `2π / (n − n_J)`, maior que o período orbital, e o ângulo lua-sol varia com `n − n_J`.
- **O sol está a distância finita** (paralaxe): o ângulo varia com o fator `1 − r / (d_sol + r)`.

Duração total, do primeiro ao último contato: `2 (ro + rs) / k`; umbra: `2 (ro − rs) / k`; com `k = (n − n_J) (1 − r / (d_sol + r))`.
A "% do tempo" é a duração total sobre o intervalo.

| Lua | Raio de órbita | Período orbital (ticks) | Intervalo entre eclipses (ticks) | Intervalo (dias) | Duração total (ticks) | Umbra (ticks) | Penumbra, cada lado (ticks) | % do tempo | Duração total (min reais) |
|---|---|---|---|---|---|---|---|---|---|
| Io | 1.381.000 | 154.575 | 163.445 | 6,81 | 13.681 | 11.681 | 1.000 | 8,37% | 11,4 |
| Europa | 2.197.000 | 310.167 | 348.069 | 14,50 | 19.635 | 15.376 | 2.130 | 5,64% | 16,4 |
| Ganimedes | 3.505.000 | 625.003 | 800.697 | 33,36 | 31.520 | 21.722 | 4.899 | 3,94% | 26,3 |
| Calisto | 6.165.000 | 1.457.973 | 2.986.838 | 124,45 | 80.851 | 44.304 | 18.274 | 2,71% | 67,4 |

O JUnit `EclipsesTest` confere a tabela com as fórmulas e, para Io, com a simulação pelas posições reais (1% de tolerância: 13.674 ticks
simulados contra 13.681 da fórmula). No relógio 0 as luas já têm fases distintas (Io 0°, Europa 100°, Ganimedes 200°, Calisto 300°), então os
eclipses das quatro luas não coincidem sempre. O doc de planetas distantes (seção 4.5) diz que Júpiter "libra" até ~13° no céu de cada lua;
isso não muda o eclipse, que usa a posição real.

## 3. Efeito no jogo

1. **Painel solar (K1, esta tarefa):** o rendimento multiplica pela fração visível. Zera na umbra, cai na penumbra, não muda fora do eclipse.
   `SolarYield.forBody(body, clock)` = rendimento por distância × `Eclipses.sunVisibleFraction(body, clock)`.
2. **Céu e luz (K2):** na umbra o céu escurece como na noite (a luz do dia some) e o sol some atrás do disco de Júpiter; na penumbra o sol é
   uma crescente. O disco de Júpiter na lua do lado do sol já existe no céu; o que falta é a ordem de desenho (sol atrás de Júpiter) e a luz.
3. **Autoteste (K3):** em jogo, painel em Io gerando antes, zerado na umbra e voltando depois.

## 4. Fases

| Fase | O quê | Estado |
|---|---|---|
| K1 | Cálculo (`com.spacehorizons.space.eclipse.Eclipses`) e `SolarYield.forBody(body, clock)`; JUnit | feito em código. **Falta ligar** o `MoonBlockEntity.tickSolar` (hoje `SolarYield.forBody(body)`) ao `forBody(body, SpaceClock.ticks(level))`; é arquivo fora dos touches desta tarefa |
| K2 | Visual do céu e da luz | ⬜ |
| K3 | Autoteste em jogo | ⬜ |

O `MoonBlockEntity` relê o rendimento a cada 100 ticks; com o eclipse variando mais devagar que isso (a penumbra de Io dura 1.000 ticks de cada lado) a
atualização a cada 100 ticks basta, mas na K1 de ligação convém reler a cada 20 ticks, junto com a altura do sol.

## 5. A Lua da Terra tem eclipse com a mesma conta?

Tem: o pai (Terra, raio ~104.300) visto da Lua (600.000) tem raio angular ~10°, contra ~5,7° do sol (400.000 a 4.000.000). A mesma função
cobre a Lua: `appliesTo` só precisa aceitar `SolarSystem.MOON`. A diferença é a inclinação de 5° da órbita lunar (`ORBIT_INCLINATION`):
o eclipse acontece só quando a Lua passa perto da linha sol-Terra com a inclinação a favor, uns poucos por ano do jogo, e não a cada volta.

**Fica como opção, desligada** (`Eclipses.EARTH_MOON_ECLIPSES = false`): ligá-la muda o rendimento do painel e o céu da Lua, que hoje não têm
eclipse, e o plano do céu da Lua (a Terra grande no céu) não foi feito para isso. É decisão do usuário; para ligar basta virar a constante,
conferir `SolarYieldTest` (que hoje exige rendimento 1 na Lua) e fazer a K2 para a Lua.
