# Encounter audit

Post-movement/pre-combat observations; no new RNG draws or event emissions. LOS means unobstructed geometry; directed visibility adds the engine sight cone. Directed visibility is the engine detection opportunity, not a measured human reaction time. Global first-event times can involve different pairs. FIRED is an expected landed-hit quantum, not a physical shot. Kill sub-tick time comes from its matching FIRED event; trade-window eligibility retains the existing inclusive tick-based definition.

## map1

500 rounds; 2971 deaths; 22 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 500 | 16.708 | 15.200 | 15.800 | 18.400 |
| first_directed_s | 500 | 16.779 | 15.400 | 15.900 | 18.400 |
| first_mutual_s | 434 | 20.178 | 15.700 | 18.600 | 23.500 |
| first_acquired_s | 500 | 16.779 | 15.400 | 15.900 | 18.400 |
| first_fired_s | 500 | 17.287 | 15.873 | 16.443 | 18.893 |
| first_kill_tick_s | 500 | 17.331 | 15.900 | 16.500 | 19.000 |
| first_kill_exact_s | 500 | 17.375 | 15.923 | 16.574 | 19.016 |
| los_to_directed | 500 | 0.071 | 0.000 | 0.000 | 0.200 |
| directed_to_acquired | 500 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 500 | 0.508 | 0.468 | 0.513 | 0.555 |
| first_fire_to_first_kill | 500 | 0.088 | 0.019 | 0.114 | 0.131 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 733 | 2971 | 24.672% |
| 3 s | 762 | 2971 | 25.648% |
| 5 s | 780 | 2971 | 26.254% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 312 | 780 | 40.000% |
| trader_already_fired | 34 | 780 | 4.359% |
| trader_trade_action_at_death | 82 | 780 | 10.513% |
| trader_trade_action_after_death | 460 | 780 | 58.974% |
| trader_already_sees_killer | 341 | 780 | 43.718% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 200232: earliest opening

