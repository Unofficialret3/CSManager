# Gate 4 control round-trace review

Selection follows the [rule declared before control outcomes](TRACE-PROTOCOL.md).
The first 14 slots are the earliest T win and earliest CT win in each forced-map
BO1 arm, ordered by seed then round. Each row was read from the complete ordered
`events.jsonl.gz`, matching `round-loadouts.json`, and the same-seed spatial
sidecar under `generated/gate4-control/<arm>/`. Event and sidecar hashes are
tracked by the arm signatures and append-only spatial ledger.

| Map / seed / round | Winner / ending | Trace observation |
| --- | --- | --- |
| Map1 / 4204100000 / 0 | T / explosion | T switched to a B execute, planted, then killed three CTs after plant. Three CTs were alive at plant and eventually came within six bomb cells; a first-10-second distance reduction alone would overstate how early they threatened the site. The flash objective generated 138 `UTILITY_NO_INVENTORY` events, with no actual throw. |
| Map1 / 4204100000 / 2 | CT / timeout | No plant. Five kills included three recorded trades; the T execute did not complete before the 115-second live round limit. Fifty-five `UTILITY_INFEASIBLE` events are repeated request diagnostics, not 55 throws. |
| Map2 / 4204101000 / 2 | T / explosion | Two CTs remained at plant. Their first-10-second displacement toward the bomb was below one cell, but a living CT later came within six cells; both the early delay and eventual approach matter. T won the final close exchanges. |
| Map2 / 4204101000 / 0 | CT / defuse | Both surviving CTs started over 50 cells from the planted A bomb and did not move toward it during the first 10 seconds. They then rotated across the map; player 9 reached the bomb and defused. This is a late successful retake, not a round-long wrong-site hold. |
| Map3 / 4204102000 / 0 | T / explosion | Three CTs remained at plant, at least one reached within six cells, and T killed the remaining defenders. The round logged 115 no-inventory utility requests and no throw. |
| Map3 / 4204102000 / 1 | CT / defuse | Five CTs were alive at plant; they closed to within one bomb cell. CT player 10 killed three Ts before a trade, and defenders won the post-plant sequence. Three of ten players had armored rifle/sniper gear after buy. |
| Map4 / 4204103000 / 9 | T / explosion | Seven players had armored rifle/sniper gear. Three CTs were alive at plant and moved, but the closest was still about 36 cells away after 10 seconds; one later reached within six before T won the exchanges. This is not evidence of useful bomb coverage at the early sample. |
| Map4 / 4204103000 / 0 | CT / defuse | Pistol gear. CTs opened with four kills, T planted despite losing players, and the surviving defenders reached the bomb. The first-10-second CT movement was modest but the full post-plant path reached the site. |
| Map5 / 4204104000 / 1 | T / explosion | Four CTs were alive at plant. They moved from roughly 37–55 cells to 7–8 cells from the bomb, then all died; none reached six cells. This is a death-in-transit retake failure, not proof of a retained wrong-site call. |
| Map5 / 4204104000 / 0 | CT / defuse | Four CTs were alive at plant and later reached the bomb; the T side lost several post-plant fights. Initial CT heavy-mid/rotate-B calls preceded a successful retake in this case. |
| Map6 / 4204105000 / 0 | T / explosion | No CT was alive when the bomb was planted, so this round is ineligible for a two-CT retake question. T had traded through several defenders before the plant; the explosion ending reflects planted-bomb rules. |
| Map6 / 4204105000 / 1 | CT / elimination | No plant. Seven kills and several trades occurred inside 16 seconds; this fast wipe should not be mixed with the post-plant retake denominator. |
| Map7 / 4204106000 / 0 | T / explosion | Only one CT remained at plant, so the two-CT retake test is ineligible. Repeated no-inventory requests did not become a useful throw. |
| Map7 / 4204106000 / 1 | CT / defuse | A T flash blinded two CTs; the same event stream records several immediate trades. Three CTs were alive at plant and eventually came within six cells, then defused. A blind event alone does not prove the flash improved the T outcome. |

