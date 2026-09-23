# Encounter audit

Post-movement/pre-utility/pre-combat observations; no new RNG draws or event emissions. LOS uses static map geometry; directed visibility also consults the sight cone and current smoke/blind state. Utility advances after the sampled frame, so activation, expiry or flash detonation can change visibility before combat in that tick. Frame visibility is a sampled opportunity, not exact visibility at a later fire event or a measured human reaction time. Global first-event times can involve different pairs. FIRED is an expected landed-hit quantum, not a physical shot. Kill sub-tick time comes from its matching FIRED event; trade-window eligibility retains the existing inclusive tick-based definition.

## encounters

200 rounds; 1274 deaths; 37 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 200 | 16.848 | 15.200 | 17.700 | 18.200 |
| first_directed_s | 200 | 16.905 | 15.200 | 17.700 | 18.200 |
| first_mutual_s | 185 | 21.731 | 15.200 | 17.800 | 37.500 |
| first_acquired_s | 200 | 16.905 | 15.200 | 17.700 | 18.200 |
| first_fired_s | 200 | 17.325 | 15.579 | 18.036 | 18.593 |
| first_kill_tick_s | 200 | 17.379 | 15.600 | 18.000 | 18.700 |
| first_kill_exact_s | 200 | 17.430 | 15.695 | 18.070 | 18.705 |
| los_to_directed | 200 | 0.058 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 200 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 200 | 0.420 | 0.347 | 0.393 | 0.534 |
| first_fire_to_first_kill | 200 | 0.104 | 0.035 | 0.114 | 0.131 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 220 | 1274 | 17.268% |
| 3 s | 240 | 1274 | 18.838% |
| 5 s | 254 | 1274 | 19.937% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 127 | 254 | 50.000% |
| trader_already_fired | 33 | 254 | 12.992% |
| trader_trade_action_at_death | 14 | 254 | 5.512% |
| trader_trade_action_after_death | 115 | 254 | 45.276% |
| trader_already_sees_killer | 140 | 254 | 55.118% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 6000012: earliest opening

