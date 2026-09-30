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
