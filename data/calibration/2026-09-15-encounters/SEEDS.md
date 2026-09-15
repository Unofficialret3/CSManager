# Encounter audit

Post-movement/pre-combat observations; no new RNG draws or event emissions. LOS means unobstructed geometry; directed visibility adds the engine sight cone. Directed visibility is the engine detection opportunity, not a measured human reaction time. Global first-event times can involve different pairs. FIRED is an expected landed-hit quantum, not a physical shot. Kill sub-tick time comes from its matching FIRED event; trade-window eligibility retains the existing inclusive tick-based definition.

## fresh-baseline

500 rounds; 2971 deaths; 25 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 500 | 16.802 | 15.200 | 15.800 | 18.400 |
| first_directed_s | 500 | 16.883 | 15.400 | 15.900 | 18.400 |
| first_mutual_s | 448 | 20.177 | 16.300 | 18.600 | 26.900 |
| first_acquired_s | 500 | 16.883 | 15.400 | 15.900 | 18.400 |
| first_fired_s | 500 | 17.387 | 15.866 | 16.459 | 18.896 |
| first_kill_tick_s | 500 | 17.429 | 15.900 | 16.500 | 19.000 |
| first_kill_exact_s | 500 | 17.476 | 15.924 | 16.590 | 19.019 |
| los_to_directed | 500 | 0.081 | 0.000 | 0.000 | 0.200 |
| directed_to_acquired | 500 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 500 | 0.504 | 0.458 | 0.510 | 0.557 |
| first_fire_to_first_kill | 500 | 0.089 | 0.023 | 0.114 | 0.130 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 753 | 2971 | 25.345% |
| 3 s | 780 | 2971 | 26.254% |
| 5 s | 801 | 2971 | 26.961% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 333 | 801 | 41.573% |
| trader_already_fired | 36 | 801 | 4.494% |
| trader_trade_action_at_death | 89 | 801 | 11.111% |
| trader_trade_action_after_death | 479 | 801 | 59.800% |
| trader_already_sees_killer | 360 | 801 | 44.944% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 400507: earliest opening