Winner T; first LOS 15.10000000 s; directed visibility 15.10000000 s; first kill 15.48509333 s. Event hash `fb0589cbc81914fadfa1750ef898faf4dd1e9a138c5ef8ba48aba8007b4990bc`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.100 | ACQUIRED | 5 → 7 | (1789,2032) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 125° / -76° |
| 15.100 | ACQUIRED | 7 → 5 | (1648,2224) → (1789,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -76° / 125° |
| 15.100 | ACQUIRED | 9 → 5 | (1616,2224) → (1789,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -50° / 125° |
| 15.300 | ACQUIRED | 4 → 7 | (1776,2032) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 123° / -58° |
| 15.500 | ACQUIRED | 7 → 4 | (1648,2224) → (1776,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -76° / 124° |
| 15.500 | ACQUIRED | 9 → 4 | (1616,2224) → (1776,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -87° / 124° |
| 15.485 | KILL | 7 → 5 | (1648,2224) → (1743,2065) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=false; Trade after=true |
| 15.863 | KILL | 3 → 7 | (1765,2043) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.006 | KILL | 9 → 4 | (1616,2224) → (1732,2108) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=true; Trade after=true |
| 16.174 | KILL | 3 → 9 | (1737,2071) → (1616,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.384 | KILL | 1 → 8 | (1738,2070) → (1648,2256) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.702 | KILL | 3 → 10 | (1652,2156) → (1648,2512) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 20.780 | KILL | 2 → 6 | (1296,304) → (1264,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 6000124: latest opening

Winner T; first LOS 21.40000000 s; directed visibility 29.10000000 s; first kill 29.83668568 s. Event hash `3b206eb9af96565e0560e0d3862e788e9d81b34eee52857096711a25fbe9fa91`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 29.100 | ACQUIRED | 1 → 9 | (2032,957) → (1153,865) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings -144° / 5° |
| 29.100 | ACQUIRED | 9 → 1 | (1153,865) → (2032,957) | Rotate[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 5° / -144° |
| 29.300 | ACQUIRED | 8 → 1 | (1174,880) → (2013,925) | Defuse[]; target sees attacker: true; facings 37° / -178° |
| 41.500 | ACQUIRED | 3 → 8 | (1616,2256) → (1424,2027) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -131° / -54° |
| 41.500 | ACQUIRED | 4 → 8 | (1616,2224) → (1424,2027) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -135° / -54° |
| 41.700 | ACQUIRED | 8 → 5 | (1449,2057) → (1584,2224) | Defuse[]; target sees attacker: false; facings 18° / 166° |
| 29.837 | KILL | 1 → 9 | (1931,880) → (1259,939) | victim Defuse[]; traded=true; trader=8; already targeting=true; Trade after=false |
| 29.838 | KILL | 8 → 1 | (1244,924) → (1931,880) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 41.923 | KILL | 3 → 8 | (1616,2256) → (1456,2074) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 52.297 | KILL | 4 → 7 | (1616,2224) → (1466,2246) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 57.053 | KILL | 3 → 6 | (1616,2256) → (1502,2078) | victim Defuse[]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 6000000: CT win

Winner CT; first LOS 17.70000000 s; directed visibility 17.70000000 s; first kill 18.18944046 s. Event hash `d4f1724e51282f7a752bad76c3155e918789b659a86c438fa97b3ae78b1bb52d`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 17.700 | ACQUIRED | 10 → 2 | (1232,304) → (1232,206) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -108° / 162° |
| 17.800 | ACQUIRED | 2 → 10 | (1232,226) → (1232,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 126° / -90° |
| 18.100 | ACQUIRED | 9 → 2 | (1264,304) → (1232,286) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 180° / 90° |
| 18.600 | ACQUIRED | 10 → 5 | (1232,304) → (1232,207) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -108° / 163° |
| 19.000 | ACQUIRED | 9 → 5 | (1264,304) → (1232,287) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 180° / 145° |
| 20.100 | ACQUIRED | 6 → 4 | (1296,2384) → (1492,2100) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -87° / -135° |
| 18.189 | KILL | 10 → 2 | (1232,304) → (1232,286) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.094 | KILL | 10 → 5 | (1232,304) → (1232,287) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 20.659 | KILL | 6 → 4 | (1296,2384) → (1424,2029) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 34.708 | KILL | 1 → 7 | (1648,2224) → (1424,2125) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=6; already targeting=false; Trade after=false |
| 39.121 | KILL | 6 → 1 | (1296,2384) → (1361,2447) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 42.821 | KILL | 10 → 3 | (1456,2224) → (1616,2224) | victim ; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 6000001: Trade action after death

Winner CT; first LOS 15.70000000 s; directed visibility 15.70000000 s; first kill 16.18379167 s. Event hash `e4d9ee5719bf7649ce2460b24875835a0e6283a130d5500e127d14a18042c4d8`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.700 | ACQUIRED | 3 → 6 | (1779,2032) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 124° / 166° |
| 15.700 | ACQUIRED | 9 → 3 | (1648,2288) → (1779,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -79° / 124° |
| 16.000 | ACQUIRED | 1 → 8 | (1756,2052) → (1648,2256) | Plant[]; target sees attacker: false; facings 77° / 104° |
| 16.200 | ACQUIRED | 9 → 1 | (1648,2288) → (1732,2076) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -79° / 115° |
| 16.700 | ACQUIRED | 1 → 6 | (1712,2128) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 135° / 166° |
| 17.900 | ACQUIRED | 2 → 10 | (1232,210) → (1264,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 71° / 169° |
| 16.184 | KILL | 9 → 3 | (1648,2288) → (1738,2070) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.670 | KILL | 1 → 8 | (1698,2142) → (1648,2256) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=9; already targeting=true; Trade after=false |
| 16.722 | KILL | 9 → 1 | (1648,2288) → (1712,2128) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.541 | KILL | 2 → 10 | (1200,304) → (1264,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=true; trader=7; already targeting=true; Trade after=false |
| 18.612 | KILL | 7 → 2 | (1296,304) → (1200,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=false; Trade after=true |
| 19.167 | KILL | 7 → 4 | (1296,304) → (1200,304) | victim Push[zone=ZoneId[value=B_SITE]]; traded=true; trader=5; already targeting=false; Trade after=true |
| 19.709 | KILL | 5 → 7 | (1192,304) → (1296,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 32.280 | KILL | 6 → 5 | (1512,496) → (877,464) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

