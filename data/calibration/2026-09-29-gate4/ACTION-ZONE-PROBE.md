# Gate 4 CT action-zone probe — exploratory

The [frozen control](CONTROL-REPORT.md) stores each selected action's class
but not its zone. A read-only, additive `actionZone` field in
`Gate4SpatialCapture` now records the zone of a public `ZoneObjective`; it
does not call the decision code or consume RNG. Five complete forced-BO1
series were replayed into separate ignored diagnostic sidecars. Their
canonical event hashes matched the frozen signatures exactly. The original
3,700 control sidecars, signatures and report were not changed.

The ten rounds below are the **first five no-six-cell explosions in seed
order** on Map4 and Map6, selected after the control report showed those
maps' high rates. Every listed CT was alive at plant. The table records its
action zone on the first post-plant snapshot; `Reposition` has no zone. An
action zone different from the planted site is an observation, not proof
that its route, staging objective or tactical call was wrong.

| Map / seed / round | Planted site | CT action zones at plant | First-10-second detail |
| --- | --- | --- | --- |
| Map4 / `4204103001` / 0 | A | `A_B_CON`, B | CT9 held `A_B_CON` for 100 sampled ticks and moved 8.9 cells farther from the bomb; CT10 held B for 70 ticks, then repositioned. |
| Map4 / `4204103002` / 12 | A | `A_B_CON` ×3, B | All four switched to A-site `Hold` for at least a few ticks within the window; one closed 31.3 cells. |
| Map4 / `4204103003` / 1 | A | `A_B_CON` ×3, B | At least one CT held A later; another initially moved 11.9 cells farther from the bomb. |
| Map4 / `4204103003` / 5 | A | `A_B_CON`, B | Both retained their initial non-A `Hold` through at least 91 of the first 100 sampled ticks. |
| Map4 / `4204103003` / 12 | A | `Reposition`, `A_B_CON` ×2, B | Several switched to A `Hold` later; another closed 26.5 cells despite initially holding B. |
| Map6 / `4204105000` / 12 | B | A, `Reposition` | Both then held A for 99–100 sampled ticks; they moved 6.7 and 0.4 cells farther from the bomb. |
| Map6 / `4204105000` / 14 | B | A ×2 | Both held A for at least 70 ticks and initially moved farther from the bomb. |
| Map6 / `4204105000` / 20 | B | A-side derived entry ×3 | All three held the derived A-side entry for 59 sampled ticks; one closed 23.0 cells despite this label. |
| Map6 / `4204105001` / 3 | B | A ×2, `Reposition` | All three then held A for at least 91 ticks and initially moved farther from the bomb. |
| Map6 / `4204105001` / 4 | B | A ×2 | Both held A for at least 89 ticks; one showed no net bombward displacement in the window. |

| Arm / series | Canonical event hash | New sidecar SHA-256 |
| --- | --- | --- |
| Map4 / 0002 | `fd7cff180498ee78a32c6955c23a5a5932f6a0373ab26acb1cbe4b0adf19a7ae` | `e2a8f681afe07b63881dbac61739a34d2ce95958b716cfc7160b5f37d646a410` |
| Map4 / 0003 | `25ebdd5150d28933f474a07ead67b18c0800d062ba2e785b4c1e0292166837aa` | `a377fe82370ecca03b8821ce7c5f7648292916e20d5869f268a30db6cc7aff24` |
| Map4 / 0004 | `088a2e52c873e066560188033d558181638721ccc5cb397e0a28d5cb0b5d5fc4` | `8d26d83ce096786c7f2834d058c27e772b1ef0ab1c818a45289cc2c174035966` |
| Map6 / 0001 | `d512fc38b5ea4010c8e2004b28eb01f7e2017e11b9bc208e8d6c60768d41263e` | `e71af5b5800827cc1ad4b6438ce6a9e016081b9f20e07cf2bbd5f43346cae4eb` |
| Map6 / 0002 | `856af58d2de78b1c9a608bc0c9e985a3258dbbdaa662886e9d4efd5d83fc4a66` | `7954b1f1f7c08c791ccd2e0dbca1febb02ff89a83494ee8ab399621abe03ba33` |

**Next discrimination:** measure the same action-zone timing among successful
retakes and all eligible plants on the frozen Map4/Map6 arms, with the full
match as uncertainty unit. Join delivered calls and deadline feasibility;
only then decide whether a CT action-policy candidate is warranted. The
observer still does not expose effective line-of-sight or decision scores.
