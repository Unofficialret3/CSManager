# Encounter audit

Post-movement/pre-utility/pre-combat observations; no new RNG draws or event emissions. LOS uses static map geometry; directed visibility also consults the sight cone and current smoke/blind state. Utility advances after the sampled frame, so activation, expiry or flash detonation can change visibility before combat in that tick. Frame visibility is a sampled opportunity, not exact visibility at a later fire event or a measured human reaction time. Global first-event times can involve different pairs. FIRED is an expected landed-hit quantum, not a physical shot. Kill sub-tick time comes from its matching FIRED event; trade-window eligibility retains the existing inclusive tick-based definition.

## map1-audit

200 rounds; 1298 deaths; 52 CT wins.

| Time (s) | n | Mean | p10 | p50 | p90 |
|---|---:|---:|---:|---:|---:|
| first_los_s | 200 | 16.816 | 15.400 | 15.800 | 18.300 |
| first_directed_s | 200 | 16.831 | 15.400 | 16.000 | 18.400 |
| first_mutual_s | 192 | 18.721 | 15.400 | 17.800 | 21.500 |
| first_acquired_s | 200 | 16.831 | 15.400 | 16.000 | 18.400 |
| first_fired_s | 200 | 17.259 | 15.762 | 16.495 | 18.831 |
| first_kill_tick_s | 200 | 17.312 | 15.800 | 16.600 | 18.900 |
| first_kill_exact_s | 200 | 17.362 | 15.844 | 16.626 | 18.915 |
| los_to_directed | 200 | 0.015 | 0.000 | 0.000 | 0.000 |
| directed_to_acquired | 200 | 0.000 | 0.000 | 0.000 | 0.000 |
| acquired_to_first_fire | 200 | 0.428 | 0.347 | 0.393 | 0.549 |
| first_fire_to_first_kill | 200 | 0.104 | 0.039 | 0.114 | 0.129 |

| Trade window | Traded deaths | All deaths | Rate |
|---|---:|---:|---:|
| 2 s | 254 | 1298 | 19.569% |
| 3 s | 285 | 1298 | 21.957% |
| 5 s | 299 | 1298 | 23.035% |

| Among 5-second traded deaths | Count | Applicable n | Rate |
|---|---:|---:|---:|
| trader_already_targeting | 124 | 299 | 41.472% |
| trader_already_fired | 21 | 299 | 7.023% |
| trader_trade_action_at_death | 14 | 299 | 4.682% |
| trader_trade_action_after_death | 138 | 299 | 46.154% |
| trader_already_sees_killer | 151 | 299 | 50.502% |

A Trade action is an observed zone-based commitment, not proof of causal intent toward this particular death. Already-targeting/fired are reconstructed at the exact death event ordinal. Post-kill exposure uses subsequent tick samples only; same-tick revenge has no post-kill geometry sample. Exposure fractions are conditioned on the killer being traded, not on all killers. Displacement is endpoint distance, not path length.

### Representative seeds

#### Seed 700156: earliest opening

