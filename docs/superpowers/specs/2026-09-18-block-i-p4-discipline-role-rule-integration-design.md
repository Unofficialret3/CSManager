# Block I — P4: Discipline / RoleRule Call Integration — Design

Status: approved design for Block I's P4 slice, reviewed 2026-09-18 on branch
`worktree-block-i-p0-p1-round-construction` after P0/P1/P2/P3 landed on the same
branch. Temporary working document; fold outcomes into `roadmap.md`/`DECISIONS.md`
once P4 lands.

[roadmap.md](../../../roadmap.md) Block I and [IGL-prework.md](../../archive/IGL-prework.md)
(§8 "I7 — Discipline and local autonomy", §12's P4 row) remain authoritative. This
document is the concrete engineering translation of §8's already-settled
recommendations, grounded against the actual current `engine.ai` code (`RoleRule`,
`ForbidElsewhereRule`, `PreferZoneRule`, `InjectZoneCandidateRule`,
`EffectiveDiscipline`, `RoleAssignment`, `Role`) and Block I's own P3 slice (already
committed on this branch).

## 0. Scope

Block I's **P4** slice: "I7 integration" per IGL-prework §12 — replace P3's
unconditional gameplan zone-objective mechanism with the existing, already
Discipline-gated `RoleRule` pipeline, so a gameplan call becomes a *judgment* a player
can disobey (per their Disposition and effective Discipline) rather than a hard rule.
Per IGL-prework §12's exit criterion: "Discipline changes compliance; utility calls
preserve local costs and knowledge boundaries; locks hold."

**Explicitly not in scope:** utility intent (`gameplanUtilityObjectives`) — P3's
mechanism there was already a bounded local-scoring multiplier, never a hard
replacement, so it already satisfies IGL-prework §8's "no second obedience roll"
requirement without further change. Phase graphs/conditional calls (P6). IGL
designation/selection (P5). Personal calling cost (P7).

## 1. Key grounding fact that shapes this design

`ForbidElsewhereRule`, `PreferZoneRule` and `InjectZoneCandidateRule` (all existing,
from Block I's F6 predecessor work) read `RoleAssignment.zone()` **dynamically** at
evaluation time — they carry no zone of their own. This means **rebinding a player's
existing `RoleAssignment`'s zone to their gameplan objective automatically retargets
every rule that already reads that zone** — exactly IGL-prework §8's own instruction:
"Rebind an Anchor's permitted zone on a delivered rotation rather than add a second
opposing zone restriction." No new `RoleRule` type is needed; the existing three
already compose into exactly the desired "goal exists, but Discipline/Disposition can
override it" behavior.

The one gap: not every F6 role's catalog entry includes `InjectZoneCandidateRule` (only
roles that already needed a non-site zone do, e.g. `MapControl`). A role like `Anchor`
(only ever assigned to a bomb site) has `ForbidElsewhereRule(Hold)`/`PreferZoneRule(Hold)`
but no `InjectZoneCandidateRule(Hold)` — rebinding its zone to a non-site gameplan
objective like `MID` would leave `ForbidElsewhereRule` forbidding both site holds with
nothing to fall back to. `InjectZoneCandidateRule`'s own existing dedup logic
("checks for an existing candidate first") makes it safe to always ensure present.

## 2. The mechanism: an effective role, computed once at construction

`TacticalAi`'s 9-arg constructor (from P3) currently stores `roleAssignments` and
`gameplanZoneObjectives` as two separate fields, and `candidatesFor()` unconditionally
replaces a bound player's `Push`/`Hold` candidates. P4 removes that branch entirely and
instead **merges the two inputs into one effective `roleAssignments` map at
construction time** — `gameplanZoneObjectives` is no longer stored as its own field.

For each player with a gameplan zone objective:

1. Start from their existing `RoleAssignment` (F6), if any; if none, synthesize a
   minimal `Role` named `"GameplanCall"` with an empty rule list as the base.
2. Rebind the zone: the effective assignment's `zone()` becomes the gameplan
   objective, regardless of what the F6 assignment's own zone was.