The six distinct active BO3 slots also follow the predeclared selection rule.
All are on Map1 (`mapIndex=0`); the series number identifies the raw event,
loadout, and same-seed spatial files in the active BO3 arm.

| Selection / series / seed / round | Winner / ending | Trace observation |
| --- | --- | --- |
| First defuse / 0001 / 4204200000 / 8 | CT / defuse | Four CTs were alive at the B plant. A CT `rotate-b` call was delivered before the plant; defenders closed by over 35 cells in the first 10 seconds and reached the bomb. CTs won several post-plant exchanges. Three of ten players had armored rifle/sniper gear. |
| Second defuse / 0001 / 4204200000 / 12 | CT / defuse | Four CTs were alive at the B plant after a `rotate` call. No CT came within six bomb cells in the first 10 seconds, but one did later and defused. All ten players lacked armored rifle/sniper gear. The first-window six-cell flag alone would misclassify the eventual retake. |
| First explosion with at least two CTs alive at plant and none within six cells / 0002 / 4204200001 / 1 | T / explosion | Four CTs were alive at the A plant. The `rotate-a` call followed the plant by 35 ticks. They reduced bomb distance in the first 10 seconds; none came within six cells during the full post-plant. One CT survived, ending roughly 28.5 cells from the bomb; the others died after getting to roughly 17–18 cells. This does not prove a retained wrong-site call. |
| Second such explosion / 0003 / 4204200002 / 1 | T / explosion | Four CTs were alive at the A plant and received `rotate-a` five ticks after plant. They closed by up to 26.4 cells in the first 10 seconds, but all four died while still at least roughly 16 cells from the bomb. This is a failed rotation with deaths in transit, not an observed wrong-site hold. |
| First distinct enemy-flash round / 0001 / 4204200000 / 1 | T / explosion | T player 3 threw one flash after the B plant. It blinded CT players 6 and 8 and the thrower, player 3. CTs had a delivered `rotate-b` call and later came within six cells, but T won the exchanges. The flash event and outcome are associated; its causal effect is not established. |
| First distinct overtime round / 0005 / 4204200004 / 24 | T / explosion | All ten players had armored rifle/sniper gear. The T execute and CT `rotate-a` calls were delivered. Four CTs were alive at plant; their first-10-second approach did not reach six cells, though a CT came within six later. T won the post-plant fights. |

Across these 20 deterministic slots, active-player styles cannot be compared by
explicit role or disposition: the active roster assigns neither. Paired sweep
traces are required for that criterion. The event stream records call delivery,
kills, trades and utility effects, while the spatial sidecar records position
and facing; it does not expose dynamic line-of-sight, so a crossfire or visible
support claim remains unverified until a suitable observer or manual viewer
inspection supplies it. The repeated utility-request diagnostics are a visible
behavioral concern, but this selected trace set alone is not a distributional
rate or a reason to change coefficients.

The canonical event hash is for the complete series containing a selected
round; the SHA-256 is for its complete compressed spatial sidecar. Several
selected rounds share one series and therefore share these identifiers. Raw
files are retained under ignored `generated/gate4-control/<arm>/cohort/` and
`generated/gate4-control/<arm>/spatial/`.