Winner T; first LOS 15.30000000 s; directed visibility 15.30000000 s; first kill 15.69663797 s. Event hash `2914d75b2eaa136dc97396ffdc2e3cd52b261a7ee3a2e354dec8a4e56ce9e45a`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 15.300 | ACQUIRED | 5 → 6 | (1789,2032) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 125° / -72° |
| 15.300 | ACQUIRED | 6 → 5 | (1648,2224) → (1789,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -72° / 125° |
| 15.300 | ACQUIRED | 7 → 5 | (1648,2256) → (1789,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -58° / 125° |
| 15.300 | ACQUIRED | 10 → 5 | (1648,2288) → (1789,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -79° / 125° |
| 15.500 | ACQUIRED | 4 → 6 | (1776,2032) → (1648,2224) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 123° / -58° |
| 15.700 | ACQUIRED | 6 → 4 | (1648,2224) → (1776,2032) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -23° / 124° |
| 15.697 | KILL | 6 → 5 | (1648,2224) → (1743,2065) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=false; Trade after=true |
| 16.047 | KILL | 3 → 6 | (1765,2043) → (1648,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=false; Trade after=false |
| 16.103 | KILL | 7 → 4 | (1648,2256) → (1742,2098) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=3; already targeting=false; Trade after=true |
| 16.271 | KILL | 1 → 9 | (1745,2063) → (1616,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 16.460 | KILL | 3 → 7 | (1709,2099) → (1648,2256) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=true; trader=10; already targeting=true; Trade after=false |
| 16.681 | KILL | 10 → 3 | (1648,2288) → (1681,2127) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=true; Trade after=false |
| 16.698 | KILL | 1 → 10 | (1743,2065) → (1648,2288) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 22.477 | KILL | 2 → 8 | (1296,304) → (1264,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 700084: latest opening

Winner T; first LOS 22.10000000 s; directed visibility 22.70000000 s; first kill 23.48910488 s. Event hash `572fb88563beff723773d88909d9444ac12ad36511ed8357b87bca7ae74dbfef`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 22.700 | ACQUIRED | 1 → 7 | (1318,2490) → (1296,2416) | Reposition[cell=GridPosition[x=40, y=78]]; target sees attacker: false; facings -73° / -87° |
| 23.300 | ACQUIRED | 7 → 1 | (1296,2416) → (1328,2374) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -87° / -19° |
| 34.200 | ACQUIRED | 4 → 6 | (1616,2224) → (1424,2122) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 166° / 108° |
| 41.300 | ACQUIRED | 4 → 10 | (1616,2224) → (1392,2094) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 166° / 122° |
| 41.900 | ACQUIRED | 4 → 8 | (1616,2224) → (1424,2175) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings 166° / 125° |
| 58.200 | ACQUIRED | 2 → 9 | (1648,2256) → (1601,2177) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: false; facings -77° / 115° |
| 23.489 | KILL | 7 → 1 | (1296,2416) → (1328,2374) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 34.688 | KILL | 4 → 6 | (1616,2224) → (1424,2202) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 41.816 | KILL | 4 → 10 | (1616,2224) → (1392,2194) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 42.402 | KILL | 4 → 8 | (1616,2224) → (1424,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 58.725 | KILL | 2 → 9 | (1648,2256) → (1648,2224) | victim Defuse[]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 700045: CT win

Winner CT; first LOS 17.80000000 s; directed visibility 17.80000000 s; first kill 18.31323370 s. Event hash `5d7d04998c5752e7b9aebd77dada1dcca8390f2cde26552dc47f63e91e1b27f1`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 17.800 | ACQUIRED | 2 → 10 | (1232,198) → (1264,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 108° / -108° |
| 17.800 | ACQUIRED | 10 → 2 | (1264,304) → (1232,198) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings -108° / 108° |
| 18.000 | ACQUIRED | 7 → 2 | (1296,304) → (1211,229) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: true; facings 180° / 55° |
| 18.400 | ACQUIRED | 10 → 3 | (1264,304) → (1223,217) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -120° / 116° |
| 18.500 | ACQUIRED | 7 → 3 | (1296,304) → (1209,231) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -180° / 126° |
| 18.900 | ACQUIRED | 10 → 5 | (1264,304) → (1232,219) | Hold[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings -130° / 162° |
| 18.313 | KILL | 10 → 2 | (1264,304) → (1200,275) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.892 | KILL | 10 → 3 | (1264,304) → (1200,287) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 19.333 | KILL | 7 → 5 | (1296,304) → (1232,285) | victim Push[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 21.802 | KILL | 6 → 4 | (1296,2384) → (1296,2512) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 30.165 | KILL | 1 → 6 | (1304,2504) → (1296,2384) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 30.454 | KILL | 1 → 8 | (1296,2512) → (1296,2448) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 39.280 | KILL | 7 → 1 | (1424,1694) → (1310,2498) | victim Reposition[cell=GridPosition[x=51, y=69]]; traded=false; trader=; already targeting=; Trade after=false |

#### Seed 700043: Trade action after death

Winner T; first LOS 16.50000000 s; directed visibility 16.50000000 s; first kill 17.12811669 s. Event hash `0b36d44907fb4253b65edfc8aff80960c1470230c3f988a5dd9e5da8458d3a9f`.

| s | Event | Player → target | Positions | Actions / context |
|---:|---|---|---|---|
| 16.500 | ACQUIRED | 5 → 8 | (1631,2177) → (1513,2295) | Push[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings 152° / -40° |
| 16.500 | ACQUIRED | 8 → 5 | (1513,2295) → (1631,2177) | Reposition[cell=GridPosition[x=51, y=69]]; target sees attacker: true; facings -40° / 152° |
| 16.700 | ACQUIRED | 1 → 8 | (1657,2151) → (1541,2267) | Plant[]; target sees attacker: true; facings 124° / -37° |
| 17.200 | ACQUIRED | 8 → 1 | (1623,2224) → (1648,2224) | Hold[zone=ZoneId[value=A_SITE]]; target sees attacker: true; facings -36° / 180° |
| 17.900 | ACQUIRED | 2 → 10 | (1232,198) → (1264,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 108° / 0° |
| 18.400 | ACQUIRED | 3 → 10 | (1232,197) → (1264,304) | Push[zone=ZoneId[value=B_SITE]]; target sees attacker: false; facings 107° / 0° |
| 17.128 | KILL | 8 → 5 | (1603,2224) → (1616,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=true; trader=1; already targeting=true; Trade after=true |
| 17.215 | KILL | 1 → 8 | (1648,2224) → (1623,2224) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 18.494 | KILL | 2 → 10 | (1200,285) → (1264,304) | victim Hold[zone=ZoneId[value=B_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 31.015 | KILL | 1 → 9 | (1648,2224) → (1392,2100) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 31.623 | KILL | 1 → 6 | (1648,2224) → (1424,2174) | victim Hold[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |
| 50.962 | KILL | 7 → 1 | (1480,2232) → (1648,2224) | victim Push[zone=ZoneId[value=A_SITE]]; traded=false; trader=; already targeting=; Trade after=false |