Winner T; first LOS 15.20000000 s; directed visibility 15.20000000 s; first kill 15.81972219 s. Event hash `5c96d1110bca6844b6d2c0695ba5faaa04901a6cdf6bac2b933a92875710ce5e`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.200 | ACQUIRED | 5 → 6 | (1791,2032) → (1606,2182) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 180° / -108° |
| 15.300 | ACQUIRED | 2 → 6 | (1899,1973) → (1591,2167) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 163° / -135° |
| 15.300 | ACQUIRED | 4 → 6 | (1776,2032) → (1591,2167) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 180° / -135° |
| 15.700 | ACQUIRED | 1 → 6 | (1808,2032) → (1535,2111) | Plant[]; target sees attacker: false; facings 180° / -135° |
| 15.900 | ACQUIRED | 1 → 7 | (1771,2037) → (1507,2083) | Plant[]; target sees attacker: false; facings 163° / -135° |
| 15.900 | ACQUIRED | 2 → 7 | (1818,2032) → (1507,2083) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 180° / -135° |
| 15.820 | KILL | 4 → 6 | (1728,2112) → (1521,2097) | victim Rotate[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.429 | KILL | 5 → 7 | (1666,2206) → (1428,2032) | victim Rotate[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.560 | KILL | 10 → 1 | (1424,2128) → (1648,2224) | victim Plant[]; traded=true; trader=5; already targeting=false; Trade after=false |
| 18.748 | KILL | 8 → 2 | (1424,2168) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 19.365 | KILL | 5 → 8 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.503 | KILL | 4 → 9 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.726 | KILL | 5 → 10 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200109: latest opening

Winner T; first LOS 24.80000000 s; directed visibility 24.80000000 s; first kill 25.33115028 s. Event hash `bf771ee803b3305f8a0af3a777f1931b8e15ee1d91e08eb56687a7e293f81246`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 24.800 | ACQUIRED | 1 → 6 | (1520,1492) → (1552,1300) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings -90° / 94° |
| 24.800 | ACQUIRED | 6 → 1 | (1552,1300) → (1520,1492) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 94° / -90° |
| 24.800 | ACQUIRED | 7 → 1 | (1552,1300) → (1520,1492) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 94° / -90° |
| 28.700 | ACQUIRED | 2 → 7 | (1648,2224) → (1424,2019) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -106° / -86° |
| 28.700 | ACQUIRED | 3 → 7 | (1648,2224) → (1424,2019) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -106° / -86° |
| 28.700 | ACQUIRED | 4 → 7 | (1648,2224) → (1424,2019) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -106° / -86° |
| 25.331 | KILL | 7 → 1 | (1552,1392) → (1520,1392) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=2; already targeting=false; Trade after=false |
| 29.063 | KILL | 2 → 7 | (1648,2224) → (1424,2079) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 29.453 | KILL | 4 → 6 | (1648,2224) → (1424,2135) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 34.206 | KILL | 9 → 2 | (1424,2092) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 34.463 | KILL | 8 → 3 | (1424,2100) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 34.677 | KILL | 8 → 4 | (1424,2140) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 35.503 | KILL | 5 → 8 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 35.835 | KILL | 5 → 9 | (1608,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 41.545 | KILL | 10 → 5 | (1424,1706) → (1296,2512) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200067: CT win

Winner CT; first LOS 18.30000000 s; directed visibility 18.30000000 s; first kill 18.89016699 s. Event hash `554e62de287ada50eedb4200d114ec91282fc07e13cc9d2a2aa376f276a0a271`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 18.300 | ACQUIRED | 3 → 6 | (1232,225) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 90° / 0° |
| 18.400 | ACQUIRED | 4 → 6 | (1234,242) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 85° / 0° |
| 18.900 | ACQUIRED | 3 → 8 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 36° / 72° |
| 18.900 | ACQUIRED | 4 → 8 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 36° / 72° |
| 19.100 | ACQUIRED | 3 → 9 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 36° / 143° |
| 19.100 | ACQUIRED | 4 → 9 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 36° / 143° |
| 18.890 | KILL | 4 → 6 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.019 | KILL | 4 → 8 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.198 | KILL | 4 → 9 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 20.672 | KILL | 10 → 1 | (1296,2224) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 20.834 | KILL | 7 → 2 | (1360,2224) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200044: already-engaged trade

Winner T; first LOS 15.80000000 s; directed visibility 15.90000000 s; first kill 16.56094642 s. Event hash `b1889f25108fc2d29c5199cd2c7b4ccd0cfff15c2e0ff6488ee1edb239c9ebf3`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.900 | ACQUIRED | 1 → 7 | (1771,2037) → (1648,2224) | Plant[]; target sees attacker: false; facings 163° / 0° |
| 16.100 | ACQUIRED | 2 → 7 | (1767,2041) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 150° / 0° |
| 16.600 | ACQUIRED | 1 → 9 | (1705,2135) → (1648,2224) | Plant[]; target sees attacker: false; facings 135° / 0° |
| 16.600 | ACQUIRED | 2 → 9 | (1737,2103) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 135° / 0° |
| 16.800 | ACQUIRED | 1 → 10 | (1691,2149) → (1648,2224) | Plant[]; target sees attacker: false; facings 135° / 0° |
| 16.800 | ACQUIRED | 2 → 10 | (1723,2117) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 135° / 0° |
| 16.561 | KILL | 1 → 7 | (1719,2121) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.757 | KILL | 2 → 9 | (1737,2103) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 17.001 | KILL | 2 → 10 | (1694,2146) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 35.709 | KILL | 6 → 3 | (1296,304) → (1296,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=true; Trade after=false |
| 35.775 | KILL | 5 → 6 | (1296,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 36.235 | KILL | 2 → 8 | (1648,2224) → (1424,2147) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200048: Trade action after death

Winner T; first LOS 17.80000000 s; directed visibility 17.80000000 s; first kill 18.41399175 s. Event hash `9dc023aaf49b9a94bbc65c752532c99175388b43cf7a0cf62bebd376644c7dcd`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 17.800 | ACQUIRED | 2 → 6 | (1232,226) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 90° / 0° |
| 18.500 | ACQUIRED | 2 → 7 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 36° / 108° |
| 18.600 | ACQUIRED | 7 → 2 | (1296,304) → (1232,304) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 143° / 0° |
| 18.700 | ACQUIRED | 5 → 8 | (1232,237) → (1043,397) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 124° / 69° |
| 19.100 | ACQUIRED | 2 → 8 | (1232,304) → (1100,340) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 133° / 101° |
| 20.500 | ACQUIRED | 1 → 9 | (1648,2224) → (1296,2028) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -108° / -26° |
| 18.414 | KILL | 2 → 6 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.710 | KILL | 2 → 7 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.273 | KILL | 5 → 8 | (1232,304) → (1118,336) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 20.751 | KILL | 9 → 1 | (1296,1988) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=4; already targeting=true; Trade after=false |
| 20.892 | KILL | 4 → 9 | (1648,2224) → (1296,1968) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 20.990 | KILL | 10 → 3 | (1296,2224) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=4; already targeting=true; Trade after=true |
| 21.127 | KILL | 4 → 10 | (1648,2224) → (1296,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

## control

100 rounds; 710 deaths; 42 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 100 | 0.660 | 0.600 | 0.600 | 0.700 |
| first_directed_s | 100 | 0.687 | 0.600 | 0.600 | 0.700 |
| first_mutual_s | 100 | 0.696 | 0.600 | 0.600 | 0.700 |
| first_acquired_s | 100 | 0.687 | 0.600 | 0.600 | 0.700 |
| first_fired_s | 100 | 1.433 | 0.957 | 0.988 | 2.509 |
| first_kill_tick_s | 100 | 2.048 | 1.000 | 2.500 | 2.600 |
| first_kill_exact_s | 100 | 2.109 | 1.006 | 2.560 | 2.623 |
| los_to_directed | 100 | 0.027 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 100 | 0.746 | 0.260 | 0.364 | 1.861 |
| first_fire_to_first_kill | 100 | 0.676 | 0.028 | 0.144 | 1.614 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 236 | 710 | 33.239% |
| 3 s | 255 | 710 | 35.915% |
| 5 s | 284 | 710 | 40.000% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 138 | 284 | 48.592% |
| trader_already_fired | 18 | 284 | 6.338% |
| trader_trade_action_at_death | 32 | 284 | 11.268% |
| trader_trade_action_after_death | 122 | 284 | 42.958% |
| trader_already_sees_killer | 165 | 284 | 58.099% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 200108: earliest opening

Winner CT; first LOS 0.60000000 s; directed visibility 0.60000000 s; first kill 0.95933585 s. Event hash `c8d2acdcaa3131e5d1f6b4c6f18ab6fa0313887f4d8bcdd2d1d853a0e6ecf324`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.600 | ACQUIRED | 4 → 7 | (367,208) → (784,625) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.600 | ACQUIRED | 7 → 4 | (784,625) → (367,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 2 → 9 | (112,272) → (720,880) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 3 → 6 | (336,176) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 5 → 9 | (208,368) → (720,880) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 6 → 3 | (784,624) → (336,176) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.959 | KILL | 10 → 2 | (756,916) → (140,300) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.747 | KILL | 3 → 6 | (688,176) → (784,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=7; already targeting=true; Trade after=true |
| 2.800 | KILL | 9 → 4 | (361,848) → (596,436) | victim Fallback[zone=ZoneId[value=UPPER_LINK]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.917 | KILL | 7 → 3 | (784,304) → (688,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.085 | KILL | 7 → 1 | (784,304) → (599,144) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 3.585 | KILL | 9 → 5 | (304,848) → (240,688) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200109: latest opening

Winner CT; first LOS 1.40000000 s; directed visibility 4.10000000 s; first kill 4.84851694 s. Event hash `3d76869fbd8cd9d60422eaefa4187a755b6040dbca472309db5717c123d2fe63`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 4.100 | ACQUIRED | 8 → 1 | (208,635) → (688,144) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -90° / 0° |
| 4.900 | ACQUIRED | 8 → 2 | (314,518) → (688,132) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -34° / -162° |
| 5.000 | ACQUIRED | 2 → 8 | (688,144) → (308,524) | PickupBomb[]; target sees attacker: true; facings 162° / -45° |
| 5.000 | ACQUIRED | 9 → 2 | (144,688) → (688,144) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -37° / 162° |
| 5.500 | ACQUIRED | 10 → 2 | (128,688) → (688,144) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -37° / 127° |
| 6.300 | ACQUIRED | 5 → 8 | (624,208) → (434,398) | Rotate[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 147° / -30° |
| 4.849 | KILL | 8 → 1 | (300,532) → (688,144) | victim Plant[]; traded=true; trader=3; already targeting=false; Trade after=false |
| 5.596 | KILL | 9 → 2 | (187,645) → (688,144) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 6.686 | KILL | 8 → 5 | (472,360) → (582,250) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=3; already targeting=false; Trade after=false |
| 7.622 | KILL | 3 → 8 | (688,176) → (599,233) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=false; Trade after=true |
| 8.678 | KILL | 9 → 3 | (591,241) → (688,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 9.406 | KILL | 6 → 4 | (496,336) → (624,232) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200046: CT win

Winner CT; first LOS 0.70000000 s; directed visibility 0.70000000 s; first kill 1.05198299 s. Event hash `51c947fb106929ae9e435be61d9ceae07d111c8fca3e0406c4fc4108018ea376`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.700 | ACQUIRED | 2 → 6 | (272,112) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 3 → 6 | (336,176) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 5 → 6 | (368,208) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 6 → 5 | (784,624) → (368,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 9 → 5 | (880,720) → (368,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 10 → 5 | (944,784) → (368,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 1.052 | KILL | 9 → 2 | (848,673) → (319,144) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.613 | KILL | 5 → 7 | (688,208) → (752,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=6; already targeting=true; Trade after=false |
| 2.619 | KILL | 6 → 5 | (784,304) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.695 | KILL | 8 → 4 | (304,816) → (240,688) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.853 | KILL | 9 → 3 | (848,329) → (688,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.053 | KILL | 9 → 1 | (848,304) → (628,144) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200042: Trade action after death

Winner T; first LOS 0.60000000 s; directed visibility 0.60000000 s; first kill 0.99281096 s. Event hash `51492a6a16a5e75ba35bf2d6246231c1fc394b1e4f7356347e744a1480659896`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.600 | ACQUIRED | 4 → 7 | (367,208) → (784,625) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.600 | ACQUIRED | 7 → 4 | (784,625) → (367,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 2 → 6 | (272,112) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 3 → 6 | (336,176) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 5 → 6 | (368,208) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 6 → 5 | (784,624) → (368,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.993 | KILL | 9 → 2 | (852,692) → (300,140) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=false; Trade after=false |
| 2.550 | KILL | 4 → 7 | (688,208) → (784,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=true; Trade after=false |
| 2.570 | KILL | 8 → 4 | (816,304) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=false; Trade after=false |
| 2.572 | KILL | 3 → 6 | (680,176) → (784,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=false; Trade after=true |
| 2.740 | KILL | 9 → 5 | (848,363) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=false; Trade after=false |
| 2.946 | KILL | 9 → 3 | (848,323) → (694,214) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=false; Trade after=false |
| 3.198 | KILL | 1 → 8 | (600,144) → (816,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.369 | KILL | 1 → 9 | (640,144) → (848,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.664 | KILL | 1 → 10 | (688,144) → (848,304) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

## arena

100 rounds; 766 deaths; 31 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_directed_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_mutual_s | 100 | 0.648 | 0.500 | 0.600 | 0.800 |
| first_acquired_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_fired_s | 100 | 0.492 | 0.357 | 0.422 | 0.662 |
| first_kill_tick_s | 100 | 0.679 | 0.500 | 0.700 | 0.800 |
| first_kill_exact_s | 100 | 0.716 | 0.507 | 0.719 | 0.866 |
| los_to_directed | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 100 | 0.492 | 0.357 | 0.422 | 0.662 |
| first_fire_to_first_kill | 100 | 0.224 | 0.141 | 0.143 | 0.369 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 368 | 766 | 48.042% |
| 3 s | 424 | 766 | 55.352% |
| 5 s | 453 | 766 | 59.138% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 131 | 453 | 28.918% |
| trader_already_fired | 16 | 453 | 3.532% |
| trader_trade_action_at_death | 53 | 453 | 11.700% |
| trader_trade_action_after_death | 265 | 453 | 58.499% |
| trader_already_sees_killer | 146 | 453 | 32.230% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 200044: earliest opening

Winner T; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.50050306 s. Event hash `b753825172288da084f3d439fb1e39b8520328cb38a56eddca9e81178ad843c9`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 9 | (132,304) → (912,356) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (172,304) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 7° / 90° |
| 0.500 | ACQUIRED | 5 → 8 | (328,560) → (1008,392) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -37° / 90° |
| 0.500 | ACQUIRED | 10 → 3 | (1008,368) → (232,304) | Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; target sees attacker: true; facings 162° / 5° |
| 0.600 | ACQUIRED | 3 → 7 | (252,304) → (900,368) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -1° / 126° |
| 0.501 | KILL | 3 → 10 | (232,304) → (1008,368) | victim Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; traded=false; trader=; already targeting=; Trade after=false |
| 0.719 | KILL | 2 → 6 | (240,176) → (848,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=false |
| 1.502 | KILL | 4 → 9 | (464,432) → (848,432) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.076 | KILL | 3 → 7 | (508,304) → (848,289) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.206 | KILL | 8 → 1 | (1008,176) → (500,48) | victim Plant[]; traded=true; trader=5; already targeting=false; Trade after=false |
| 2.497 | KILL | 8 → 2 | (1008,176) → (540,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 3.185 | KILL | 5 → 8 | (824,560) → (1008,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200098: latest opening

Winner T; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 2.60819803 s. Event hash `153f57a2f90d5426c806103f54dd84728c357b93986e9cfdf83d9c0cb8794eb8`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 9 | (126,290) → (912,356) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -36° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (126,290) → (1008,400) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 8° / 90° |
| 1.200 | ACQUIRED | 5 → 8 | (256,320) → (1008,400) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 13° / 90° |
| 1.900 | ACQUIRED | 5 → 7 | (364,244) → (912,400) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 23° / 90° |
| 2.600 | ACQUIRED | 7 → 5 | (912,368) → (503,240) | Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; target sees attacker: true; facings 162° / 17° |
| 2.608 | KILL | 5 → 7 | (503,240) → (912,368) | victim Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; traded=true; trader=6; already targeting=false; Trade after=true |
| 2.899 | KILL | 6 → 5 | (848,232) → (543,240) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=2; already targeting=false; Trade after=false |
| 3.371 | KILL | 2 → 6 | (752,176) → (848,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.776 | KILL | 4 → 10 | (848,432) → (848,343) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.059 | KILL | 1 → 8 | (848,48) → (848,380) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.187 | KILL | 2 → 9 | (848,176) → (848,360) | victim Rotate[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 200042: Trade action after death

Winner CT; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.85786879 s. Event hash `e9d9d16e8851d35ad6a7c73a390fb76dbe24470f9dd59bc0434d905d9ed44589`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 9 | (126,290) → (912,356) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -36° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (126,290) → (1008,400) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 8° / 90° |
| 0.500 | ACQUIRED | 5 → 10 | (328,560) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -8° / 90° |
| 0.800 | ACQUIRED | 7 → 5 | (912,400) → (388,560) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 126° / -15° |
| 0.800 | ACQUIRED | 8 → 5 | (1008,400) → (388,560) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 126° / -15° |
| 0.858 | KILL | 5 → 10 | (388,560) → (988,400) | victim Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CONNECTOR]]; traded=true; trader=8; already targeting=true; Trade after=true |
| 1.157 | KILL | 8 → 5 | (976,388) → (408,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.221 | KILL | 6 → 4 | (836,432) → (596,432) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.906 | KILL | 2 → 7 | (656,176) → (848,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=true; Trade after=true |
| 3.140 | KILL | 9 → 2 | (816,176) → (696,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=true; Trade after=false |
| 3.303 | KILL | 3 → 9 | (648,176) → (836,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 4.599 | KILL | 6 → 1 | (848,432) → (848,48) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.746 | KILL | 8 → 3 | (848,176) → (848,240) | victim Trade[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