3. For each of `"Push"` and `"Hold"`, ensure the base role's rule list contains — by
   semantic key `(rule type, actionName)`, deduplicated, appended in stable order if
   missing, never duplicated if already present:
   - an `InjectZoneCandidateRule(actionName)` (guarantees a candidate exists at the
     new zone even if it's not a site);
   - a `ForbidElsewhereRule(actionName, DispositionAxis.INDEPENDENCE, false)` (a
     player who leans toward independence is more tempted to freelance away from a
     received call — a fresh axis choice for a *call*, distinct from whichever axis an
     existing *role* like `Anchor` uses for its own standing "don't rotate" rule,
     which is preserved unchanged if the role already defines one for that action);
   - a `PreferZoneRule(actionName, CALL_PREFER_BONUS)` (`CALL_PREFER_BONUS = 0.3`,
     an unsourced placeholder matching this file's existing constant conventions,
     e.g. `Anchor`'s own `preferZone` bonus in `data/roles.json`).
4. The role's original rules for every *other* action (e.g. `Entry`'s
   `ThrowFlash` preference) are preserved unchanged and untouched by this merge.

A player with **no** gameplan zone objective keeps their original `RoleAssignment`
(or none) completely unchanged — this merge only ever touches gameplan-bound players.

```java
private static Role effectiveCallRole(Role base, DispositionAxis axis) {
    List<RoleRule> merged = new ArrayList<>(base.rules());
    for (String action : List.of("Push", "Hold")) {
        addIfMissing(merged, action, InjectZoneCandidateRule.class,
                r -> ((InjectZoneCandidateRule) r).actionName().equals(action),
                () -> new InjectZoneCandidateRule(action));
        addIfMissing(merged, action, ForbidElsewhereRule.class,
                r -> ((ForbidElsewhereRule) r).actionName().equals(action),
                () -> new ForbidElsewhereRule(action, axis, false));
        addIfMissing(merged, action, PreferZoneRule.class,
                r -> ((PreferZoneRule) r).actionName().equals(action),
                () -> new PreferZoneRule(action, CALL_PREFER_BONUS));
    }
    return new Role(base.name(), merged);
}
```
(Illustrative shape; the implementation plan pins the exact helper signature.)

**Correction (post-implementation, final review):** the shipped code diverges from the
loop above. Iterating both `"Push"` and `"Hold"` per bound player, as shown here, was
found during review to inject a spurious wrong-side candidate — a CT-side player would
get a `Push` mechanic rule it can never use (`candidatesFor()` never generates `Push`
for a CT-side player at all), and symmetrically for a T-side player and `Hold`. The
shipped implementation instead resolves the bound player's actual `Side` and handles
only the ONE action that side offers (`Push` for T, `Hold` for CT) — see
`mergeWithGameplanZoneObjectives`/`withCallMechanicRules` in `TacticalAi.java` for the
corrected implementation of record; the text and code above are left as originally
written for history.

## 3. Consequence for P3's own tests

P3's `GameplanZoneObjectiveTest` asserted **exact, deterministic** candidate lists for
a bound player (e.g. `List.of(new ZoneId("MID"))`, nothing else) — that assumption is
exactly what P4 removes on purpose. Once routed through `ForbidElsewhereRule`'s RNG
disobedience roll, a bound player's candidate list becomes probabilistic: most of the
time the site candidates are forbidden and only the objective remains, but a real
(if small) chance lets a site candidate survive. **P3's existing exact-list tests must
be replaced**, not left in place expecting the old deterministic guarantee — this is
an intentional, documented behavior change, not a regression to paper over.

Replacement tests need: (a) a **seeded, single-tick** test proving a specific known RNG
draw either keeps or drops a site candidate exactly as `EffectiveDiscipline.disobeyChance`
predicts (mirroring `ForbidElsewhereRule`'s existing own unit-test pattern, if one
exists — check `engine/src/test/.../ai/ForbidElsewhereRuleTest.java` first for the
established convention before inventing a new one); (b) a statistical test across many
seeds proving a **high-Discipline, low-Independence** player follows the call the
overwhelming majority of the time, while a **low-Discipline, high-Independence** player
disobeys measurably more often — the same style of evidence IGL-prework §13.2's
"behavior" test layer already asks for elsewhere in Block I.

## 4. Testing plan

1. **Contracts:** the effective-role merge is pure and deterministic given its inputs;
   dedup never doubles a rule the base role already defines; a player with no F6 role
   gets exactly the three call-mechanic rules per action, nothing else.
2. **Execution:** a bound `Anchor` player's `Hold` rules keep `Anchor`'s own
   `ForbidElsewhereRule`/`PreferZoneRule` (not replaced by call-specific ones) but gain
   `InjectZoneCandidateRule` if rebound to a non-site zone; a bound player with no F6
   role gets the full three-rule call set.
3. **Behavior:** Discipline/Disposition measurably changes compliance (§3, above) —
   this is the slice's own DoD-critical proof, mirroring how P3's own final review
   caught test gaps in exactly this category; write it with the same rigor from the
   start rather than relying on a later review to catch a weak assertion.
4. **Regression:** every existing `TacticalAi`/`RoleRule` test (from F6 and P3) that
   does *not* involve a gameplan objective must stay green unmodified — this merge
   only activates for gameplan-bound players.
5. **Integration:** full `./gradlew test` stays green throughout.

## 5. Self-review

- **Placeholder scan:** none; the mechanism, dedup key, and default axis/bonus are all
  concretely specified.
- **Internal consistency:** the effective-role merge operates on exactly the
  `roleAssignments`/`gameplanZoneObjectives` fields P3 already introduced on
  `TacticalAi`; no new constructor parameter is needed, only a change to what the
  existing 9-arg constructor does with two of its existing inputs.
- **Scope:** a single, well-bounded implementation plan — one merge algorithm, its
  wiring into `TacticalAi`'s constructor, and the test-suite rewrite P3's own removal
  requires. Smaller than P2/P3 in raw surface area, but touches determinism-sensitive
  `engine/ai` code and removes/replaces already-shipped behavior, so it gets the same
  review rigor.
- **Ambiguity check:** "replace vs. keep P3's mechanism as a fallback" was resolved
  explicitly by the user's own choice — replace entirely, no dual mechanism. The
  default call-disobedience axis (`INDEPENDENCE`) and bonus magnitude (`0.3`) are
  documented placeholders, consistent with every other unsourced constant already in
  this codebase pending Block D6/G3 calibration.