Winner CT; first LOS 15.20000000 s; directed visibility 15.20000000 s; first kill 15.81121050 s. Event hash `bfc124b0280b1dc6474ab64274621f7af26c5957a97dfc2939e5c95743326907`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.200 | ACQUIRED | 5 → 6 | (1791,2032) → (1606,2182) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 180° / -108° |
| 15.300 | ACQUIRED | 4 → 6 | (1776,2032) → (1591,2167) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 180° / -135° |
| 15.500 | ACQUIRED | 3 → 6 | (1819,2032) → (1563,2139) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 173° / -135° |
| 15.700 | ACQUIRED | 1 → 6 | (1808,2032) → (1535,2111) | Plant[]; target sees attacker: false; facings 180° / -135° |
| 15.900 | ACQUIRED | 1 → 7 | (1771,2037) → (1507,2083) | Plant[]; target sees attacker: false; facings 163° / -135° |
| 15.900 | ACQUIRED | 3 → 7 | (1750,2058) → (1507,2083) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 135° / -135° |
| 15.811 | KILL | 4 → 6 | (1728,2112) → (1521,2097) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.452 | KILL | 5 → 7 | (1666,2206) → (1428,2032) | victim Rotate[zone=ZoneId[value=B_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 18.564 | KILL | 10 → 1 | (1424,2128) → (1648,2224) | victim Plant[]; traded=true; trader=5; already targeting=false; Trade after=false |
| 18.748 | KILL | 9 → 3 | (1424,2168) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 19.383 | KILL | 5 → 9 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 19.499 | KILL | 5 → 10 | (1648,2224) → (1424,2224) | victim Trade[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 21.086 | KILL | 8 → 4 | (1424,2108) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 21.382 | KILL | 8 → 5 | (1424,2168) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400243: latest opening

Winner T; first LOS 21.40000000 s; directed visibility 26.80000000 s; first kill 27.52553637 s. Event hash `284ba9fdd52dbfbdf567d39e3a8c6a2c0bf0277f2c2b84561ac58f292f99ba74`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 26.800 | ACQUIRED | 1 → 6 | (1687,1161) → (2032,1006) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -45° / 90° |
| 26.900 | ACQUIRED | 6 → 1 | (2019,1021) → (1687,1161) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 126° / -23° |
| 35.100 | ACQUIRED | 2 → 6 | (1648,2224) → (1424,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 141° / 90° |
| 35.100 | ACQUIRED | 3 → 6 | (1648,2224) → (1424,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 141° / 90° |
| 35.100 | ACQUIRED | 4 → 6 | (1648,2224) → (1424,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 141° / 90° |
| 35.100 | ACQUIRED | 5 → 6 | (1648,2224) → (1424,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 141° / 90° |
| 27.526 | KILL | 6 → 1 | (1960,1080) → (1763,1117) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 35.268 | KILL | 3 → 6 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 42.347 | KILL | 2 → 8 | (1648,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 42.465 | KILL | 4 → 9 | (1648,2224) → (1424,2224) | victim Trade[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 42.583 | KILL | 5 → 10 | (1648,2224) → (1424,2224) | victim Trade[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400143: CT win

Winner CT; first LOS 15.80000000 s; directed visibility 15.80000000 s; first kill 16.38312324 s. Event hash `d92906f7045dc1b466f3448262433595e17552775538f6bf2b1c5e0d24bc9e68`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.800 | ACQUIRED | 1 → 6 | (1788,2032) → (1423,2257) | Plant[]; target sees attacker: true; facings 180° / -45° |
| 15.800 | ACQUIRED | 6 → 1 | (1423,2257) → (1788,2032) | Reposition[cell=GridPosition[x=51, y=69]]; target sees attacker: true; facings -45° / 180° |
| 15.800 | ACQUIRED | 7 → 1 | (1423,2289) → (1788,2032) | Reposition[cell=GridPosition[x=51, y=69]]; target sees attacker: true; facings -45° / 180° |
| 17.600 | ACQUIRED | 2 → 9 | (1232,198) → (1231,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 84° / 0° |
| 20.200 | ACQUIRED | 3 → 10 | (1410,418) → (784,528) | PickupBomb[]; target sees attacker: true; facings 171° / -11° |
| 20.200 | ACQUIRED | 10 → 3 | (784,528) → (1410,418) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings -11° / 171° |
| 16.383 | KILL | 7 → 1 | (1496,2224) → (1737,2103) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 18.246 | KILL | 2 → 9 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 26.314 | KILL | 6 → 3 | (1924,1040) → (1962,1078) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 37.267 | KILL | 10 → 2 | (1104,336) → (1232,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=4; already targeting=false; Trade after=true |
| 37.537 | KILL | 4 → 10 | (1296,304) → (1151,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 61.063 | KILL | 6 → 4 | (1158,304) → (1296,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 61.306 | KILL | 7 → 5 | (1218,304) → (1296,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400042: Trade action after death

Winner T; first LOS 17.80000000 s; directed visibility 17.80000000 s; first kill 18.38697542 s. Event hash `8f7bbf913fa6ac0d0e0648c17e78d814139427133179dd8b8b38d055ed1d035b`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 17.800 | ACQUIRED | 2 → 6 | (1232,226) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 90° / 0° |
| 18.400 | ACQUIRED | 2 → 8 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 36° / 72° |
| 18.600 | ACQUIRED | 8 → 2 | (1296,304) → (1232,304) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 143° / 0° |
| 18.600 | ACQUIRED | 9 → 2 | (1296,304) → (1232,304) | Trade[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 143° / 0° |
| 18.600 | ACQUIRED | 10 → 2 | (1296,304) → (1232,304) | Trade[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 143° / 0° |
| 18.700 | ACQUIRED | 2 → 9 | (1232,304) → (1296,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 36° / 179° |
| 18.387 | KILL | 2 → 6 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=10; already targeting=false; Trade after=true |
| 18.630 | KILL | 2 → 8 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=10; already targeting=true; Trade after=true |
| 18.781 | KILL | 10 → 2 | (1296,304) → (1232,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.205 | KILL | 9 → 3 | (1296,304) → (1264,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.438 | KILL | 10 → 5 | (1296,304) → (1232,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 22.142 | KILL | 7 → 1 | (1296,2416) → (1375,2433) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 39.227 | KILL | 4 → 7 | (1332,2476) → (1296,2416) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

## final-map1

500 rounds; 2853 deaths; 30 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 500 | 16.744 | 15.100 | 15.800 | 18.200 |
| first_directed_s | 500 | 16.786 | 15.100 | 15.900 | 18.200 |
| first_mutual_s | 450 | 21.709 | 15.700 | 18.700 | 35.300 |
| first_acquired_s | 500 | 16.786 | 15.100 | 15.900 | 18.200 |
| first_fired_s | 500 | 17.286 | 15.641 | 16.459 | 18.741 |
| first_kill_tick_s | 500 | 17.337 | 15.700 | 16.500 | 18.800 |
| first_kill_exact_s | 500 | 17.385 | 15.772 | 16.590 | 18.869 |
| los_to_directed | 500 | 0.042 | 0.000 | 0.000 | 0.100 |
| directed_to_acquired | 500 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 500 | 0.501 | 0.458 | 0.509 | 0.554 |
| first_fire_to_first_kill | 500 | 0.098 | 0.026 | 0.128 | 0.131 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 428 | 2853 | 15.002% |
| 3 s | 457 | 2853 | 16.018% |
| 5 s | 474 | 2853 | 16.614% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 177 | 474 | 37.342% |
| trader_already_fired | 35 | 474 | 7.384% |
| trader_trade_action_at_death | 16 | 474 | 3.376% |
| trader_trade_action_after_death | 304 | 474 | 64.135% |
| trader_already_sees_killer | 202 | 474 | 42.616% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 400198: earliest opening

Winner T; first LOS 15.10000000 s; directed visibility 15.10000000 s; first kill 15.59044539 s. Event hash `f5bf992bd5db63091471fd1e12c8c5b6372327049dcbbbfacdf8e7a5ad30199d`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.100 | ACQUIRED | 5 → 7 | (1789,2032) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 171° / 0° |
| 15.400 | ACQUIRED | 4 → 7 | (1762,2046) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 144° / 0° |
| 15.600 | ACQUIRED | 4 → 8 | (1762,2046) → (1648,2256) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 132° / 0° |
| 15.600 | ACQUIRED | 5 → 8 | (1714,2094) → (1648,2256) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 131° / 0° |
| 15.700 | ACQUIRED | 3 → 8 | (1779,2032) → (1648,2256) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 132° / 0° |
| 15.800 | ACQUIRED | 1 → 8 | (1788,2032) → (1648,2256) | Plant[]; target sees attacker: false; facings 133° / 0° |
| 15.590 | KILL | 4 → 7 | (1776,2032) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 15.806 | KILL | 4 → 8 | (1762,2046) → (1648,2256) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.750 | KILL | 3 → 9 | (1710,2162) → (1551,2225) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.419 | KILL | 2 → 10 | (1232,304) → (1264,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400387: latest opening

Winner T; first LOS 23.30000000 s; directed visibility 23.30000000 s; first kill 23.67712409 s. Event hash `ee331bb12a7871d0ccc50a7d4185b114819d9f050305d67cf6dad909a90b8538`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 23.300 | ACQUIRED | 7 → 1 | (1440,1600) → (1296,2512) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 88° / 135° |
| 23.600 | ACQUIRED | 1 → 7 | (1296,2468) → (1424,1654) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings -117° / 99° |
| 25.500 | ACQUIRED | 2 → 7 | (1648,2256) → (1424,2034) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -105° / 82° |
| 25.500 | ACQUIRED | 3 → 7 | (1616,2256) → (1424,2034) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -103° / 82° |
| 25.500 | ACQUIRED | 4 → 7 | (1616,2224) → (1424,2034) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -103° / 82° |
| 25.500 | ACQUIRED | 5 → 7 | (1584,2224) → (1424,2034) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -100° / 82° |
| 23.677 | KILL | 7 → 1 | (1424,1654) → (1296,2468) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=4; already targeting=false; Trade after=false |
| 25.916 | KILL | 4 → 7 | (1616,2224) → (1424,2110) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=6; already targeting=false; Trade after=true |
| 28.923 | KILL | 6 → 5 | (1424,2062) → (1584,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=false; Trade after=false |
| 29.077 | KILL | 4 → 8 | (1616,2224) → (1392,2073) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=6; already targeting=true; Trade after=true |
| 29.318 | KILL | 6 → 4 | (1424,2142) → (1616,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=true; Trade after=false |
| 29.489 | KILL | 3 → 6 | (1616,2256) → (1424,2162) | victim Trade[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 34.614 | KILL | 10 → 3 | (1424,2110) → (1616,2256) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 35.038 | KILL | 10 → 2 | (1424,2186) → (1648,2256) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400073: CT win

Winner CT; first LOS 15.70000000 s; directed visibility 15.80000000 s; first kill 16.41198876 s. Event hash `8203e000d2a9f536b5faf6ee1343c055c1d96a024bb8cf06835902b42fdf271b`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.800 | ACQUIRED | 3 → 6 | (1764,2044) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 144° / 0° |
| 15.900 | ACQUIRED | 1 → 6 | (1771,2037) → (1648,2224) | Plant[]; target sees attacker: false; facings 163° / 0° |
| 15.900 | ACQUIRED | 7 → 1 | (1447,2297) → (1771,2037) | Reposition[cell=GridPosition[x=51, y=71]]; target sees attacker: true; facings -45° / 163° |
| 16.000 | ACQUIRED | 2 → 7 | (1783,2032) → (1463,2288) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 180° / -39° |
| 16.200 | ACQUIRED | 10 → 2 | (1616,2224) → (1775,2065) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / 141° |
| 16.500 | ACQUIRED | 1 → 10 | (1740,2100) → (1616,2224) | Plant[]; target sees attacker: true; facings 135° / -45° |
| 16.412 | KILL | 1 → 6 | (1733,2107) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=7; already targeting=true; Trade after=false |
| 16.593 | KILL | 7 → 1 | (1563,2288) → (1740,2100) | victim Plant[]; traded=true; trader=2; already targeting=true; Trade after=true |
| 16.655 | KILL | 2 → 7 | (1741,2099) → (1583,2288) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=true; Trade after=false |
| 16.664 | KILL | 10 → 2 | (1616,2224) → (1741,2099) | victim Trade[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=true; Trade after=true |
| 16.808 | KILL | 3 → 10 | (1657,2151) → (1616,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 17.148 | KILL | 3 → 8 | (1648,2192) → (1648,2256) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 49.035 | KILL | 9 → 5 | (1191,304) → (1264,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 49.348 | KILL | 9 → 4 | (1251,304) → (1296,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400055: already-engaged trade

Winner T; first LOS 15.20000000 s; directed visibility 15.40000000 s; first kill 15.99457955 s. Event hash `c75ab739e236d4a1ce654bf4f8a4c9bf7bf20878f5bc1f7e8c8db5a0b3812dd2`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.400 | ACQUIRED | 5 → 7 | (1758,2050) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 135° / 0° |
| 15.800 | ACQUIRED | 1 → 7 | (1788,2032) → (1648,2224) | Plant[]; target sees attacker: false; facings 133° / 0° |
| 16.000 | ACQUIRED | 1 → 8 | (1756,2052) → (1648,2256) | Plant[]; target sees attacker: false; facings 132° / 0° |
| 16.000 | ACQUIRED | 2 → 8 | (1783,2032) → (1648,2256) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 133° / 0° |
| 16.000 | ACQUIRED | 5 → 8 | (1696,2144) → (1648,2256) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 135° / 0° |
| 16.200 | ACQUIRED | 1 → 9 | (1728,2080) → (1480,2296) | Plant[]; target sees attacker: true; facings 132° / -45° |
| 15.995 | KILL | 1 → 7 | (1771,2037) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.188 | KILL | 1 → 8 | (1742,2066) → (1648,2256) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.773 | KILL | 5 → 9 | (1654,2186) → (1551,2225) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.866 | KILL | 3 → 10 | (1232,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 43.113 | KILL | 6 → 4 | (1067,373) → (1200,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=3; already targeting=true; Trade after=true |
| 43.411 | KILL | 3 → 6 | (1232,304) → (1109,331) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400042: Trade action after death

Winner T; first LOS 17.70000000 s; directed visibility 17.70000000 s; first kill 18.28510723 s. Event hash `f37b5b258530b43b33c4f6c779625ab8869776a8a2599840e3f953a273f41502`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 17.700 | ACQUIRED | 2 → 10 | (1232,206) → (1232,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 90° / 0° |
| 18.200 | ACQUIRED | 3 → 10 | (1232,205) → (1232,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 121° / 0° |
| 18.200 | ACQUIRED | 10 → 2 | (1232,304) → (1232,304) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 0° / 54° |
| 18.600 | ACQUIRED | 3 → 9 | (1264,272) → (1264,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 133° / 138° |
| 18.600 | ACQUIRED | 6 → 2 | (1296,304) → (1232,304) | Trade[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 143° / 133° |
| 18.600 | ACQUIRED | 9 → 2 | (1264,304) → (1232,304) | Trade[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 138° / 133° |
| 18.285 | KILL | 2 → 10 | (1232,304) → (1232,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=6; already targeting=false; Trade after=true |
| 18.689 | KILL | 6 → 2 | (1296,304) → (1232,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.055 | KILL | 9 → 3 | (1264,304) → (1232,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.210 | KILL | 4 → 7 | (1616,2224) → (1302,2218) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.411 | KILL | 6 → 5 | (1296,304) → (1200,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

## baseline-arena_01

100 rounds; 758 deaths; 34 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_directed_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_mutual_s | 100 | 0.636 | 0.500 | 0.700 | 0.800 |
| first_acquired_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_fired_s | 100 | 0.502 | 0.367 | 0.455 | 0.642 |
| first_kill_tick_s | 100 | 0.670 | 0.500 | 0.700 | 0.800 |
| first_kill_exact_s | 100 | 0.715 | 0.529 | 0.721 | 0.871 |
| los_to_directed | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 100 | 0.502 | 0.367 | 0.455 | 0.642 |
| first_fire_to_first_kill | 100 | 0.213 | 0.141 | 0.143 | 0.357 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 351 | 758 | 46.306% |
| 3 s | 397 | 758 | 52.375% |
| 5 s | 429 | 758 | 56.596% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 126 | 429 | 29.371% |
| trader_already_fired | 8 | 429 | 1.865% |
| trader_trade_action_at_death | 56 | 429 | 13.054% |
| trader_trade_action_after_death | 256 | 429 | 59.674% |
| trader_already_sees_killer | 145 | 429 | 33.800% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 400120: earliest opening

Winner T; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.50050306 s. Event hash `f41b9cb6c034d6a596269c73be16bb1bfa87ac37726a2c7d0f0ec8708b7bfa58`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 9 | (132,304) → (912,356) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (172,304) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 7° / 90° |
| 0.500 | ACQUIRED | 5 → 8 | (328,560) → (1008,392) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -8° / 90° |
| 0.500 | ACQUIRED | 10 → 3 | (1008,368) → (232,304) | Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; target sees attacker: true; facings 162° / 5° |
| 0.600 | ACQUIRED | 3 → 7 | (252,304) → (900,368) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -1° / 126° |
| 0.501 | KILL | 3 → 10 | (232,304) → (1008,368) | victim Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; traded=true; trader=9; already targeting=false; Trade after=true |
| 1.492 | KILL | 8 → 5 | (944,400) → (500,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=4; already targeting=false; Trade after=true |
| 1.791 | KILL | 6 → 1 | (848,176) → (408,48) | victim Plant[]; traded=true; trader=2; already targeting=false; Trade after=true |
| 2.471 | KILL | 4 → 8 | (604,432) → (817,432) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=6; already targeting=false; Trade after=true |
| 2.528 | KILL | 3 → 7 | (581,336) → (848,339) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=true; Trade after=true |
| 2.642 | KILL | 9 → 3 | (841,304) → (601,336) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=2; already targeting=true; Trade after=true |
| 2.880 | KILL | 2 → 9 | (588,272) → (831,304) | victim Fallback[zone=ZoneId[value=CT_SPAWN]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.912 | KILL | 6 → 4 | (848,216) → (848,376) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=2; already targeting=false; Trade after=true |
| 4.254 | KILL | 2 → 6 | (783,240) → (848,276) | victim Rotate[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400117: latest opening

Winner T; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 1.06630903 s. Event hash `0c9a47cf22043537fc88e995a6052597136c10d56fc41671cd2156ff1f9d864f`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 9 | (126,290) → (912,356) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -36° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (126,290) → (1008,400) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 8° / 90° |
| 0.500 | ACQUIRED | 5 → 10 | (328,560) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -8° / 90° |
| 0.700 | ACQUIRED | 5 → 7 | (368,560) → (912,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings -16° / 126° |
| 0.700 | ACQUIRED | 7 → 5 | (912,400) → (368,560) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 126° / -16° |
| 1.066 | KILL | 9 → 5 | (944,447) → (412,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=2; already targeting=false; Trade after=false |
| 2.095 | KILL | 1 → 10 | (468,48) → (1008,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 2.163 | KILL | 9 → 3 | (940,268) → (344,240) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=2; already targeting=false; Trade after=false |
| 2.305 | KILL | 1 → 6 | (520,48) → (820,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 3.393 | KILL | 2 → 9 | (728,176) → (819,176) | victim Rotate[zone=ZoneId[value=A_SITE]]; traded=true; trader=7; already targeting=false; Trade after=true |
| 3.601 | KILL | 7 → 2 | (816,176) → (748,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=true; Trade after=false |
| 3.843 | KILL | 1 → 7 | (820,48) → (848,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 4.268 | KILL | 8 → 1 | (836,176) → (848,48) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=4; already targeting=true; Trade after=true |
| 4.546 | KILL | 4 → 8 | (848,372) → (848,192) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400042: Trade action after death

Winner CT; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.52864851 s. Event hash `309f618d1c5072bf5a3b9a8fecb59dad5e3222d8cb5202c08ab2733664252f52`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 9 | (132,304) → (912,356) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (172,304) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 7° / 90° |
| 0.500 | ACQUIRED | 5 → 8 | (328,560) → (1008,392) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -8° / 90° |
| 0.500 | ACQUIRED | 10 → 3 | (1008,368) → (232,304) | Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; target sees attacker: true; facings 162° / 5° |
| 0.600 | ACQUIRED | 3 → 7 | (252,304) → (900,368) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -1° / 126° |
| 0.529 | KILL | 3 → 10 | (232,304) → (1008,368) | victim Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CT_SPAWN]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 1.170 | KILL | 2 → 7 | (280,272) → (880,288) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=8; already targeting=false; Trade after=true |
| 1.786 | KILL | 8 → 2 | (912,288) → (376,272) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 2.183 | KILL | 6 → 1 | (848,176) → (472,48) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 2.211 | KILL | 8 → 3 | (912,292) → (508,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 2.852 | KILL | 5 → 8 | (732,560) → (912,400) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=6; already targeting=false; Trade after=false |
| 3.180 | KILL | 9 → 4 | (820,432) → (728,432) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=true; Trade after=false |
| 3.455 | KILL | 5 → 9 | (836,560) → (848,432) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=6; already targeting=true; Trade after=false |
| 3.766 | KILL | 6 → 5 | (848,236) → (848,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

## final-arena_01

100 rounds; 761 deaths; 61 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_directed_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_mutual_s | 100 | 0.663 | 0.600 | 0.700 | 0.700 |
| first_acquired_s | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| first_fired_s | 100 | 0.649 | 0.566 | 0.602 | 0.883 |
| first_kill_tick_s | 100 | 0.790 | 0.700 | 0.800 | 0.900 |
| first_kill_exact_s | 100 | 0.836 | 0.715 | 0.885 | 0.937 |
| los_to_directed | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 100 | 0.649 | 0.566 | 0.602 | 0.883 |
| first_fire_to_first_kill | 100 | 0.188 | 0.017 | 0.141 | 0.335 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 326 | 761 | 42.838% |
| 3 s | 369 | 761 | 48.489% |
| 5 s | 397 | 761 | 52.168% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 108 | 397 | 27.204% |
| trader_already_fired | 23 | 397 | 5.793% |
| trader_trade_action_at_death | 53 | 397 | 13.350% |
| trader_trade_action_after_death | 248 | 397 | 62.469% |
| trader_already_sees_killer | 115 | 397 | 28.967% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 400078: earliest opening

Winner CT; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.67693403 s. Event hash `893b28a8c37104616d0fc82733ae36049018bef95f1e60039feb34d57144ed3d`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 10 | (126,290) → (994,382) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -36° / 36° |
| 0.100 | ACQUIRED | 3 → 9 | (112,304) → (884,364) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / 72° |
| 0.300 | ACQUIRED | 3 → 10 | (140,276) → (976,400) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 10° / 135° |
| 0.500 | ACQUIRED | 5 → 8 | (328,560) → (1008,392) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -24° / 90° |
| 0.500 | ACQUIRED | 10 → 5 | (976,400) → (328,560) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 135° / -24° |
| 0.677 | KILL | 2 → 6 | (220,176) → (848,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=false; Trade after=true |
| 0.984 | KILL | 9 → 5 | (833,432) → (408,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 1.380 | KILL | 9 → 4 | (848,432) → (408,432) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 1.819 | KILL | 1 → 8 | (396,48) → (1008,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=false; Trade after=true |
| 3.099 | KILL | 10 → 1 | (880,176) → (636,48) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 3.348 | KILL | 10 → 2 | (908,148) → (704,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.995 | KILL | 10 → 3 | (1008,68) → (848,259) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400048: latest opening

Winner CT; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 1.24006622 s. Event hash `903b0f58325309c319a6dc9d9f076daed91a2a253eb6458ffc4f23740ec77873`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 3 → 6 | (126,318) → (848,228) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 36° / 36° |
| 0.200 | ACQUIRED | 3 → 10 | (126,318) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -4° / 90° |
| 0.400 | ACQUIRED | 2 → 6 | (160,224) → (848,308) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 45° / 90° |
| 0.500 | ACQUIRED | 3 → 6 | (169,361) → (848,328) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -5° / 90° |
| 0.500 | ACQUIRED | 5 → 10 | (328,560) → (1008,400) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -24° / 90° |
| 1.000 | ACQUIRED | 1 → 8 | (268,48) → (1008,176) | Plant[]; target sees attacker: false; facings 20° / -90° |
| 1.240 | KILL | 5 → 10 | (468,560) → (988,400) | victim Peek[fromZone=ZoneId[value=B_SITE], intoZone=ZoneId[value=CONNECTOR]]; traded=true; trader=9; already targeting=true; Trade after=true |
| 1.564 | KILL | 9 → 5 | (865,432) → (504,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 1.734 | KILL | 1 → 8 | (408,48) → (1008,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=7; already targeting=false; Trade after=true |
| 1.786 | KILL | 9 → 4 | (832,448) → (504,432) | victim Trade[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.085 | KILL | 9 → 3 | (848,464) → (364,432) | victim Fallback[zone=ZoneId[value=T_SPAWN]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.202 | KILL | 7 → 1 | (816,176) → (492,48) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 3.992 | KILL | 7 → 2 | (848,176) → (245,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400043: CT win

Winner CT; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.72159842 s. Event hash `08893e53c2f1ae1c8340c25c25d0caeadf1e3995474c06d794ca959217eef871`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 10 | (132,304) → (994,382) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / 36° |
| 0.100 | ACQUIRED | 3 → 9 | (152,304) → (884,364) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 6° / 72° |
| 0.300 | ACQUIRED | 3 → 8 | (192,304) → (1008,352) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 8° / 90° |
| 0.500 | ACQUIRED | 5 → 8 | (328,560) → (1008,392) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -24° / 90° |
| 0.500 | ACQUIRED | 10 → 5 | (976,400) → (328,560) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 135° / -24° |
| 0.722 | KILL | 2 → 6 | (240,176) → (848,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=false; Trade after=true |
| 1.071 | KILL | 3 → 8 | (332,304) → (976,388) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=7; already targeting=false; Trade after=false |
| 1.093 | KILL | 9 → 5 | (848,417) → (412,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.085 | KILL | 7 → 3 | (848,273) → (531,307) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.715 | KILL | 9 → 2 | (880,176) → (632,176) | victim Rotate[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.878 | KILL | 9 → 1 | (880,176) → (604,48) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 4.236 | KILL | 9 → 4 | (880,216) → (848,412) | victim Rotate[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400042: Trade action after death

Winner T; first LOS 0.00000000 s; directed visibility 0.00000000 s; first kill 0.89378087 s. Event hash `84bb7a732ca55d40720728e8d20a6acccaf1c2e473ad9ba77d1bfefc4fbc4b3f`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.000 | ACQUIRED | 2 → 6 | (100,176) → (848,188) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 0° / -36° |
| 0.000 | ACQUIRED | 3 → 10 | (126,318) → (994,382) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 36° / 36° |
| 0.100 | ACQUIRED | 3 → 9 | (112,304) → (884,364) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 6° / 72° |
| 0.300 | ACQUIRED | 3 → 7 | (140,332) → (912,320) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 5° / 90° |
| 0.500 | ACQUIRED | 5 → 8 | (328,560) → (1008,392) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -24° / 90° |
| 0.500 | ACQUIRED | 10 → 5 | (976,400) → (328,560) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 135° / -24° |
| 0.894 | KILL | 7 → 5 | (912,400) → (388,560) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=4; already targeting=false; Trade after=true |
| 1.862 | KILL | 1 → 6 | (428,48) → (828,176) | victim Peek[fromZone=ZoneId[value=A_SITE], intoZone=ZoneId[value=RAMP]]; traded=true; trader=9; already targeting=false; Trade after=true |
| 2.514 | KILL | 1 → 10 | (544,48) → (944,176) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=false; Trade after=true |
| 2.589 | KILL | 9 → 2 | (848,337) → (536,272) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=4; already targeting=false; Trade after=false |
| 3.440 | KILL | 1 → 8 | (708,48) → (880,208) | victim Fallback[zone=ZoneId[value=B_SITE]]; traded=true; trader=9; already targeting=true; Trade after=true |
| 3.706 | KILL | 9 → 1 | (799,176) → (752,48) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=4; already targeting=false; Trade after=false |
| 4.245 | KILL | 4 → 7 | (848,400) → (848,225) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.506 | KILL | 4 → 9 | (848,400) → (848,236) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

## baseline-control_01

100 rounds; 683 deaths; 52 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 100 | 0.649 | 0.600 | 0.600 | 0.700 |
| first_directed_s | 100 | 0.676 | 0.600 | 0.600 | 0.700 |
| first_mutual_s | 100 | 0.703 | 0.600 | 0.600 | 0.700 |
| first_acquired_s | 100 | 0.676 | 0.600 | 0.600 | 0.700 |
| first_fired_s | 100 | 1.249 | 0.957 | 0.982 | 2.291 |
| first_kill_tick_s | 100 | 1.965 | 1.000 | 2.500 | 2.600 |
| first_kill_exact_s | 100 | 2.024 | 1.017 | 2.557 | 2.661 |
| los_to_directed | 100 | 0.027 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 100 | 0.573 | 0.259 | 0.359 | 1.682 |
| first_fire_to_first_kill | 100 | 0.776 | 0.034 | 0.308 | 1.647 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 225 | 683 | 32.943% |
| 3 s | 247 | 683 | 36.164% |
| 5 s | 263 | 683 | 38.507% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 142 | 263 | 53.992% |
| trader_already_fired | 27 | 263 | 10.266% |
| trader_trade_action_at_death | 32 | 263 | 12.167% |
| trader_trade_action_after_death | 115 | 263 | 43.726% |
| trader_already_sees_killer | 159 | 263 | 60.456% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 400116: earliest opening

Winner CT; first LOS 0.60000000 s; directed visibility 0.60000000 s; first kill 0.97221877 s. Event hash `bdce69e99f64a6d881fb22cf8526590a577a6534042d945a9d3498a9bbe64333`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.600 | ACQUIRED | 4 → 7 | (208,367) → (625,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.600 | ACQUIRED | 7 → 4 | (625,784) → (208,367) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 180° / 90° |
| 0.700 | ACQUIRED | 2 → 9 | (112,272) → (720,880) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 3 → 6 | (336,176) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 5 → 9 | (208,368) → (720,880) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 6 → 3 | (784,624) → (336,176) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.972 | KILL | 10 → 2 | (756,916) → (140,300) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 2.593 | KILL | 4 → 7 | (208,688) → (304,784) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.730 | KILL | 4 → 9 | (208,688) → (333,848) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.094 | KILL | 5 → 10 | (208,688) → (404,848) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.579 | KILL | 6 → 3 | (784,304) → (688,262) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.820 | KILL | 6 → 1 | (784,304) → (688,131) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 6.404 | KILL | 5 → 8 | (208,688) → (304,747) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400128: latest opening

Winner T; first LOS 1.40000000 s; directed visibility 4.10000000 s; first kill 4.69252952 s. Event hash `93072c59a8d87628e52558de41a3d7f6de3123c7dd3204d9f972755bf6305cf9`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 4.100 | ACQUIRED | 6 → 1 | (208,635) → (688,144) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -90° / 0° |
| 4.100 | ACQUIRED | 8 → 1 | (208,635) → (688,144) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -90° / 0° |
| 4.500 | ACQUIRED | 10 → 1 | (148,692) → (688,144) | Reposition[cell=GridPosition[x=1, y=21]]; target sees attacker: false; facings -63° / 0° |
| 6.600 | ACQUIRED | 6 → 3 | (554,278) → (688,176) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -21° / 180° |
| 6.600 | ACQUIRED | 8 → 3 | (554,278) → (688,176) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -21° / 180° |
| 6.800 | ACQUIRED | 3 → 8 | (688,176) → (582,250) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 180° / -35° |
| 4.693 | KILL | 6 → 1 | (271,561) → (688,144) | victim Plant[]; traded=true; trader=5; already targeting=false; Trade after=false |
| 7.096 | KILL | 3 → 8 | (688,176) → (602,230) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=6; already targeting=true; Trade after=false |
| 7.266 | KILL | 6 → 3 | (645,208) → (688,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=5; already targeting=false; Trade after=false |
| 7.606 | KILL | 5 → 6 | (688,304) → (688,208) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 8.975 | KILL | 5 → 9 | (688,304) → (688,257) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 9.089 | KILL | 5 → 10 | (688,304) → (688,272) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 10.360 | KILL | 5 → 7 | (688,304) → (688,263) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400042: Trade action after death

Winner CT; first LOS 0.60000000 s; directed visibility 0.60000000 s; first kill 0.98430158 s. Event hash `386cf8c50e27bd8a5ecfc7d829a6a4155c2a603233b726c8d0d87f458613f540`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.600 | ACQUIRED | 4 → 7 | (367,208) → (784,625) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.600 | ACQUIRED | 7 → 4 | (784,625) → (367,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 2 → 6 | (112,272) → (624,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 3 → 6 | (176,336) → (624,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 5 → 6 | (208,368) → (624,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 6 → 5 | (624,784) → (208,368) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 180° / 90° |
| 0.984 | KILL | 10 → 2 | (756,916) → (140,300) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.582 | KILL | 7 → 4 | (784,304) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.680 | KILL | 8 → 5 | (304,816) → (208,688) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.735 | KILL | 3 → 6 | (176,688) → (304,784) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=9; already targeting=true; Trade after=true |
| 2.854 | KILL | 9 → 3 | (319,848) → (176,688) | victim Trade[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.085 | KILL | 7 → 1 | (784,304) → (688,144) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |

## final-control_01

100 rounds; 688 deaths; 48 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 100 | 0.649 | 0.600 | 0.600 | 0.700 |
| first_directed_s | 100 | 0.702 | 0.600 | 0.600 | 0.700 |
| first_mutual_s | 100 | 0.702 | 0.600 | 0.600 | 0.700 |
| first_acquired_s | 100 | 0.702 | 0.600 | 0.600 | 0.700 |
| first_fired_s | 100 | 1.274 | 0.957 | 0.983 | 2.282 |
| first_kill_tick_s | 100 | 2.009 | 1.000 | 2.500 | 2.600 |
| first_kill_exact_s | 100 | 2.062 | 1.022 | 2.518 | 2.668 |
| los_to_directed | 100 | 0.053 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 100 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 100 | 0.572 | 0.259 | 0.361 | 1.678 |
| first_fire_to_first_kill | 100 | 0.788 | 0.044 | 0.317 | 1.673 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 230 | 688 | 33.430% |
| 3 s | 245 | 688 | 35.610% |
| 5 s | 265 | 688 | 38.517% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 139 | 265 | 52.453% |
| trader_already_fired | 16 | 265 | 6.038% |
| trader_trade_action_at_death | 35 | 265 | 13.208% |
| trader_trade_action_after_death | 133 | 265 | 50.189% |
| trader_already_sees_killer | 164 | 265 | 61.887% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 400052: earliest opening

Winner CT; first LOS 0.60000000 s; directed visibility 0.60000000 s; first kill 0.97329611 s. Event hash `627f647d14dd7a549b24692d083335b90c1688a85b483af89ecbaf34f62b2c23`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.600 | ACQUIRED | 4 → 7 | (208,367) → (625,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.600 | ACQUIRED | 7 → 4 | (625,784) → (208,367) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 180° / 90° |
| 0.700 | ACQUIRED | 2 → 6 | (272,112) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 5 → 6 | (368,208) → (784,624) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.700 | ACQUIRED | 6 → 5 | (784,624) → (368,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 8 → 5 | (816,656) → (368,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.973 | KILL | 10 → 2 | (916,756) → (300,140) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.609 | KILL | 3 → 7 | (176,688) → (304,784) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.646 | KILL | 6 → 5 | (784,304) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 3.317 | KILL | 6 → 1 | (784,304) → (656,144) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
| 7.068 | KILL | 9 → 4 | (880,304) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 34.705 | KILL | 9 → 3 | (208,637) → (182,650) | victim PickupBomb[]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400128: latest opening

Winner T; first LOS 1.40000000 s; directed visibility 6.70000000 s; first kill 7.08423170 s. Event hash `0c853c87340290ad7790e04e225431355e4fcecd6ded9c3b6ffbf5f03c6862ba`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 6.700 | ACQUIRED | 1 → 6 | (688,140) → (544,288) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 169° / -22° |
| 6.700 | ACQUIRED | 6 → 3 | (544,288) → (688,176) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -22° / 108° |
| 6.700 | ACQUIRED | 8 → 3 | (544,288) → (688,176) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -22° / 108° |
| 6.900 | ACQUIRED | 9 → 1 | (128,688) → (662,170) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -37° / 135° |
| 7.000 | ACQUIRED | 3 → 8 | (688,176) → (587,245) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 180° / -34° |
| 7.000 | ACQUIRED | 10 → 1 | (135,688) → (648,184) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -37° / 135° |
| 7.084 | KILL | 1 → 6 | (648,184) → (561,271) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=true; Trade after=true |
| 7.235 | KILL | 1 → 8 | (620,212) → (615,217) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=true; Trade after=true |
| 7.562 | KILL | 10 → 1 | (208,624) → (578,254) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 10.139 | KILL | 10 → 3 | (561,271) → (688,176) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 10.620 | KILL | 2 → 9 | (624,140) → (648,208) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=true; Trade after=false |
| 10.827 | KILL | 10 → 2 | (611,221) → (660,144) | victim Fallback[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 11.631 | KILL | 10 → 5 | (688,208) → (644,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 11.873 | KILL | 10 → 4 | (688,208) → (636,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 400042: Trade action after death

Winner CT; first LOS 0.60000000 s; directed visibility 0.60000000 s; first kill 0.98430158 s. Event hash `386cf8c50e27bd8a5ecfc7d829a6a4155c2a603233b726c8d0d87f458613f540`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 0.600 | ACQUIRED | 4 → 7 | (367,208) → (784,625) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 0° / -90° |
| 0.600 | ACQUIRED | 7 → 4 | (784,625) → (367,208) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -90° / 0° |
| 0.700 | ACQUIRED | 2 → 6 | (112,272) → (624,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 3 → 6 | (176,336) → (624,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 5 → 6 | (208,368) → (624,784) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 90° / 180° |
| 0.700 | ACQUIRED | 6 → 5 | (624,784) → (208,368) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 180° / 90° |
| 0.984 | KILL | 10 → 2 | (756,916) → (140,300) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.582 | KILL | 7 → 4 | (784,304) → (688,208) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.680 | KILL | 8 → 5 | (304,816) → (208,688) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 2.735 | KILL | 3 → 6 | (176,688) → (304,784) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=9; already targeting=true; Trade after=true |
| 2.854 | KILL | 9 → 3 | (319,848) → (176,688) | victim Trade[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 4.085 | KILL | 7 → 1 | (784,304) → (688,144) | victim Plant[]; traded=false; trader=; already targeting=; Trade after=false |