| Arm | Series | Seed | Canonical event hash | Spatial sidecar SHA-256 |
| --- | --- | ---: | --- | --- |
| map1-bo1 | series-0001 | 4204100000 | `7ff6a36dad922896f7932b2a6c21ecda4dbb3ba1d256c1ce6d6921cc16ba8253` | `826c37c73ff36cd50da10a54a5ab7cef88b8aca793e0e7108534fd67e94644a7` |
| map2-bo1 | series-0001 | 4204101000 | `ead63de7290b2854e8b2519115dd10319ed14fc08da75712642c5aec2e4dc813` | `3d637391aa21fdbd849d3823a66a06b5966c7cbde32e09dc0e02c4d00d08210b` |
| map3-bo1 | series-0001 | 4204102000 | `508256c26ad700188e15ba62d2d25cc7a77fc06a538965b99005c2afe40c7d71` | `11e2d46b70e778409a44b93deb003486a8772aedf628b2b2979b3467050a8f8c` |
| map4-bo1 | series-0001 | 4204103000 | `bf1d5748bef089e9e5e3ebf146f2a3e2c5dac5164db0ea34db51a99a6621b587` | `043b66ad0737b7770b50b576ffa5d41fde5d21f79236487f9d1a93988773074c` |
| map5-bo1 | series-0001 | 4204104000 | `31a7b9a1e09bc3baf264fc80752c7cc7ecf213ebfa0ee1f998099cb7f69749a5` | `1c07c488b943361c0ef0232962171a1701d5ba71656c4bf77f2861ba6ce8c2d4` |
| map6-bo1 | series-0001 | 4204105000 | `d512fc38b5ea4010c8e2004b28eb01f7e2017e11b9bc208e8d6c60768d41263e` | `0bff641efd7dcd855b7f98655cfea21ea1aa0d372220ea6d5927b271404fb1c2` |
| map7-bo1 | series-0001 | 4204106000 | `30f101be22b01b47bf51e646589762ff1d63163fc296b502bd1d0bb8cb1cb3df` | `bbf01140d523f5e625983bf592c79d46e274ad7b501c668da09553b6dd363b14` |
| active-bo3 | series-0001 | 4204200000 | `e050dff74f661c73cbeb36ce681b7b165a647a2530d5fa3bc4c0f02e0b27612b` | `19b1bfbe2586c581290a37c97d7e9f41b21647c97cfaf7158f9bbb12d46725aa` |
| active-bo3 | series-0002 | 4204200001 | `35307fd4f83ce8ae22115b72503fd560dbf19b681e9a5bc5b552687161a6b852` | `82a8e19954fb3db4905bb81812c538729a54213a681e0f44ab5ad915bf0bb80f` |
| active-bo3 | series-0003 | 4204200002 | `27806b58feab2ee8cc719ced8215d5260543e79aecdd8f2e1512704344eddc54` | `3b24d08cf3d1ad90c228eebc8b9a5b5c92bf000677a3c3382f585911c55dd40a` |
| active-bo3 | series-0005 | 4204200004 | `162e076861aaedbbdb96785f507eee5355e22340b7e75278cada59a0c86a9370` | `f72f38d4e4620ccaae51faacc6a97ea43c4ae19e8d01bc2fc92b77f33a2ee1e8` |

The expanded read-only reducer agrees with the manual retake reading in four
adverse cases: Map2 seed `4204101000` round 0 has zero first-10-second
distance reduction but a 52.27-cell reduction over the full post-plant and
two CTs alive at the last sample; Map5 seed `4204104000` round 1 has no CT
within six cells and all four CTs alive at plant dead by the last sample.
BO3 seeds `4204200001` and `4204200002`, round 1, also never reach six cells;
the former has one CT alive at the last sample, the latter none. None of these
four measurements alone identifies why a call was chosen.

The trace-level F plausibility reading has these limits:

| Question | Observation from the selected rounds | Status |
| --- | --- | --- |
| Rotation and retake | Both successful late defuses and failed rotations after a delivered call are visible; the Map5 and BO3 examples above distinguish deaths in transit from stationary holding. | Observed, with adverse examples retained. |
| Support and trades | Recorded trade flags and ordered kills identify combat exchanges, but do not establish that a supporting player had useful line-of-sight before contact. | Event association only; visible support unverified. |
| Crossfire and attention | Facing and position are sampled; dynamic visibility and each player's inferred threat target are absent. | `N/A` for an effective crossfire or attention-quality claim. |
| Passivity and position/route monopoly | Individual early delays and repeated utility requests are visible; this selected trace set cannot estimate population rates or repeated-position concentration. | Population question awaits complete-control spatial reduction. |
| Role and disposition style | Active rosters assign no explicit roles or dispositions. | `N/A` until paired assigned-role/disposition traces. |
