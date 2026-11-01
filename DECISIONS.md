# DECISIONS.md

ADR-lite log: date, decision, alternatives considered, rationale. Purpose is purely
practical (roadmap Teil 5) — after months away from this project, this is where you find
out *why* something is the way it is instead of accidentally reverting it. Only decisions
that aren't already fully explained by re-reading `roadmap.md` go here; things the
roadmap itself already pins down and justifies aren't duplicated.

---

## 2026-09-07 — Gradle Kotlin DSL over Groovy DSL

**Decision:** All build scripts (`build.gradle.kts`, `settings.gradle.kts`) use Gradle's
Kotlin DSL.

**Alternatives:** Groovy DSL (`build.gradle`) — the older convention, more examples
online historically.

**Rationale:** Kotlin DSL is the modern Gradle default, type-safe, and has better
IntelliJ support. Roadmap doesn't specify either way; picked as the unambiguous better
default for a new project in 2026.

---

## 2026-09-07 — Base package `io.github.unofficialret3.cssim`

**Decision:** All Java code lives under `io.github.unofficialret3.cssim`, derived from
the GitHub remote (`github.com/Unofficialret3/CSManager`).

**Alternatives:** `com.csmanager` (matches repo name), `com.csmanager.cssim`.

**Rationale:** Reverse-domain convention tied to the actual GitHub identity — standard
for a Java project that might eventually be public/open-source.

---

## 2026-09-07 — Repo root used directly, no nested `cs-sim/` folder

**Decision:** `CSManager/` (the repo root) *is* the project root. The roadmap's
`cs-sim/` tree (Teil 2) is not a literal folder name to create.

**Alternatives:** Nest everything under `CSManager/cs-sim/`.

**Rationale:** The repo already exists and is already named `CSManager`; an extra
nesting level buys nothing and the roadmap's tree reads as illustrative.

---

## 2026-09-07 — CI matrix covers ubuntu + windows + macos

**Decision:** GitHub Actions `build+test` job runs on all three OSes, not just Linux.

**Alternatives:** ubuntu-only (faster, cheaper).

**Rationale:** The project's core claim is "byte-identical on Windows and Mac"
(roadmap 1.1). A CI matrix covering both is the natural way to actually check that
claim continuously, not just assert it once locally.

---

## 2026-09-07 — `MatchState` is mutable, not an immutable snapshot per tick

**Decision:** `MatchState` mutates in place (`tickIndex++` via a package-private
`advanceTick()`), rather than `Engine.advanceOneTick()` returning a new `MatchState`
each call.

**Alternatives:** Immutable snapshot rebuilt every tick — easier to reason about in
isolation, trivial to keep full history for free.

**Rationale:** Batch-performance requirements are explicit and early in the roadmap
(Block D: 10,000 matches in under 5 minutes; Block M's own perf math assumes ~2µs per
player-update). Rebuilding a growing state tree (players, rounds, economy, beliefs)
every 100ms tick, 600 ticks/round, at that scale gets expensive fast without hand-rolled
structural sharing (Java has no built-in persistent collections). Also consistent with
why roadmap 1.1 explicitly bans parallelism *inside* a match but allows it *across*
matches — that rule only matters if there's one shared mutable thing being threaded
through a sequence.

---

## 2026-09-07 — `Rng` wraps `java.util.Random` with a narrow surface

**Decision:** `engine.core.Rng` wraps a private `java.util.Random`, exposing only
`nextDouble()`/`nextInt(bound)`/`nextBoolean()`/`nextGaussian()`. No `ints()`/`doubles()`/
`longs()` stream methods.

**Alternatives:** Use `java.util.Random` directly as a field on `MatchState`, no
wrapper class.

**Rationale:** The single easiest determinism rule to violate as the codebase grows
through Blocks C–I is "fixed RNG consumption order per tick" (roadmap 1.1) — a raw
`Random`'s stream methods invite lazy or `.parallel()` consumption that silently breaks
that guarantee. A wrapper costs one file and forces every future call site through an
audited surface. Also gives a single seam if the underlying algorithm ever needs
swapping later.

---

## 2026-09-07 — `MapId` lives in `engine.map`, not `engine.core`

**Decision:** `MapId` (record wrapping a `String`) is in the `engine.map` package,
even though right now it's only used by `engine.core.MatchSetup`.

**Alternatives:** Keep it in `engine.core` next to `MatchSetup`/`MatchState`/`Engine`,
since that's the only place using it today.

**Rationale:** `engine.map`'s own `package-info.java` already documents it as "Grid,
Zonen, Pathfinding, LOS" (roadmap Teil 2) — real map types land there starting Block B.
Placing `MapId` there from the start avoids a forced move later once other code depends
on its current location, which is exactly the kind of "cheap now, refactor-through-
everything later" pattern roadmap 1.10 warns about for `mapId` generally.

---

## 2026-09-07 — `Event` is a sealed interface

**Decision:** `engine.core.Event` is `sealed`, explicitly `permits`-listing every
implementing event type (currently just `Tick`).

**Alternatives:** A plain (non-sealed) interface or marker interface.

**Rationale:** Every new event type must be added to `permits`, which forces every
exhaustive `switch` over `Event` (e.g. the round-log formatter) to be updated too — the
compiler rejects a build that silently ignores a new event type, instead of failing at
runtime or, worse, not failing at all.

---

## 2026-09-07 — Round-log text formatting lives in `batch`, not `engine`

**Decision:** `RoundLogFormatter` is in the `batch` module.

**Alternatives:** Put formatting helpers inside `engine` for convenience.

**Rationale:** Roadmap 1.2 is explicit: the engine "rendert nichts" and knows nothing
about consumers. The round-log is one of three external consumers of the event stream
(alongside the viewer and stats). Keeping formatting out of `engine` keeps that
boundary real, not just documented.

---

## 2026-09-07 — Text formatting uses `Locale.ROOT` explicitly

**Decision:** `RoundLogFormatter` uses `String.format(Locale.ROOT, ...)`, not
`String.formatted(...)` (which uses the JVM default locale).

**Alternatives:** Default locale formatting (simpler code).

**Rationale:** Caught in testing: `%.1f` with the default locale printed `3,4s`
(comma) instead of `3.4s` on a machine with a German locale. Silent, machine-dependent
output differences are exactly the kind of thing this project's determinism focus
should never allow to sneak in via a text formatter, even though `EventStream` itself
(the actual determinism-relevant output) was never affected.

---

## 2026-09-07 — `EventStream.contentHash()` uses SHA-256, not `List.hashCode()`

**Decision:** The determinism fingerprint (A5) is a SHA-256 digest over each event's
canonical `toString()`, not Java's built-in 32-bit `List.hashCode()`.

**Alternatives:** `events.hashCode()` — built in, zero extra code.

**Rationale:** A 32-bit hash collides at roughly the square root of its space (~65,000
comparisons) — squarely within reach of Block D's batch runs (10,000+ matches, and
Block D5's variant comparisons on top of that). A collision there would falsely read as
"identical result." SHA-256's 256-bit space and avalanche property make that
practically impossible, at the cost of one small utility method.

---

## 2026-09-07 — B1's map JSON loader is a hand-rolled parser, not a library

**Decision:** `engine.map.JsonParser` (package-private) is a small hand-written JSON
parser, used only by `GridMapLoader`. No external JSON library (Jackson, Gson, ...) was
added to `engine`.

**Alternatives:** Add a JSON library as a dependency of `engine`; or keep JSON parsing
out of `engine` entirely and have `batch`/`viewer` parse map files themselves (both
already allow external dependencies) before handing a constructed `GridMap` in.

**Rationale:** `engine` has had zero external dependencies since A1, stated explicitly
in CLAUDE.md and verified via `./gradlew :engine:dependencies`. The second alternative
(parsing outside `engine`) was seriously considered but rejected: `batch` and `viewer`
are siblings that don't depend on each other, so a loader living in only one of them
couldn't be shared by the other without duplicating it — `engine` is the only module
both already depend on, so that's where a loader usable by both has to live. Given that,
adding a JSON library felt like the natural move, but it would be the first crack in a
rule that's been literally true and load-bearing for five backlog items running; a
hand-rolled parser (~180 lines, standard recursive descent, handles the full JSON
grammar including string escapes) keeps the rule intact at a bounded, one-time cost.

---

## 2026-09-07 — B6 uses a viewer-local patrol fixture until player events exist

**Decision:** `ArenaDemo` consumes engine `Tick` events and advances ten fixed patrols
through the existing `Mover`, `Pathfinder` and `LineOfSight` APIs. The JavaFX renderer
reads this adapter. The fixture is package-private, uses no RNG and updates IDs 0–9
in order. Playback controls only change JavaFX cadence.

**Alternatives:** Add a player model, movement events and route commands to the engine
as part of B6; or animate independent points with JavaFX interpolation.

**Rationale:** B4 provides standalone movement, while the engine currently emits only
`Tick` and has no roster. A small disposable fixture demonstrates Block B's spatial
DoD without prematurely designing Block C's player state or bypassing the existing
movement rules. When player events land, replace the fixture with their projection.
The viewer does not append events to the engine stream. Observer selection queries
LOS in the selected direction because the existing Bresenham implementation must
not be assumed symmetric. These lines show geometry, not Block E perception.

The arena JSON is copied into viewer resources by Gradle so a packaged distribution
works from any working directory while `data/maps/arena_01.json` stays authoritative.

---

## 2026-09-07 — B7 separates angular geometry from LOS and awareness

**Decision:** `engine.map.SightCone` stores normalized facing and full FOV in degrees,
independent of any mover. It tests continuous positions before invoking the unchanged
grid raycast with the caller's static and dynamic blockers. Zero degrees faces east;
positive angles turn toward positive map y (south). StrictMath computes bearings for
cross-platform reproducibility; inclusive edges allow 1e-10 degrees of rounding.
Coincident positions pass the angular test because they have no bearing; the demo
excludes self-visibility by player ID. There is no range cutoff.

**Alternatives:** Add facing to Mover or bake cones into LineOfSight; implement
awareness and automatic look-target choices now.

**Rationale:** Strafing and holding angles need movement and facing to vary separately.
LOS remains useful for pure geometry regardless of an observer's attention. Keeping
this primitive in map makes it reusable without introducing perception state. B7
prepares combat to use directional contact while later sound/comms can still convey
knowledge outside the cone. Demo gaze alternates on ticks, consumes no RNG and is
explicitly temporary. The 90° default is a demo setting, not a tuned CS parameter.

---

## 2026-09-07 — C1's round rules live in `engine.core`, not a new package

**Decision:** `Player`, `Bomb`, `BombState` and its variants, `RoundRules`, and
`RoundState` are all in `engine.core`, not a new `engine.round` (or similar) package.

**Alternatives:** A dedicated `engine.round` package; putting `Bomb`/`RoundState` in
`engine.combat` instead, since C1 sits right before C2/C3 (weapons, duels).

**Rationale:** The roadmap's own module tree (Teil 2) names exactly six `engine`
subpackages — `core`, `map`, `combat`, `perception`, `ai`, `tactics` — and none of them
is described as "rounds." Round/timer/win-condition bookkeeping is match-progression
state, the same category as `MatchState` (already in `core`), not weapon/duel logic
(`combat`'s actual stated scope: "Duellmodell, Waffen, Schaden"). Adding a seventh
package wasn't something the roadmap asked for, so `core` was the better fit of the two
that already exist. `Player` composes a `Mover` (`engine.map`) rather than duplicating
movement — exactly the shape anticipated in B4's own commit message.

---

## 2026-09-07 — Defuse wins a tie against the bomb's fuse expiring

**Decision:** If a defuse's remaining ticks and the bomb's remaining fuse ticks would
both reach zero on the same tick, `Bomb.advanceOneTick()` resolves it as `Defused`, not
`Exploded` — the defuse-completion check runs first.

**Alternatives:** Let the explosion win ties; make it configurable.

**Rationale:** A tie is an edge case that will almost never occur in practice (defuse
and fuse countdowns rarely align to the exact tick), so the choice mostly doesn't
matter — but it needs to be *some* fixed, documented rule for determinism (roadmap 1.1),
not incidental behavior. Defuse-wins matches the common intuition that the defuse
action, once its countdown completes, disarms the bomb at that instant.

Also decided alongside C1: `RoundRules`' default tick counts (round 115s, plant 3.2s,
defuse 10s with no kit, fuse 40s) are commonly cited CS values used as reasonable
placeholders, not calibrated — that calibration is explicitly Block D6/G3's job, once
reference data exists. Defuse kits aren't modeled (no distinct faster defuse time)
since they're an economy item and the economy doesn't exist until Block J.

---

## 2026-09-07 — C2 is a versioned firearm snapshot, not a damage model

**Decision:** `data/weapons.json` stores the user's 28-firearm community table with
explicit units, per-weapon headshot multipliers, purchase sides, schema version and
content revision. `WeaponDefinition`/`WeaponCatalog` are immutable; the loader rejects
invalid or ambiguous rows. `combat` changes are limited to C2 data types/loading,
authorized by the user's C2 request. No player equipment, shots or duel logic is added.

**Alternatives:** Hardcode an AK/M4/AWP subset, treat HS as always 4×, or implement
weapon damage and grenade curves along with the table.

**Rationale:** Content belongs in JSON and C3 needs explicit, reproducible inputs.
Percentages become fractions; range loss becomes retained damage per 500 units.
M4A1-S 3.475× and Deagle 3.9× remain separate data. Supplied integer RPM is preserved
as approximate nominal default-mode data, not misrepresented as exact cycle timing.
Burst scheduling, R8 charge delay, armor depletion and damage rounding belong to C3.
The source claims a July 20, 2026 check and the user reports a March 18 baseline;
neither is a verified game build. Limited primary-source spot-checks and unverified
grenade estimates are recorded in `data/weapon-sources.md`. Unknown effect curves
stay out of runnable data until H. This does not mark Block C's round DoD complete.

## 2026-09-07 — Share JSON decoding in a small `engine.data` support package

**Decision:** Move the existing map-private parser to `engine.data.JsonParser` and
expose its parse entry point for both loaders. No external dependency is added.
Unlike the six simulation-domain packages, this package only provides decoding.
Reject duplicate keys, non-JSON number spellings/non-finite values, unescaped control
characters and incomplete Unicode escapes rather than accepting ambiguous content.

**Alternatives:** Duplicate the parser inside combat, expose a map-specific parser
as combat's dependency, or introduce a third-party JSON library.

**Rationale:** C2 is the second data format; one shared decoder avoids divergence and
keeps weapon loading independent of map implementation details. Domain validation
remains in each loader. Tightening JSON parsing prevents silent overrides or numeric
coercions from hiding data errors; existing map fixtures remain valid.

---

## 2026-09-07 — `Attributes` is 4 fields, not 1.8's full "Start" table of 5

**Decision:** `engine.core.Attributes` has `aim`, `reaction`, `gameSense`,
`consistency` — not `discipline`, even though roadmap 1.8's own "Start (Block C–G)"
table lists all five together.

**Alternatives:** Add all 5 now, matching the table's grouping; leave `discipline` as
a documented placeholder field that no mechanic reads yet.

**Rationale:** 1.8 states a stricter rule than that table implies: "Ein Attribut
existiert nur, wenn genau eine Mechanik es liest." `discipline`'s mechanic is Block
F's role/discipline friction, which doesn't exist yet — adding the field now would
mean shipping exactly the "a number that does nothing" smell 1.8 itself warns players
notice immediately. The table's "Start (Block C–G)" phrasing reads better as "these
five attributes each start existing somewhere across C through G, as their mechanics
land" than "all five appear simultaneously at C3." `discipline` (Block F),
`communication` (Block E), and `composure` (Block G) each join when something reads
them.

This is a deliberate prerequisite for C3 (the duel model, roadmap 1.6/1.8: t_aim
reads Aim, t_react reads Reaction and GameSense, σ reads Consistency) — built as its
own small step so duel-model variants can be drafted and tested against real
`Player`/`Attributes` objects before any one variant is chosen or implemented, per
C3's own instruction to write multiple variants first.

---

## 2026-09-07 — C3: `expectation` is an external input, never computed by DuelModel

**Decision:** `Combatant.expectation()` is supplied entirely by whoever calls
`DuelModel.resolve()`. The model never inspects geometry, LOS, or visibility history to
guess how surprised a combatant is.

**Alternatives considered (three variants were drafted and compared before this one was
picked, per C3's own instruction not to jump straight to an implementation):** (A) a
caller-supplied boolean/scalar flag — what was chosen; (B) a geometric heuristic baked
into the duel model itself, e.g. "how many ticks has the defender already had LOS on the
attacker" derived from B7's SightCone/LineOfSight; (C) a hybrid — an optional override
falling back to (B)'s heuristic by default.

**Rationale:** C3's own roadmap line says expectation is a placeholder "für jetzt...
später E1/E2" — the real Belief State replaces it once E1/E2 exist. (A) makes that swap
touch only the caller, never `DuelModel`; (B) and (C) would need their geometric
heuristic ripped back out of the model's internals when Belief State lands. Confirmed in
conversation as the right call specifically because it's cheap to retrofit later — the
same reasoning already applied to `mapId` (1.10) and the RNG wrapper. Peeker's advantage
falls out for free from the same design: the caller gives the peeker an expectation near
1.0 (they chose the moment); no "who initiated" flag exists anywhere in the API.

---

## 2026-09-07 — C3 uses "curve-based" modulator shapes, not linear

**Decision:** `t_react`/`t_aim`/noise-σ use easing/saturating curves (power and
exponential functions), not straight linear interpolation, to translate attributes and
distance into time.

**Alternatives:** Linear scaling throughout (simplest, cheapest, easiest to hold in your
head); noise applied independently per sub-component instead of once on the total.

**Rationale:** Matches the response-curve approach F2 already plans for utility AI, so
it's not throwaway complexity. Traded off explicitly against linear's advantages
(fewer free parameters to mistune blind, easier to debug) — accepted the extra curve
parameters now, with the explicit understanding they're placeholders Block D6/G3 will
refit against real data, not tuned values. All curve constants are private to
`DuelModel`, not externalized into a config record the way `RoundRules` externalizes
bomb sites/timings — those are legitimate per-match setup, these are calibration
constants nobody can tune correctly before real reference data exists.

---

## 2026-09-07 — Sniper scope-in is ~5ms, not ~300ms

**Decision:** `DuelModel`'s `SCOPE_IN_MS` constant is 5, not the 300 an earlier draft
used.

**Rationale:** Factual correction, not a tuning choice — real CS scoping is close to
instant; you're briefly less accurate for a few milliseconds during the transition, not
meaningfully delayed. The original 300ms guess was wrong, and it was wrong in a way that
was easy to catch empirically: running the model (AWP vs. AK at 800 units, otherwise
equal) showed the AWP losing 98% of the time, the exact opposite of roadmap 1.6/1.9's
stated goal that "AWP-Dominanz auf Distanz fällt heraus." Traced to the 300ms tax not
being offset by anything — the AWP's one-shot-kill `t_damage` advantage was only worth
about 100ms in this model. Fixing the constant alone (without adding any sniper-specific
distance-curve mechanism) restored AWP dominance at range: re-running the same scenario
afterward showed 82-98% AWP win rates depending on distance and `awping` skill. No
special-cased "AWP bonus" was added — the dominance now falls out of the existing
mechanics once the input constant is honest, exactly as 1.6 intends.

---

## 2026-09-07 — Counter-strafing: `JUST_STOPPED` is not worse than `STANDING`

**Decision:** `DuelModel.movementPenalty()` gives `JUST_STOPPED` the same factor as
`STANDING` (1.0), not a worse one.

**Rationale:** An earlier draft penalized `JUST_STOPPED` at 1.15x, treating "just
stopped" as less stable than "been standing." That's wrong for CS specifically:
counter-strafing (tapping the opposite movement key to cancel momentum) is a real,
learnable technique that gives full accuracy the instant you actually stop, not a moment
later. This engine doesn't model counter-strafe execution quality (that would require
tracking real movement-input sequences, well beyond this model's scope) — it simply
assumes stopping means stopping, matching how the mechanic works when executed
correctly. `WALKING`/`RUNNING` remain penalized; moving inaccuracy while actually moving
is real and significant in CS.

---

## 2026-09-07 — `Aim` splits into `Aim` / `Rifling` / `Awping`

**Decision:** Roadmap 1.8's single `Aim` attribute becomes three: `Aim` (universal
crosshair-tracking skill, the only one pistols read), `Rifling` (rifle/SMG-specific
mastery), `Awping` (sniper-specific mastery). `DuelModel.effectiveAim()` combines them:
for pistols, effective aim = `Aim` alone; for rifle/SMG, effective aim = `Aim` ×
`categoryFactor(Rifling)`; for sniper, effective aim = `Aim` × `categoryFactor(Awping)`,
where `categoryFactor` ranges from 0.6 (zero mastery) to 1.0 (full mastery) — mastery
scales `Aim`'s effect, it never works alone or replaces it.

**Alternatives considered:** (A) keep a single `Aim` attribute, unchanged; (B) a full
4-way split matching C2's `WeaponCategory` exactly (separate Pistol/SMG/Rifle/Sniper aim
attributes, no shared general `Aim`).

**Rationale:** Real evidence, not just intuition: Block Q's real-player attribute-fitting
section explicitly lists "AWP-Kills/Runde" as a statline to fit against — that only
makes sense if the model has something distinct from general aim to fit it to. (A) was
rejected on that basis. (B) was rejected against roadmap 1.8's own rule ("ein Attribut
existiert nur, wenn genau eine Mechanik es liest") — with only the duel model exercising
these attributes so far, a 4-way split would likely leave 3 of the 4 under-exercised for
a long time (most early testing naturally centers on rifles), which is exactly the
"numbers that do nothing yet" smell 1.8 warns players notice immediately. The chosen
design keeps pistols simple (skill is skill, no spray pattern or scope to master) while
giving rifle- and sniper-specific mastery genuine, separately-testable weight — see
`DuelModelTest`'s `higherRiflingWinsMoreOftenOnRiflesEvenWithEqualAim` and
`higherAwpingWinsMoreOftenOnSnipersEvenWithEqualAim`, which directly prove each category
attribute matters independently of raw `Aim`.

This also incidentally fixed the AWP-dominance bug from the scope-in entry above in a
principled way: a specialized `Awping` value now genuinely differentiates AWP
performance, rather than every combatant sharing one undifferentiated aim number
regardless of weapon.

---

## 2026-09-07 — Captured, not built: scoped AWPers should move slower

**Decision:** Documented as a known requirement, not implemented: a player who is
already scoped in with a sniper rifle should move at roughly 75% of a rifle-holder's
speed (matching real CS's significant movement penalty while zoomed).

**Rationale:** This is a movement mechanic (would live in `engine.map.Mover`'s speed
handling, weapon-aware), not a duel-timing mechanic — `DuelModel` already treats
scope-in as near-instant (previous entry), so this is about positioning/rotation
tradeoffs, not `t_aim`. Not implemented now because the supporting infrastructure
doesn't exist yet: `Player` doesn't carry an equipped weapon, and `Mover` takes a flat
speed at construction with no per-weapon or per-state modulation. Building that wiring
now would be scope creep well beyond "implement the duel model" — captured here so it
isn't lost, for whenever Player↔weapon↔movement integration actually happens (likely
around C5 or later action-execution work).

---

## 2026-09-07 — C4 trades use real health tracking, not a post-fight penalty flag

**Decision:** `Combatant` gained a `health` field. `DuelModel.shotsNeeded` targets the
opponent's actual current health, not a fixed 100. `DuelResult` gained
`winnerHealthRemaining`, derived from the existing timing model (how many of the
loser's shots would have landed, by their own `t_react`/`t_aim`/fire-rate timeline,
before the winner's kill did) — no new RNG draw, no separate damage simulation.

**Alternatives considered:** (A) reuse `expectation` alone to represent post-fight
vulnerability — rejected earlier in this same conversation, before C4 was scoped, for
conflating two genuinely different concepts (anticipation of *this* contact vs. fatigue
from a *previous* one) that would collide once E1/E2 computes real expectation values.
(B) A new, separate `postFightPenalty` multiplier on `Combatant`, externally supplied
like `expectation` — kept the "external input" philosophy clean, cheaper to build than
real health tracking, but the user explicitly preferred real health as more realistic
("you can win a fight without taking damage but more often than not you're hurt").

**Rationale:** This was the user's explicit call, made after weighing that (B) is
cheaper but (C) is more realistic and directly answers a question (B) can't: how
wounded is the killer, specifically, not just "how penalized." It reuses 100% of C3's
existing timing formulas — no new mechanic, just asking an already-implied question
("how far did the loser get through their own attack before dying") that the model's
existing structure already answers. Mathematically guaranteed sound: since
`shotsNeeded` is a ceiling function, `(shotsNeeded - 1) * damagePerShot < opponent's
health` always holds, so `winnerHealthRemaining` can never reach zero or go negative —
no clamping needed, no possible mutual-kill edge case to special-case.

**Not built:** full `Player`-level health persisted across an entire life outside of a
trade chain (e.g. surviving a duel elsewhere, later dying to unrelated damage). `Trade`
threads health only within one `resolveChain` call. Wiring `Player` itself to carry
live health across a whole round is the same deferred integration noted in the
scoped-AWP-movement entry above — needs weapon/armor on `Player`, which doesn't exist
yet, and is scope beyond "implement the trade mechanic."

---

## 2026-09-07 — Trade explicitly overrides expectation for both sides, not left to the caller

**Decision:** `Trade.resolveChain` forces the trader's `expectation` to `1.0` and the
killer's to `0.1`, regardless of what the input `Combatant`s carried. Unlike
`DuelModel.resolve`, where every input is caller-supplied on principle, `Trade` bakes
in these two specific values as part of what "a trade" *means*.

**Rationale:** The user asked for a "slight buff" representing the trader having
"perfect information... on the guy who killed his teammate" via the death notification
— that's a concrete domain rule about what a trade is, not a generic tunable the caller
should have to remember to set correctly every time. Baking it into `Trade` means every
future caller (a test, later the real combat loop) gets it right automatically instead
of risking a forgotten or wrong `expectation` value at each call site.

**Known gap, captured for Block H:** the "perfect info" buff currently ignores smoke
entirely — a trader gets `expectation = 1.0` even if a smoke would actually be
obscuring the killer's position by the time H1 exists. Flagged in roadmap.md under
Block H so it isn't forgotten when smokes land as dynamic occluders.

---

## 2026-09-07 — Trade eligibility is a snapshot at the kill, not a search

**Decision:** `Trade.isEligible` checks range + LOS once, at the position each side
occupies at the instant of the kill. It does not search forward in time for a teammate
who could reposition into range within some window.

**Alternatives:** A multi-tick eligibility window, letting a teammate who reacts
quickly reposition into LOS/range shortly after the kill.

**Rationale:** Repositioning *toward* a trade opportunity is a decision a player or AI
makes, not a raw mechanic — that's explicitly F1's `Trade(mate)` action (Block F),
which doesn't exist yet. Building a time-window search into C4 would mean guessing at
decision-making logic that's scoped to a much later block. The roadmap's own wording
("Teamkollegen in Reichweite mit LOS") reads as a snapshot condition, not a search, and
keeping it that way keeps `Trade` a pure mechanic C5/F1 can build real decisions on top
of later, rather than something that already half-contains a decision of its own.

---

## 2026-09-07 — Multikills are chaining, not a separate mechanic

**Decision:** `Trade.resolveChain` takes an ordered list of eligible traders and
resolves them one at a time against the killer's health as it stands after each
survived engagement, stopping the moment the killer dies. There is no distinct
"multikill" code path.

**Rationale:** The user asked for "a chance for multikills." Given health already
threads through consecutive engagements (previous entry), a killer surviving one
trader and immediately facing a second, third, etc. — with cumulatively less health
each time — already *is* a multikill chance, without inventing anything new. Confirmed
with a statistical test (`chainingAgainstTwoTradersKillsTheKillerMoreOftenThanASingle
TraderWould`) that a two-trader chain kills the same killer measurably more often than
a single trader would alone.

---

## 2026-09-07 — Player carries live health; applyDamage joins reportDeath

**Decision:** `engine.core.Player` gained a `health` field (starts at `FULL_HEALTH`
every round) and a package-private `takeDamage(amount)`. `RoundState` gained
`applyDamage(playerId, amount)` alongside the existing `reportDeath`, both now sharing
one `handleDeathFallout` method for the bomb-carry/plant/defuse consequences.

**Rationale:** User-identified gap: `Trade.resolveChain` already threaded a killer's
health correctly *within* one chain call, but `Player` itself had no health at all, so
the same killer walking into a completely separate later fight would incorrectly start
that fight at full health. This is a deliberately partial fix, not full C5 integration:
`Player` now has the correct place to record a duel's outcome, so whenever something
(C5, next) resolves fights in sequence, health carries forward naturally — but nothing
yet automatically calls `applyDamage` from a live round loop, since that loop doesn't
exist yet. `reportDeath` (instant, health-independent) is kept alongside `applyDamage`
(health-based) since both remain useful — direct test setup still wants an unconditional
kill sometimes.

---

## 2026-09-07 — Killer's post-fight expectation scales with gameSense, not flat

**Decision:** `Trade`'s killer-side expectation is no longer a flat `0.1` for everyone.
It's `0.1 + 0.65 × gameSenseFraction` — floor 0.1 at zero game sense, up to 0.75 at
100 (deliberately short of the trader's flat 1.0: even a great player can't be as
certain as someone actively choosing this exact moment to engage).

**Rationale:** User-identified inconsistency: `gameSense` already governs anticipation
and crosshair placement everywhere else in `DuelModel` (`t_react`, `t_aim`'s pre-aim
factor) — it would be incoherent for the *same* underlying skill (situational
awareness, positioning discipline) to matter for "do I expect this contact" but not for
"do I expect a second one right after winning the first." A player with strong game
sense re-checking angles and resetting to cover after a kill is the same skill applied
to a slightly different question, not a separate mechanic.

---

## 2026-09-07 — Misses exist, but as stretched time between hits, not reduced damage

**Decision:** `DuelModel` now models missed shots via `effectiveIntervalMs` — the
weapon's raw fire interval divided by hit chance — not by folding a miss factor into
`effectiveDamagePerShot`. `shotsNeeded` (and therefore whether a weapon one-shots at
all) is completely independent of miss chance.

**What was tried and reverted first:** the initial implementation blended miss chance
directly into `effectiveDamagePerShot`, the same "expected value" pattern already used
for headshot chance. It compiled, passed all tests written against it, and was
committed-ready — then a routine sanity re-run of the earlier AWP-vs-AK demo (kept from
the C3 scope-in investigation) showed the AWP's win rate had collapsed from ~85-98% to
**0%**. Traced to: the miss-chance-adjusted expected damage per AWP body shot dropped
to ~80, just under the 100-health one-shot threshold, pushing `shotsNeeded` from 1 to 2
— and at the AWP's ~41 RPM, a second shot costs ~1.46 seconds, completely erasing its
speed advantage. A weapon's one-shot-kill identity is a discrete threshold; averaging a
miss probability directly into the damage magnitude is fine for continuous quantities
but corrupts threshold-crossing behavior in a way that's wildly disproportionate for
slow-firing weapons specifically.

**Rationale for the fix:** a missed shot doesn't deal partial damage in reality — it
means the *next successful hit* takes longer to arrive, because you have to fire again.
Modeling that as `interval / hitChance` (expected number of attempts per landed hit,
applied to timing) keeps `effectiveDamagePerShot`/`shotsNeeded` exactly as they were
before misses existed, so one-shot thresholds are untouched, while sustained multi-shot
engagements do get measurably slower under heavier miss chance (distance, movement,
low aim) — the realism this was meant to add in the first place, without the
side effect. Re-confirmed the AWP demo afterward: back to ~99.8%.

This is kept in the log specifically because it was caught *after* tests passed and
*before* being reported as done — a reminder that passing unit tests validate the
formulas you wrote, not necessarily that the emergent behavior those formulas produce
together is still sane. The ad-hoc demo scripts, not the unit tests, caught this.

---

## 2026-09-07 — Magazine size and reloading remain unmodeled (deferred, not forgotten)

**Decision:** No magazine capacity or reload-time mechanic was added. `shotsNeeded`
still implicitly assumes unlimited ammunition for the duration of one duel/trade
engagement.

**Rationale:** User asked directly whether this was modeled; it isn't, and there's no
data for it yet — C2's `WeaponDefinition` schema has no magazine-capacity field across
any of the 28 weapons in `data/weapons.json`. Fixing it properly means extending C2's
already-committed, sourced data file (each weapon's real magazine size, with the same
sourcing/confidence discipline `data/weapon-sources.md` already applies) plus a reload-
time mechanic, which is a meaningfully bigger and differently-scoped change than
anything else in this session — deliberately not bundled into C3/C4's cleanup. Flagged
in roadmap.md for whenever weapon data gets revisited.

---

## 2026-09-07 — Dead players stay in the roster, filtered at every read site

**Decision:** `RoundState` never removes a dead `Player` from its internal list. All
decision-relevant reads (contact checks, trade eligibility, elimination win condition)
go through the new `RoundState.livingPlayers(Side)`, which filters `alive()` fresh on
every call, rather than maintaining a separate mutated "alive roster" list.

**Alternatives:** removing dead players from the list on death.

**Rationale:** roadmap 1.1's determinism rules forbid decision-relevant mid-iteration
list mutation — removing an entry from a list `RoundSimulator`'s own tick loop is
actively iterating over is exactly the kind of thing that's easy to get subtly wrong
(index shifting, concurrent-modification-shaped bugs) for zero benefit; the roster is
small (10) so re-filtering every tick is free. `players()` on `RoundState` is kept
separate and returns the *full* roster including corpses, for anything that legitimately
needs dead players too (a future round-log summary, "who died this round" reporting).

---

## 2026-09-07 — `PlaceholderAi`: deterministic command cycling, facing derived from movement

**Decision:** `PlaceholderAi` (roadmap C5) assigns every player one of `GO_A`/`GO_B`/
`HOLD` at construction time by cycling `PlaceholderCommand.values()` over the roster in
list order — no RNG draw. A player's `SightCone` facing isn't a real look-direction
decision; it's derived every tick from the delta between their current and previous
position (`atan2(dy, dx)`), defaulting to due-east (0°) while stationary.

**Alternatives considered:**
- Randomized command assignment — rejected outright: roadmap 1.1 requires the RNG to be
  consumed in a fixed, predictable order, and "which of 10 players goes where" pulling
  from the shared RNG stream would shift every subsequent duel/trade roll downstream of
  it for no gameplay benefit this block needs.
- A real look-direction/aim-target model for facing — this is F1's job (actual
  decision-making, target selection, turning). B7's own note already flagged that its
  `SightCone` needs *a* facing source without specifying one; movement-delta is the
  cheapest placeholder that isn't nonsense (players do generally look where they're
  walking) and is trivially replaced later — `PlaceholderAi.facingDegrees` is the only
  thing `RoundSimulator` reads, so swapping the implementation touches nothing else.

**Rationale:** C5's own scope is "just enough that rounds run to completion", not
tactical realism. Cycling deterministically means a fixed seed still fully determines
who does what, and the demo/tests can assert exact command assignment by index instead
of by RNG outcome.

---

## 2026-09-07 — `RoundSimulator` contact expectation is a flat placeholder, not derived

**Superseded (2026-09-08):** the flat placeholder described below is gone — see the
later "E1/E2: BeliefState and perception replace the flat expectation placeholder"
entry. The seam this entry identifies (only `RoundSimulator.toCombatant` needs to
change, not `DuelModel` or `Trade`) is exactly what E1/E2 used.

**Decision:** Every contact `RoundSimulator` resolves into a `DuelModel` fight uses a
fixed `Combatant.expectation` of 0.5 for both sides (`PLACEHOLDER_EXPECTATION`), same as
`Trade`'s own combatant-construction philosophy from C4: never inferred from geometry or
history inside the class that resolves the fight.

**Rationale:** matches the C3 decision that `expectation` is always caller-supplied
(`DuelModel` itself never estimates it) — extending that same discipline to
`RoundSimulator` means E1/E2's real Belief State, once it exists, only has to change
`RoundSimulator`'s `toCombatant` conversion, not `DuelModel` or `Trade`. A flat 0.5
(neither side favored) was picked over asymmetric guesses like "whoever's moving is
surprised" specifically to avoid quietly encoding a fake Belief State inside what's
supposed to be a placeholder.

---

## 2026-09-07 — `RoundSimulator` takes a pre-built `PlaceholderAi`, doesn't construct one

**Decision:** `RoundSimulator`'s constructor accepts an already-built `PlaceholderAi`
rather than the site-target `GridPosition`s needed to build one internally.

**What was tried first:** the initial design took `(GridPosition siteATarget,
GridPosition siteBTarget)` directly and constructed its own `PlaceholderAi` inside the
constructor. Reworked before any test was written against it, once it became clear this
made `RoundSimulator` tests unable to control or inspect AI assignment independently of
round simulation.

**Rationale:** dependency injection here isn't philosophical — it's the difference
between `RoundSimulatorTest` being able to build a `PlaceholderAi` once, assert things
about it in isolation (`PlaceholderAiTest` does exactly that), and reuse the identical
instance when constructing `RoundSimulator`, versus every `RoundSimulator` test being
unable to see or influence command assignment at all.

---

## 2026-09-07 — Trade chain reuses one fixed killer distance across the whole chain

**Decision:** `RoundSimulator.attemptTrade` builds a single killer `Combatant` (fixed
distance: to the *nearest* eligible trader) and passes it once to `Trade.resolveChain`,
which reuses it for every engagement in the chain rather than recomputing killer
distance per trader.

**Rationale:** this is a known simplification, not an oversight — `Trade.resolveChain`'s
existing signature (established in C4) takes one killer `Combatant`, not a list or a
supplier; changing that to support per-engagement distance means changing `Trade`'s own
API, which is outside C5's scope (C5 is "wire C1-C4 into a running round", not "revise
C4"). In practice the error this introduces is small — a multi-kill chain plays out over
a few duels within `Trade`'s own eligibility range (1200 units), so the *distance to the
next-nearest trader after one dies* rarely differs enough from the *first* nearest
trader's distance to change an engagement's outcome. Flagged in roadmap.md's C5 note
for whenever `Trade`'s signature gets revisited.

---

## 2026-09-08 — D1–D4 samples are independent rounds until Block J

**Decision:** One batch sample runs the existing C5 `RoundSimulator` once. Team JSON
contains five ordered names and the six implemented attributes. Team A's side is an
explicit input, fixed within a batch; fresh IDs 1–5 belong to A, 6–10 to B. Map spawn
cells are discovered in row-major order and spread across each spawn zone; no arena
coordinates are hardcoded in the new runner. All players use the chosen shared weapon,
matching C5. The old single-round text demo remains available as `--demo`.

**Rationale:** Full matches require J's economy/halves/overtime and would make D1 a
premature second match engine. Reports say rounds explicitly. Side and command-order
bias remain visible and reproducible; the runner does not try to rebalance the AI.

## 2026-09-08 — Deterministic parallel sampling and explicit statistic denominators

**Decision:** Use `parallelStream` only over round indices, seed+i with overflow
validation. Workers own mutable state and RNG; immutable content is shared. Collect
in encounter order and reduce statistics sequentially. Export actual seeds, event
hashes, content fingerprints and catalog revision. Sweeps vary one of the six skills
for all A players and reuse seeds across points without changing B.

**Rationale:** Scheduling must not alter output row order, floating-point sum order,
or RNG consumption. Ten-round serial/parallel equality tests cover reports and CSVs.
Content hashes identify inputs but do not replace retaining the JSON and code revision.

Winrate intervals use Wilson 95%, suitable for small-sample displays; reference and
all metric definitions are in `batch/README.md`. Damage assists require 20 health
damage before a teammate's kill; causal traded deaths use a five-second window.
Opening success excludes rounds/players without an opening attempt; undefined values
export blank. KAST uses logical OR, and team ADR/KAST use five player-rounds per round.
The `wasTrade` flag alone cannot define KAST because C5 also sets it on failed-trade
multikills. Completed plant events prevent interrupted attempts from inflating plant rate.

## 2026-09-08 — Add telemetry without silently repairing C5's wound bookkeeping

**Decision:** Add typed Damage/BombPlanted events in `engine.core.RoundSimulator`.
Record actual capped health loss and completed plant transitions; do not change
DuelModel, Trade, AI decisions, state-update order or RNG draws. Wounds on a successful
trader and on a killer who later dies within the chain remain the pre-existing C5 gaps.
They are called out in the roadmap, workbench and metric documentation.

**Rationale:** D3 needs trustworthy reporting of what the current engine applies.
Repairing the missing wounds would change round outcomes, so it was raised separately
for user input and was not assumed authorized as a reporting change. Until corrected,
ADR and assists describe the current implementation, not all wounds predicted by
individual duel results. New event types intentionally change event hashes; they do
not change the outcome or health state themselves.

## 2026-09-08 — Batch workbench reuses batch APIs from viewer

**Decision:** `viewer` now also depends on `batch`; `batch` still depends only on
`engine`, and `engine` retains zero external/project dependencies. The optional
`:viewer:batchRun` window calls the same runner, reductions and CSV exporter as the CLI.
It runs work on a background thread, supports cancellation between rounds and starts
idle. User-adjustable batch count defaults to ten; development checks use batches of
at most ten. Large performance validation was not run.

**Rationale:** Reusing the non-UI batch API prevents a second, subtly different stats
implementation. This introduces no cycle and no JavaFX dependency into engine/batch.
The original spatial viewer remains independently launchable. No automatic exports
or large batch jobs happen when a window opens.


## 2026-09-08 — Fractional attributes and explicitly authorized trade-wound correction

**Decision:** All six Attributes components are finite doubles in [0,100]. Roster
JSON, CLI and workbench accept fractional values, including 0.01 and 99.9. Sweep
points use decimal arithmetic, include the final endpoint even when the last step
is shorter, and cap point count at 10,001. Existing integer inputs remain valid.

**Why:** A fractional UI over an integer engine would silently lose the precision
needed for later fitting. Decimal stepping prevents repeated binary additions from
losing endpoints. No skill-response formula or random draw is changed.

**Trade correction:** Supersedes the earlier D1 telemetry limitation: the user now
explicitly requested fixing it. RoundSimulator persists winner wounds after each
trade engagement. A later killer death no longer discards earlier attackers' damage,
and a successful trader no longer receives implicit healing. Standalone-model versus
round-state regression tests cover both cases, including chronological damage credit.
The intentional fixed killer-distance simplification remains separate.

**Diagnosis:** Side comparisons currently conflate side with placeholder commands.
A controlled diagnostic using T-first/CT-second AI assignments removes the A/B label
asymmetry (identical 10,000-seed T win totals after relabeling). Production AI remains
unchanged during this investigation; a pre-D5 correction is recorded in the roadmap.
Measurements and limitations are in BALANCE.md. Scenario fingerprints advance to D1-v2
because persisted health behavior and attribute representation changed.


## 2026-09-08 — D5 seed-paired comparisons and label-independent batch tactics

**Decision:** Add an explicit two-scenario comparison API and `--compare-a` CLI mode.
Both arms use seed+i, fresh engines and the same count. Report the mean paired A-win
indicator difference plus gained/lost/unchanged counts; export aligned observations
and both fingerprints/hashes. Reject mismatched report seeds/indices. Existing sweeps
already implement CRN at seed level and retain their behavior.

**Why:** Manually running two batches can accidentally change the seed range; an API
contract prevents that. Paired outcome counts expose how a net change arises rather
than merely subtracting rounded headline percentages. Individual Wilson intervals
are not repurposed as a paired-difference interval. Branch-dependent RNG consumption
means CRN is not guaranteed to reduce variance, and this feature must not introduce
extra engine RNGs or silently redesign the deterministic random stream.

**Prerequisite correction:** The batch runner supplies PlaceholderAi with T slots
first, then CT slots, leaving player IDs and round roster order unchanged. This
promotes the tested diagnostic policy to production. It keeps the prior A=T tactics
as the baseline and removes the accidental HOLD bomb carrier caused by A/B labeling.
A regression uses unequal rosters swapped between labels while preserving physical
sides and checks individual round outcomes and damage. No engine/combat formula or
AI implementation is modified. The fixed policy enters scenario fingerprints as D5-v1.
The earlier notes about leaving production assignment unchanged are superseded here.

## 2026-09-08 — D6 produces a comparability contract and a pipeline, not tunable numbers

**Decision:** D6's deliverable is `data/reference/README.md` — a contract assigning every
reference statistic a tier and a **gate**, the earliest roadmap block from which comparing
it to the simulation is meaningful — plus `targets.v*.json` under
`data/reference/targets.schema.json`, plus a one-pass extractor in `tools/refstats/`.
A target outside its gate is reported by `batch --reference` as `N/A (gated)` and may
never be cited to justify an engine coefficient change.

**Alternatives:**

- *Collect pro aggregates now and start closing the gaps* — the literal reading of D6's
  one-line description. Rejected: it is the fastest route to fitting missing mechanics
  into `DuelModel`'s constants. Those constants are already on record as placeholders for
  D6/G3 (2026-09-07, "C3 uses curve-based modulator shapes", and `DuelModel`'s own class
  Javadoc), while the simulation has no economy, no utility, no belief state, no bomb
  pickup, a synthetic map, and a `RoundSimulator` that hardcodes `MovementState.STANDING`
  and `armored = false`. A constant fitted today to make an aggregate match would absorb
  all of that, would look like successful calibration, and would have to be torn out at
  H5 and again at J. It would also make G2 unanswerable, because the absence of a
  mechanic would already have been compensated numerically.
- *Postpone D6 until after F/H/J, when comparisons are valid* — rejected: Block D sits
  before the intelligent AI on purpose, and the pipeline plus the documented gap list is
  what F7 and G2/G3 need to exist in advance. Postponing also means pulling demos later,
  on a different patch and meta, with no baseline to compare against.
- *Marginal instead of conditional distributions* — rejected: a marginal duel statistic is
  dominated by the map's distance distribution, so comparing `arena_01` (33 x 19 cells at
  `cellSize` 32, diagonal about 1218 units) against a real map would compare the maps, not
  the duel model. Every duel-level row is stored per conditioning bucket with a per-bucket
  `n`, and `targets.schema.json` enforces the shape.

**Rationale:** Block D's own DoD asks that you know your actual distributions, your target
distributions, and the distance between them. It does not ask that the distance be small.
Making the gate explicit is what keeps that honest once G3 starts changing numbers.

## 2026-09-08 — D6 splits into function-level (A) and aggregate-level (B) calibration

**Decision:** Reference targets carry a `level`. **Level A** compares `DuelModel`'s
closed-form functions against demo-measured conditional rates with no simulation run
involved; **Level B** compares `batch`'s aggregated reports and is gated by tier. Within
Level A, a target that is identifiable from within-player variation alone records an empty
`anchorAssumption`; a target that needs an assumption about where a tier-1 pro sits on the
0-100 attribute scale must state that assumption in the row and is re-checked at Block Q.

**Rationale:** `DuelModel.resolve` reads only attributes, weapon, distance, movement
state, expectation, armour and health, and several sub-functions map one-to-one onto what
a demo parser measures per shot: `missChance` onto landed hits over shots fired,
`headshotChance` onto headshot share of landed hits, `effectiveDamagePerShot` onto
`dmg_health` per hit, `effectiveIntervalMs` onto the gap between successive landed hits.
None of the missing mechanics in the gap table can contaminate that comparison, because no
round is simulated. `missChance` is multiplicative, so in logs a player's skill term is a
constant: a within-player regression of hit rate on distance and movement state identifies
`DISTANCE_MAX_FACTOR`, `DISTANCE_SATURATION_UNITS` and the movement ladder without any
attribute-scale assumption. The level constants cannot be identified that way, which is
why the assumption is made explicit rather than absorbed.

**Two findings this immediately produces, both G2 input:** `headshotChance` has no weapon
term, so the model predicts one headshot share for Deagle, AK and AWP at equal effective
aim, and a systematic per-weapon residual is expected. And there are two movement ladders
for one phenomenon — `movementPenalty` (1.4/2.0) feeding `tAim`, and the switch inside
`missChance` (1.3/1.8) — whose combined effect is all a demo constrains, so one must be
fixed by fiat before fitting the other.

**Known limits recorded with the decision:** the distance fit is only supported out to
about 1200 units until J6 supplies a real map; and the assumption that engine game units
equal Hammer units (supported by `cellSize` 32 and the per-500-unit `rangeModifier`
convention) is spot-checked against a known damage-falloff value before the fit is
trusted, not assumed.

## 2026-09-08 — One metric implementation, two inputs, guarded by a golden test

**Decision:** Demo events and simulation events are both lowered into one neutral event
schema (`rounds`/`shots`/`kills`/`damages`/`players`, times in seconds from round start),
and a single implementation in `tools/refstats/metrics.py` computes the metrics for both.
`batch`'s Java aggregation (D3) is unchanged and is pinned to that implementation by a
golden test: `metrics.py` over an event export from a fixed batch seed must equal `batch`'s
own report within tolerance. Columns the simulation cannot fill (`amount_armor`,
`hitgroup`, `eq_value_*`, all of `shots`) are written empty and treated as "not
applicable", never as zero.

**Alternatives:**

- *Hand-copy the definitions from `batch/README.md` into a Python extractor* — rejected.
  The project's assist threshold (20 damage) already differs from HLTV Rating 3.0's (40,
  since 2025-08-20), its traded-death window (50 ticks, derived from chronological kills
  rather than `Kill.wasTrade`) has no published HLTV counterpart, and its opening duel is
  the first `Kill` in event order per round. Definitions this specific drift silently when
  they live in two places, and the drift surfaces only as a wrong calibration months later.
- *Port CS2 demo parsing into `batch` so everything is Java* — rejected. The maintained
  CS2 demo parsers are Rust/Python/Go (`demoparser2` 0.42.0, August 2026; `awpy` 2.0.2,
  March 2025), and `engine` must keep zero dependencies (`CLAUDE.md`, roadmap Teil 2), so
  a parser would live in `tools/` regardless and a port buys only the port.
- *Compare only at the level of `batch`'s printed report* — rejected: that fixes the
  definitions in Java where the demo side cannot reuse them.

**Rationale:** the empty-means-not-applicable rule is what makes the tier gates mechanical
rather than remembered — a metric whose inputs are absent on the simulation side returns
`N/A` by construction instead of a plausible-looking zero.

## 2026-09-08 — HLTV Rating is permanently excluded as a calibration target

**Decision:** HLTV Rating (2.0 or 3.0) never appears in `targets.v*.json` as a target.
Reference numbers are computed by our own extractor from raw demo events using our own
definitions; aggregator sites are used only as a coarse sanity check, and then the exact
on-site filter and the retrieval date are recorded in the row's provenance.

**Alternatives:** use Rating as a single summary target, the way the naive version of
Block Q would ("Rating 1.15 -> Aim 82") — already rejected in the roadmap's Q section as
underdetermined.

**Rationale:** beyond being underdetermined, the formula has never been published, and it
moves: Rating 3.0 (2025-08-20) replaced Impact with round-swing plus multi-kill ratings,
added an economy adjustment, and moved the assist threshold from 25 to 40 damage. A target
whose definition changes without notice cannot anchor a calibration. Demos are the better
source anyway for a spatial, temporal simulation — HLTV gives outcomes, demos give the
per-shot mechanisms Level A needs.

## 2026-09-08 — The D6 event export writes raw facts only, and runs serially

**Decision:** `batch --events-out DIR` (`EventExport`) writes the neutral event schema —
`rounds.csv`, `kills.csv`, `damages.csv`, `players.csv`, a header-only `shots.csv`, and a
`source.json` provenance sidecar — containing **no derived quantity**. No opening flag, no
traded-death flag, no survival flag, no per-player totals. The mode runs serially through
a new `BatchRunner.runWithEvents` and streams one round at a time. `--events-out` is
rejected together with `--sweep` or `--compare-a`. CSV cell formatting moved into a
package-private `Csv` helper that `CsvReports` now also uses.

**Alternatives:**

- *Export the derived columns too, since `Statistics` already computes them* — rejected,
  and this is the whole point. The golden test's job is to require that the shared Python
  metric implementation reproduces this module's independent Java reduction of the same
  rounds. If the export carried `is_opening` and `is_traded`, the test would compare a
  number against itself and would keep passing through a definition change.
- *Retain event streams on `RoundSample` and export after the batch* — rejected: at
  100,000 rounds, roughly a thousand events per round, that does not fit in memory, which
  is exactly why `RoundSample` discards them today.
- *Collect streams from the parallel workers and write them in index order* — rejected for
  the same reason; ordering would require buffering every stream. Serial costs nothing
  here (10,000 rounds run in single-digit seconds) and a test asserts the exported run's
  report equals both the parallel and the serial run's.
- *Add positions and distance to `Kill`/`Damage` so the spatial columns could be filled* —
  deliberately not done. It is an `engine.core` event-shape change that would alter every
  event hash, and the spatial rows are T4, gated to J6 anyway. Left as a separate decision
  for whoever needs them.

**Rationale:** `Event.toString` feeds `EventStream.contentHash`, so the export had to be
purely additive to avoid disturbing existing hashes; it reads the stream and writes files,
and touches no engine code. Empty cells mean "not applicable", never zero, which is what
makes the tier gates mechanical: a metric whose inputs are absent returns `N/A` by
construction. `is_utility` and `has_armor` are written as `false` instead, because those
are true statements about the current scenario rather than missing data. `shots.csv` is
written with its header and no rows for the same reason — a missing file would be
indistinguishable from a failed export.

## 2026-09-08 — `missChance`'s movement ladder is fitted; `movementPenalty` is fixed

**Decision:** When Level A fits movement effects against demo data, the ladder inside
`DuelModel.missChance` (`STANDING`/`JUST_STOPPED` 1.0, `WALKING` 1.3, `RUNNING` 1.8) is the
one that moves. `movementPenalty`, which feeds `tAim` (1.0/1.0/1.4/2.0), stays as it is
until some mechanism constrains it separately.

**Alternatives:** fit `movementPenalty` instead and pin `missChance`; or merge the two
into a single ladder read by both.

**Rationale:** the model has two ladders for one physical phenomenon, and a demo only
constrains their combined effect on duel outcomes, so the fit is under-determined unless
one is pinned. `missChance` is the one to fit because its counterpart is directly
observable: landed hits over shots fired, per movement state, straight out of
`weapon_fire` and `player_hurt`. `tAim` has no observable counterpart at all — only the
sum `tReact + tAim + tDamage` shows up in timings. Merging them was rejected as a change
to combat behaviour made for tidiness before any data exists to justify it; `CLAUDE.md`
requires explicit go-ahead for `combat/` changes, and this decision deliberately does not
touch the model.

## 2026-09-08 — A tier-1 professional is anchored at aim = rifling = awping = 80

**Decision:** Level A's level parameters are anchored on the assumption that a tier-1
professional corresponds to `aim = rifling = awping = 80`. Every target row whose fit
depends on this states it in `anchorAssumption`, and Block Q re-checks it.

**Alternatives:** anchor at 90 or 95 (closer to "the best player in the sample is the top
of the scale"); or derive the anchor from data instead of assuming it.

**Rationale (the user's, recorded because it is a design constraint, not a measurement):**
80 leaves headroom above for the genuine outliers of a generation, and leaves the range
below usable for tier-2 to tier-4 players once the manager layer expands. An anchor at 90+
would compress the whole professional scene into the top tenth of the scale and leave the
outliers nowhere to go. Deriving the anchor from data is Block Q's inverse problem and
cannot be done before the model is otherwise calibrated — which is why this is an
assumption with an expiry date rather than a result.

**Precision matters here:** "aim 80" alone is ambiguous, because `effectiveAim` also reads
the category mastery attribute. At `aim = rifling = 80` the rifle/SMG effective aim is
0.80 × (0.6 + 0.4 × 0.80) = **0.736**; a pistol reads `aim` alone, so **0.800**.

**What this pins down, as falsifiable predictions for the fit** (computed from the current
constants, not measured against anything yet):

| Quantity at the anchor | Model's current prediction |
|---|---:|
| Headshot share, rifle | 27.1 % |
| Headshot share, pistol | 30.0 % |
| Hit rate, rifle, standing, 0 units | 88.2 % |
| Hit rate, rifle, standing, 500 units | 84.6 % |
| Hit rate, rifle, standing, 1218 units (arena diagonal) | 82.3 % |
| Hit rate, rifle, running, 0 units | 78.7 % |

Two of these are worth stating in advance as things the fit is expected to move. The hit
rate barely falls with distance — the whole 0-to-1218-unit range spans about six
percentage points — and a landed-hit rate near 88 % for a professional is high enough that
it should be checked against demo data early rather than late. And the model predicts a
*higher* headshot share for a pistol than for a rifle at identical attribute values, which
is not a modelled intent but a side effect of category mastery scaling `aim` downward
while pistols read it raw. Neither is asserted here to be wrong; both are consequences the
data can now confront.


## 2026-09-08 — D6 merge-review corrections

Add an original event ordinal to kills/damages: ticks are insufficient to reconstruct
same-tick ordering across separate CSVs, which the planned golden comparison needs.
Export completed defuse time from the existing round-end fact. Reject invalid export
parameters before truncating files and separate report/export directories; close all
already-open writers if setup fails. No engine behavior or RNG consumption changes.

The earlier fit argument is qualified: log **miss** probability is additive only below
the cap; log hit rate is not. One attribute anchor does not identify several free
base/scale/exponent coefficients simultaneously. Real demo confounders and shot-to-target
assignment remain extraction requirements. The schema now actually rejects scalar
Level A targets as the contract promises. The example's anchor uses the already-decided
80/80/80 assumption. Real targets and Python validation remain outstanding D6 work.


## 2026-09-08 — Independent Python reduction and honest demo telemetry

Implement shared Python metrics with standard-library-only tests. The golden check
launches the live Java exporter and compares every numeric report column, rather than
pinning a copied CSV fixture that would miss engine changes. CI runs the same test on
all three platforms. Raw damage uses round-trip precision so CSV rounding cannot turn
sub-threshold damage into a 20-damage assist.

The demo adapter uses pinned demoparser2 0.42.0 and explicit provenance. The parser's
per-type output cannot reconstruct original cross-type network order, so demo order is
explicitly normalized by tick, damage before death, then within-type order. Sim order
remains exact. Fire rows without a defensible intended target have unknown hit/distance
labels; inventing nearest-opponent targets would create a false fit signal. Missing
full-buy labels, trajectory metrics and causal utility attribution are coverage gaps,
not zero observations. Raw selected events are retained to permit further derivation.

A public parser fixture validates integration but is prohibited from reference target
creation. The partial target writer rejects duplicate content and mixed event/map/build
cohorts and records missing planned targets. Descriptive hit mixtures remain parked at
Q until confounders and fitting design are addressed. No calibration coefficients changed.

---

## 2026-09-08 — J6 pulled forward; a new `tools` module for the map editor

**Superseded (2026-09-08, same day):** the "actual Mirage grid data" framing below is
outdated — see the later "Custom maps replace official CS maps" entry. Everything
about the editor itself (the `tools` module, `MapEditorApp`, its design) still
stands unchanged.

**Decision:** J6 was pulled forward out of sequence (Blocks D–I are still unstarted)
and split along its own "Wer" column: the editor tool was built now; the actual
Mirage grid data was not. A new Gradle module, `tools`, was added — depending only on
`engine`, matching exactly the tree roadmap.md's Teil 2 already laid out
(`engine`/`batch`/`viewer`/`tools`), rather than folding the editor into `viewer`.

**Alternatives considered:** adding the map editor as another screen inside
`viewer` (which already hosts `ViewerApp` and `BatchApp`/`BatchLauncher`).

**Rationale:** the user asked directly whether J6 could be done now; roadmap.md
itself explicitly permits this ("J6 ist übrigens der eine Block, den du jederzeit
vorziehen darfst … sobald das Map-Format aus B1 stabil ist" — true since Block B).
Splitting the task along J6's own "D (Editor), S (Map)" column rather than doing all
of J6 follows Teil 4's "Selbst — ohne Ausnahme" boundary: deriving an accurate
Mirage grid from a radar image is a "richtig ist durch Spielgefühl definiert" task
(correct sightlines, correct callout boundaries), the same category as the duel
model — not something to delegate. A separate module over a `viewer` tab: Teil 2's
own tree already reserves `tools/` for exactly this ("Map-Editor, Analyse-Skripte"),
and the editor's own lifecycle (open arbitrary map files, no simulation running) has
nothing in common with `viewer`'s playback-fixture design.

---

## 2026-09-08 — `MapDocument` is its own model, not a `GridMap` wrapper

**Decision:** The editor's mutable document (`MapDocument`) is a standalone class
mirroring the B1 JSON schema directly (parallel `char[][]` grids plus an ordered
legend/zoneLegend), not a wrapper or subtype of `engine.map.GridMap`.

**Alternatives:** load into a real `GridMap` via `GridMapLoader` and mutate a
parallel "dirty cell" overlay, reusing `engine.map.Cell` for storage.

**Rationale:** `GridMap` is immutable by design (package-private constructor, built
only by `GridMapLoader`) and, critically, its `Cell` record only stores resolved
`walkable`/`blocksSight`/`zoneId`/`cover` booleans — the original legend *character*
each cell was painted with is thrown away during loading. An editor needs that
character back: re-saving a file after a one-cell edit must not silently reassign
every legend character and produce a diff touching the entire file. Keeping the
editor's model schema-shaped instead (and converting only at the `MapDocumentIo`
boundary) also means loading round-trips byte-stable — confirmed by
`MapDocumentIoTest.realArena01FileRoundTripsThroughTheEditorUnchanged`, which loads
the actual committed `arena_01.json` and checks every cell survives a save/reload
cycle unchanged.

---

## 2026-09-08 — Every editor save is validated through the real `GridMapLoader`

**Decision:** `MapDocumentIo.toJson`/`save` always call `engine.map.GridMapLoader.load`
on their own freshly rendered JSON before returning, discarding the result and only
checking that it didn't throw.

**Rationale:** cheap and structurally guarantees the editor can never hand back (or
write to disk) a file the engine itself would reject — the same self-checking
instinct as C4's `winnerHealthRemaining` being mathematically incapable of going
negative, applied to file I/O instead of a formula. `MapDocument`'s own API already
makes an invalid legend character impossible to paint onto the grid (every
`paintCell`/`paintZone`/`fillCellRect`/`fillZoneRect`/`resize` call validates the
symbol against the registered palette first), so this check is a defensive backstop
that should never actually fire — but it's a one-line call against a real
"trusted" format enforcer that already exists, so there's no reason not to have it.

---

## 2026-09-08 — Editor undo/redo covers grid edits only, not identity or palette

**Decision:** `MapDocument.undo()`/`redo()` snapshot and restore only the
`cellGrid`/`zoneGrid`/`width`/`height` state (covering paint strokes, rectangle
fills, and resizes). Renaming the map, changing `cellSize`, and adding/removing a
palette entry (`CellType`/`ZoneType`) are not undoable actions.

**Alternatives:** a single undo stack covering every mutation, including palette and
identity fields.

**Rationale:** palette/identity edits are rare, deliberate actions a user makes
consciously (typically once, via a dialog) — bundling them into the same undo stack
as "oops, wrong brush stroke" would mean an innocuous Ctrl+Z during painting could
silently un-name a zone type mid-edit, or worse, delete a palette entry while cells
still reference it (an inconsistent state `MapDocument`'s own API is otherwise
designed to make unreachable — `removeCellType`/`removeZoneType` refuse to remove a
symbol still painted anywhere). Scoping undo to exactly what a paint stroke can
touch keeps that invariant intact without needing undo to know about it.

---

## 2026-09-08 — Cell-type/zone-type names and colors aren't part of the B1 schema

**Decision:** `CellType.name()` (a display label) and every rendering color in
`MapEditorApp` are derived at runtime (a synthesized name on load, an
index-derived HSB color), never serialized into the map JSON and never read back
out of it.

**Rationale:** B1's actual schema (`engine.map.GridMapLoader`) has no name or color
field on a legend entry — only `walkable`/`blocksSight`/`cover` are engine-relevant,
matching `engine.map.Cell`'s own fields exactly. Adding cosmetic fields to the real
file format only to satisfy an editor UI would mean every hand-written or externally
generated map JSON (like the existing `arena_01.json`) becomes technically
non-canonical unless it also carries UI metadata it has no use for — the same
"engine renders nothing" boundary that already keeps `RoundLogFormatter` in `batch`
instead of `engine` applies here to "what color is this legend entry," just at the
file-format layer instead of the event-stream layer. A loaded file's three B1
convention characters (`.`/`#`/`o`) get their familiar names back on load; anything
else gets a generic placeholder the user can rename freely without it ever touching
the saved file.

## Professional demo round boundaries (2026-09-08)

Cologne final demos expose entity-derived round_end events absent from native event
discovery. Request round_start/end explicitly. Match each freeze-end to a unique end
inside its tick window, because native ends have pre-increment round counters and
numeric winners, while derived ends have incremented counters and string sides.
Reject ambiguous windows rather than silently assigning another round's result.

Store the first real snapshot under data/reference/cologne-final-mirage-v1 so its
manifest and coverage remain versioned together. Keep Anubis/Inferno out of Mirage's
cohort. One final is an integration check, not adequate calibration evidence; the
observed head-hit row stays gated at Q and missing filters remain explicit.

---

## 2026-09-08 — 2D-only maps, confirmed while building the J6 editor

**Decision:** `GridMap` stays a flat, single-elevation 2D grid. No Z-coordinate, no
layered/multi-level cell representation, no attempt to model a cell being
simultaneously "under" and "over" another cell at the same `(x, y)`.

**Rationale:** this is not a new decision — roadmap.md 1.5 already named it
explicitly: *"2D-Vereinfachung: CS-Maps sind 3D, LOS hängt an Höhe. Du ignorierst
das bewusst. Es kostet dich Sprünge, erhöhte Winkel und Mirage-Palace-vs-Ramp-
Feinheiten. Akzeptiere es, schreib es in `DECISIONS.md`, geh weiter."* That note
asked for exactly this log entry and never got one — closing the gap now, prompted
by hitting the concrete case while actually tracing Mirage: Underpass runs
underneath B Apartments/Short/Ladder Room, three genuinely different playable
spaces sharing one `(x, y)` footprint.

**Practical consequence for the J6 map editor:** a `MapDocument` cell can hold
exactly one `CellType`/`ZoneType` pair — there is no way to paint "Underpass" and
"the room above it" onto the same coordinates. For a real overlap, paint whichever
elevation is tactically load-bearing at that spot (usually the chokepoint itself,
e.g. the Underpass tunnel) and accept that the other layer simply isn't represented
there — consistent with the accepted cost above (no elevated-angle LOS, no
Palace-vs-Ramp height nuance).

**Alternatives considered:** a `layer`/`z` field per cell, or a fully separate
per-elevation `GridMap` stitched together at runtime. Rejected for now, not
forever — roadmap 1.5's own framing is "accept it and move on," not "never
revisit it." A layered model is a real, scoped redesign (grid, `Pathfinder`,
`LineOfSight`, `SightCone`, every consumer that reads a `Cell` by `(x, y)`), not
something to bolt on incidentally while building an editor tool for J6.

## Multipart reference maps and OT (2026-09-08)

A recording suffix is not a gameplay phase: 9z–FURIA and NAVI–G2 have p1/p2 without
Mirage OT, while Spirit–9z has OT in one file. Export optional `round_number` from
freeze-end `total_rounds_played + 1`; join ordered parts by that counter and persistent
Steam IDs, not local ticks or initial-side labels. The cohort rejects gaps, overlaps,
roster changes and score mismatches. This prevents a side switch at a recording restart
from silently relabeling a team or counting one map as two independent matches.

The manifest explicitly sets 24 regulation rounds for this MR12 cohort. Report
regulation and OT separately, while retaining both in the descriptive per-hit snapshot.
Store v2 beside the final-only v1; v2 includes v1's demo once and supersedes its sample
for this cohort. Raw demos/events remain local, with explicit `.dem` ignore protection.

---

## 2026-09-08 — Custom maps replace official CS maps as the target

**Decision:** The game's maps are purpose-designed, original 2D maps built with the
J6 editor — not faithful recreations of official CS maps, Mirage first among them.
`arena_01`-style invented test maps were always the pattern for engine development
(B1); this makes that pattern permanent for the actual game too, not a placeholder
until "real" maps arrive in Block J.

**Alternatives considered:**
- Faithfully flatten real CS maps (Mirage first) into the existing 2D grid format —
  J6's original plan.
- Extend the engine to a genuine multi-level model so real maps' verticality could be
  preserved, then still target official maps.

**Rationale:** drafted with the user and Codex, 2026-09-08, once the real
Mirage/Cologne demo work made the tradeoff concrete. Core
argument: a real CS map can't be faithfully flattened into a single-elevation 2D
grid — connections, travel time, and sightline/exposure fidelity can't all survive
flattening at once (Underpass running under B Apartments/Short/Ladder Room is the
concrete case that surfaced this — see the "2D-only maps" entry above). The
compromise middle ground is worse than committing either way: calling a distorted
2D map "Mirage" and tuning combat parameters until its stats resemble real Mirage
would launder geometry errors into weapon/attribute values, which then resurface
wrong on every other map. Real multi-level 3D was rejected as disproportionate for
a solo project right now, and revisiting B1's 2D-simplification decision was never
meant to happen incidentally alongside a map-strategy question.

**What stays unaffected:** the real-demo pipeline (D6/`tools/refstats`) — real pro
demos remain useful for combat-mechanic calibration (weapon damage/distance curves,
hit patterns, engagement timing), since those are map-independent once conditioned
on distance/weapon/armor. They stop being useful for anything map-specific: Mirage's
own routes, rotation timings, and position frequencies don't transfer to a different
map's geometry. The J6 editor (`tools`, `MapEditorApp`) is unaffected — same tool,
now aimed at designing original maps instead of tracing a real one; its
reference-image underlay still works for sketching from a hand-drawn layout or loose
inspiration, just not for pixel-tracing a real radar.

**What changes in `roadmap.md`:** J6's table entry (was "derive Mirage's grid from a
radar image"), Block J's DoD (was "simulate a BO3 on Mirage"), and B1's "why an
invented map" note (the "Mirage comes in Block J" pointer is gone — there's no more
"not yet" here, invented maps are the permanent pattern).

**What real-demo data stays transferable, and what doesn't:** damage-by-weapon/
distance/hitbox/armor curves, hit/headshot patterns under comparable conditions, and
duel-timing distributions condition on distance/weapon/armor and so carry over
map-independent — that's D6's Ebene A, unaffected by this decision. Map-specific
readings don't transfer: Mirage's own routes, position frequencies, and rotation
timings are tied to Mirage's geometry and say nothing about a different map's layout.
The same split applies to attributes: demos show performance and behavior, not
attribute values on our 0–100 scale directly — role, opponent, weapon access, and
favorable angles all confound a raw stat like AWP kills/round. The Tier-1 anchor
(`aim = rifling = awping = 80`, D6) stays a modeling assumption for exactly this
reason, not something demos hand us; custom maps don't change that underlying
uncertainty, they just make it clearer that no map can paper over it.

**Left open, deliberately:** the actual map designs (a symmetric control map plus at
least two structurally different play maps, geometry validated — reachability, travel
time, sightlines, bombsite access — before combat parameters are touched) are a
concrete design task for whoever builds them, not something this entry decides. Per
Teil 4's ownership split, that's "S" — a "richtig ist durch Spielgefühl definiert"
task, same category J6's Map half always was. Practical validation sequence for that
task: geometry first (legal connections, spawn reachability, travel times, alternate
routes, sightlines, bombsite access) — don't react to a spatial problem by retuning
combat parameters; build the control map plus at least two structurally different play
maps under the same ruleset, so team-label/spawn artifacts and single-map overfitting
both surface; once the relevant AI blocks exist, run targeted scenario checks (correct
vs. wrong rotation, flank against a bad facing, trade with/without sight, support with
fresh vs. stale information) that must be explainable from the round-log; and compare
attribute/map changes with matched seed sets, documented before/after — remembering
that a shared seed means the same *initial* RNG stream, not identical downstream draws
once a changed decision actually diverges (the same caveat D5 documents for CRN).

---

## 2026-09-08 — First real play map targets full CS scale; `arena_01` stays the engine fixture

**Decision:** `arena_01` is not resized and not reused as a play map. It keeps its
current small footprint (33×19 cells) as the engine/AI-debugging fixture B2 always
intended it as — `BatchRunnerTest`, `EventExportTest`, `DeterminismTest`,
`GridMapLoaderTest`, `LineOfSightTest`, `PathfinderTest`, `Main`/`Inputs`' defaults, and
both viewer demos all hardcode its geometry today, and none of that needs to change to
get real rotation timing. The first real play map (J6's "Spielmap," pulled forward
alongside the control map per J6's standing permission to jump the queue) targets
roadmap 1.5's own real-CS-map reference scale: ~4000×4000 units, ~125×125 cells, at the
existing 32-unit cell size.

**Rationale:** at the existing move speed (200 units/s, `BatchRunner`'s real game path),
`arena_01`'s ~1056-unit width crosses in ~5s — too fast for a rotation to read as a
rotation rather than a lunge. At ~4000 units, a straight crossing takes ~20s, matching
real CS rotation times, without touching the speed constant or cell size — the fix is
purely the map's footprint and corridor length. This doesn't reopen the D6 distance-fit
question either: `DuelModel`'s distance term (`DISTANCE_MAX_FACTOR = 0.6`,
`DISTANCE_SATURATION_UNITS = 700`) is already ~94–99% saturated by 2000–3000 units, so
longer real-map-style sightlines sit on the same plateau real CS's own
corridor-constrained sightlines do — bigger geometry doesn't push the curve into new,
unvalidated territory. No structural size limit stands in the way either:
`GridMapLoader` just allocates `Cell[height][width]`, `Pathfinder.findPath` runs once
per player per round rather than per tick (`PlaceholderAi.ensurePath` caches the
assigned path), and the J6 map editor's canvas is already scrollable and zoomable
(6–64 px/cell), so a 125×125 grid is a non-issue there too.

**Noted, not acted on:** `RoundSimulator.resolveContacts()` checks every T×CT pair each
tick with no distance cutoff, and a pair that passes the (cheap, distance-independent)
bearing check pays for a `LineOfSight` raycast whose cost scales with cell-distance. A
bigger map means occasional longer raycasts — still nowhere near the batch time budget
at 5v5/1150 ticks, so this is a future optimization candidate, not a blocker now.

**What stays open:** actual lane layout, site placement, cover, and the map's ID/name
are a design task for whoever builds it — same "S" ownership as the entry above. This
entry only fixes scale and confirms `arena_01` isn't touched.

---

## 2026-09-08 — `control_01`: the control map, built by construction rather than by hand

**Decision:** `data/maps/control_01.json` is a 31×31-cell map generated from a
symmetric 3×3 grid of 9×9 rooms (`T_SPAWN`, `A_SITE`, `B_SITE`, `CT_SPAWN` in the
corners; `UPPER_LINK`/`LOWER_LINK`/`LEFT_LINK`/`RIGHT_LINK` on the edges; `MID` in the
center), each pair of orthogonally adjacent rooms joined by a single centered 3-cell
doorway, and one cover crate dead-center in every room. It's exactly 180-degree
point-symmetric: `T_SPAWN`↔`CT_SPAWN`, `A_SITE`↔`B_SITE`, `UPPER_LINK`↔`LOWER_LINK`,
`LEFT_LINK`↔`RIGHT_LINK`, `MID` to itself.

**Rationale:** this is the control map the 2026-09-08 "custom maps" entry left open —
its whole job is catching team-label/spawn artifacts, which only works if a measured
T/CT winrate gap can be blamed on code with certainty, never on the map being slightly
less symmetric than intended. Hand-painting a large grid to exact pixel symmetry (even
with the map editor's new live-mirroring, see below) is exactly the kind of task where a
human eye can miss a single off-by-one cell that then quietly biases every batch run
against it. Building it from a small set of uniform rules instead — same room size
every time, same doorway width and centering every time, same cover rule every time —
makes the symmetry a property of the construction, not something to inspect for. The
generator script computed the whole grid this way, then asserted the mirror invariant
over every cell before writing the file at all (belt) — and separately,
`engine.map.ControlMapTest` re-derives and checks the same invariant against the real
loaded `GridMap`, independent of whatever produced the JSON (suspenders). A third check,
`batch.ControlMapTest`, runs the map through `Scenario` validation and a real
multi-round `BatchRunner` batch to confirm the whole pipeline accepts it — deliberately
without asserting anything about the resulting winrate, since a handful of rounds has
nowhere near the statistical power for that (D6's own standard-error note).

**Why "every adjacent room gets a doorway" instead of a sparser layout:** simplicity
was the point, not tactical depth — that's the real play maps' job (still "S", still
open, per the entry above). A fully-connected 3×3 grid of rooms is trivial to verify by
eye, gives real chokepoints (each doorway is a 3-cell bottleneck) and genuine rotation
choice (T→A directly via `UPPER_LINK`, or the long way via `LEFT_LINK`→`MID`→`RIGHT_LINK`),
without any asymmetric special-casing to get wrong.

**Why the editor's new symmetry tooling didn't build this instead:** the map editor
(same day, see its own commit) now supports exactly this — live mirrored painting plus
a zone-pairing dialog — and is the right tool for a human designing a play map by feel.
For a map whose entire purpose is mechanical symmetry, generating it from rules and
verifying the invariant twice in code is strictly more certain than any amount of
careful clicking, so that's what this one got. Nothing stops someone from opening
`control_01.json` in the editor later for touch-ups; its mirror-pairing dialog will need
`T_SPAWN`↔`CT_SPAWN` and `A_SITE`↔`B_SITE` configured to keep further hand-edits
symmetric.

**Size:** 31×31 cells (992×992 units at the standard 32-unit cell size) — deliberately
not the ~125×125 real-CS scale targeted for the actual play map above. That target was
about rotation *timing* realism; this map's job is statistical, and a smaller map means
cheaper batch runs when it's used at the high round counts artifact-detection needs
(D6's ±1pp-at-n=10,000 standard-error math applies here too). Nothing about the
symmetry argument depends on scale.

---

## 2026-09-08 — E1/E2: BeliefState and perception replace the flat expectation placeholder

**Decision:** A new `engine.perception` package (`InfoSource`, `EnemyBelief`,
`BeliefState`, `SoundPropagation`, `Perception`) implements roadmap 1.7's belief-state
sketch and E2's perception sources (sight, sound, death info). `RoundSimulator` now owns
a `Map<PlayerId, BeliefState>` (one per living player) and reads it in `toCombatant()`
instead of the flat `PLACEHOLDER_EXPECTATION = 0.5` documented in the "flat placeholder"
entry above — that constant is deleted. Delegated at the user's explicit request; the
roadmap itself lists Block E as "S — ohne Ausnahme" (Teil 4: "Emergentes Verhalten kann
nur debuggen, wer das Modell im Kopf hat"), so this was planned and reviewed in detail
before writing any code, not a normal "D" handoff.

**Where belief state lives:** a `RoundSimulator`-owned map, not a new field on `Player`.
`Player`'s constructor is shared by tests with nothing to do with perception
(`PlayerTest`, `RoundStateTest`, `RoundTelemetryTest`, `PlaceholderAiTest`, plus
`BatchRunner`) — keeping belief state a `RoundSimulator` concern avoids touching all of
them and mirrors how `RoundSimulator` already privately owns AI/contact-resolution
state.

**Sound propagation superseded the zone-adjacency-graph idea discussed earlier.**
`SoundPropagation` is a plain, uncached breadth-first flood over walkable cells (the
same 8-directional, corner-cutting-safe neighbor rule `Pathfinder` uses, duplicated
since `Pathfinder`'s copy is a private A* implementation detail with no public hook),
run fresh each time a sound event actually happens — no precomputed zone-adjacency
table, no map-format change, no new JSON field. This works because sound events turned
out to be rare, not continuous: **footsteps are throttled to zone transitions**
(`RoundSimulator.detectFootsteps()` compares each living player's zone to their zone at
the end of the previous tick), not emitted every tick a player moves. That's both the
cheap choice (a handful of zone crossings per player per round, not a BFS per mover per
100ms tick) and the more faithful one — 1.7 itself frames sound as "Zonen-Granularität"
information, so "entered a new zone" is the natural event, not "moved 6.25 units."
Gunfire noise (`RoundSimulator.recordGunfire`) piggybacks on the existing
`resolveDuel`/`attemptTrade` call sites; plant noise piggybacks on the existing
`BombPlanted` emission point in `runToCompletion()`. Neither adds new per-tick cost.
Walls fully block sound (the flood only traverses `Cell.walkable()` cells) — no
"muffled through a door" nuance in this pass, since 1.7 doesn't ask for one.

**What a sound event teaches a listener** is the *source's* current zone, never the
listener's and never exact position, matching 1.7's "Sound -> Zonen-Granularität,
mittlere Confidence" line exactly. The radius/flood only decides *who* hears it.

**Sight ordering matters and was deliberate:** `resolveDuel`/`attemptTrade` build both
`Combatant`s (reading whatever belief already existed) *before* calling
`Perception.recordSight`, so a contact's own surprise term reflects what each side
already knew going in, not the fact that they're looking at each other this instant.
For a fight's gunfire broadcast, `recordGunfire` runs *before* `recordSight` on purpose:
gunfire is coarser and reaches every living opposing player, while sight is precise but
only between the two direct participants — sight overwriting gunfire's belief for
exactly those two, in that order, produces the right final state for both groups. A
trade chain's eligible traders each get a sight/gunfire recording too, before
`Trade.resolveChain` runs — `Trade.isEligible` already requires line of sight, so every
eligible trader genuinely could see the killer regardless of whether the chain gives
them a combat turn.

**Untouched on purpose:** `DuelModel` and `Trade` — per the existing documented seam
("C3: expectation is an external input" above), only `RoundSimulator.toCombatant()`'s
input changed. `Trade`'s own internal `withExpectation` overrides (post-fight
vulnerability, a genuinely different phenomenon per the C4 decision entry above) still
don't read belief state, same as they never read the old placeholder either — building
their own `Combatant`s via `toCombatant` first and then discarding that expectation is
harmless, not wasted: it keeps belief state itself correctly updated for later ticks
even though it can't affect the trade it's computed for.

**Confidence -> expectation, and the deliberate E4-placeholder cutoff:**
`BeliefState.expectationOf` returns a floor (`NO_INFORMATION_EXPECTATION = 0.1`, an
ambush) unless a belief about that exact enemy exists, matches the zone contact is
actually happening in, and is no older than `STALE_AFTER_TICKS` (100 ticks = 10
real-time seconds) — otherwise it scales linearly with the belief's stored confidence.
A belief about the right enemy in the *wrong* zone is still a positional surprise
("I knew he was on A, not here"). The hard staleness cutoff is a deliberately crude
stand-in for Block E4's real decay curve, needed only so a single early-round sighting
can't grant permanent full expectation for the rest of the round — E4 replaces this
constant with the real thing, not the surrounding structure.

**Loudness/confidence constants** (`Perception.FOOTSTEP_RADIUS_CELLS = 8`,
`GUNFIRE_RADIUS_CELLS = 20`, `SOUND_CONFIDENCE = 0.5`, `DEATH_INFO_CONFIDENCE = 0.65`,
`SIGHT_CONFIDENCE`/`PLANT_CONFIDENCE = 1.0`) are placeholders in the same spirit as
`DuelModel`'s distance curve or `weapons.json`'s "community baseline, not verified"
framing — qualitatively ordered correctly (seeing beats hearing, gunfire carries
further than footsteps), not measured against anything.

**Deliberately left open, per the user's explicit choice:** no new `engine.core.Event`
types and no round-log changes in this pass — perception stays internal engine
mechanics. `SoundHeard`/`PlayerSpotted`-style visibility, and the viewer's "Ground
Truth" vs. "what p3 believes" toggle, are E5's job (separately listed as "D",
delegable) and can be added later without touching anything here. Also unimplemented:
`Communication`/comms-channel noise (E3) and `GameSense`-modulated inference rules
(E4's other half) — `InfoSource.COMM`/`INFERENCE` exist as enum constants because 1.7
already specifies the full five-source model, but nothing produces them yet.

---

## 2026-09-09 — Sound flood is bounded to a box, not the whole map

**Decision:** `SoundPropagation.flood` allocates its working `boolean[][]`/`int[][]`
grids sized to a box around the source (clamped to `[radiusCells, map dimensions]`
per edge), not `map.height() x map.width()`. A private `Flood(reached, minX, minY)`
record translates map coordinates into that box and reports "unreached" for anything
outside it, so `audibleFrom`'s public behavior is unchanged.

**Rationale:** raised while scoping the real play map's ~125x125-cell target (see the
size-decision entry above). Footstep/gunfire radii are already scale-safe in the sense
that matters — they're fixed cell counts at a fixed 32-unit cell size, so a hearing
range is the same absolute distance on any map, and correctly covers a *smaller
fraction* of a bigger map, which is the realistic direction. But the old
implementation still allocated and zero-filled two full-map-sized arrays on every
single footstep/gunfire/plant event regardless of how small the actual radius was —
wasted work that scales with map area, not with the radius doing the real work, and
would only get worse as maps grow. `Integer.MAX_VALUE` (the plant radius, "the whole
connected area") is clamped to `max(width, height)` before any arithmetic — a BFS can
never reach further than the map anyway, so this changes no behavior, only avoids
overflow from adding an enormous radius to a coordinate.

**What wasn't touched:** the radius *values* themselves
(`Perception.FOOTSTEP_RADIUS_CELLS`/`GUNFIRE_RADIUS_CELLS`) remain the same documented
placeholders as the E1/E2 entry above — this is a performance fix, not a balance pass.
Sight range also wasn't touched: no distance cutoff on `SightCone`/`LineOfSight` is
intentional (roadmap 1.6 wants AWP dominance at range to fall out of the model, not be
capped away), and its cost is proportional to real geometry being checked, not wasted
allocation — a "watch if it's ever slow" item, not a bug.

---

## 2026-09-09 — Map editor: required zones pre-seeded, completeness check, wall reference in zone mode

Three related J6 editor fixes, found while the user built a real map by hand.

**Zones pre-seeded, not typed:** every new `MapDocument` now seeds `T_SPAWN`,
`CT_SPAWN`, `A_SITE`, `B_SITE` (`ZoneType`'s new constants, symbols `T`/`X`/`A`/`B` —
matching `arena_01.json`'s and `control_01.json`'s own convention) alongside the
existing `NONE`. `batch.Scenario` rejects a map outright without exactly these four
names; seeding them removes the one typo ("Tspawn", "ASite", differing case, ...) that
previously wouldn't surface until a batch run, long after the map was drawn. Loading an
existing file is unaffected — `MapDocumentIo.parse` still builds its palette entirely
from whatever the file's own `zoneLegend` contains, regardless of these new defaults.

**Completeness check added to the existing "Validate…" action**, rather than a new
menu item: it already round-trips the document through the real `GridMapLoader`
(`MapDocumentIo.toGridMap`, a new public method returning the loaded `GridMap` instead
of discarding it like `toJson` does) — a natural place to also ask "does this have
usable T_SPAWN/CT_SPAWN/A_SITE/B_SITE" using the exact same rule `Scenario` enforces
(5+ walkable cells for spawns, 1+ for sites). That rule now lives in one place,
`GridMap.walkableCellsInZone(ZoneId)` (new public method) — `Scenario.zoneCells`
becomes a one-line wrapper around it instead of its own duplicate scan, and the editor
calls it directly. The three-way result (`ERROR` doesn't load at all, `WARNING` loads
but Scenario would still reject it, `INFORMATION` fully valid) distinguishes "broken
JSON" from "valid but incomplete," which a single pass/fail check couldn't.

**Alternative considered and rejected:** giving `tools` a dependency on `batch` to
reuse `Scenario`'s validation directly. Rejected as disproportionate — `Scenario`
needs a `Roster`, a `WeaponCatalog`, and a picked side just to construct, none of which
exist yet while someone is drawing a map. The two numbers (5, 1) are duplicated as a
result (in `MapEditorApp.validateNow`, with a comment pointing at `Scenario`'s own
check) — small, stable, and already load-bearing enough elsewhere that drift would be
caught immediately by `batch`'s own tests.

**Wall reference restored in zone-paint mode:** switching to "Paint zones" on a map
that already has walls used to render an almost blank canvas — zone mode drew *only*
the zone layer, and an unzoned map's zone color is nearly transparent, so the walls a
user had just spent time placing became invisible with no way to see where to paint
zone boundaries relative to them. `render()` now always draws the cell layer first,
and additionally blends the zone layer on top (at its existing partial alpha) when in
zone mode — walls remain visible as a silhouette under the zone tint instead of
disappearing. Cell-paint mode is unchanged (zone layer never shows there — it wasn't
what was asked for and would add clutter, not reference).

---

## 2026-09-09 — Live viewer preparation for E5

**Decision:** Replace the viewer application's scripted patrol with a viewer-local
`LiveRound` session constructed from existing batch input types and the same spawn,
weapon and side-first command policy. Extract `RoundSimulator.advanceOneTick()` from
its completion loop; both batch and JavaFX drive that method, preserving tick order
and RNG consumption. Completed rounds ignore further stepping and emit one final
`RoundEnded`. Headless integration tests compare live and batch event hashes on both
bundled maps and multiple seeds.

**Scope:** The viewer reads current round state for ground-truth positions, health,
facing and bomb status, and consumes ordered events for its log. It stores no frames.
CT/T rosters and the player inspector exist only in live viewing. The current shared
scenario weapon is displayed as the in-hand weapon for living players; dead players
show none. No pistol slot or switching is fabricated. Inventory needs its own engine
feature, with purchase/carry rules still assigned to J1.

**E5 remains open:** The inspector is the integration point for a future read-only
perception snapshot (observer, enemy, last-known zone, source, confidence, age).
Ground truth is the only available perspective until that exists. Geometric sightlines
must not be presented as beliefs. E3/E4 perception and AI code were not changed;
their tick updates should remain in the shared single-step path.

---

## 2026-09-09 — E3/E4: comms channel, confidence decay, and inert inference groundwork

**`Communication` joins `Attributes`** as a seventh field (roadmap 1.8: "ein Attribut
existiert nur, wenn genau eine Mechanik es liest" — E3's comms channel is that
mechanic). Every `new Attributes(...)` call site, the roster JSON schema
(`data/rosters/*.json`, `Inputs.parseRoster`'s allowlist), `Skill`'s sweep enum, and
`batch`/`data` README schema docs were updated together — `Inputs.parseRoster` rejects
both unknown *and* missing fields, so this is a breaking schema change for any
externally authored roster file, not additive.

**E3 — comms channel.** Delegated at the user's explicit request (same as E1/E2), with
the design settled over several rounds before writing code:

- **Scoped to sight only**, not sound or death info. A heard footstep/gunshot/plant
  already physically reaches every listener within `Perception`'s radius constants — a
  verbal relay on top would extend that reach, not fill a gap direct perception can't.
  Death info is written by `Perception.recordDeath` to *every* living teammate already,
  synchronously — the same way a real kill feed is unavoidably team-wide and instant,
  not something a player chooses to call out; there's no "rest of the team" left to
  relay to. Sight, by contrast, is witnessed by exactly the one or two players actually
  looking at that instant, which is the actual gap comms exists to fill. Extending this
  to sound later (a teammate too far to hear something directly, but told anyway) is a
  reasonable, separately-scoped follow-up.
- **New `engine.perception.Comms`**, deliberately not folded into `Perception`: every
  `Perception` method is RNG-free by design (its own class doc says so), and a comms
  roll genuinely needs one. Keeping the draw in its own class confines E3's one
  RNG-consumption-order concern to a single place rather than complicating
  `Perception`'s existing "pure function" guarantee. `RoundSimulator` calls
  `Comms.relay` right after every `Perception.recordSight`, in both directions, so the
  RNG draw sequence (one per teammate, in `livingPlayers`'s fixed order) is itself fixed
  per tick (roadmap 1.1).
- **Drop-or-deliver, not content corruption.** A per-teammate roll either drops the
  message outright (probability rising as either side's `Communication` falls, capped
  at `Comms.MAX_DROP_CHANCE = 0.5` so even the worst comms usually gets *something*
  through) or delivers it with confidence discounted by both sides' `Communication`
  (`Comms.MIN_CONFIDENCE_RETENTION = 0.5` floor at zero combined quality). A third
  option — corrupting the *zone* reported, not just dropping/discounting — was
  considered and rejected: a spatially plausible wrong zone (confusing A_Long with
  A_Short, not A_Site with CT_Spawn) needs some notion of which zones are near each
  other, which nothing in this engine tracks (sound propagation floods cells directly,
  no persistent zone-adjacency structure — the same reason that was left out of E1/E2).
- **Near-instant delivery, not real latency**, per explicit user direction:
  `Comms.CALLOUT_DELAY_TICKS = 3` (300ms) models "see, think, say," not a communications
  delay. `Communication` was deliberately kept out of the delay calculation entirely —
  mixing drop-probability, confidence, *and* timing off one attribute would make it hard
  to tell which knob a debugging session is actually looking at, the same debuggability
  bar Block E's "S — ohne Ausnahme" scoping exists to protect.
- **Delivery queue:** `PendingComm` records + `RoundSimulator`'s new
  `pendingComms` list, drained by `deliverPendingComms()` at the very start of each
  `advanceOneTick()` — before movement or contact resolution, so a callout landing this
  tick can still inform this same tick's `expectationOf`, matching how a fresh
  sight/sound update already does.

**E4 — confidence decay.** `BeliefState.expectationOf` gained a `gameSense` parameter
and lost `STALE_AFTER_TICKS` entirely — no hard cutoff remains. `decayedConfidence`
applies `confidence * 0.5^(elapsed/halfLife)`, with `halfLife` interpolated from
`MAX_HALF_LIFE_TICKS = 200` (10s, `gameSense = 0`) down to `MIN_HALF_LIFE_TICKS = 50`
(5s, `gameSense = 100`).

**Higher `GameSense` decays *faster*, confirmed with the user before building it** —
the alternative (higher `GameSense` = slower decay, "better memory") was rejected: nothing
else in this model frames `GameSense` as memory duration (it's crosshair placement,
inference quality, utility-score noise elsewhere), and "a sharp player correctly
recognizes stale information as stale and discounts it quickly, a dull player keeps
trusting an old read and gets baited by it" is the more tactically interesting failure
mode — it gives low `GameSense` a visible, specific downside instead of just "worse at
everything a bit."

**E4 — inference, deliberately inert.** `BeliefState.stillUnaccounted` implements
roadmap 1.7's own example ("3 enemies seen on A, so at most 2 elsewhere") as a
confidence-weighted expected count (`aliveEnemies.size() - Σ decayedConfidence`) rather
than a hard integer built from a confidence threshold — the user specifically asked for
this over a threshold/bump version, so a shaky read (low confidence, or aged by decay)
only partially removes an enemy from the "could still be anywhere" pool instead of
counting as a crisp yes/no. **This method is not called from `expectationOf` or
anywhere else** — fully implemented, fully tested, deliberately not wired in. The
user's own framing: a player who has correctly narrowed "at most ~1 enemy left" should
be able to trust that and peek confidently for an isolated 1v1 — but *making* that
choice is a decision (peek vs. hold), which is F1's Action-Set/utility-scoring job, not
a belief-state concern, and F1 doesn't exist yet (`PlaceholderAi` has no
peek/aggression variable at all). Wiring a guessed effect size into `expectationOf` now,
before anything exists to calibrate against, would mean F-block later has to reverse-
engineer or fight an arbitrary existing effect instead of just calling
`stillUnaccounted` directly for the decision it was built for. `GameSense` already
gates it correctly (via the same `decayedConfidence` decay speed), so no separate
"inference quality" knob was added.

**What changed in `RoundSimulator`:** `beliefs.get(self.id()).expectationOf(...)` now
passes `self.attributes().gameSense()`; a `pendingComms` field and
`deliverPendingComms()`/`relaySight()` methods were added; `resolveDuel` and
`attemptTrade`'s trader loop each call `relaySight` in both directions right after
`Perception.recordSight`. `DuelModel` and `Trade` remain untouched — same seam as
E1/E2.

---

## 2026-09-09 — Directed firing eligibility and dead-player isolation

**Problem:** Round contact used `a sees b OR b sees a`, then allowed both combatants
to fire and recorded mutual sight. Trade eligibility used range/LOS without facing,
and all candidate trade sightings/gunfire were published before resolving the chain.
E3 delivery also updated recipients who had died during its delay. The user explicitly
requested checking/fixing these combat and perception rules.

**Decision:** Keep one-sided contacts, but gate each combatant's firing independently
on its living state, cone and LOS. A non-seeing combatant cannot win or inflict wounds.
The geometric caller supplies eligibility to DuelModel; the original overload remains
for standalone mutually visible duels. Both Gaussian draws still occur in a-then-b
order. Returned times for a non-shooter are hypothetical estimates, not actual shots.
There is no automatic turn: facing/turn timing remains F1, and today's atomic duel
therefore gives a unilateral contact to the seeing shooter.

Trades require the trader's cone as well as range/LOS. Resolve one actual attempt at
a time using the current pair's distance/health and the existing post-fight expectation
rules, stopping when the killer dies. Only actual participants emit contact observations;
only directed observers gain SIGHT or relay it. Sound can still inform a living player
who faces away. This supersedes the old fixed trade-distance and prepublished candidate
observation simplifications. It intentionally changes round results and RNG sequences
where those former invalid contacts/callouts occurred; identical current inputs still
produce identical live and batch streams.

Dead players receive no new sight, sound, death-info or delayed callouts, and cannot
send new sounds/callouts. Messages already queued while a sender was alive may reach
still-living teammates. Dead recipients are discarded on delivery. Existing AI living
checks keep death positions fixed; the viewer renders an X and DEAD label there, without
facing markers, cones or outgoing sightlines.

**Duel deaths:** The partial-damage cap already leaves exactly one survivor per duel.
Regression coverage now includes wounded winners, unilateral contacts and ordered live
damage/kill events. Record the loser's nonlethal damage before their lethal damage/Kill,
so the event log no longer suggests a corpse fired. A separate immediate trade may kill
the original winner at the same tick; that is two sequential engagements, not a mutual
kill in one duel.

---

## 2026-09-09 — E5: belief perspective is an overlay toggle, not a separate view

**`RoundSimulator.beliefStateOf(PlayerId)` becomes public**, moved out of the
test-only section it lived in since E1. It hands back the live, mutable
`BeliefState` — read-only by convention, not by type, the same trust boundary this
codebase already extends to `Player` and `RoundState` (both freely handed to
consumers who could technically mutate them but are documented not to). Adding a
defensive read-only wrapper type was considered and rejected as inconsistent with
that existing pattern, and premature: nothing outside `engine` writes to a
`BeliefState` today, and the viewer is the only external reader.

**Decision: Belief mode is an overlay on Ground Truth, not a separate exclusive
render path.** The roadmap frames E5 as a "toggle," which could mean either "flip
between two completely different views" or "toggle an overlay on top of the existing
one." The DoD text — "see that p3 suspects an enemy on A who has long been on B" —
specifically requires seeing *both* the belief and the truth at once to notice they
disagree; a strict either/or toggle would force memorizing one view while looking at
the other. So `ViewerApp`'s existing "Ground Truth"/"Belief" perspective combo (already
scaffolded, unused, by the "Overhaul live round debugger" work) drives an overlay:
in Belief mode, an enemy's true position fades to a small, unlabeled, low-alpha dot
(still visible for comparison) while a glowing marker appears at the *believed* zone's
center, opacity scaled by decayed confidence. Teammates and the observer render
normally regardless of mode — belief only exists about enemies (`EnemyBelief`'s own
naming), so applying the overlay to your own side would be meaningless.

**Zone markers, not position markers.** `EnemyBelief` only ever stores a `ZoneId`
(roadmap 1.7's own granularity), never a position — so a belief marker is drawn at a
new `LiveRound.zoneCenter(ZoneId)`, the unweighted average of the zone's walkable
cells' centers. For the rectangular zones every bundled map (`arena_01`, `control_01`)
and the hand-built `Map1.json` currently use, this average always lands back inside a
cell belonging to that same zone (verified directly in `LiveRoundTest`, not assumed) —
an oddly-shaped or disconnected zone could in principle average out to a point outside
itself, which would need a real polygon-centroid or "closest interior cell" fix if it
ever comes up. Not built preemptively for zone shapes nothing currently produces.

**Inspector panel duplicates the map overlay as text**, listing every enemy's believed
zone, source, age and confidence, and naming the actual zone whenever it disagrees —
the DoD's "and trace why" half, which a glowing dot alone can't fully answer (you can
see a mismatch on the map, but not *why* the belief thinks what it thinks without the
source/confidence/age behind it).

**Left open:** the overlay only covers what E1-E4 already produce (sight/sound/death-
info/comms, decay). No new event types or belief content were added for E5 itself.


---

## 2026-09-09 — F0: ongoing combat before tactical AI

The user approved replacing atomic live duels with interruptible combat and requested
viewer feedback. Each player owns one target, reaction/aim deadlines and one weapon
cooldown shared across targets. Existing C3 curves supply reaction, aim, expected hit
size and effective landed-hit interval; no complete winner is rolled in advance.
Acquisition samples timing noise once in ascending player-ID order; reaction is clamped
to at least one millisecond. Retain a visible target; only losing it or its death frees the
target slot. Reacquisition/target changes pay reaction and aim again and cannot bypass
weapon cooldown. Intelligent switching, turning and retreat choices remain F1.

Movement and geometry update once per 100-ms tick. Firing deadlines within that tick
are processed in chronological order, then ascending shooter ID on exact ties; this
is deterministic serial execution, not parallelism. Recheck living state and directed
sight before applying damage. A death immediately cancels the victim's pending fire
and all targeting of that victim. Retarget after a firing-time death on the next tick; sight loss detected at the start
of a tick may select another visible target immediately, with fresh acquisition delay.
A firing quantum represents
one expected landed hit, with miss cost in its interval (the existing C3 approximation),
not ballistic bullet simulation. Health persists after contact ends. The atomic duel
winner/partial-damage cap is no longer used for live rounds.

A trade becomes an actual later kill of a recent teammate's killer (five-second window),
not an immediate recursive engagement or bonus attack. Existing DuelModel.resolve and
Trade standalone helpers remain benchmarks; their old automatic trade expectation buffs
do not apply to the new round scheduler. Results and event hashes intentionally change.
Combat activity carries a tick and within-tick offset; existing damage/kill export times
remain tick-granular, with event ordinal preserving the exact emission order.

Smoke spam remains H: explicitly target an uncertain area using beliefs, independently
of direct visual target lock. This milestone only adds interruptible direct fire and
keeps dynamic sight blockers rechecked. Viewer phase/target overlays describe ground
truth and are labeled separately from E5 belief observations.


**Implementation and validation:** `RoundDriver` is the movement/facing seam, implemented
by the existing PlaceholderAi and viewer-only CombatLab scripts. The lab uses ten named
players with unused teammates in enclosed rooms; fixed baseline skills (Consistency 100)
and a shared Glock make the seed-42 wounded escape and support arrival easy to inspect.
These scripts demonstrate mechanics, not completed F1 tactical intelligence. Phase and
target snapshots are immutable; CombatActivity adds acquisition/end/firing events.
All living visible enemies receive fresh sight each tick; target acquisition triggers
one comms relay, rather than repeatedly flooding the queue while holding a target.
Acquisition and comms-recipient RNG order are sorted by player ID. The `F0-v1` scenario
fingerprint distinguishes the new round policy from historical results. Physical shots
remain unavailable to neutral export: expected-hit quanta must not be counted as shots.

Headless tests cover clean/wounded retreat, dynamic sight interruption, reacquisition,
shared cooldown, support before death, exact firing-time tie cancellation, roster-order
invariance, damage conservation and live/batch event-hash equality. Desktop smoke checks
exercise both demonstrations alongside playback, reset and the existing E5 perspective.


**Documentation audit:** The D6 reference contract now distinguishes F0 movement/timing
from historical C5 assumptions, and explains why analytical hit activity cannot supply
physical shot counts. Scheduler deadlines/cancellation, immutable snapshots, driver
requirements and viewer helpers have Javadocs. An explicit documented BeliefState
constructor preserves its previous default-constructor behavior and clears the existing
Javadoc warning. The live log associates subsequent damage/death with the known firing
offset; neutral export remains tick-granular.


---

## 2026-09-09 — Viewer map and weapon dropdowns

Map choices come from a build-generated, sorted index of all `data/maps/*.json`
files, and all those maps are bundled. A resource index works inside installed JARs
without relying on the working directory or hardcoding map names. Map menu labels use
filenames rather than internal mapId, so an editor file such as Map1.json with an
internal `untitled` ID stays recognizable. Open map adds external JSON files to the
same menu. Validation happens on load, so an incomplete map does not block startup.

Weapon choices include the full catalog with readable names and stable IDs; the
selected weapon is passed into the actual scenario for every player. Labs retain their
required combat_lab geometry and default to Glock-18, but allow weapon experiments.
Switching back to standard restores its prior selections; Reset replays the loaded
scenario rather than unapplied dropdown edits. No engine behavior changed.

---

## 2026-09-09 — F1, staged: knowledge-based facing/turn-timing before the full Action-Set

**Decision:** Implement only a slice of F1 now: `KnowledgeBasedFacing` (a `RoundDriver`
decorator) replaces `PlaceholderAi`'s movement-derived facing with target-then-belief-
then-fallback priority and explicit turn-rate-limited turn-timing, and `DisengageAi` (a
second decorator) adds exactly one small reflexive action — retreating one zone back
when health drops below `DISENGAGE_HEALTH_FRACTION` (0.4), never to spawn, never
resetting once triggered. The full F1 Action-Set (`Hold`, `Peek`, `Rotate`, `Push`,
`Fallback`, `Trade`, `Reposition`, `Plant`, `Defuse`, `PickupBomb`) and its utility
scoring remain open for F2+.

**Alternatives considered:** (1) facing-only, no new action at all; (2) implement the
full Action-Set at once with a hand-rolled priority rule instead of F2's proper utility
scoring; (3) facing first, then exactly one small new action. Option 3 was chosen (user
approved) as the smallest slice that's still genuinely useful, retiring `CombatLab`'s own
documented gap ("keeps gaze independent of movement so backing away does not imply
turning around") without walking into F4's flip-flop trap that jumping straight to
multi-action selection would hit.

**Naming:** the reflex is `DisengageAi`, not `FallbackAi`. The user explicitly rejected
an earlier draft that retreated to spawn: "fallback shouldn't be to spawn. just back to
break the sideline (falling back out of a zone or smth should be a gamesense decision
not a fight mechanic (like not giving up map control without reason))." Abandoning a
zone/lane entirely is F1's real `Fallback(zone)` Action-Set item, and needs F2's utility
scoring (or at least a real tactical evaluation) to be more than a guess — reserving the
name avoids conflating the two. `DisengageAi` only ever retreats to the player's own
immediately-previous zone (tracked independently, mirroring but not depending on
`RoundSimulator.detectFootsteps`'s zone-transition detection), triggers once per player
per round (health only decreases within a round, so this can't flip-flop without F4), and
does nothing if the player has no zone history yet.

**Turn-timing simplification:** facing moves toward its desired target by at most
`TURN_DEGREES_PER_SECOND` (placeholder 360, i.e. a half-second 180° turn) per tick,
rather than modeling a separate "notice the threat" reaction delay before turning starts.
The turn-rate cap alone already prevents an instant snap, which is enough for this slice;
a two-phase reaction+turn latency is deferred.

**Supporting engine changes:** `RoundSimulator.currentTick()` and
`GridMap.zoneCenter(ZoneId)` (the latter shared with E5's viewer belief-overlay, which
now delegates to it instead of duplicating the "average of a zone's walkable cells"
logic). `KnowledgeBasedFacing` needs the owning `RoundSimulator` (for
`combatStatusOf`/`beliefStateOf`) but `RoundSimulator`'s constructor needs a fully-built
driver — resolved with two-phase construction (`attachSimulator(RoundSimulator)` called
once after both are built).

**A real bug this surfaced, and its fix:** `PlaceholderAi.ensurePath` used a one-shot
`pathAssigned` flag, set once at round start and never revisited. Once `DisengageAi`
started calling `Mover.followPath` directly mid-round, any player who ever fell below
the health threshold was left stranded forever — `PlaceholderAi` never noticed the
reroute and never sent them back toward their site. Fixed by keying `ensurePath` off
`Mover.isMoving()` instead: a path is (re-)issued any time the player isn't currently
moving, so movement resumes automatically once an external reroute (a disengage, or any
future decorator) finishes. Confirmed by the F0/F1 `batch:run` before/after check
(below) and by `DisengageAiTest`.

**Fingerprint:** `Scenario.fingerprint()` bumped `F0-v1` → `F1-v1` with
`facing=knowledge-based;disengage=one-shot-previous-zone` tags, following F0's own
precedent — this changes round outcomes the same way F0's bump documented.

**A dramatic, expected batch-statistics shift:** The `batch:run --n 200 --seed 42`
before/after check (this codebase's standard F-block sanity gate) went from A winning
100% with a 100% plant rate and ~47s average rounds, to B winning 100% with a 0% plant
rate and every single round hitting the exact 115s time limit. Traced with a
tick-by-tick harness: the T bomb carrier in the default scenario dies at tick 16,
nowhere near either site. This is not a bug — before F1, a `HOLD` defender's facing was
frozen at its initial value forever (pure movement-direction derivation), so a rusher
approaching from any angle outside that frozen cone was effectively invisible to them; a
CT holding a site was a free kill from the side or rear. Now that defenders correctly
turn toward footstep/gunfire sound (F1's actual point), and `PlaceholderAi`'s rush path
is identical and un-disguised every single seed (pure positional command cycling, no
RNG, no deception), the predictable straight-line rush essentially never survives the
approach. Neither side gets fully eliminated either, since `HOLD` players on both sides
never engage at all, which is why every round hits the exact time limit. This is the
same category of finding as the AWP scope-in fix above: a real correctness fix in the
model exposes that the old aggregate numbers were themselves an artifact of the bug it
fixed, not a target to preserve. Per this project's standing calibration split, tuning
`PlaceholderAi`'s rush behavior or these new placeholder constants
(`DISENGAGE_HEALTH_FRACTION`, `TURN_DEGREES_PER_SECOND`) against real win-rate targets
is explicit D6/G3 work, not something to backfill here.

**Test symmetry cost:** `ComparisonTest.teamLabelsDoNotChangeSideTactics` previously
asserted bit-for-bit physical equality of every round under an A/B relabeling.
`RoundSimulator`'s acquisition/fire scheduler already tie-breaks by ascending
`PlayerId` (documented since F0), and which side ends up holding the low IDs is a
byproduct of team-label assignment, not of side — harmless before F1, since nothing
outside combat itself consumed that tie-break. `KnowledgeBasedFacing` now feeds it back
into movement and sight, so a relabeling that swaps which side holds the low IDs can
cascade into a fully different round. Same-seed-same-scenario determinism is untouched;
only this secondary cross-scenario mirror check had to weaken, from exact per-round
equality to aggregate win-rate parity (`n = 2000`, 5-percentage-point tolerance — the
actual gap measured 0.3pp) per this project's existing win-rate standard-error framing
(`data/reference/README.md`).

---

## 2026-09-09 — F1, completed: the full Action-Set via a fixed-priority `TacticalAi`

**Decision:** Implement the rest of roadmap F1 — `Hold`, `Peek`, `Rotate(zone)`,
`Push(zone)`, `Fallback`, `Trade(mate)`, `Reposition`, `Plant`, `Defuse`, `PickupBomb` —
as a new `engine.ai.TacticalAi` (`RoundDriver`), replacing `PlaceholderAi` and F1-stage-1's
`DisengageAi` in production. Each action is a tiny record (`engine.ai`, one file each,
matching `BombState`'s own `Carried`/`Dropped`/... convention). Decisions are made by a
fixed-priority heuristic chain, not real utility scoring — F2 ("Considerations mit
Response-Kurven, Gewichte aus JSON") doesn't exist yet, and building a "lite" utility
scorer now would just be reinventing F2's own design work ahead of time. A chosen action
is held for `TacticalAi.COMMIT_TICKS` (placeholder 30) before being reconsidered, unless
a strong trigger (damage taken, a newly-acquired combat target, a bomb-state change, or
a fresh `DEATH_INFO` belief) forces an earlier re-evaluation — a minimal, hardcoded
stand-in for F4's real hysteresis framework, built specifically because the roadmap's own
"Praktische Falle" note warns that switching actions with no commitment at all causes
constant flip-flopping.

**`PlaceholderAi` is not retired.** It stays exactly as it was — a deliberately-dumb,
widely-used test fixture (`RoundSimulatorTest`, `RoundTelemetryTest`, `PlaceholderAiTest`,
`RoundDemo`) for exercising combat mechanics independent of tactical intelligence.
`DisengageAi` (F1-stage-1's own one-shot reflex), by contrast, only ever had two
consumers (production wiring, and its own test) and is fully superseded: its exact
"retreat one zone back, never spawn" behavior is now `TacticalAi`'s `Fallback` action,
promoted from a one-shot flag into a real (still commit-windowed) decision — literally
what the name was reserved for. `DisengageAi.java` and `DisengageAiTest.java` are
deleted.

**Two engine gaps this closes, both previously flagged as deliberately unwired:**
`BeliefState.stillUnaccounted` (added in E4, explicitly documented as "reserved for F1's
peek/aggression decision, which doesn't exist yet") now drives `Peek`'s trigger directly.
`Perception.recordDeath`'s `DEATH_INFO` belief (E2) now drives `Trade` directly — a
teammate's death already gives every surviving teammate a belief about the killer's
zone for free; `Trade` just decides to act on it. Neither needed new engine-perception
plumbing, only a consumer.

**New engine infrastructure:** `GridMap.zoneNeighbors(ZoneId)` — a zone-adjacency graph,
computed once at load time (bundled maps are small; eager beats lazy-with-invalidation
here) by scanning every cell's east/south 4-directional neighbor for a zone boundary.
Nothing in this engine tracked zone adjacency before this (flagged as a known,
deliberately-deferred gap in `SoundPropagation`'s and `Comms`'s own class docs, going
back to E1/E2) — `Peek` is the first consumer, picking which neighboring zone to look
into.

**Three real bugs found during implementation, all caught by re-running the batch
sanity check mid-implementation rather than only at the end** (per this project's own
established practice — see the F1-stage-1 entry above and the verification-rigor
lesson it produced):

1. `TacticalAi` initially never called `Mover#advanceOneTick()` at all — it only ever
   assigned paths via `followPath`. Nobody moved a single unit in a full batch run.
   Fixed by calling it once per living player per tick, matching `PlaceholderAi`'s own
   pattern.
2. A freshly-committed action was silently ignored if the player happened to already be
   mid-path from the *previous* action, because the movement executors checked
   `Mover#isMoving()` before ever assigning a new path — a guard meant to avoid
   redundant re-pathing of an *unchanged* action, but it also blocked a genuinely new
   one from taking effect. Fixed by threading a `justCommitted` flag through every
   executor: a fresh commit always redirects; a continuing action only re-paths if not
   already moving.
3. `chooseAction`'s `Plant`/`Defuse` conditions only matched the terminal `Carried`/
   `Planted` states, not the in-progress `Planting`/`Defusing` ones. The instant a plant
   or defuse actually started, that state transition fired the bomb-state-change strong
   trigger, `chooseAction` re-ran, the condition no longer matched (now `Planting`, not
   `Carried`), and the planter/defuser abandoned the action mid-attempt — wandering off
   via whatever the chain picked next (usually `Peek`). The plant/defuse itself still
   technically completed regardless (`Bomb#advanceOneTick` counts down independent of
   what the AI does), but the visible behavior was wrong, and a `Peek`/`Reposition`
   detour taken this way could get stuck behind their own re-trigger cooldowns for a
   long time with nothing to interrupt it. Fixed by matching "I'm carrying it *or* I'm
   the one currently planting/defusing it".

A fourth issue was a genuine design gap, not a one-line bug: `Peek` and `Reposition`
were originally reachable at any time, including while a player was still mid-approach
to their real objective — so a player could get diverted into a peek or a cosmetic
reposition (each gated behind its own tens-of-ticks cooldown) before ever reaching or
holding the site they were actually supposed to push or hold. Fixed by gating both on
`atObjective` (the player's current zone already equals their assigned objective) —
peeking and repositioning are things you do *from* a held position, not detours on the
way to one.

**Fingerprint:** `Scenario.fingerprint()` bumped `F1-v1` → `F1-v2` with
`decision=tactical-ai;actions=full-set;commit=30-ticks` tags.

**Batch sanity check, before/after (`--n 200 --seed 42`):** F1-stage-1 had left the
scenario at a 0% plant rate with every round hitting the exact 115s time limit (see that
entry above). With the full Action-Set — `PickupBomb` recovering a dropped bomb,
`Trade`/`Rotate` giving attackers a reason to regroup or redirect instead of dying
one-by-one on a fixed path — rounds now resolve in a few seconds on average (mean ~5s),
mostly by elimination, with plants happening in a small fraction of rounds (~2%) rather
than never. This is reported as a data point, not tuned toward: `PlaceholderAi`'s rush
is still a fixed, undisguised path, `TacticalAi`'s decisions are still a placeholder
heuristic chain rather than real utility scoring, and none of the new constants
(`COMMIT_TICKS`, `PEEK_*`, `ROTATE_CONFIDENCE_THRESHOLD`, ...) are calibrated — per this
project's standing split, that's explicit D6/G3 work once real reference data exists,
not something to backfill here by adjusting constants until a number looks better.

---

## 2026-09-09 — Enforcing the Plant/Defuse move-and-fire lock at the engine level

**Decision:** Add `RoundState.isImmobilized(PlayerId)` — `true` while that player is the
active planter (`Planting`) or defuser (`Defusing`). `RoundSimulator.advanceCombat()`
now excludes an immobilized player from acquiring or firing (an existing contact ends
the same way sight loss already does), while leaving them fully visible and killable —
death is what actually interrupts a plant/defuse, already handled by
`handleDeathFallout`. `TacticalAi` skips an immobilized player entirely: no decision, no
movement, not even under a strong trigger (e.g. damage, which would otherwise force an
immediate `Fallback`).

**Why this wasn't already true:** nothing previously checked planting/defusing state in
combat at all. A planter looked stationary only because `TacticalAi.pursuePlant` simply
never reissues a path once already on-site — an AI-behavior accident, not an enforced
rule. A different or buggy driver could have freely moved a "planting" player, and
nothing stopped a planter from also fighting back mid-animation. Caught by the user
directly, in the course of a design discussion about F2: real CS locks you out of both
moving and shooting during either animation, and that's a real mechanic gap, not a
detail.

**This surfaced a modeling error in the same conversation, worth recording alongside
it:** F1's `TacticalAi` had treated `Plant`/`Defuse`/`PickupBomb` as automatic once
eligible — "always do this the instant you can" — rather than as genuine tactical
decisions. The user's counter-examples are the actual CS decision space: fake-defusing
to bait a peek instead of eating the fixed defuse time; clearing a site before
committing to a 4-second-plus immobile plant; not grabbing a dropped bomb just because
you're nearest to it, if you're about to lurk alone and taking it away from your team's
actual push is strictly worse. The fix isn't in this commit (that's F2's job once
designed) but the framing is now corrected: eligibility (can I do this at all) stays a
hard boolean gate, but *whether to prioritize it over other eligible options* has to be
a scored decision like everything else once real utility scoring exists — not an
automatic win the instant it's legal.

**Numbers checked against the user directly, both kept as-is:** plant duration stays
3.2s / 32 ticks (`RoundRules.DEFAULT_PLANT_TICKS`) — the existing "commonly cited CS
value" was correct, not the 4s first suggested. A 5s (with kit) vs 10s (no kit) defuse
split needs a per-player kit flag; deliberately not added now — the existing
`RoundRules` doc already reserves any kit/economy concept for Block J, and a half-built
kit flag with nothing else around it would be exactly the kind of premature concept this
project avoids elsewhere (see `Attributes`' own "an attribute exists only if a mechanic
reads it and a statistic shows it" rule). Defuse stays a flat 10s for everyone until
real economy exists.

**Tests:** `RoundSimulatorTest.immobilizedPlanterCannotFireAndDisengagesFromAnActiveTarget`
— a planter with an active contact disengages the instant planting starts and never
reacquires while `Planting` persists, even with the enemy still visible; re-acquires
immediately once `Planted`. `TacticalAiTest.immobilizedPlayerIsSkippedEntirelyEvenUnderAStrongTrigger`
— an immobilized carrier's position is provably untouched across a tick where damage
would otherwise force an immediate `Fallback`.

---

## 2026-09-09 — F2 Approach B: Considerations + JSON weights, all ten actions scored

**Decision:** Implemented Approach B, as chosen by the user after a two-approach
comparison: a Consideration's response-curve *shape* stays hardcoded Java (mirroring
`engine.combat.DuelModel`'s own hardcoded curve constants — same "calibration constants
nobody can tune correctly before real reference data exists" reasoning as the
2026-09-07 entry), while its *weight* per action is external JSON
(`data/ai_weights.json`), mirroring `weapons.json`/`WeaponCatalogLoader`'s existing
schema conventions (`schemaVersion`/`revision`/`metadata`, `engine.data.JsonParser`
reuse, unknown-field rejection). `AiWeightsLoader` additionally validates every action
and consideration name in the JSON against `ConsiderationRegistry` — a typo is a load-
time `IllegalArgumentException`, not a silently-ignored 0 weight.

Twelve `Consideration`s were added (`HealthConfidence`/`HealthUrgency` as an explicit
inverse pair, `DistanceConfidence`, `TeamBalance`, `InformationUrgency`, `BeliefMatch`,
`ThreatAbsence`, `FuseUrgency`, `TeammatesCovering`, `TeamCommitment`,
`RepositionBoredom`), each a small 0–1 "higher is better for this action" formula —
never a negated weight on something else, so a low-is-good raw signal (e.g. "enemies
still unaccounted for, for `Defuse`") gets its own higher-is-better Consideration
(`ThreatAbsence`) instead. `ConsiderationRegistry` is the static, shared source of truth
for which Considerations apply to which of the ten actions, used both by
`TacticalAi.score()` and by `AiWeightsLoader`'s validation.

Scoring combines a candidate's applicable Considerations via a **weighted geometric
mean** (`exp(Σ weight·ln(clamp(factor, MIN_FACTOR, 1.0)) / Σweight)`, `MIN_FACTOR =
0.1`): a single near-zero factor drags the whole score down instead of being diluted
away by an arithmetic average, and the floor keeps one weak-but-nonzero-weighted
Consideration from reading as a full disqualification. `candidatesFor` still hard-gates
*eligibility* exactly as F1 did (can't plant without the bomb, can't defuse without a
planted bomb, `PickupBomb` only for the tick's designated nearest carrier candidate) —
that part of the user's correction was never in dispute. What changed is that
`Plant`/`Defuse`/`PickupBomb` are no longer automatic wins the instant they're eligible:
they're scored candidates like everything else, exactly as the user insisted ("should I
defuse now or fake-defuse and fight; should I pick the bomb up from spawn or leave it
for my team — it is all judgement").

**Rotate becomes a relabel, not a scored candidate.** Once `Push(A)`/`Push(B)` (or
`Hold(A)`/`Hold(B)`) compete directly on score every cycle, a separately-scored "should
I switch sites" judgment would double-count that same decision. `Rotate` is now applied
post-hoc in `relabelIfSwitchingSites`: if the winning zone-based candidate differs from
the player's previously-committed site (tracked via `lastSiteChoice`), the *same* action
is relabeled `Rotate(zone)` for logging/testing; execution is identical either way (the
new `ZoneObjective` marker interface, implemented by `Push`/`Hold`/`Rotate`/
`Fallback`/`Trade`, is what lets zone-based Considerations like `DistanceConfidence` and
`TeamBalance` operate generically across all of them).

**A real production bug, not just a test artifact, was caught and fixed during this
work:** with all candidates enumerated, ties (common whenever several actions score
near-identically, e.g. a clean scenario with nothing threatening) are broken by
enumeration order (`candidateScore > bestScore`, strict `>`, first-enumerated wins —
still fully deterministic, no RNG). `candidatesFor` originally enumerated
`Fallback`/`Trade` *before* `Push`/`Hold`, so a real but stale zone-history entry (e.g.
left over from a legitimate `Peek` round-trip) could make `Fallback` spuriously eligible
and win a tie against `Push`/`Hold` on a healthy player who should never have retreated.
Fixed by reordering `candidatesFor` so `Push`/`Hold` are enumerated first: a tie should
favor the safe default (stay put / keep pushing) over something as disruptive as
`Fallback` actually moving the player, which now needs a real, positive score to win —
not just a bare eligibility check plus enumeration order. Found via a live-run debug
harness while chasing an unexpected mid-round position shift; see
`peekWinsWithNoInformationAndReturnsToTheSite` for the regression test.

**Fingerprint:** `Scenario.fingerprint()` bumped `F1-v2` → `F2-v1`
(`decision=scored-considerations`), and now also appends `Inputs.aiWeights("")`'s own
content so a weights-file change is fingerprint-visible, matching how map/weapon content
is already folded in.

**Batch sanity check, before/after (`--n 200 --seed 42`):** F1-complete's fixed priority
chain had produced a lopsided ~83%/17% win split. With all ten actions genuinely
competing on score — `Push`/`Hold` site choice now emergent via `TeamBalance` instead of
fixed-alternating, `Plant`/`Defuse`/`PickupBomb` no longer automatic wins — the same
scenario now resolves roughly balanced: A 48.0% / B 52.0% (95% CI overlapping), plant
rate 5.5%/0%, duration mean 20.4s (p50 4.2s, p90/max 115.0s). Reported as a data point
per this project's standing practice, not tuned toward: the weights in
`ai_weights.json` are explicitly unsourced starting guesses (see the file's own
`metadata.verification`), pending Block D6/G3 calibration against real reference data.

**Tests:** `ConsiderationsTest` — one direct `score()` test per Consideration, isolated
from `TacticalAi`'s multi-tick decision timing. `TacticalAiTest` — rewritten around
`headToHead(favoredAction, favoredConsideration, competingAction, competingConsideration)`
(all other action/consideration weight pairs zeroed, so the outcome isolates exactly one
Consideration's effect), covering: `PickupBomb` losing to a nearby default when the
player is about to lurk alone (`TeamCommitment`); `Defuse` winning when the site reads
clear and losing when a threat belief exists (`ThreatAbsence`) — constructed via direct
`RoundState` API calls to avoid a sight-belief being auto-recorded by proximity; `Trade`
winning on a fresh death-info belief; `Rotate` only appearing when the winning zone
actually differs from the previously-committed site, `Push`/`Hold` otherwise; the
Fallback-enumeration-order regression above; and the immobilization/strong-trigger
behavior from the prior entry, unchanged and re-verified under real scoring.

---

## 2026-09-09 — F3: additive Gaussian noise on the final score, not per-Consideration or softmax

**Decision:** `TacticalAi.score()` adds one `Rng.nextGaussian() * sigma` draw on top of
the deterministic weighted-geometric-mean value, exactly the shape
`engine.combat.DuelModel.resolve` already uses for duel timing
(`base + rng.nextGaussian() * sigma(...)`). `sigma` (`TacticalAi.scoreNoiseSigma`) folds
in three factors: `Consistency` sets the baseline via the same curve shape as
`DuelModel.sigma` (own constants — the score scale, roughly `MIN_FACTOR`–1.0, has
nothing to do with duel timing's millisecond scale); `GameSense` scales that baseline
down further, to `GAME_SENSE_NOISE_FLOOR` (0.4) of it at `GameSense = 100`; and a
pressure proxy (`TacticalAi.pressureOf`) adds a flat extra term on top.

**Alternatives considered:**
1. Noise on individual `Consideration` factors instead of the final score (e.g.
   `BeliefMatch`, `ThreatAbsence`) — more mechanistically realistic (ties noise to a
   specific misread rather than a generic "misjudged the option"), but multiplies RNG
   draws per decision several-fold, compounds nonlinearly through the geometric mean per
   action differently, and makes the DoD's "GameSense 50 vs 90 measurable, sensibly-
   directed winrate delta" much harder to validate (which of several perturbed factors
   caused a given pick, when it misbehaves). Also a bigger `ai/`-internals change than
   this roadmap item's own scope calls for.
2. Softmax/probabilistic selection over the deterministic scores instead of noised
   argmax — cheapest in RNG draws (one categorical draw per decision instead of one
   Gaussian per candidate), and a legitimate classic Utility-AI technique. Rejected
   because it forks the engine's noise vocabulary in two: `DuelModel` already committed
   to additive-Gaussian, and a softmax temperature has no natural relationship to that
   scale or to the roadmap's own `σ_base + pressure × slope(Composure)` formula (1.8) —
   wiring `Composure` in later (Block G/J) would mean deriving a second pressure-response
   curve from scratch instead of reusing the first.

**Rationale for the winner:** the roadmap's own wording for `GameSense` (1.8) is
literally "Rauschen auf Utility-Scores" — additive score noise is what's specified, not
implied. Reusing `DuelModel`'s exact `base + gaussian*sigma` shape keeps the engine to
one noise vocabulary a human can hold in their head (CLAUDE.md), and the Composure
hookup later is a one-line change to `scoreNoiseSigma` (swap the flat
`PRESSURE_SIGMA_SLOPE` constant for `pressure * slope(Composure)`), not a new mechanism.

**Pressure proxy, before `Composure` exists:** the roadmap's own example list for what
should drive `Druck` is "Clutch-Situation (1vX), Rundenwichtigkeit (Matchpoint,
Verlängerung), Turnierstufe/LAN, Punktestand" (1.8) — everything past the first needs
match-level score/round-importance state that doesn't exist before Block J, and
`Composure` itself isn't unlocked until Block G/J either. `pressureOf` implements only
the first: `max(0, (livingEnemies - livingOwnTeam) / livingEnemies)`, in `[0, 1)`. Swap
target for the real Composure-modulated pressure term once G/J lands.

**A real interaction with F2's own tie-break fix was found and worked through, not
patched over.** F2's entry above documents a deliberate fix: an exact-value tie between
two candidates (common — e.g. `Push(A_SITE)` and `Push(B_SITE)` both genuinely
uncommitted at round start, or two zero-weighted actions both floored at `MIN_FACTOR`)
was broken by enumeration order, so the safe default reliably won over something
disruptive. Once every candidate gets its own independent noise draw, an *exact* tie
essentially never survives noise unperturbed — it becomes a per-seed coin flip between
the tied candidates instead of a deterministic enumeration-order pick. This is judged
intentional, not a regression: once real decision noise exists, "which of two genuinely
equally-attractive options wins" is exactly the kind of call noise is supposed to be
allowed to unsettle — a human player facing a truly symmetric choice doesn't reliably
break it the same way every time either. It surfaced as three `TacticalAiTest` failures
(caught by the full suite, not assumed away): two players independently timing-diverged
to different bomb sites on a zero-signal first decision before the bomb even dropped
(`pickupBombPrefersATeammateWithBetterCommitment` — fixed by making the nearer,
lower-player-ID teammate evaluate *before* the other one physically moves within the
same tick, so `TeamCommitment` reads real pre-movement adjacency instead of an
accidental enumeration-order artifact); a `Push`/`Push` site tie no longer reliably
converging both players onto the same site first, breaking a later `Rotate`-relabel
demonstration that depended on it (`rotateRelabelsOnlyWhenTheWinningSiteActuallyChanges`
— fixed with a small `distanceConfidence` tiebreak weight alongside the test's dominant
`teamBalance` one, so the *initial* site choice is a real, noise-dominating gap instead
of a mathematical tie, while the later teamBalance-driven switch this test actually
exercises is untouched); and a mid-`Peek`-return player's `Hold(A)`/`Hold(B)`
re-evaluation (while physically off-site, so `Peek` itself isn't even a candidate) no
longer reliably returning to the original site
(`peekWinsWithNoInformationAndReturnsToTheSite` — same fix, a small `distanceConfidence`
weight on `Hold`, since the player is always physically nearer the site it started at
and is returning to). A new `TacticalAiTest` helper,
`weightsFavoringWithTiebreak(favoredAction, favoredConsideration, tiebreakAction,
tiebreakConsideration, tiebreakWeight)`, documents this pattern for future tests that
need one specific side of an exact tie, as distinct from
`fallbackDoesNotWinATieOverTheSafeDefault`-style tests that cover the tie-break behavior
itself.

**Fingerprint:** `Scenario.fingerprint()` bumped `F2-v1` → `F3-v1`
(`decision=scored-considerations-with-noise`).

**Batch sanity check, before/after (`--n 200 --seed 42`):** F2's roughly balanced A
48.0% / B 52.0% (plant 5.5%/0%, duration mean 20.4s) moves to A 40.5% / B 59.5% (plant
5.0%/0%, duration mean 17.6s) once decision noise is added on top of the same
`ai_weights.json`. Reported as a data point, not tuned toward — same standing practice
as every prior block, and expected: `Consistency = 50`/`GameSense = 50` for both default
rosters means both sides carry real, un-calibrated decision noise now, not a value
judgment about which side that noise happens to favor at these placeholder weights.

**DoD check (roadmap F3: "`GameSense` 50 vs. 90 ergibt einen messbaren, sinnvoll
gerichteten Winrate-Unterschied"):** `--sweep GAME_SENSE --from 50 --to 90 --step 40 --n
300 --seed 42` (team A only, team B fixed at 50): A's win rate moves from 47.0% [95% CI
41.4–52.6%] at `GameSense = 50` to 58.3% [52.7–63.8%] at `GameSense = 90` — barely-
overlapping CIs, a real and correctly-directed 11.3-point swing (higher `GameSense` both
sharpens combat via C3 and quiets decision noise via F3; this sweep measures their
combined effect, which is what the DoD asks for). Round-log plausibility (the DoD's
other check, "20 zufällige Runden durchliest") wasn't done as a literal manual read this
round either, matching F1/F2's own practice of leaning on batch statistics as the
primary verification signal for a placeholder-weights, pre-calibration stage.

**Tests:** all three affected `TacticalAiTest` scenarios fixed as described above (root-
caused via a temporary scratch reproduction harness and a per-candidate score debug
print, not guessed at); the rest of the 245-test engine suite, plus `batch`/`viewer`,
pass unchanged.

---

## 2026-09-09 — F4: score-margin hysteresis, not adaptive duration or K-confirmations

**Decision:** `TacticalAi.chooseAction` adds a fixed `STICKY_BONUS` (0.15) to whichever
candidate's score matches the player's currently-committed action
(`TacticalAi.isCurrentCommitment`) before comparing — a challenger has to clear the
incumbent by more than that margin to win, not just edge past it on a fresh F3 noise
draw. `COMMIT_TICKS` (30, F1's original flat placeholder) and the fixed strong-trigger
list are untouched; F4 only changes *how* a reconsideration is decided once it happens,
not *when* one happens.

**Why this was needed, measured first:** F3 (previous entry) gave every reconsideration
independent per-candidate noise. On 500 `arena_01` rounds at default attributes
(`GameSense = 50`, `Consistency = 50`), only 4.4% of non-trigger reconsiderations
actually changed the chosen action — the existing 30-tick window already absorbed most
of F3's noise there. At `GameSense = 10, Consistency = 10` (this project's own worst
case, and exactly the population the roadmap's D4 sweep is meant to show meaningfully
*worse* decisions for), that jumped to 49.3%: roughly half of all "stable"
reconsiderations were pure coin flips between near-tied candidates, not situational
responses. This was measured with temporary debug counters in `TacticalAi` (removed
before this change landed), not assumed from reading the code.

**Alternatives considered (user comparison, three options plus a recommendation):**
1. **Adaptive commit duration** — replace the flat `COMMIT_TICKS` with one computed from
   how decisively the previous choice won (a landslide gets a long hold, a narrow win
   gets an even longer one, specifically because narrow wins are the ones that flip).
   Smallest diff from what already existed, and cheapest at batch scale (confident
   decisions get reconsidered *less* often). Rejected as the primary fix because it only
   delays the problem: whenever the window does eventually expire, the decision is still
   made via naked noisy argmax with no stickiness at that moment, so a persistent
   near-tie can still flip once the (longer) window runs out.
2. **K-consecutive-confirmations** — track a separate "pending challenger" that must win
   several reconsiderations in a row before actually taking over. Statistically the most
   robust against one-off noise spikes without a hand-tuned score margin, and gives a
   nice "reconsidering..." state for round logs/viewer. Rejected: needs new per-player
   state (pending candidate + counter, reset logic) and stacks latency *on top of* the
   existing window (K reconsiderations × 30 ticks before a real switch lands, unless the
   window itself shrinks too) — more moving parts than the problem needs, and mapping a
   0–100 `Discipline` attribute onto an integer confirmation count later is awkward
   compared to a continuous score-space bonus.
3. **Score-margin hysteresis (chosen)** — fixes the actual comparison directly (the
   near-tie is what flips, so bias the near-tie), stays cost-neutral (same number of
   `chooseAction` calls as before F4 existed), and gives F6's `Discipline` a one-line
   future hook exactly like F3 did for `Composure`: `STICKY_BONUS` becomes
   `BASE + Discipline-scaled term` once that attribute is unlocked, no new mechanism.
   This is the standard "IAUS momentum" technique from utility-AI game design (Dave
   Mark's Infinite Axis Utility System), not invented for this project.

**Identity across the `Rotate` relabel.** `TacticalAi.isCurrentCommitment` matches
`ZoneObjective` candidates (`Push`/`Hold`/`Rotate`/`Fallback`/`Trade`) purely on
`.zone()`, deliberately across all five types: the committed action is frequently a
`Rotate` (F2's post-hoc relabel, never itself a raw candidate — see the F2 entry above),
while the fresh candidate being compared against it is a raw `Push`/`Hold` from
`candidatesFor`, and "still headed to the same zone" is the same physical commitment no
matter which label either one carries. Every other action type (`Peek`, `Reposition`,
`Plant`, `Defuse`, `PickupBomb`) matches on class alone.

**Bonus magnitude.** 0.15 sits comfortably above a typical player's F3 σ
(`TacticalAi.scoreNoiseSigma`, ≈0.014 at default attributes) while staying below the
kind of real, decisive score gap a genuine situational change produces (F2/F3 entries
above show gaps of 0.25–0.4+ in such cases) — so real changes still win immediately, no
separate trigger list needed for them. Deliberately *not* large enough to fully
stabilize the worst-case roster (σ can reach ≈0.3+ there): F3 exists so low-`GameSense`/
`Consistency` players behave more erratically, and F4 should reduce needless
flip-flopping without erasing that differentiation. Placeholder like every other
constant here, pending D6/G3.

**Fingerprint:** `Scenario.fingerprint()` bumped `F3-v1` → `F4-v1`
(`decision=scored-considerations-with-noise-and-hysteresis`).

**Flip-flop measurement, before/after (same 500-round harness as above):** default
attributes: switch rate 4.4% → 0.52% (flip-backs 0/18, down from 3/46). Worst-case
roster: switch rate 49.3% → 23.2% (flip-backs 4/110, down from 14/240) — more than
halved, and, as expected, not eliminated at the extreme end.

**Batch sanity check, before/after (`--n 200 --seed 42`):** F3's A 40.5% / B 59.5%
(plant 5.0%/0%, duration mean 17.6s) moves to A 31.0% / B 69.0% (plant 7.5%/0%,
duration mean 22.5s). A large swing again, and expected for the same reason the F3
before/after swing was: changing whether/when any player's decision differs at all
diverges the whole downstream simulation trajectory (different movement → different
duel timing → different RNG consumption from that point on), not just the tick where
the difference originates. Reported as a data point, not tuned toward — same standing
practice as every prior block.

**DoD re-check (F3's own DoD, since F4 changes the mechanism it was measured through):**
`--sweep GAME_SENSE --from 50 --to 90 --step 40 --n 300 --seed 42`: A's win rate moves
from 31.7% [95% CI 26.7–37.1%] at `GameSense = 50` to 55.7% [50.0–61.2%] at
`GameSense = 90` — non-overlapping CIs, a 24-point swing, still clearly measurable and
correctly directed after F4.

**Tests:** no existing test needed changes — `STICKY_BONUS` only suppresses switches
that would otherwise have won by a margin smaller than it, and every `TacticalAiTest`
scenario that depends on a specific winner was already built around a real, dominant
score gap (own explicit design goal per the F2/F3 entries above), not a marginal one.
The full engine/batch/viewer suite passes unchanged.

---

## 2026-09-09 — F5: per-player weight bias (`dispositionBias`), not new Considerations or a hard gate

**Decision:** A new `Disposition` record (`engine.core`, three axes — `aggression`,
`independence`, `utilityFocus`, each a signed lean in `[-1, 1]`) attaches to `Player`
alongside `Attributes`, defaulting to `Disposition.NEUTRAL` via a convenience
constructor overload for every caller that doesn't supply one. `TacticalAi.score` no
longer reads `weights` (the shared `data/ai_weights.json` table) directly — every
(action, consideration) weight lookup now goes through the new
`engine.ai.DispositionBias.effectiveWeight`, which biases that shared baseline by the
scored player's `Disposition`. This is the left half of F6's own eventual
`finalWeights = lerp(dispositionBias, roleTarget, effectiveDiscipline)` (roadmap F-B) —
F6 only needs to add the second lerp operand once `Role`/`Discipline` exist, not build
this layer from scratch.

**Alternatives considered (user comparison, three options plus a recommendation):**
1. **Three new `Consideration`s** (`DispositionAggression`/`Independence`/
   `UtilityFocus`), scored and weighted in `ai_weights.json` exactly like the existing
   twelve. Lowest-risk, cheapest, zero new architecture — the recommended option going
   in. Not chosen because it hands F6 nothing: F6's own `lerp(dispositionBias, …)`
   formula needs a per-player weight-bias layer to lerp *into*, and this option leaves
   `weights` as one shared table, meaning F6 would need to build exactly the machinery
   below anyway, on a compressed timeline once Role/Discipline actually land.
2. **Hard candidate-eligibility gate** (e.g. a low-`aggression` player's
   `candidatesFor` never even offers `Push`). Rejected outright: this directly
   contradicts an already-established project rule — see the F2 entry above,
   "eligibility is a hard gate, priority is a judgment call, a trait must not
   auto-disqualify a legal option." A fully passive team could become structurally
   unable to ever approach a site, even when it's obviously the right call (man-
   advantage, bomb about to blow) — a real degenerate-round risk, not just a style
   concern.
3. **Per-player weight bias (chosen)** — matches the roadmap's own formula shape
   directly, and least total future work across F5+F6 combined, at the cost of being
   the larger lift *now*.

**A real algebraic trap, found before it shipped, not after:** the first design drafted
for this was "disposition scales one action's *entire* weight row uniformly" (e.g. every
one of `Push`'s considerations multiplied by the same `aggression`-derived factor).
That has **zero effect** on `TacticalAi.score`'s output: the weighted geometric mean
(`exp(Σ weight·ln(factor) / Σweight)`) is scale-invariant to uniformly scaling every
weight in the sum by the same constant — it cancels between the numerator and
`totalWeight`. The same degenerate case bites even harder whenever an action has only
one nonzero-weight consideration at all (the common case in this project's own
`weightsFavoring`/`headToHead` test-isolation helpers): *any* positive weight on a lone
term produces the identical result, so `DispositionBias`'s effect is invisible in those
tests by construction, not a bug — the real per-cell effect only shows up once an
action's *own* considerations shift relative to each other, or under the real,
multi-consideration `ai_weights.json`. Caught by hand-deriving the math before writing
the mapping, not by a failing test.

**Cell selection — eight, not a full grid.** `DispositionBias` biases a small, curated
set of eight (action, consideration) cells, not every cell for every action: `Push:
distanceConfidence` / `Hold:distanceConfidence` / `Fallback:distanceConfidence` oppose
each other on `aggression` (a push-leaning player's advance is driven more by "am I
close enough," a hold-leaning player's caution less so); `Peek:informationUrgency` /
`Reposition:boredom` (both `+independence`) versus `Trade:beliefMatch` (`-independence`)
— solo-leaning players act on their own initiative more, and divert for a teammate's
death less; `PickupBomb:teamCommitment` / `Defuse:teammatesCovering` (both toward the
support pole, `-utilityFocus`) — a support-leaning player weighs "does this serve the
team" more before fetching the bomb or committing to a defuse. `utilityFocus` reaches
only two cells, deliberately: the current ten-action Action-Set has no explicit
"hunt a duel" action for its "eigene Frags" pole to grab onto. Block H's utility (nade)
decisions, once H4 lands, are a much stronger future home for that axis than anything
available now — flagged as a known, honest limitation rather than forced onto a weak
cell.

**Bounds — `[-1, 1]`, not `[0, 100]`.** Unlike `Attributes` (unipolar skill magnitude,
0–100, matching the roadmap's own "`Aim 85`" style references), each `Disposition` axis
is an explicitly bipolar lean ("Raum nehmen ↔ Raum halten"), where the roadmap's own
"A ↔ B" framing has no natural zero point at either end. A signed `[-1, 1]` range with
`0` as true neutral matches that shape directly and simplifies the bias math (the axis
value plugs straight into `exp(axisValue * STRENGTH)` with the correct sign already
baked in) — this project's own choice, not specified by the roadmap, logged here per
this file's own purpose.

**Bias magnitude.** `STRENGTH = 0.7` (`exp(±0.7)` ≈ a 2×/0.5× swing at a fully-leaned
axis) — same placeholder status as every constant in this codebase, pending D6/G3.

**Fingerprint:** `Scenario.fingerprint()` bumped `F4-v1` → `F5-v1`
(`decision=scored-considerations-with-noise-hysteresis-and-disposition`).

**Verified inert for every existing player.** `Disposition.NEUTRAL` (the default via
`Player`'s 4-arg constructor — every `Roster`-loaded, `PlaceholderAi`-fixture, and
pre-F5-test player) reproduces `score`'s pre-F5 output bit-for-bit: the batch sanity
check (`--n 200 --seed 42`) is **identical to F4's own recorded numbers down to the
decimal** — A 31.0%/B 69.0% (plant 7.5%/0%), duration mean 22.5s (min 2.6s, p50 4.3s,
p90/max 115.0s). Reported as confirmation, not a new data point: this refactor was
designed to be behaviorally inert for today's rosters, and it measurably is. `Roster`/
`data/*.json` roster loading doesn't carry `Disposition` yet — extending it is Block K's
job (real player generation), matching roadmap F-C's own framing ("Direkt relevant für
den Manager-Teil (Block K)... deshalb gehört die Datenstruktur schon in F5" — F5 stands
up the data structure and mechanic, Block K populates it).

**Tests:** `DispositionBiasTest` — direct tests of `effectiveWeight`'s math: `NEUTRAL`
reproduces the base weight exactly; each axis's extreme (`±1`) produces exactly
`exp(±STRENGTH)` on its own cells; a real, nonzero, but non-curated cell
(`Push:healthConfidence`) is untouched even at maximally extreme disposition; a
zero/negative base weight is never turned on by bias. `TacticalAiTest` — one new
behavioral test, `independenceBiasesTradeVsPushOnTheFirstDecision`, satisfying F5's own
DoD directly: two players, identical `Attributes`, only `independence` differing
(`+1` vs. `-1`), same map/weights/fresh death-info belief — the solo-leaning player
picks `Push`, the grouped-leaning player picks `Trade`. Deliberately scored on each
player's *first-ever* decision (no prior committed action) to avoid F4's
`STICKY_BONUS` as a confound, and built with a low-noise `Attributes` profile
(`GameSense = 100, Consistency = 100`) so the ~0.06 disposition-driven score gap sits
comfortably above F3's noise floor (σ ≈ 0.008) instead of racing it — the margin was
hand-derived with `Consideration.score` calls in a throwaway scratch harness before
being written into the real test, the same empirical-first discipline used throughout
F3/F4. The full engine/batch/viewer suite passes unchanged.

---

## 2026-09-09 — F6, redesigned: `RoleRule` candidate rules with a disobedience roll, not a weight-space lerp

**Decision:** F6's initial design (proposed by the assistant: a `Role` enum mapping to a
canonical `Disposition`, lerped with the player's own — reusing F5's `DispositionBias`
unchanged) was rejected by the user before implementation, for two reasons stated
directly: (1) the roster of roles actually needed (Anchor, Entry — on both sides,
Lurker, Support, Rotation, Map Control, plus AWPer/IGL as edge cases) doesn't compress
cleanly onto three `Disposition` axes — too many roles, too fine-grained a distinction
between some of them; (2) a role should read as "core rules for the player this round,"
not "one more vote in the geometric mean" — the user explicitly wants role adherence to
feel like a real tactical instruction, with a personality-driven chance of being ignored,
not a soft nudge on a score.

**The resulting mechanism:** `Role` = a name plus a list of `RoleRule`s. Each rule
either filters the candidate list `TacticalAi.candidatesFor` produces (before any
F2–F5 scoring runs) or adds a `Discipline`-scaled preference bonus to a candidate that
survives (the same "additive bonus before argmax" shape `STICKY_BONUS` already proved
out in F4). Nothing downstream of candidate generation needs to know a role exists —
Considerations, F3's noise, F4's hysteresis, and F5's `DispositionBias` all still run
unmodified on whatever candidate list results.

**The disobedience roll — the user's own explicit requirement, worked into the
mechanism, not bolted onto it after:** a forbidden candidate isn't removed
unconditionally. Every reconsideration, one RNG draw (same shared `Rng`, same
fixed-per-player order as F3's noise) decides whether the rule actually applies this
time:

```
pull = max(0, relevantDispositionAxisValue)
disobeyChance = pull * (FLOOR + (1 - FLOOR) * (1 - effectiveDiscipline/100))
```

Each forbidding `RoleRule` binds to exactly one `DispositionAxis` — whichever axis
actually creates the temptation (an "anchor, don't push" rule binds to `aggression`,
matching the user's own worked example: "an aggressive player even with good discipline
should still occasionally push when told not to — his nature shouldn't be hardcoded out
of him, just lessened by discipline"). `pull = 0` (no natural lean toward the forbidden
action at all) means `disobeyChance = 0` regardless of `Discipline` — there's no nature
to leak through. `FLOOR` (a placeholder, pending D6/G3, same status as every other
constant here) keeps `disobeyChance` strictly positive even at maximum `Discipline` and
maximum `pull` — deliberately never hardcoded to zero, per the user's own framing:
"with low discipline he might ignore the no-push order 8/10 times... with high
discipline maybe 1-2/10, but never zero." Same floor-plus-decay shape as
`scoreNoiseSigma`/`DuelModel.sigma` elsewhere in the engine, not a new kind of formula.

**Why this doesn't reintroduce the hard-gate problem F5 already ruled out.**
`RoleRule` only ever restricts the *tactical/positional* candidate space (which zone to
push/hold, whether to peek) — it never touches the safety-critical eligibility gates
that already exist independent of any role (`Fallback` under real damage, `Plant`/
`Defuse` under bomb-timer pressure). An Anchor forbidden from leaving their zone can
still `Fallback` if they're dying — the role narrows tactical intent, never
self-preservation. And because the disobedience roll is a structural part of every
forbidding rule, not an opt-in extra, no role can make a team structurally incapable of
something: there's always a nonzero chance a naturally-leaning player breaks the
restriction if the situation calls for it. If a future rule genuinely needs to be
non-negotiable (a physical constraint, not a tactical preference), that belongs in the
engine's own hard eligibility gates — never in `RoleRule`, keeping that boundary sharp.

**`Discipline` becomes a real attribute now**, not a forward reference — `Attributes`
gains an eighth field. Given the blast radius (~50 existing `new Attributes(...)` call
sites across combat/perception/AI tests that have nothing to do with roles), a 7-arg
convenience constructor defaulting `discipline` to `50` (neutral, matching `AVERAGE`'s
other axes) keeps every one of them compiling and behaviorally unchanged — the same
overload pattern `Player`'s `Disposition` field used in F5. `discipline` is appended as
the 8th (trailing) canonical parameter, preserving every existing positional call's
meaning for the first seven.

**Scope decisions, made explicitly rather than left implicit:**
- **IGL is out of this system entirely.** It's Block I's own concept (`I3`, its own
  `IglProfile`, team-tactic *selection* rather than individual site *behavior*) — a
  different layer with a different owner, and folding it into `RoleRule` would blur a
  distinction Block I's own I-A section already draws deliberately.
- **AWPer ships with its behavioral half only** (patient, holds sightlines, rotates
  less) — the purchase-priority half needs an economy that doesn't exist before Block J.
  Flagged as an honest gap, not silently faked.
- **Role assignment is external, per round, and needs no new `Player` mutability** —
  since every round already rebuilds its `Player` list fresh (`BatchRunner`/`LiveRound`),
  a `Map<PlayerId, RoleAssignment>` is just one more `TacticalAi` constructor input,
  exactly like `weights` today. F6 doesn't decide which roles a team gets each round —
  that's `I6`'s (IGL-AI) future job; until then batch/viewer/tests supply it directly,
  the same "build the mechanism, feed it externally, let a later block's AI drive the
  input" pattern every block since F1 has used.
- **Catalog is JSON from the start** (`data/roles.json`, `ai_weights.json`'s schema
  conventions) rather than a Java enum — new `RoleRule` *types* are rare and stay code;
  new *roles* are the common case and are data: a name plus a combination of existing
  rule types with their own parameters (which action, which axis, which bonus). Adding
  a role later needs no new Java class.

**Skeleton scope for this change:** one proof role (`Anchor` — forbids rotating to the
other site, governed by `aggression`; prefers holding the assigned site, `Discipline`-
scaled bonus), two reusable `RoleRule` types (`ForbidElsewhereRule`,
`PreferZoneRule`), the JSON loader, and `TacticalAi` wiring. The full role catalog
(Entry on both sides, Lurker, Support, Rotation, Map Control) is deliberately deferred
to a follow-up pass, designed together rather than guessed at in one sitting.

---

## 2026-09-10 — F6 catalog, first pass: `invert`, two more rule types, four more roles

**Decision:** Extended the F6 skeleton with `Entry`, `Clear`, `Lurker`, and `Support` in
`data/roles.json`, plus two new reusable `RoleRule` types (`ForbidRule`,
`PreferActionRule`) and an `invert` field on both forbidding rule types
(`ForbidElsewhereRule`, `ForbidRule`). All three additions were discovered by actually
trying to build the next roles, not planned in advance — the skeleton's own "new roles
are data, new rule types are rare" promise held: two rule types covered four roles.

**Why `invert` was needed — a real gap, not a hypothetical.** `Anchor`'s rule
("forbid `Push`, governed by `AGGRESSION`") reads `pull = max(0, aggression)` directly,
because `AGGRESSION`'s *positive* pole ("Raum nehmen") is the same direction as the
forbidden action. `Lurker`'s rule ("forbid `Trade`") needed the opposite: the temptation
to disobey "don't trade" comes from *low* (negative) `INDEPENDENCE` — a grouped-leaning
player wants to trade for their team, so a naive `max(0, independence)` would have read
exactly backwards, giving disobedience to solo-leaning players who have no urge to trade
at all and near-zero disobedience to the grouped-leaning players who actually do. Fixed
by adding `invert` (default `false`) to both forbid rule types: `pull = max(0, invert ?
-axisValue : axisValue)`. `data/roles.json`'s `Lurker` entry sets
`"axis": "INDEPENDENCE", "invert": true`.

**Why `Trade` specifically forced `ForbidRule`/`PreferActionRule` (the unconditional,
non-zone-relative pair) rather than reusing `ForbidElsewhereRule`/`PreferZoneRule`.**
`Trade` does implement `ZoneObjective` (it targets the believed killer's zone), but that
zone is only known once a teammate actually dies — never at assignment time, unlike an
`Anchor`'s site. `ForbidElsewhereRule`'s "except at the assigned zone" framing and
`PreferZoneRule`'s "bonus at the assigned zone" framing both need a zone fixed in
advance, which `Trade` structurally can't supply. `ForbidRule`/`PreferActionRule` drop
the zone check entirely — same disobedience/Discipline-scaling math, applied to every
candidate of the named action regardless of where it targets. `PreferActionRule` turned
out to generalize further than expected: since it only matches by action name (no
`ZoneObjective` requirement), it also works for `Peek` — not a `ZoneObjective` at all —
letting `Lurker` get a `preferAction Peek` nudge with zero new code.

**New roles, one clean story each:**
- **`Entry`** (`preferZone Push`) and **`Clear`** (`preferZone Hold`) are the same
  pattern on opposite sides — `Push` only exists as a T candidate, `Hold` only as a CT
  one, so one role definition can't serve both; the user's own "we kinda need that on
  CT too when they want to clear something" became two role entries, not one
  side-conditional rule.
- **`Lurker`** (`forbid Trade` inverted on `INDEPENDENCE`, `preferAction Peek`) — doesn't
  trade unless their own grouped-leaning nature overrides it, and leans into gathering
  information independently.
- **`Support`** (`preferAction Trade`) — always ready to trade for a dying teammate,
  wherever it happens. Deliberately minimal for now; a Defuse-covering half was
  considered and dropped as not yet well-justified rather than guessed at.

**Open, flagged rather than decided:**
- **Map Control** is mechanically identical to `Anchor` (`forbidElsewhere Hold` +
  `preferZone Hold`) — the only difference would be which zone a manager assigns (a
  site vs. `MID`). Not added as a separate named role pending the user's call: reuse
  `Anchor` with a different `RoleAssignment.zone`, or give it its own name anyway for
  manager-facing clarity even though the rules are identical.
- **Rotation** needs a target that isn't fixed at assignment time at all (whichever
  site currently needs help most) — a genuinely different rule shape (reading
  `TeamBalance`'s own live value, not a static zone/action bonus) that none of the four
  existing rule types cover. Deferred, not attempted.
- **AWPer**'s purchase-priority half still needs Block J's economy; its behavioral half
  (patient, holds sightlines) wasn't added this pass either, pending a clearer sense of
  which existing considerations it should lean on.

**Verified inert for every existing round**, same check as every prior F-block change:
batch sanity (`--n 200 --seed 42`) identical to the F6 skeleton's own numbers to the
decimal — the new rule types and roles are additive data, unused by any player without
an explicit assignment.

**Tests:** `ForbidRuleTest`/`PreferActionRuleTest` mirror the direct-rule-level style of
their zone-relative siblings, including a dedicated case proving `invert` actually flips
which pole is tempted (`withoutInvertHighIndependenceWouldBeTheTemptedPoleInstead`).
`RoleCatalogLoaderTest` gained coverage for all four new roles plus `invert`'s parsing
(present/absent/non-boolean). 285 tests total in the engine module, all passing.

---

## 2026-09-10 — F6 catalog, bucket 1/2: a new Consideration and a conditional-gate rule

**Decision:** After a direct question — "is the current implementation actually able to
fulfill what roles should do?" — the user's own examples (Anchor should be passive and
buy time; Entry should push *when backed up*, not unconditionally; Anchor should rotate
*only once the bomb is confirmed elsewhere*) were sorted into three buckets, agreed
with the user, and two of the three built this pass:

- **Bucket 1** — behaviors that belong in a new, generically-scored `Consideration`,
  not the Role system at all (a context-aware factor every player benefits from, not a
  role-specific override).
- **Bucket 2** — behaviors the Role system genuinely can't express yet: a rule whose
  forbid/prefer effect should only apply *while some round-state fact holds*, not just
  scaled by personality/Discipline.
- **Bucket 3** — behaviors that need a block that doesn't exist yet (utility = Block H,
  IGL calls/comms-driven rotation = Block I). Documented as outstanding (roadmap.md's
  F6 catalog note, this entry) rather than faked; the JSON-driven catalog already
  accommodates adding them later without restructuring, so nothing here blocks them.

**Bucket 1, one addition, zero new code:** `TeamCommitmentConsideration` ("how many
living teammates are in my own current zone right now") already existed for
`PickupBomb` — reused as-is for `Push` (`ConsiderationRegistry`, plus a `0.5` placeholder
weight in `data/ai_weights.json`). This is exactly "am I backed up before I commit to
pushing," the scored half of the Entry example, and it's a genuine, global improvement
to `Push`'s scoring for every player, not an Entry-specific effect — the Entry role's
own bucket-2 bonus (below) is a *further* nudge stacked on top of an already
context-aware base score, not a substitute for one.

**Bucket 2 — `RoundCondition` + `ConditionalRule`, a decorator, not a fifth rule
type.** `ConditionalRule(condition, rule)` delegates to `rule` only while
`condition.holds(ctx, assignment)` is true; otherwise it's a complete no-op (candidates
pass through unfiltered, bonus is `0`). Composing via decoration rather than adding
"conditional" variants of each existing rule type means every current *and future* rule
type gets gating for free, no combinatorial explosion. `RoundCondition` carries a
default `negate()` (mirroring `java.util.function.Predicate`), so "only forbid X while Y
is *false*" needs no separate "unless" concept — it's just `condition.negate()`.

Two conditions shipped, both read from data already on hand:
- **`BombPlantedElsewhere`** — is the bomb planted/being defused at a site other than
  this role's assigned zone? Reads `round.bomb().state()` directly, the same source
  `TeammatesCoveringConsideration`/`ThreatAbsenceConsideration` already use — the engine
  doesn't model per-player knowledge of the plant yet (no belief-filtered "does this
  player know" check), so this is globally accurate the instant the bomb is planted,
  same honest simplification every other bomb-state read in `engine.ai` already carries,
  not a new inconsistency introduced here.
- **`TeammatesNearby(minCount)`** — at least `minCount` other living teammates share
  this player's current zone. The gated sibling of bucket 1's `TeamCommitmentConsideration`
  read: same underlying fact, scored there, gated here.

**Applied to the existing catalog**, not left unused: `Anchor`'s `forbidElsewhere` rule
is now wrapped in `ConditionalRule(new BombPlantedElsewhere().negate(), ...)` — the
"don't rotate off site" restriction stops applying the instant the bomb is confirmed
elsewhere, so a late rotation becomes a normal, scoreable option (governed by
`TeamBalance`/distance/etc. from then on) instead of staying forbidden all round. The
`preferZone` half is deliberately left unconditional — the user wants rotation to still
read as *late*, not instant, and the existing preference bonus already provides that
lean without hardcoding a delay timer. `Entry`'s `preferZone Push` rule is now wrapped
in `ConditionalRule(new TeammatesNearby(1), ...)` — the extra push motivation only
applies while at least one teammate is actually in the same zone, matching "push first
when teammates are behind him to trade" directly.

**JSON schema:** any rule entry may carry an optional `"if": {"condition": "...", ...,
"negate": true}` object; the loader wraps whatever base rule the `"type"` builds in a
`ConditionalRule` when present. `"minCount"` is `teammatesNearby`'s own parameter;
`"negate"` is optional on every condition, same default-`false` convention as `invert`.

**Verified inert for every existing role-less round**, isolated from bucket 1: bucket 2
alone (the conditional mechanism, unused by any player without an explicit role
assignment) changes nothing for a role-less round. The batch sanity check
(`--n 200 --seed 42`) *does* shift from the F6 catalog's first-pass numbers (A 31.0% /
B 69.0%) to A 28.0% / B 72.0% (plant 8.0%/0%, duration mean 19.7s) — attributable
entirely to bucket 1's new, globally-scored `Push:teamCommitment` weight, not bucket 2.
Reported as a data point, not tuned toward, same standing practice as every prior
F-block change.

**Tests:** `ConditionalRuleTest` proves the mechanism behaviorally rather than by
introspecting `negate()`'s opaque lambda — a real plant sequence (`round.startPlant` +
ticking to `Planted`) shows `Anchor`'s wrapped forbid rule is active before the plant
and a complete no-op after, at the other site. `TeammatesNearbyTest` covers the
condition directly. `RoleCatalogLoaderTest` gained coverage for `"if"` parsing
(present/absent, unknown condition, unknown field, non-boolean `negate`). 295 tests
total in the engine module, all passing.

---

## 2026-09-10 — F6 catalog: Anchor, role-by-role pass 1 (workflow change)

**Decision:** Starting now, new/changed roles go through a propose-react-implement loop
per role, not batches designed in one sitting: the assistant proposes one role's
concrete rule list with reasoning, the user says what to change, repeat until approved,
only then implement. This entry is the first role to go through it.

**Anchor gained one rule**: `preferAction Peek -0.2` — a *discouragement*, the first
real use of `PreferActionRule`'s `maxBonus` going negative. Answers the user's "values
his life" example directly: an Anchor shouldn't be poking angles hunting for picks,
that's the opposite of what the role is for. Deliberately narrow — `Fallback` and
`Defuse` were considered and left untouched, since "values his life" reads as "doesn't
take *optional* risks," not "is worse at recognizing real danger": `HealthUrgency`
already drives retreat and `ThreatAbsence`/`FuseUrgency` already drive defuse timing for
every player, an Anchor shouldn't be tuned to react *worse* to an actual threat than
anyone else.

**`PreferActionRule`'s negative-bonus capability was already there mathematically**
(`maxBonus * effectiveDiscipline/100` has no sign restriction) but never exercised or
documented as intentional until now — its doc and a new test
(`negativeBonusDiscouragesAndStillScalesTowardZeroAtLowDiscipline`) make the "prefer vs.
discourage is just the sign of the same field" contract explicit rather than an
accident a future reader would have to reverse-engineer.

**Two items from the user's original Anchor description were *not* built, and are now
recorded as reserved, not silently dropped** — `data/roles.json`'s `metadata.reserved`
gained a per-role list for exactly this:
- "uses utility to buy time when pressured" — no utility/throwable mechanic exists in
  the Action-Set at all yet (Block H). Reserved as a new `RoleRule` once H lands, not a
  retrofit of an existing rule.
- "...or the IGL calls for his rotation," as an alternative to `bombPlantedElsewhere` —
  needs Block I's call system. Mechanically just `RoundCondition.negate()`'s sibling,
  an `or(RoundCondition)` combinator, composed with a future `IglCalledRotation`
  condition — noted as trivial to add *when* Block I exists, deliberately not built
  speculatively ahead of it (nothing to compose it with yet).

**Verified inert**, same check as every prior catalog change: batch sanity
(`--n 200 --seed 42`) identical to the previous pass's numbers — no batch/viewer player
carries an `Anchor` assignment, so nothing to affect. 296 tests total in the engine
module.

**Entry, same pass — a correction to the mental model, not code.** The user pushed
back on `teammatesNearby(1)` before it could be mistaken for the finished answer: push
timing shouldn't be Entry's own local judgment call at all — it should follow the
team's call ("push A" from the IGL/gameplan), and Entry goes first *when the group
goes*, not whenever a teammate happens to be standing nearby. Recorded in
`data/roles.json`'s `metadata.reserved.Entry`, documentation only, no rule change:
once Block I's call system exists, an `IglCalledPush`-style `RoundCondition` likely
*replaces* `teammatesNearby(1)` rather than supplementing it, since the real trigger is
the call, not local proximity — today's condition is an honest, acknowledged proxy for
that, not a permanent design. Also recorded: `Entry`'s own utility item ("use util fast
for map control, because he's more likely to die"), same Block H status as `Anchor`'s.

**Support's own utility item was missed in the earlier catalog pass and is fixed here**:
"offers utility for fights" (setting a teammate up *before* a duel, not just trading
after one) — the existing `preferAction Trade` rule only covers the after-the-fact
half of Support's job. Same Block H status as the other two.

---

## 2026-09-10 — F6 catalog: Clear removed, Lurker pass 1

**`Clear`** (the CT-side counterpart to `Entry` from the first catalog pass) was
removed by explicit user decision — no longer part of the catalog. Removal only,
no replacement proposed in its place.

**`Lurker` went through two rounds of the propose-react loop, and the assistant got
something wrong both times before landing on the right mechanism — both corrections
are worth keeping on record, not just the final result:**

1. **First correction: the original `forbid Trade` rule was wrong in kind, not just in
   parameters.** `Lurker`'s first pass (the earlier catalog-first-pass entry) forbade
   `Trade` outright (inverted on `INDEPENDENCE`, so a grouped-leaning Lurker could still
   override it). The user corrected this directly: a Lurker should trade completely
   normally *whenever he happens to have a teammate* — his rarity of trading should
   fall out of usually being positioned alone, not from a rule suppressing the action
   when the opportunity genuinely arises. **Removed entirely**, not adjusted — this
   wasn't a tuning problem, the rule shouldn't have existed. `independence`'s own F5
   disposition bias, plus simply being alone most of the time, already produces the
   intended behavior without it.

2. **Second correction: the assistant's own proposed fix for "hang onto his life when
   discovered" leaked information the player shouldn't have.** The first proposal was a
   new `Spotted` `RoundCondition` — true while a living enemy's own `CombatStatus`
   currently targets this player — gating extra caution once "discovered." The user
   caught this immediately: reading an *enemy's own private targeting state* is
   omniscience a real player doesn't have access to, exactly the kind of ground-truth
   leak the engine's whole belief/perception architecture (Block E) exists to prevent
   — this project's core "same seed, same result, but only through what a player could
   actually know" discipline applies to `RoleRule` conditions too, not just
   `Consideration`s. Replaced with something structurally different, not a patched
   version of the same idea: an **unconditional**, Discipline-scaled discouragement on
   `Push` (`preferAction Push -0.15`) — `Peek` (already encouraged, `+0.2`) stays the
   information-gathering tool, brief and low-commitment by its own construction (out,
   hold, return); "less eager to fight/expose himself" maps onto *committing* to a
   fight, which `Push` represents and `Peek` structurally doesn't. This also
   reinforces "doesn't group up" a second way: not just rarely trading (because rarely
   with the team), but also rarely initiating a push alongside them.

`Lurker`'s "joins late, waiting for an advantage from information" was deliberately
**not** given a new rule — `InformationUrgency`/`BeliefMatch` already drive `Peek`
toward acting on a real read over a guess, and `independence`'s F5 bias already pulls a
genuine Lurker the same direction; adding a `Lurker`-specific mechanism on top would
double-count a signal that already exists generically.

**Two items recorded as reserved, not built:**
- "don't throw utility when unknown" — Block H, same status as every other role's
  utility item.
- **Silent movement / footstep avoidance, confirmed absent from the engine entirely**
  while checking this, not just deferred for `Lurker` specifically: `Mover` has one
  fixed speed per player with no stealth/speed choice at all, and
  `RoundSimulator.detectFootsteps()` emits a footstep sound unconditionally on every
  zone change regardless of how a player got there. Doesn't fit cleanly under an
  existing future Block (not H's utility, not I's calls) — flagged as its own open
  capability gap, most likely a revisit of E2's sound model whenever it's prioritized,
  not assigned a Block letter speculatively.

**Verified inert**, same check as every prior catalog change: batch sanity
(`--n 200 --seed 42`) identical to the previous pass's numbers. 297 tests total in the
engine module (`ForbidRuleTest` kept — `ForbidRule`/`invert` remain real, general-
purpose capabilities other roles may use later, even though the real `Lurker` no
longer exercises them; its doc comment updated to say so explicitly rather than imply
current `Lurker` behavior).

---

## 2026-09-15 — F6 catalog: Support pass 1

**`Support` gained two rules, both `preferAction`, no new rule types needed:**

- **`PickupBomb +0.2`** — a Support is the reliable one who grabs a dropped bomb for
  the team if the carrier dies. Reinforces `TeamCommitmentConsideration`'s existing
  generic "am I backed up" read on `PickupBomb` rather than replacing it — same
  layering relationship as `Entry`'s push preference stacking on top of the same
  Consideration's `Push` wiring (bucket 1, 2026-09-10).
- **`Push -0.15`** — a Support follows the entry rather than leading; found the same
  way `Lurker`'s `Push` discouragement was found (proposed as an open question, not
  asserted), and confirmed directly by the user: "a true support does follow but isn't
  really comfortable going first." Same magnitude as `Lurker`'s discouragement, but
  worth keeping distinct in reasoning, not just copy-pasted: `Lurker`'s is about
  avoiding fights he doesn't need, `Support`'s is about not being the one who initiates
  contact — two different roles arriving at the same number by coincidence, not because
  one rule secretly serves two purposes.

`Support`'s utility item ("offers utility for fights") was already reserved in the
prior pass; nothing new to add there.

**Verified inert**, same check as every prior catalog change: batch sanity
(`--n 200 --seed 42`) identical to the previous pass's numbers. 297 tests total in the
engine module (extended existing assertions, no new test methods needed).

---

## 2026-09-15 — F6 catalog: Rotation and Map Control pass 1

**`Rotation` (CT-only) and `MapControl` (T-only, the counterpart to `Anchor`) both went
through a real correction before landing, same discipline as `Lurker`'s two-round
pass — proposed, found a problem, fixed the actual mechanism, not just tuned it.**

**`Rotation`:** first proposal reinforced `TeamBalanceConsideration` (fewer defenders =
more pull) — the user corrected this directly: Rotation isn't about counting
defenders, it's about going where he (or eventually the IGL) *expects* the enemy to be,
a belief question, not a headcount one. `BeliefMatchConsideration` already computes
exactly that reading ("the strongest belief I hold about any enemy being in
`candidate`'s target zone") but only for `Trade`/`Peek` — **generalized** to any
`ZoneObjective` (`Peek` keeps its own `intoZone()` special case, since it isn't one)
rather than left `Hold`-specific, and wired into `Hold`'s registry + `ai_weights.json`
(`beliefMatch: 1.0`) as a real, general improvement — every CT's site choice is now
belief-aware, not just `Rotation`'s. New `PreferBelievedEnemyZoneRule(actionName,
maxBonus)` reuses that same Consideration directly (zero duplicated belief-reading
logic) as `Rotation`'s own reinforcement, scaled by *both* Discipline and belief
strength — a weak or absent belief produces a small or zero bonus regardless of
Discipline, matching "he needs an actual read, not just permission to act on one."
Reserved: "or the IGL expects" — needs Block I, same status as `Entry`'s call-timing
item; likely an additional term once `IglProfile`/calls exist, not a replacement for
the player's own belief.

**`MapControl`:** first proposal assumed it was mechanically identical to `Anchor` with
a different assigned zone (`MID` instead of a site) — the user corrected the premise
entirely: it's `Anchor`'s **T-side** counterpart (`Anchor` is CT-only), holding down
part of the map and *giving that space up readily* when he expects to lose the fight
(e.g. "expects a lot of CTs pushing"), the opposite exposure profile from `Anchor`'s
passive hold. Checking this against `TacticalAi.candidatesFor` surfaced a real
architectural gap, not just a design question: `Push`/`Hold` candidates are *only ever*
generated for the match's two configured bomb sites — a role assigned to `MID` would
have had nothing legitimate to hold at all (`ForbidElsewhere` would still correctly
suppress both site-pushes as "elsewhere," but `PreferZone` would have nothing to
reward, since the assigned zone was never offered as a candidate in the first place).

Fixed with a new `InjectZoneCandidateRule(actionName)` — adds a `Push`/`Hold` candidate
for the assigned zone if one isn't already offered, checked against duplicates first
(two identical candidates would each draw independent F3 noise, silently giving that
zone two chances to win the argmax instead of one). This is the piece that actually
makes "hold down a part of the map" honest, not just `Anchor` renamed. `MapControl`'s
full rule list: `injectZoneCandidate Push`, then the same `forbidElsewhere`/
`preferZone` shape `Anchor` uses (`Push` instead of `Hold`), `preferAction Peek +0.2`
(opposite of `Anchor`'s `-0.2` — contesting map info is his job, not passive holding),
and `preferAction Fallback +0.3` for "gives up space when pressured." That last one was
offered as a deliberate simplification: the fuller version needs a new Consideration
counting *distinct* enemies this player currently has a fresh, confident belief about
being nearby (not `BeliefMatchConsideration`'s single-strongest-belief, which serves a
different question) — the user chose the simpler flat version for this pass; the
belief-based one is reserved, not abandoned.

**Fingerprint-adjacent:** `ai_weights.json` bumped to `f6-catalog-v3`
(`Hold.beliefMatch` added); `data/roles.json` bumped to `f6-catalog-v7`. Also fixed in
passing: a stray syntax error (`]1` instead of `]`) had appeared in `data/roles.json`
on disk before this pass — invalid JSON, flagged rather than silently patched, fixed as
part of this edit since it was blocking any further changes to the file regardless.

**Verified inert for role-less rounds** — no batch/viewer player carries a `Rotation`/
`MapControl` assignment, so neither role itself changes anything for them. The batch
sanity check (`--n 200 --seed 42`) *does* shift substantially, from the previous pass's
A 28.0%/B 72.0% to A 51.0%/B 49.0% (plant 4.5%/0%, duration mean 13.4s) — entirely
attributable to `Hold.beliefMatch`'s new bucket-1 weight (a real, global scoring change
affecting every CT player), not to either new role. Reported as a data point, not
tuned toward, same standing practice as every prior general-Consideration change
(`Push.teamCommitment`'s own batch shift, 2026-09-10, was the same shape). 308 tests
total in the engine module.

---

## 2026-09-15 — F6 catalog: AWPer pass 1

**`AWPer`, behavioral half only — no new rule types, deliberately kept small.** Two
`preferAction` discouragements, both reusing existing capability: `Reposition -0.2`
(patient, holds an angle rather than fidgeting — the opposite lean from what
`RepositionBoredomConsideration` alone would otherwise nudge a typical player toward)
and `Push -0.15` (doesn't lead the push; his value is the long sightline, not being
first through a doorway — same shape as `Lurker`/`Support`'s own `Push` discouragement,
coincidentally the same number again, for a third distinct reason). Purchase priority
("who gets to buy it") stays reserved for Block J's economy, as flagged from the very
first conversation about this role — nothing new to add there, no purchase decision
exists anywhere in the engine to hook a rule into yet.

**Verified inert**, same check as every prior catalog change: batch sanity
(`--n 200 --seed 42`) identical to the previous pass's numbers — pure role-data
addition, no Consideration/registry/weight changes this time. 309 tests total in the
engine module.

**The catalog now covers every role from the user's original list**: `Anchor`,
`Entry`, `Lurker`, `Support`, `Rotation`, `MapControl`, `AWPer` — `Clear` removed,
IGL deliberately out of this system entirely (Block I's own concept). Four reusable
rule types (`ForbidElsewhereRule`, `ForbidRule`, `PreferZoneRule`, `PreferActionRule`),
one candidate-injection rule (`InjectZoneCandidateRule`), one belief-reinforcing rule
(`PreferBelievedEnemyZoneRule`), one conditional-gate decorator (`ConditionalRule`) that
composes with all of them, and two `RoundCondition`s (`BombPlantedElsewhere`,
`TeammatesNearby`) — the whole catalog built without a single new rule *type* beyond
what these seven roles actually needed, `data/roles.json` doing the rest as pure data.

## 2026-09-10 — D6 broad telemetry archive alongside the comparability adapter

The user requested extraction for current and future calibration work while F6 is
being developed separately. Added `tools/refstats/archive_demos.py`: all discovered
events, broad player state, full grenade trajectories, player information and item-drop
records, with native columns and per-table coverage/type/hash metadata. CSV collection
is intentionally independent of professional-cohort eligibility and retains warmup,
restarts and incomplete rounds. Hash-addressed archives support verified resume and
local directory batches. Default eight-tick player sampling additionally retains every
event tick and its predecessor; full-tick sampling and extra parser fields are explicit
options. Queries materialize in the pinned parser, so demos run serially.

`extract_demos --from-archive` streams freeze snapshots and restores typed event facts
into the existing normalizer and shared metrics, preserving D6's gates and definitions.
It requires match provenance and validates archive integrity, map and tick rate. This
avoids requiring another demo parse just to recompute the current reference metrics.
No engine/F6 code or calibration constants changed. Intent, reaction time, shot targets,
role compliance and hidden attributes are not inferred from telemetry. See
`tools/refstats/ARCHIVE.md` for schemas, limitations and the real-demo integration check.

## 2026-09-15 — F7/G: measure role-dependent skills and reject non-generalizing fits

The user explicitly requested F7 and all of G against existing extracted demos,
authorizing the calibration work despite the roadmap's historical S-only labels.
The result is a reproducible measurement pass, not a claim that the full realism
acceptance criteria have been met: [BALANCE.md](docs/balance/BALANCE.md#f7--g-calibration-audit-2026-09-15)
and [the full evidence](data/calibration/2026-09-15/REPORT.md).

**Measurement inputs belong to Scenario/Roster.** F7 needs alternate weights without
editing shared resources or restarting with hidden global state. `Scenario` now owns
immutable `AiWeights`; the six-argument constructor retains bundled defaults. CLI
`--ai-weights` reaches normal, sweep, paired-comparison and raw-event runs. Roster
members optionally carry Discipline, Disposition and role/zone names; old JSON remains
valid with Discipline 50, neutral disposition and no assignment. New values use the
existing F5/F6 mechanics. Sweeping one attribute preserves every other field. The old
seven-argument `Attributes` reconstruction in `Skill.replace` silently discarded
Discipline, which is now fixed. Roles requiring a zone and unknown catalog names/zones
are rejected before simulation starts. Immutable bundled role rules are parsed once;
mutable assignments/players/AI/RNG remain fresh per round.

**Fingerprints must be canonical.** `AiWeights` uses immutable maps whose iteration
order may vary between JVMs. Hashing their `toString()` was therefore unstable even
when simulation events were identical. The fingerprint now sorts action/consideration
keys and includes complete bundled role source plus roster assignments/dispositions.
The policy label becomes F7-v1-inputs. Historical measurement artifacts retain the
fingerprint version actually used; a format-label change is not an event-stream change.
Long experiments copy the installed runtime into their own generated output directory
so a later installDist cannot replace a JAR while they are reading it.

**Do not mistake an unused fixture for an absent attribute mechanic.** Discipline had
an engine consumer but no batch input/role assignment. Once exposed, it changes live
role behavior, with positive or negative match consequences depending on the fixed
assignment. Higher compliance is not universally better judgment. All eight skills
have complete 50–90 curves; no new skill buff, attribute deletion, Composure field or
role-rule redesign is justified by the observations.

**Use the extracted cohort, not the similarly named simulation fixture.**
`generated/d6-review` is a sim export. The audited Mirage-v2 neutral events and broad
telemetry archives yield 96 qualifying regulation rounds across 12 match maps using
an explicit freeze-end armor + rifle/sniper loadout filter. Saved/inexpensive buys can
qualify, so this is documented as a loadout proxy, not inferred buying intent. Whole-map
bootstrap intervals preserve within-match dependence; trade windows and same-tick
ordering get sensitivity checks. Accepted rounds and both archive/neutral input hashes
are recorded. No raw demo/archive data is committed and no old snapshot is overwritten.

**Independent confirmation can veto a promising fit.** Eight bounded F7 weight
candidates use identical training seeds and a predeclared T1 objective. The winning
Trade belief weight passes directional validation on two small maps but fails larger
confirmation: its arena improvement is unresolved and its Map1 regression is resolved.
It is rejected and the existing weights remain unchanged. J-gated aggregates and
Q-parked head-hit observations never justify coefficient changes. F7/G3's full
calibration acceptance stays open; G1/G2/G4's concrete work is recorded as completed.

## 2026-09-15 — Diagnose encounters before further weight tuning

The user approved a Map1 encounter audit followed by one evidence-backed change.
Read-only post-movement/pre-combat snapshots distinguish geometric LOS, directed
visibility, acquisition, firing and deaths; current commitments distinguish Trade
actions from revenge kills. They do not consume RNG or emit engine events. The
batch observer reuses the production runner, and 700 historical event hashes match.

Independent nearest/farthest destination selection stacked teammates at identical
zone endpoints. TacticalAi now prefers reachable cells unoccupied and unreserved by
living teammates, resolving ties in stable player order. Occupied cells remain a
fallback when free cells are unreachable or absent. Exact pickup/defuse goals remain
shared. This uses teammate knowledge only and introduces neither collision physics
nor enemy avoidance. The scenario policy label is F7-v2-team-destinations.

Fresh Map1 seeds remove observed exact overlap and substantially reduce immediate
revenge. Keep this spatial correction, while recording that five-second trades now
undershoot the reference, Map1 timeouts increase, and arena side outcomes shift.
Small maps test functioning movement/objectives/determinism; they do not have to fit
Mirage statistics. First-contact geometry and blind opening victims remain unresolved;
no weight, turn-rate or combat-curve adjustment accompanies this change. F7/G3
acceptance stays open. Evidence: [encounter report](data/calibration/2026-09-15-encounters/REPORT.md).

## 2026-09-15 — Confirmed deaths override positional beliefs

The user requested that players stop expecting already-dead enemies in other zones.
RoundSimulator previously retained those beliefs, and delayed sight reports could
refresh them after their subject died. Confirmed deaths now remove that player's
positional belief from every observer at the kill, including the last kill of a round.
BeliefState retains a per-round confirmed-dead set, so later observations cannot restore
the position. Contact expectation and unaccounted-enemy inference return no possibility
for a known-dead enemy, even if the caller supplies a stale candidate list.

This is public death information, not knowledge of surviving enemies' hidden positions.
It consumes no RNG and leaves confidence decay and Communication curves unchanged.
Queued reports from a dead sender about a living enemy still arrive; reports about
a dead enemy cannot recreate a belief. Deaths injected through RoundState are reconciled
before the next simulator step, including a step on an already-finished round. Fresh
rounds create fresh belief states. Archived dead observers also have obsolete positions
removed, but receive no new positional observations.

Regression tests cover immediate final-kill invalidation, blocked delayed reports,
source precedence, fresh-round reset and zero expectation/inference for confirmed deaths.
The batch policy fingerprint advances to F7-v3-confirmed-deaths; historical calibration
artifacts remain unchanged and describe their original code.

## 2026-09-15 — Derive facing targets from geometry, never authored watch areas

The user rejected map-authored watch areas and requested the geometry-based option as a
future-proof implementation. `KnowledgeBasedFacing` now delegates idle attention to a
round-owned `GeometryFacingPlanner`. For an observer cell it finds walkable static-LOS
samples, prioritizes visible cells bordering hidden traversable space, and retains broad
angular sectors where no corner exists. It aims at one real visible sample rather than
averaging separate openings into a wall. Zone labels do not define entrances.

Candidates are ranked by bounded geometry value, E4-decayed belief support, the wrapped
driver's coarse tactical zone intent, actual recent cone coverage, angular switching
cost and soft teammate coverage. Teammate coverage reads one pre-turn facing snapshot,
so player iteration cannot create same-tick coordination. Selection has minimum dwell
and a switch margin; strong fresh evidence may interrupt it. The existing 360-degree/s
turn cap remains unchanged. TacticalAi exposes only `attentionZone`; it supplies no
look-at point. No map schema, authored angle, hidden enemy position, RNG draw or combat
coefficient was added.

Beliefs and intent are projected with deterministic reverse distance fields from every
cell to a target zone. Fields are built lazily in stable order per round and replace an
initial A*-per-query implementation that was too expensive. Candidate discovery uses
static geometry only. Actual detection and retained-target tracking still use the live
RoundSimulator blockers. An acquired target's exact current coordinate is read only if
it remains visible through the player's pre-turn cone; otherwise facing falls back to
permitted beliefs and geometry, preventing tracking behind a corner.

Attention memory is bounded to the round. A candidate counts as observed only while its
sample is actually inside the current 90-degree cone with static LOS, not merely because
it was selected. Cached geometry is non-semantic: warm/cold cache state returns the same
stable angular order. Future smoke-aware attention must depend on observed smoke state;
an unseen dynamic blocker cannot become information. IGL calls may later supply intent,
never coordinates. Full design and extension plan: [FACING-prework.md](docs/archive/FACING-prework.md).

Fresh 200-round Map1 seeds (700042–700241, all skills 80, A=T, AK-47) shift A wins
184→156, opening wins 95.0%→26.0%, and mean duration 61.8→60.3s versus the retained
pre-change runtime. The matching read-only encounter audit reports opening victims seeing the attacker
20.0%→46.0%, mean first kill 17.243s→17.308s, two-second trades 15.57%→19.16%, and
five-second trades 18.17%→21.11%. The first-contact clock barely moves while visual
preparedness changes, which is the intended mechanism rather than a reaction-delay fit.
These are guardrail observations, not calibration acceptance. The policy fingerprint
advances to `F7-v4-geometry-facing`; historical reports remain tied
to their original fingerprints. Small maps remain regression fixtures, not realism
targets. F7/G3 and H5 remain the owners of later balance calibration.

## 2026-09-15 — H1: smoke as a stateful dynamic occluder, not a record; flight modeled as pure delay

**Decision:** `engine.utility.SmokeCloud` implements `SightBlocker` as a small mutable
class with an `advanceOneTick()` bump plus an internal elapsed-tick counter — not an
immutable `record`, and not a class that reaches into `engine.core.Engine`/`MatchState`
to ask "what tick is it." `RoundSimulator` ticks every `SmokeCloud` currently in its
(now-mutable) `blockers` list once per `advanceOneTick()`, right before `advanceCombat()`.

**Rationale:** `SightBlocker.isBlocked(GridPosition)` takes no tick parameter by design
(its own Javadoc: adding smokes later shouldn't require changing the interface or the
raycast). A stateful cloud that owns only elapsed time, updated externally, mirrors
`Mover`'s existing "caller advances, object answers queries against its own state"
split — and avoids adding a *second* cross-reference between `core` and `map`/`utility`
on top of the one that already exists: `engine.map.Mover` already imports
`engine.core.Engine` for `TICK_MS`, and `engine.core.RoundSimulator` needs to depend on
`SmokeCloud` to call its own `throwSmoke`. If `SmokeCloud` also depended on
`engine.core.Engine` for "now," that would be a second, unrelated `core ↔ utility`
reference alongside the existing `core ↔ map` one — not something worth introducing
just to avoid a per-tick counter bump.

**New package:** `engine.utility`, not `engine.map` or `engine.combat`. Smoke only needs
`map` (it's a pure LOS concept), but flash (H2, player state), Molotov (H3, pathfinding
cost + damage) and HE/decoy (H4) are all cross-cutting in ways neither `map` nor
`combat` alone fits — `utility` is deliberately the future home for all of Block H's
grenade types, not smoke-specific.

**Flight is a time delay, not a trajectory:** no arc, no collision, no miss chance — a
thrown smoke always lands exactly on its target cell after
`distance / FLIGHT_SPEED_CELLS_PER_TICK` ticks (rounded up, minimum one). Modeling an
actual lob arc was considered and rejected for H1: nothing sources a real CS throw
velocity, and simulating a trajectory just to occlude a landing point buys no behavior
the roadmap's H1 DoD asks for. Bloom (a further fixed delay after landing before the
cloud blocks anything) was kept as a separate phase rather than folded into "flight"
because it's conceptually a different real-world delay (canister opening vs. arriving)
and the user specifically asked for both to be modeled.

**Placeholder constants, explicitly not sourced:** `RADIUS_CELLS` (4.5, ≈144 units),
`FLIGHT_SPEED_CELLS_PER_TICK` (2.0, ≈640 units/s) and `BLOOM_TICKS` (15, ≈1.5s) have no
citation anywhere — unlike `ACTIVE_TICKS` (180, ≈18s), which traces to the user-supplied
estimate already in `data/weapon-sources.md`. All four get the same treatment
`DuelModel`'s curve constants get: documented as placeholders on the class itself,
expected to move under a later calibration pass, never presented as measured.

**Deferred, not fixed here:** `Trade.resolveChain`'s trader `expectation = 1.0` ("perfect
info" via the death notification) still ignores smoke entirely, even though a smoke now
existing between the trader and the killer's last known position is exactly the
situation flagged for Block H back when `Trade` was built (see the 2026-09-07 entry
above). The user explicitly chose to keep H1's diff scoped to the occluder mechanism and
track the `Trade` fix as its own follow-up (H1b in `roadmap.md`) rather than bundle it in.

**Events, but no AI wiring:** `throwSmoke` emits `UtilityThrown`/`UtilityActive` (see the
entry below) so the round log shows what happened, but no AI decides when/where to call
it — that's explicitly out of scope, deferred to H4. The user asked for the entry point
to be "future-proof" for that hookup; `throwSmoke(PlayerId thrower, GridPosition target)`
takes exactly the two pieces of information an eventual AI decision already has to
produce, so H4 should be able to call it directly without reshaping the method.

## 2026-09-15 — H1's round-log visibility: new generic `UtilityThrown`/`UtilityActive` events, not a reuse of `Damage`/`Kill`

**Decision:** Two new `Event` types, `UtilityThrown(tickIndex, thrower, kind, target)`
and `UtilityActive(tickIndex, kind, zone, ticksLeft)` (`kind` a new `UtilityKind` enum),
restore the event sketch roadmap 1.2 originally proposed and never built. `throwSmoke`
emits `UtilityThrown` immediately; `SmokeCloud` gained a one-line `justActivated()`
query (`elapsedTicks == flightTicks + bloomTicks`) so `RoundSimulator.advanceUtility`
can emit `UtilityActive` exactly once, at the tick a cloud finishes blooming, without
`SmokeCloud` itself needing to know events exist.

**Why not reuse `Damage`/`Kill`:** neither fits a grenade throw at all — there's no
damage, no victim, no `WeaponDefinition` to attribute a throw to. A generic pair of
"thrown"/"became active" events, parameterized by `UtilityKind`, is the right shape for
something that isn't combat.

**Why exactly once, not a per-tick broadcast:** a `UtilityActive` emitted every tick a
cloud stays active (up to 180 ticks) would flood the round log the same way raw `Tick`
events already do — why those are filtered out of `batch:run`'s own report (see the C5
note above). One discrete "just happened" event per transition matches every other
event in the stream (`Kill`, `BombPlanted`, etc.).

**Blast radius from `Event` being sealed:** adding these two `permits` entries broke
compilation at every place outside `engine` that switches over `Event` exhaustively —
`batch`'s `RoundLogFormatter`, `Statistics`, `EventExport`, and `viewer`'s `ArenaDemo`
(`ViewerApp`'s own switch has a `default` case and needed no change). `RoundLogFormatter`
got real text for both, since round-log visibility was the actual point.
`Statistics`/`EventExport`/`ArenaDemo` got `ignored -> {}`, matching the existing
precedent for `Tick`/`CombatActivity` there — utility stats/CSV/viewer rendering is
real scope, just not this item's.

## 2026-09-15 — H2: flash as two-phase player state, one deliberately narrow `engine.combat` change

**Decision:** Flash blindness lives directly on `engine.core.Player` (`applyFlash`,
`isFullyBlind`, `flashPenalty`) as two absolute end-ticks, `flashFullBlindUntilTick`
and `flashFadeUntilTick`, the same "mutable state + package-private mutator" pattern
`health`/`alive`/`takeDamage` already use. It is two phases, not one continuous value:
full blindness (`sees()` returns `false` outright for that player as observer) then a
separate fading window (sight is back, but `Combatant.flashPenalty` — a new field,
externally supplied exactly like `expectation` — scales `DuelModel.tReact`).

**Rationale:** A single blindness value that fully blocks sight until it hits zero
would make the "affects t_react" half of roadmap H2's own requirement ("Flash: Zustand
am Spieler, wirkt auf `t_react` *und* Sicht") permanently unobservable — by the time
sight is back, the value would already be zero, so the reaction penalty could never
show up in a measurable way. Two independent phases make both effects real and
separately testable, which matches this project's own G-block rule that a mechanism
without a measurable effect shouldn't exist. Confirmed with the user before
implementing (2026-09-15) rather than assumed.

**The only `engine.combat` change, made with explicit user go-ahead (2026-09-15):**
`Combatant` gains one field, `flashPenalty` (`[0, 1]`, validated the same way
`expectation`/`health` already are), and `DuelModel.tReact` gains one multiplicative
term, `(1 + FLASH_REACT_PENALTY_MAX * self.flashPenalty())`, applied alongside the
existing skill-reduction term rather than restructuring the function.
`FLASH_REACT_PENALTY_MAX = 1.0` (doubles reaction time at max penalty) is an unsourced
placeholder, same treatment as everything else here. `CombatTiming` needed no change —
`acquire()` already just forwards to `DuelModel.tReact(combatant)`. Two pre-existing
`Trade` helpers (`withExpectation`, `withHealth`) rebuild a `Combatant` with one field
changed; both were silently dropping whatever `flashPenalty` the original carried
before this change (an oversight predating H2, invisible until this field existed) —
fixed to preserve it, and both changed from `private` to package-private so a test can
verify that directly, the same reason `DuelModel.tReact` itself is package-private.

**Targeting reuses `sees()`'s own machinery, not a new geometry system:** a flashbang
detonation checks every living player's FOV + LOS to the detonation point with the
exact same `SightCone`+`blockers` combination `sees()` already assembles. This is why
a smoke sitting between a victim and a flash already protects them without any
special-casing — `blockers` is shared state, not flash-specific logic.

**One shared intensity, not two invented curves:** `engine.utility.FlashBang.exposureAt`
scales both `fullBlindTicks` and `fadeTicks` off one distance-driven `k ∈ [0, 1]`
(1.0 at point-blank, 0.0 at/beyond `MAX_EFFECTIVE_RANGE_UNITS`), rather than inventing
an independent falloff curve for each phase. A barely-caught victim at the edge of
range gets a short version of both phases, decaying to no effect at all, rather than a
hard binary cutoff. View-angle-within-cone falloff (center-of-view vs. edge-of-view)
and exposure-time tracking (how long they'd been looking before it popped) are both
explicitly deferred — user decision, 2026-09-15, same treatment as H1's bullet/HE-opens-
smoke deferral. Only `MAX_FULL_BLIND_TICKS` (~5s) traces to a sourced estimate
(`data/weapon-sources.md`); `MAX_FADE_TICKS` and `MAX_EFFECTIVE_RANGE_UNITS` have no
source at all.

**Detonation is a one-shot event, not a persistent occluder:** unlike `SmokeCloud`,
which stays in the blocker list forever and self-reports `false` once expired, a
flashbang detonates once. `RoundSimulator` holds a private `PendingFlash` (mirroring
the existing private `FireState` pattern) with a `ticksRemaining` countdown, decremented
once per `advanceUtility()` call — deliberately a relative countdown, not a comparison
against an absolute `engine.state().tickIndex()` value, to keep its timing semantics
identical to `SmokeCloud`'s own "one call = one tick of progress" model rather than
depending on exactly when within a tick `tickIndex()` is read. Consumed entries are
removed from `pendingFlashes` once detonated; unlike `blockers`, there is no
"answers false forever" requirement here since nothing outside this class ever holds a
reference to a `PendingFlash`.

**No side/team exemption, including the thrower:** every living player gets checked for
exposure, matching how other mechanics here don't special-case sides. Real competitive
CS sometimes limits self-flash duration; not modeled, not asked for.

**New shared helper extracted from H1's `SmokeCloud`:** `engine.utility.GrenadeFlight`
(package `engine.utility`, `public` because `RoundSimulator.throwFlash` needs it
directly — flash has no `SightBlocker`-shaped class of its own to hide it behind) now
holds the flight-speed placeholder and the flight-ticks calculation `SmokeCloud.thrownAt`
used inline before. Both grenade types share one placeholder flight speed instead of
each inventing its own unsourced number for what is physically the same kind of throw.
This was a mechanical refactor of already-tested H1 code (`SmokeCloud`'s existing test
suite was the safety net, rerun green immediately after) — chosen over duplicating the
calculation, and over the alternative of leaving a deprecated constant on `SmokeCloud`
for compatibility, which this codebase avoids for in-progress, unreleased code.

## 2026-09-15 — H2's round-log visibility: `PlayerBlinded`, not a reuse of `UtilityActive`

**Decision:** A new `PlayerBlinded(tickIndex, thrower, victim, fullBlindTicks,
fadeTicks)` event, emitted from `detonateFlash` once per victim actually affected
(skipping a zero-exposure "eligible but negligible" case), gives flash the same
round-log visibility H1 gave smoke.

**Why not `UtilityActive`:** that event models a spatial zone becoming active (a
smoke bloom, later a molotov ignition) — it carries a `zone`, not a victim. Flash has
no standing zone of its own; its effect is instantaneous and per-player. Forcing it
through `UtilityActive` would mean inventing a zone for something that isn't
zone-shaped. A dedicated per-victim event is the honest fit, mirroring how `Damage`
is per-victim rather than reusing a zone-shaped event for gunfire.

**Blast radius:** adding this one `permits` entry to `Event` required the same five
exhaustive-switch consumers H1's retrofit already touched to add one more case each —
`RoundLogFormatter` gets real text, `Statistics`/`EventExport`/`ArenaDemo` get
`ignored -> {}`, same precedent.

## 2026-09-15 — H3: fire as a `PathHazard`, not a `SightBlocker`; damage bypasses `engine.combat` entirely

**Decision:** `engine.utility.MolotovFire` mirrors `SmokeCloud`'s lifecycle exactly
(flying → igniting → active → extinguished, `advanceOneTick()`/internal-counter split,
`justActivated()`) but implements a new `engine.map.PathHazard` interface instead of
`SightBlocker`. Damage is applied via `RoundState.applyDamage` — the same path gunfire
uses — with no `engine.combat`/`Combatant`/`DuelModel` involvement at all.

**Rationale for `PathHazard` living in `engine.map`, not `engine.utility`:**
`Pathfinder.findPath` needed a new overload consulting hazard costs. The naive design
— `Pathfinder` importing `engine.utility.MolotovFire` directly — would have created a
genuinely new `map ↔ utility` cycle: `engine.utility` already imports `engine.map`
(`GridPosition`, `SightBlocker`) for every existing grenade type, and `engine.core`
(which imports `engine.utility`) would need `Pathfinder` to accept `MolotovFire`
instances, pulling `map` into depending on `utility` for the first time — unlike H2's
`Mover → Engine` case, there was no pre-existing reverse reference to point to here.
`PathHazard` (a `@FunctionalInterface` with one method, `extraCost(GridPosition)`)
lives in `engine.map` instead, and `MolotovFire implements PathHazard` — exactly
mirroring `SightBlocker`'s existing shape and direction (interface in `map`,
implementation in `utility`, dependency runs one way).

**Fire isn't a `SightBlocker`:** real molotov fire doesn't meaningfully occlude sight
at this simulation's 2D, no-height-data fidelity, so that isn't modeled — a deliberate
scope decision, not an oversight, kept out of this class entirely rather than added as
an always-false stub.

**Damage bypasses `engine.combat` entirely, not routed through `Combatant`:** unlike
H2's flash (which had to touch `combat.DuelModel.tReact` because reaction time is
fundamentally a duel-model concept), fire damage in real CS is a flat environmental
tick unrelated to aim/reaction/expectation — there is no "duel" to model. Routing it
through `Combatant`/`DuelModel` would have meant inventing meaningless values for
fields like `movementState`/`expectation` that don't apply to standing in a fire.
`RoundState.applyDamage(playerId, amount)` already existed as a generic health-application
path (its own Javadoc even says "e.g. the result of a resolved `DuelModel` fight" —
"e.g.", not "only") and needed no changes to accept fire damage too. This kept H3 from
needing any `engine.combat` go-ahead at all.

**Exposure state lives on `Player`, ramp math lives on `MolotovFire` — split the same
way H2 split flash state (`Player`) from flash exposure math (`FlashBang`):**
`fireExposureTicks` is a plain incrementing/resetting counter on `Player`
(`updateFireExposure(boolean)`), mirroring `health`/`alive`/flash's pattern exactly. The
ramp formula itself (`damagePerTick(consecutiveTicks)`, linear from
`MIN_DAMAGE_PER_TICK` to `MAX_DAMAGE_PER_TICK` over `DAMAGE_RAMP_TICKS`, then plateau)
is a static function on `MolotovFire`, kept there rather than on `Player` so `Player`
stays a dumb state holder and the unsourced placeholder curve lives next to
`MolotovFire`'s other unsourced constants, all in one place. Explicitly follows
`data/weapon-sources.md`'s own instruction not to invent a flat DPS.

**`MolotovFire` doesn't know who threw it — `RoundSimulator` pairs it with a `PlayerId`
externally (`ActiveFire`), for the same reason `SmokeCloud` doesn't know about
`engine.core.Engine`:** `MolotovFire` living in `engine.utility` and depending on
`engine.core.PlayerId` (needed for `FireDamage`/`FireKill` event attribution) would be
a new `utility → core` dependency, on top of the existing `core → utility` one
(`RoundSimulator` already depends on `MolotovFire` to tick/query it) — a real new
cycle, not a pre-existing one being pointed to. `RoundSimulator` already legitimately
knows about `PlayerId`, so a small private `ActiveFire(MolotovFire, PlayerId)` pairing,
mirroring the existing private `FireState`/`PendingFlash` pattern, keeps the
attribution where it belongs without widening `MolotovFire`'s dependencies at all.

**Radius, ignition delay, the damage ramp's min/max/window and the path-cost penalty
are all unsourced placeholders** (only `ACTIVE_TICKS`, ~7s, traces to
`data/weapon-sources.md`, which also flags Incendiary's figure specifically as needing
separate verification from Molotov's) — same "flagged, pending calibration" treatment
every other Block H placeholder gets.

**AI-driven throwing and actually consulting the hazard-aware pathfinding overload are
both still H4, not this item:** `throwMolotov` exists as a direct API the same way
`throwSmoke`/`throwFlash` do; nothing in `engine.ai` calls the new `Pathfinder`
overload yet, and `TacticalAi`'s three existing call sites are untouched, still using
the plain 3-arg overload. H3 makes the capability real and tested end-to-end (see the
`PathfinderTest` case using an actual `MolotovFire`, not a lambda test double) without
deciding when an AI should reach for it.

## 2026-09-16 — H4: utility joins the scored candidate pool, not a separate decision layer

**Decision:** `ThrowSmoke(zone)`/`ThrowFlash(zone)` are two new `TacticalAction`s
competing in exactly the same weighted-geometric-mean candidate pool as `Push`/`Hold`/
etc. — not a bolted-on second decision system layered on top of positional choice.
Eligibility (`candidatesFor`) is only "does this player still have one to throw," a
placeholder per-round inventory (1 smoke, 2 flashes — the carry limits already recorded,
unverified, in `data/weapon-sources.md`, since Block J's economy doesn't exist yet to
make it a real purchase decision) that never replenishes mid-round. Whether throwing is
actually a good idea right now is entirely `Consideration` scoring's job, the same
"eligibility is a hard gate, priority is a judgment call" boundary every other action in
this file already follows (see the F2 entry above). Molotov gets no AI trigger in this
pass — deferred, not silently dropped: neither roadmap DoD example needs it, and
inventing a use case rather than deriving one from an actual requirement would be
exactly the kind of unmotivated behavior this project avoids elsewhere.

**Both roadmap DoD examples fall out of two Considerations, not three separate
mechanisms:** `PressureConsideration` (new, a one-line wrapper around the `pressureOf`
proxy F3 already built for decision noise) covers "a lone anchor throws smoke when
badly outnumbered"; the existing `TeamCommitmentConsideration` ("am I backed up right
now") covers "a squad throws utility before an execute" — reused verbatim, not
reinvented, since "backed by teammates" is exactly the same signal `Push`/`PickupBomb`
already read for an unrelated reason. `ThrowSmoke` registers both; `ThrowFlash`
registers only `teamCommitment` (a retreating, pressured player reaching for a flash
reads as offensive, not defensive — flash isn't a retreat tool the way smoke is).

**One-shot, not a `Push`/`Hold`-style standing commitment:** `TacticalAi.execute`'s
`ThrowSmoke`/`ThrowFlash` cases call `RoundSimulator.throwSmoke`/`throwFlash`, decrement
the per-round counter, and immediately set `exec.action = null` — `advanceOneTick`'s own
`exec.action == null` check then forces a fresh decision the very next tick, rather than
holding the (now-consumed, now-ineligible) throw for `COMMIT_TICKS` the way a real
zone commitment would. Deliberately not a `ZoneObjective`: `isCurrentCommitment` matches
`ZoneObjective` candidates across types by zone alone (so `Push(A)` and a later
`Hold(A)` recognize each other as "the same commitment"), and a player already
committed to `Push(A)` getting F4's sticky-bonus nudge toward `ThrowSmoke(A)` just
because the zone string matches would be an accidental coupling between two genuinely
different decisions, not a real hysteresis case.

**The role catalog's own "reserved" notes had already specified this exact shape before
H4 existed** — `data/roles.json`'s metadata flagged Anchor's "uses utility to buy time
when pressured," Entry's "uses utility fast," Support's "offers utility for fights,"
and Lurker's "don't throw utility when unknown" as blocked purely on Block H's mechanic
not existing yet, each explicitly cross-referenced to the others' identical status. This
pass fills in exactly those four, as plain `preferAction`/`forbid` rules — no new
`RoleRule` type needed for Anchor/Entry/Support (`PreferActionRule("ThrowSmoke", 0.3)`
etc.), matching the project's own stated preference ("a new role is data, a new rule
type is rare"). Lurker needed one new `RoundCondition`, `AlreadyEngaged` (holds when
`RoundSimulator.combatStatusOf` reports a live target), wrapped in a `ConditionalRule`
negated — the forbid only applies while NOT yet engaged, matching "don't throw utility
when unknown" precisely: once a fight has already revealed the lurker's position,
staying silent has nothing left to protect.

**`UTILITY_FOCUS`'s own disposition-bias hookup was predicted, not newly designed:**
`DispositionBias`'s class doc, written back at F5, already named Block H's utility
decisions as "a much more natural, stronger future home for this axis than anything
available" before H4 existed. This pass is that follow-through: `ThrowSmoke:
teamCommitment` and `ThrowFlash:teamCommitment` both bias toward the team-setup pole
(`-utilityFocus`, same sign convention as the two pre-existing cells,
`PickupBomb:teamCommitment` and `Defuse:teammatesCovering`) — a team-setup-leaning
player weighs "does this actually help my team" more heavily before spending one of a
round's few throws, an own-frags-leaning player less.

**A real test bug surfaced and was fixed during this pass, not a production bug:** an
early version of the Lurker role-integration test asserted "no `UtilityThrown` event
anywhere in the stream," which also captured an *unassigned* filler player throwing
freely under the same favorable test weights (roles only restrain players they're
actually assigned to — the filler had none). Diagnosed by adding temporary per-tick
debug output, confirmed the Lurker itself never threw, and narrowed the assertion to
that player specifically before removing the debug prints. Documented here rather than
just quietly fixed, per this session's own practice of not hiding a diagnosis that
briefly looked like a production defect.

## 2026-09-16 — H5: rerun G with utility, preserve gates and expose utility policy failures

**Decision:** Reuse the G experiment and the existing extracted Mirage cohort after
H1–H4 and utility-aware facing. H5 is a measurement/tuning pass, not permission to
fit every placeholder constant to aggregate professional outcomes. The complete
protocol and evidence live in `data/calibration/2026-09-16-utility/`.

Repeat all eight attribute curves on both sides of Arena and Control, plus the
Anchor/Entry Discipline probes. Re-audit the exact freeze-end loadout cohort and
its hashes. Extend the previous bounded weight search with two smoke pressure
weights. Candidate selection still excludes geometry-dependent opening times and
J-gated ADR, duration, plants and side wins. Require held-out directional validation
and an independently resolved loss improvement on all three confirmation maps
before promoting any candidate. Check the actual per-round seeds as well as the
provenance sidecars before computing paired uncertainty.

**Why no positive flash-weight search:** `ThrowFlash` currently has one consideration.
The normalized geometric mean is `exp(w * log(f) / w) = f` for every positive `w`.
Changing the baseline weight or its disposition multiplier therefore cannot change
this score. Smoke has two factors, so its ratio is identifiable. A new decision
factor would be a behavior/design change, not an honest claim of weight calibration.

**New raw evidence:** `EventExport` adds an optional `utility.csv` containing the
existing throw/activation/blind events in original event order. It infers no flash
assist or blind uptime; overlapping exposures are counted separately. The five
neutral D6 tables keep their schema and shared reducer. Fire damage/deaths, which
the H4 AI cannot emit, fail before writing a round instead of silently omitting
them. Complete fire statistics/export support remains necessary before Molotov AI
is enabled. `Scenario` now fingerprints the actual fixed smoke/flash inventory and
H1–H4 policy (`H5-v1-utility`). No engine RNG, decision rule or combat formula is
changed by this measurement infrastructure.

**Exploratory diagnostic kept separate from selection:** The Arena T Consistency
sweep exposed a negative effect. On 500 new paired seeds, Consistency 50→90 changes
win rate by −12.4 pp under the baseline policy, but +8.8 pp with flash's base score
set to zero on both teams. This supports a utility-policy interaction rather than
weakening the Consistency mechanic to conceal it. Zero score is not a hard utility
disable: candidates and decision noise remain. The ablation is not a production
candidate and does not satisfy H4's useful-utility requirement.

**Limits remain explicit:** All-80 rosters are controlled fixtures, not inferred
professional attributes. Old G outcomes predate spacing/facing fixes as well as
utility, so historical before/after figures do not isolate utility's causal effect.
Current trade/opening distributions and a separate Map1 encounter audit make those
remaining discrepancies inspectable. H5 does not invent armor/economy, Molotov
intent, H1b's legacy Trade fix, grenade trajectories or IGL coordination.

## 2026-09-17 — Repair local utility before Block I, coordinate through I later

H5 was committed as `1c4228a`. The user explicitly authorized evaluating its
follow-up and implementing work that should precede I. Opportunity, target selection
and local spending costs precede I because wasteful flashes confound IGL style and
Consistency measurements. Team execute synchronization belongs to I's received-intent
contract; conditional effect fitting and Molotov statistics are separate work.

Use a bounded, deterministic geometry planner receiving decayed zone samples and
own-team position/facing/movement. It never receives enemy positions or orientations.
Direct targets must be walkable and statically visible from the thrower. Flash value
uses live LOS, uncertain enemy facing and friendly exposure. Smoke value measures
currently clear threat lines that the proposed smoke would block, with a cost for
advancing teammates. Five samples per believed zone bound the search; immutable map
samples are cached. Executed friendly throws reserve their local effect area through
flight/effect time, reducing redundant spending without a hard lockout.

Expected resource value combines geometrically with preference after removing the
generic consideration floor, and scales positive role bonuses. Zero opportunity
is not raised to that floor. Existing per-candidate noise
still applies, so utility remains a judgment rather than a new hard permission gate.
The single flash preference weight remains mathematically inert; no pretend weight
fix is introduced. One existing RNG remains, with no planner draws or within-round
parallelism. Engine behavior changes intentionally invalidate historical event hashes;
the final scenario fingerprint is `H5-v3-local-utility`.

The first development comparison (`H5-v2-local-utility`, 5,000 rounds) exposed
near-total suppression: multiplying already bounded preference and resource scores
made useful throws too weak. Preserve that evidence and use fresh seeds for the
revised geometric composition. Flash opportunity saturates at one credible close
enemy under its unknown-cone prior; friendly cost is applied after saturation so
more enemies cannot erase friendly harm. Flash overlap uses the actual effect
range rather than a smaller independent target-distance heuristic.

Rejected: a spawn timer (symptom only), extra grouping factors (no target usefulness),
and a full trajectory/team scheduler (premature dependency on I). Resource-value
normalization, uncertainty priors, and overlap costs are design placeholders needing
future calibration; they are not measured grenade-effect constants. Current-facing
friendly prediction and sparse zone geometry have explicit accuracy limits.

Before I, validate focused behavior and the Consistency interaction on fresh paired
seeds against the frozen H5 runtime. Full G/H5 weight search and distribution review
follow I P10 and J, whose tempo/economy mechanisms are needed for those comparisons.
This resolves the measurement prerequisite without falsely closing realism acceptance.

Validation also corrected two old fixture assumptions: grouping without any usable
threat now asserts no immediate flash, with a separate known-threat pre-site throw
test proving positive behavior. The anchor test asserts the anchor's smoke, rather
than assuming nobody else (or decision noise) can produce another utility event.
The zero-pressure test remains in place and caught an intermediate score-floor
promotion bug; the final geometric composition removes that floor before combining
scores. A hidden-enemy-position mutation with identical knowledge leaves the throw
unchanged. Final outcomes and the rejected development pass are retained in
`data/calibration/2026-09-17-local-utility/REPORT.md` and its JSON evidence.

**Pre-I handoff audit:** The follow-up's pre-I implementation and focused validation
are complete. No further engine change is required to begin P0/P1. `IGL-prework.md`
now carries a completed prerequisite checklist, corrects its stale pre-H inventory,
and assigns utility intent to P3, local adherence to P4, coordination/evidence to P6,
full G/H5 repetition to P10, and effect/fire/J work to explicit later capability
gates. H1b remains a separate legacy-API repair before production reuse, not a blocker
for the current simulator. This updates planning status without claiming that I or
full professional realism has been implemented.

## 2026-09-17 — Block I P0/P1: shared round-construction ownership contract

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-17-block-i-p0-p1-round-construction.md`.
`engine.core.StandardRound.assemble()` builds one standard round's `Engine`,
`RoundState`, `TacticalAi` and `KnowledgeBasedFacing` from a `RoundSetup`, but
deliberately stops short of constructing `RoundSimulator` itself — it returns an
`Assembly` bundle instead, and leaves the two-phase `attachSimulator` calls
(`KnowledgeBasedFacing.attachSimulator` then `TacticalAi.attachSimulator`) to its
callers. Separately, `batch.Scenario` (not `engine`) owns `toRoundSetup()`, the
conversion from batch's roster/JSON DTOs into the engine-owned `RoundSetup`.

**Rationale for `StandardRound` not building `RoundSimulator`:** a caller — batch's
optional `EncounterTrace` — may need to wrap the driver `Assembly.look()` returns
before `RoundSimulator`'s constructor can run, and that constructor needs the final
driver up front. There's no way for `StandardRound` to hand back a fully wired
`RoundSimulator` without also deciding, on `EncounterTrace`'s behalf, whether the
driver gets wrapped first — a decision that belongs to the caller, not the shared
factory. Pushing the two `attachSimulator` calls onto callers is the direct
consequence: those calls need the `RoundSimulator` instance, which by construction
doesn't exist until after `assemble()` has already returned.

**Rationale for `Scenario` owning the conversion, not `engine`:** `engine` must never
depend on `batch`'s types (roadmap 1.1 / CLAUDE.md's module boundary rule, enforced by
Gradle, not discipline), so a conversion that reads `batch`'s `Roster`/JSON DTOs has to
live on the `batch` side of that boundary — concretely, as a method on `Scenario`, the
type that already holds those DTOs, rather than as a free function or a second type.

**The `PlayerId` 1-5/6-10 identity scheme is inherited, not new:** team A occupies ids
1-5, team B occupies ids 6-10, in roster slot order, regardless of which side each team
is playing. This is the scheme `BatchRunner.play()` and `LiveRound` already used before
this branch (see the 2026-09-08 "D1–D4 samples are independent rounds until Block J"
entry above); this branch relocated it into `Scenario.toRoundSetup()` rather than
changing it. `RoundSetup.players()`'s ordering is now documented as replay-affecting —
it flows unchanged into `RoundState.players()` and determines
`RoundSimulator.detectFootsteps()`'s iteration and belief-mutation order — but that's
only enforced against `toRoundSetup()`, today's one producer, via a pinning test
(`ScenarioTest.toRoundSetupOrdersPlayersOneThroughTenAscending`). Enforcing it across
multiple producers is explicitly deferred to P2, once a second producer (e.g. a replay
loader) actually exists to enforce it against.

## 2026-09-17 — Block I P2: round decision barrier, journal and tick ownership

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-17-block-i-p2-round-lifecycle.md`, which implements
`docs/superpowers/specs/2026-09-17-block-i-p2-round-lifecycle-design.md`. `Engine`
gains a second, round-aware constructor family (`Engine(RoundSetup, long)` and
`Engine(RoundSetup, long, BiFunction<Assembly, Engine, RoundDriver>)`), a `MatchPhase`
lifecycle (`CREATED → AWAITING_ROUND_DECISIONS → RUNNING → FINISHED`, with
`ROUND_ENDED` reserved for P9), a two-sided `submit(Side, Decision)` barrier for
`RoundStart`, and an accepted-input `journal()` that a replay can resubmit to
reproduce the same `RoundState`. `Engine` now owns round tick advancement
(`advanceOneTick()` delegates to its `RoundSimulator` and watches for
`round().isOver()`), inverting the old direction where `RoundSimulator` drove ticks
independently of `Engine`. `LiveRound`'s standard-round path and `BatchRunner.play()`
were both migrated onto this API in the same slice.

**Why the round-aware API is additive rather than reshaping `MatchSetup`:** roughly
fifty existing non-round `Engine`/`MatchSetup` call sites across the combat/AI/
perception test suites have nothing to do with round decisions. Changing `MatchSetup`'s
shape (or `Engine`'s single constructor) to carry round-construction data would force
all of them to churn for no behavioral reason. A second constructor family, gated
internally on `roundSetup` being non-null, keeps every legacy call site — and its
`Phase`/`MatchStart`/`Acknowledge` dance — completely untouched.

**Why `StandardRound.assemble` gained a `(RoundSetup, Engine)` overload instead of
`Engine` building an independent inner `Engine` for round assembly:** roadmap 1.1's
"exactly one RNG instance per match" rule forbids a second `Rng` for the same match.
`submit(Side, Decision)`'s round-assembly step reuses the calling `Engine`'s own `Rng`
by passing `this` into `StandardRound.assemble(roundSetup, this)`; the older
`(RoundSetup, long)` overload that mints its own `Engine`/`Rng` from a seed survives
only for `StandardRoundTest`'s narrower, non-round-aware assembly checks.

**Why the driver-decoration seam is a `BiFunction<Assembly, Engine, RoundDriver>`
value passed in from `batch`, rather than `engine.core` knowing about
`EncounterTrace`:** `EncounterTrace.sample`/`attach` are package-private to `batch`,
and `engine` must never gain a dependency on `batch` (CLAUDE.md's module boundary,
enforced by Gradle). The factory receives the assembled `Assembly` (for
`EncounterTrace.sample`, which needs `TacticalAi` separately from the driver) and the
`Engine` itself (for reading `state()`'s tick index), and returns whatever
`RoundDriver` the round actually runs with — `(assembly, engine) -> assembly.look()`
for no decoration.

**Why `LiveRound`'s lab and standard-round branches use different tick-driving calls**
(`simulator.advanceOneTick()` directly for lab, `engine.advanceOneTick()` for standard)
even though both eventually reach the same `RoundSimulator.advanceOneTick()`
internally: `CombatLab`/lab mode builds a legacy `Engine` from `MatchSetup` alone, which
has no `RoundSimulator` to delegate to — routing it through `engine.advanceOneTick()`
would silently stop it from simulating anything. The standard-round path's `Engine`
genuinely owns the round, and driving it through `engine.advanceOneTick()`/
`isFinished()` keeps `MatchPhase` correctly synchronized; calling `simulator` directly
there would leave `roundPhase` stuck at `RUNNING` forever.

**Why `Engine.advanceOneTick()` tolerates one extra tick past `FINISHED` instead of
throwing:** the original implementation threw `IllegalStateException("round already
finished")` in that branch, mirroring the two genuine caller-error throws above it
(advancing while awaiting round decisions, submitting without a pending decision
point). But a throw-on-extra-tick contract is a foot-gun for any future frame- or
poll-driven caller, not just this one — exactly what `LiveRound.step()` turned out to
be: JavaFX's render loop calls `step()` on its own cadence and has no way to
synchronously stop calling it the instant the round ends, so an extra `step()` after
`FINISHED` is a benign, expected race rather than a caller bug. `BatchRunner`'s
`while (!engine.isFinished())` loop never reaches that branch, so batch behavior is
unchanged. No existing test asserted the old throw — the Task 2 reviewer had already
flagged that exact gap as untested — so tolerating the extra tick fills a known gap
rather than reversing something proven correct. The fix lives in `Engine` itself
(a one-line no-op returning `state` unchanged) rather than as a guard in
`LiveRound.step()`, since the contract question is `Engine`'s to answer for every
caller, not `LiveRound`'s alone.

**Why the journal replay test re-submits `AcceptedInput`s directly instead of adding
the spec's `RoundDecisionReplayController`:** §6 of the design spec called for a
dedicated `Controller` implementation — constructed from a recorded `AcceptedInput`
list, returning each `Decision` in order, and throwing if the live protocol asks for
more decisions than were recorded (the "a replay version mismatch fails clearly"
half of the DoD). `RoundTickOwnershipTest.liveRunAndJournalReplayProduceTheSameEventHash`
proves the *behavioral* half instead — looping `engine.submit(input.side(),
input.decision())` straight over the journal and asserting the resulting
`EventStream.contentHash()` matches the live run — since nothing in this slice
actually consumes a replayed journal in production; building the dedicated type now
would be speculative. `RoundDecisionReplayController` itself, and its
mismatch-fails-clearly contract, are deferred to whichever later slice (P5 or P9)
first loads a recorded journal for real.

## 2026-09-17 — Block I P3: gameplan vertical slice

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-17-block-i-p3-gameplan-vertical-slice.md`, which
implements `docs/superpowers/specs/2026-09-17-block-i-p3-gameplan-vertical-slice-design.md`.
`engine.tactics` gains `GameplanDefinition`/`GameplanSlot`/`UtilityObjective`/
`TacticArchetype`/`GameplanAssignment` (five-slot, single-phase zone-and-utility plans
for one side on one map) and a `GameplanLoader` that validates them against a loaded
`GridMap` and `RoleCatalog` before anything downstream sees them. `TacticalAi` gained a
9-arg constructor taking per-player `gameplanZoneObjectives`/
`gameplanUtilityObjectives` maps, and `UtilityPlanner.plan()` gained a `requestedZone`
parameter. Two fixture plans (`data/tactics/measured-default-t.json`,
`data/tactics/mid-push-t.json`) and `GameplanBehaviorComparisonTest` close the slice out
by proving the mechanism actually changes behavior, not just that it type-checks.

**Why no new `TacticalAction` types were needed:** `Push`/`Hold` were already
zone-parameterized (`Push(ZoneId)`, `Hold(ZoneId)`) — the only gap was that
`candidatesFor()` hardcoded their zone argument to `siteA`/`siteB` regardless of what a
bound player's actual objective was. Reading `gameplanZoneObjectives.get(player.id())`
where present, and falling back to the two hardcoded sites otherwise, was enough; no
new action, no new scoring path.

**Why a bound player's site candidates are replaced, not added-to-with-a-bonus:** P3's
DoD asks for a mechanical proof that a plan changes a player's real goals — the
comparison test needs to see players who are physically incapable of choosing a
non-plan zone, not players who are merely nudged toward one. A probabilistic
bonus/multiplier on top of the existing site candidates would have left the effect
size dependent on `AiWeights` tuning, exactly the kind of noisy, easy-to-fake signal
this slice needed to avoid. That's deliberately deferred, not rejected: P4's
Discipline/RoleRule integration is where a soft, overridable bias belongs, once there's
a reason for a bound player to ever deviate from their plan.

**The `atASite` → `atDestination` fix, and why it was necessary:** `candidatesFor()`'s
existing gate for offering `Peek`/`Reposition` only fired once a player's current zone
equaled `siteA` or `siteB` — reasonable when every T/CT was always headed to a site,
but wrong once a gameplan could bind a player to a non-site zone like `MID`. Without
the fix, a MID-anchored player would arrive, have nothing left to do (Push to a zone
it's already in is a no-op the scorer never picks), and simply stand still for the rest
of the round instead of peeking or repositioning within MID. `atDestination` now also
treats a bound player's own `objectiveZone` as "arrived."

**Why `engine.ai` importing `engine.tactics.UtilityObjective` is intentional and
one-directional:** the original design spec's language implied `engine.ai` and
`engine.tactics` were fully decoupled; in practice `TacticalAi`'s constructor and
`UtilityPlanner.plan()` both need to read a gameplan's per-slot utility priority, which
is a `tactics` type. The roadmap's own stated module layering is
`engine.tactics` → `engine.ai` (tactics sits below ai, the way `combat`/`perception`
sit below `ai`), so this import is the correct direction and was always intended — this
entry corrects the design spec's over-stated claim rather than reflecting a deviation
from it. The layering is genuinely one-directional as of the P3 whole-branch fix wave:
`GameplanLoader` originally imported `engine.ai.RoleCatalog` to validate slot role
names, a real cycle that contradicted this same paragraph's own claim; it now takes a
`Predicate<String> roleExists` instead, so `engine.tactics` production code has zero
imports from `engine.ai`, and `TacticalAi`'s import of `engine.tactics.UtilityObjective`
is the sole remaining, intentional cross-package dependency.

**Why the utility-intent bonus is a multiplier applied in `UtilityPlanner.plan()`'s
search loop, not inside `value()`:** it matches the existing reservation-overlap
penalty's own placement (`value /= 1 + 4 * overlap`, applied after `value()` returns,
in the same loop) rather than introducing a second convention for the same kind of
post-hoc adjustment. Multiplying a value that's already `> 0` — instead of adding a
flat bonus, or applying the multiplier inside `value()` before the reservation penalty
and remaining-grenade discount run — guarantees `REQUESTED_ZONE_BONUS_MULTIPLIER`
(1.5) can never turn a zero-opportunity target (no visible threat, no useful cloud/
flash placement) into a chosen throw; a gameplan can amplify a real opportunity, never
invent one.

**`schemaVersion` is validated but not carried into `GameplanDefinition`:**
`GameplanLoader` rejects any `schemaVersion` other than `1` at load time, but that field
never appears on `GameplanDefinition` itself — it's a file-format concern (which JSON
shape the loader understood), distinct from `revision`, which identifies the plan's
actual content and does need to survive into the loaded type.

**Why this slice's comparison test builds its own round construction rather than
reusing `StandardRound`/`BatchRunner`:** no production caller resolves a
`GameplanAssignment` into player-bound objectives yet — that's P5's job, once an IGL
selector exists to pick a plan and bind it to a roster, and P8's job to route the
result into `BatchRunner`. Routing `GameplanBehaviorComparisonTest` through
`StandardRound` today would mean inventing a fake integration point now and discarding
it once the real one lands. `GameplanBehaviorComparisonTest` instead builds a minimal
`Engine`/`RoundState`/`TacticalAi`/`KnowledgeBasedFacing`/`RoundSimulator` harness
directly, the same primitives `StandardRound.assemble()` wires together, and asserts
that the `mid-push-t` fixture's five T players spend measurably more of the round's
first 200 ticks in `MID` than `measured-default-t`'s players do, averaged over ten
seeds (100–109) — confirmed manually per-seed, not just on the averages: 9 of 10 seeds
show the mid-push plan strictly ahead (one seed, 111 vs. 128 ticks, is the sole
exception), and the ten-seed averages differ by roughly 2.8x (≈323 vs. ≈115 ticks),
consistent with a real positional effect rather than seed noise or a wiring defect
that would have made the two plans indistinguishable. This "early MID-zone presence"
metric substitutes for the design spec's originally-sketched "tempo proxies
(early-contact timing, plant-zone distribution)" — chosen as the more direct,
unambiguous signal for these two specific fixtures, which differ from each other
exactly in whether a player is bound to `MID` or a site, with no plant/contact
machinery needed to observe it. The P3 whole-branch fix wave added a second run of the
same comparison under the real, bundled `data/ai_weights.json` (instead of the
all-zero weights the original test deliberately used, to isolate wiring from scoring)
— the effect holds there too, smaller but still clearly measurable: ≈189 vs. ≈95 avg
MID ticks (≈2.0x), confirming the mid-push fixture's behavioral difference survives
real `Consideration` scoring, not just an unweighted enumeration-order artifact.

## 2026-09-18 — Block I P4: gameplan calls route through the existing RoleRule pipeline

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-18-block-i-p4-discipline-role-rule-integration.md`.
P3's gameplan zone objectives were previously an unconditional mechanism —
`candidatesFor()` swapped a bound player's site candidates outright, with no chance for
the player to disobey. P4 replaces that with a merge at `TacticalAi` construction
(`mergeWithGameplanZoneObjectives`): a bound player's effective `RoleAssignment` has its
zone rebound to the gameplan objective and is guaranteed to carry
`InjectZoneCandidateRule`/`ForbidElsewhereRule`/`PreferZoneRule` for the one action their
side actually offers (`Push` for T, `Hold` for CT), added only where the role doesn't
already define one for that action. The merge resolves each bound player's side from the
round's player list, so a T-side call only ever injects `Push` rules and a CT-side call
only ever injects `Hold` rules — the two sides' mechanic rules are never both attached to
the same bound player regardless of which action name happens to appear first in
iteration order.

**Why no new `RoleRule` type was needed:** the key grounding fact is that
`InjectZoneCandidateRule`/`ForbidElsewhereRule`/`PreferZoneRule` all read
`RoleAssignment.zone()` dynamically rather than capturing a zone at construction time.
Rebinding a player's assignment zone alone is enough to retarget every rule that already
reads it — a call is just a different zone flowing through the same pipeline an
`Anchor`'s own site preference already uses.

**Why the merge happens once at construction, not as a new branch inside
`candidatesFor()`:** keeps exactly one place — `chooseAction`'s existing `RoleRule`
loop — responsible for Discipline-gated filtering, instead of two parallel mechanisms
with different obedience semantics living side by side. `candidatesFor()` itself is
unchanged by P4; everything it needs to know about a call arrives pre-folded into
`roleAssignments`.

**Why `Disposition.INDEPENDENCE` is the default governing axis for a synthesized call
rule:** a player's own role, when it already defines its own zone-mechanic rules under a
different axis (e.g. an `Anchor`'s `ForbidElsewhereRule` under `AGGRESSION`), keeps that
choice — the merge only ever adds a rule for an action the role doesn't already cover.
`INDEPENDENCE` governs solely the rules the merge itself synthesizes, as the more
appropriate axis for "will this player run off and do their own thing instead of
following a call." `CALL_PREFER_BONUS = 0.3` is an unsourced placeholder, pending Block
D6/G3 calibration, matching this file's other Disposition-adjacent constants' status.

**Why P3's exact-candidate-list tests were replaced, not extended:** a probabilistic,
Discipline-gated mechanism is incompatible with an exact-candidate-list assertion by
design — once disobedience is possible, "the candidate list is exactly X" is no longer a
true statement about the system. The replacement tests assert statistical
Discipline/Disposition compliance instead, mirroring `ForbidElsewhereRuleTest`'s already-
established pattern for the same kind of probabilistic rule. This is a deliberate
consequence of P4's design, not a test regression.

**Why `gameplanUtilityObjectives`/`UtilityPlanner`'s requested-zone mechanism is
untouched:** it was already a bounded local-scoring multiplier (`REQUESTED_ZONE_BONUS_
MULTIPLIER`, applied post-`value()` the same way the reservation-overlap penalty is) with
no hard obedience roll to soften. IGL-prework §8's "no second obedience roll" requirement
was already satisfied there before P4 started, so P4's scope is exactly the zone-
objective mechanism and nothing in `engine.tactics`'s utility path.

**Note on `atDestination` widening:** as a side effect of reading the merged
`RoleAssignment` instead of a separate gameplan-objective field, `candidatesFor`'s
`atDestination` check (governing Peek/Reposition eligibility) went from "the gameplan
objective zone" (P3) to "any assigned role zone" (P4) — a real widening of F6 behavior,
currently a no-op given the data (every zone in `data/` is `A_SITE` or `B_SITE`, both
already covered by the existing site checks), but it would matter the moment a non-site
F6 role assignment (e.g. a `MapControl` player pinned at `MID`) exists outside the
gameplan-call path too.

## 2026-09-18 — Block I P5: IGL designation, profiles, Leadership, recommendation evaluator

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-18-block-i-p5-igl-designation-profiles-leadership.md`.

**Why `Leadership` was added via the same stacked-compatibility-constructor pattern
`Discipline` already established:** `Attributes` gained a ninth field, `leadership`,
the same way `discipline` joined as its eighth — a new canonical 9-arg constructor,
plus the existing 7-arg and 8-arg convenience constructors kept in place, chained so
the 8-arg one now defaults `leadership` to a neutral `50` instead of being the
canonical form. Every copy site that constructs an `Attributes` from parsed or
generated data had to learn the new field: `Attributes` itself (the constructor
chain and its Javadoc), `batch.Skill` (the roster-fitting record `Attributes`
round-trips through), and `batch.Inputs.parseRoster` (the JSON reader). One
site explicitly needed **no** change: `viewer.LiveRound`'s hardcoded 7-arg
`Attributes` call still compiles and still runs, because the 7-arg constructor
still exists and now defaults both `discipline` and `leadership` transitively
through the constructor chain - exactly the backward-compatibility property this
pattern exists for.

**The package-cycle constraint discovered and resolved during this slice's own
grounding:** `RoundSetup` needed a way to carry a designated IGL's recommended
gameplan into round construction, and the natural type for that is `engine.tactics
.GameplanAssignment`. But `engine.tactics` already imports `engine.core` (roles,
zones, player ids), and `engine.core` must never import `engine.tactics` back -
Java has no forward-declaration escape hatch for a two-package cycle, and the
roadmap's package-boundary rule (CLAUDE.md, roadmap 1.1) isn't negotiable inside
`engine`. `RoundSetup` therefore carries `gameplanZoneObjectives`, a flattened
`Map<PlayerId, ZoneId>`, instead of the typed assignment - the same information a
`GameplanAssignment` provides via `zoneObjectivesByPlayer()`, stripped of its own
type so the dependency only ever runs one way.

**Why `gameplanUtilityObjectives` production wiring remains deferred:** unchanged
status from before this slice. `UtilityObjective` hits the identical `engine.core`
↔ `engine.tactics` cycle constraint as above, and nothing in P5's own scope - IGL
designation, profiles, Leadership, the recommendation evaluator, and zone-objective
wiring - required a utility-objective consumer to exist yet.

**The RNG-sequencing reason `Scenario.toRoundSetup(Rng)` is a new, additive
overload rather than a change to the existing no-arg one:** `TeamPlanEvaluator
.recommend`'s bounded-error noise draw needs an `Rng` instance, and at the point
`toRoundSetup()` traditionally runs (scenario → engine-type conversion, no match
yet under way) there is no match-scoped `Rng` in scope to give it - only a caller
holding one at a higher level (`BatchRunner`, a future viewer entry point) can
supply it. Retrofitting the no-arg overload to require an `Rng` would force every
existing caller, including every P0-P4 test and scenario that never touches IGL
recommendation, to thread one through for no behavioral benefit. Full unification
with the match's single RNG stream - one `Rng` instance flowing from seed through
recommendation through every in-match draw - is `DecisionPoint` territory (P6/P8
per the roadmap), explicitly out of scope for this slice; the two-overload split is
the interim seam.

**Why `estimatedTacticalValue` is an explicit `0.0` rather than a fabricated
per-plan prior:** nothing in this slice's grounding produces a trustworthy signal
for "how tactically good is this plan," and inventing one would just be a second
unsourced placeholder stacked on top of the already-unsourced `styleAffinity`/
`impliedRisk` constants - worse, it would be an *invisible* one, since a flat prior
and a fabricated-but-wrong prior both compile and both pass a naive smoke test.
Leaving it `0.0` and explicit keeps every point of fabrication visible in the
formula itself. "Quality" of the decision is still measurable even with a flat
prior, through decision *reliability* rather than decision *content*: at
`leadership = 100` the noise term vanishes entirely and the evaluator always
selects the designated IGL's own noise-free best plan (by `styleAffinity` and
`impliedRisk` alone); at lower leadership, noise increasingly perturbs the
selection away from that same plan. `TeamPlanEvaluatorTest`'s statistical test
(`higherLeadershipPicksTheDesignatedIglsOwnTruePreferenceMoreReliably`) asserts
exactly that monotonic reliability trend across a batch of seeds, not "the right
plan gets picked" in any single trial - the only claim a flat prior actually
supports. That test needed its own seed-decorrelation fix, unrelated to
production code: `java.util.Random`'s first `nextDouble()` draw doesn't diffuse
well across small sequential seeds (`0..499`), so the test multiplies each seed by
a constant (`2654435761L`) before constructing the `Rng`, confined to that one
test method - a test-methodology detail, not a change to `Rng` or any production
class.

**That the 5!-permutation assignment optimizer was explicitly scoped out, per the
user's own choice:** P5 does not search over every possible player-to-slot
assignment for a plan's five roles; `GameplanAssignment`'s existing fixed-binding
mechanism from P3 (roster slot order to plan slot order, positionally) remains the
only assignment path a recommendation produces. `TeamPlanEvaluator.recommend`
takes `orderedPlayers` and binds them exactly as it receives them.

**Build-config aside, discovered while adding P5's batch-level integration test:**
`batch/build.gradle.kts` never configured the `cssim.dataDir` system property
needed to load real `data/tactics/*.json` fixtures at test time - fixed by
mirroring the identical convention already established in `engine/build.gradle.kts`
and `tools/build.gradle.kts`, not a new pattern.

## 2026-09-18 — Block I P6: phase graphs, typed predicates, restricted evidence, call delivery, dead-IGL policy, utility coordination

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-18-block-i-p6-phase-graph-conditional-calls.md`,
which implements
`docs/superpowers/specs/2026-09-18-block-i-p6-phase-graph-conditional-calls-design.md`.
`engine.tactics` gains a bounded phase graph (`GameplanPlan`/`GameplanPhase`/
`PhaseTransition`/`TransitionKind`) wrapping existing `GameplanDefinition`s as
nodes, a closed three-valued (`TriState`) predicate vocabulary (`CallPredicate`'s
seven permitted types plus bounded `AllOf`/`AnyOf` composition), a
`RestrictedRoundView`/`TeammateStatus`/`BombStateSummary` immutable evidence
snapshot, a typed `Call` payload with revision/expiry semantics, and
`ReadinessStage`/`UtilityReadiness` utility-coordination tracking. `engine.ai`
gains `GameplanPhaseExecutor`, a `RoundDriver` decorator that evaluates phase
transitions, delivers calls, and tracks utility readiness once per tick, plus two
new package-private mutators on `TacticalAi`. `engine.perception.BeliefState`
gains one additive read-only accessor, `allBeliefs()`.

**The key architectural finding that shaped this whole slice:** grounding traced
through the pre-round `Engine`/`Controller`/`Decision`/`RoundDecisionView`
protocol P2 built out and found it was never actually activated — `Decision` is
still `sealed interface Decision permits Acknowledge`, `RoundDecisionView` is
still the content-free `record RoundDecisionView(Side side, int roundIndex)`, and
P5's `TeamPlanEvaluator` runs entirely before `Engine` even exists (inside
`Scenario.toRoundSetup(Rng)`), bypassing the protocol completely. That's a real,
already-shipped divergence from IGL-prework's own critical-review table, which
called for defining the protocol's contract in P2 and consuming it in P5, adding
live evidence in P6. Retrofitting P6 onto a protocol that was never wired to
anything would mean building the wiring for the first time under P6's own name
while also bolting on live in-round evidence — two unrelated problems solved
badly at once. P6 instead builds an entirely new in-round mechanism,
`engine.ai.GameplanPhaseExecutor implements RoundDriver`, mirroring
`KnowledgeBasedFacing`'s own proven decorator pattern: wrap another
`RoundDriver`, do per-tick work, delegate the rest unchanged. This requires zero
changes to `engine.core` — not `RoundSetup`, not `StandardRound`, not
`RoundSimulator` — because implementing an interface from `engine.ai` is not an
import-direction violation, and `RoundSimulator.advanceOneTick()`'s existing call
order (`deliverPendingComms()` → `driver.advanceOneTick(round)` → movement/
perception/combat) already gives "after comms delivery, before local action
decisions" for free once `GameplanPhaseExecutor`'s own work runs as that
`driver.advanceOneTick` call. The `Engine`/`Controller`/`Decision` protocol
remains exactly as P2 left it, still dormant.

**Why `RestrictedRoundView` is a new type rather than a grown `RoundDecisionView`:**
`RoundDecisionView` is fundamentally a pre-round type — it exists at the moment a
`RoundStart` decision is being made, before any round tick has run, before any
belief state has accumulated sightings or comms. `RestrictedRoundView` needs to
carry live, tick-by-tick in-round evidence — a designated IGL's own decayed enemy
beliefs, current teammate zones/alive status, current bomb state — none of which
has any meaning at `RoundDecisionView`'s pre-round moment. Growing
`RoundDecisionView` to also cover this would mean overloading one type with two
irreconcilable lifecycles, one of which (the round-in-progress one) is exactly the
concern IGL-prework's critical-review table flagged as the reason to defer live
evidence to P6. A new, separate type keeps each lifecycle's own invariants honest.

**Why the phase graph wraps unmodified `GameplanDefinition`s as nodes rather than
changing that type:** `GameplanPlan`/`GameplanPhase` are additive —
`GameplanDefinition` itself gained no new fields or constructors. Every P3-P5
caller that only ever knew about a single-phase plan keeps compiling and behaving
identically; a plan with exactly one phase and no transitions is just a trivial
one-node graph, and `GameplanPhaseExecutor` explicitly skips its own per-tick
view-building/transition-evaluation work in that case, so the common case costs
nothing extra at runtime either.

**The three-valued (`TriState`) predicate design:** `CallPredicate.evaluate`
returns `TRUE`/`FALSE`/`UNKNOWN`, combined through Kleene-logic `and`/`or` in
`AllOf`/`AnyOf`, and a transition only fires on `TRUE` — never on `UNKNOWN`.
`EnemyConfidenceInZoneAtLeast` never returns `FALSE` by construction: absence of a
sighting is not proof of emptiness, so failing to clear the confidence threshold
in a zone returns `UNKNOWN`, not `FALSE` — a predicate can assert "I know the
enemy is there," never "I know the enemy is not there." `EstimatedResistanceAtMost`
never estimates `LOW` off silence either: it only reports `LOW` when the observing
zone's own confidence is below a low threshold *and* an explicitly-authored
`alternativeZones` list shows fresh, high confidence elsewhere — positive evidence
the enemy is committed somewhere else, not merely evidence the observer hasn't
looked. Two zones with no evidence anywhere read as `MEDIUM`, never `LOW`. Both
designs make "reject arbitrary expressions" and "lack of a sighting is not proof
of emptiness" structural properties of the type, not documentation the type could
be misused against.

**Why `TacticalAi`'s `roleAssignments`/`gameplanUtilityObjectives` becoming
mutable was a small, low-risk change:** P4 had already built the "take a player's
existing F6 role, rebind its zone, ensure the call-mechanic rules exist" merge as
a pure, static, per-player helper, invoked once at construction. P6 needed the
identical merge callable again, per player, at runtime, on call delivery — so
`roleAssignments` became a mutable `LinkedHashMap` (matching a dozen sibling
fields already mutable the same way, e.g. `currentZone`/`lastSiteChoice`), and a
new package-private `applyGameplanZoneCall` invokes the *same* P4 merge helper
for one player. `applyGameplanUtilityCall` does the equivalent put/remove for the
utility-objective map. Neither is a new mechanism; both are the existing P4
merge, called later and narrower.

**Two deliberate scope simplifications made during grounding, recorded in the
design spec:** utility readiness (`ReadinessStage`/`UtilityReadiness`) is
tick-estimate-only — a delivered call with a utility objective advances `CALLED`
→ `THROWN` → `BLOOMED_OR_DETONATED` on fixed tick offsets from delivery, provided
the thrower stays alive, rather than observing the real throw/bloom/detonation
events. That would require a new `TacticalAi` accessor and read access into
`UtilityPlanner`'s execution internals or `GrenadeFlight`/`SmokeCloud`/
`FlashBang`'s own physical state — surface this slice doesn't otherwise need to
touch, so it's flagged as a follow-up rather than silently dropped. Second,
reservation supersession relies on `UtilityPlanner.Reservation`'s existing
`untilTick` timeout rather than precise early-clearing on death/call-change/
lost-inventory: `Reservation` tracks no thrower identity (it's side-wide, not
per-player) and reserves a `GridPosition`, not the `ZoneId` a gameplan call
actually specifies, so matching one to clear early would mean guessing at
`UtilityPlanner`'s own internal target selection from the outside. A stale
reservation simply times out unconsumed instead.

**The no-designated-IGL gap Task 12's own testing surfaced and fixed:** a side
running a `PRE_AGREED`-only plan with no designated IGL configured could never
transition at all — `advancePhaseGraph` built a `RestrictedRoundView` only when
an IGL was present, and skipped every transition whenever that view was `null`,
including own-team/timer transitions (`ElapsedRoundTicksAtLeast`,
`OwnSurvivorCount`, `BombStateIs`) that need no live IGL evidence to evaluate.
The fix builds the view unconditionally, degrading gracefully with no IGL present
(`observerGameSense` defaults to a neutral `50.0`, `enemyBeliefs` is empty)
rather than gating construction on IGL presence, so own-team/timer facts remain
evaluable regardless. `CALLER_ISSUED` transitions are still correctly gated on
`iglAlive` (now checked directly rather than inferred from view nullness). Fixing
that surfaced a second, previously latent gap: `Call.issuer()` required
non-null, but a `PRE_AGREED` transition firing with no designated IGL now
legitimately issues a call with no live IGL to attribute it to — `Call` now
accepts a null `issuer` for exactly that case, a pure widening of its contract
since no production code or existing test read `Call.issuer()`. `issuer()` still
has no consumer anywhere in the codebase today; migrating it from a nullable
`PlayerId` to `Optional<PlayerId>` (matching this package's own convention —
`GameplanSlot`/`TeammateStatus` both use `Optional` for absence) is owed as a
small, separately-scoped follow-up whenever the first real reader of `issuer()`
is added.

**Call delivery is synchronized, not per-recipient-staggered:** `Call` carries a
single `deliveryTick`, applied to every one of its recipients in the same
`deliverPendingCalls` pass once `now >= deliveryTick` — there is no window in
which two recipients of the *same* call are running different phases from each
other. The design spec originally described a "recipient-effective" delivery
where two recipients' individual deliveries could straddle a few ticks apart;
that specific staggered-timing property was never implemented (single global
`deliveryTick`, not per-recipient ticks) and no task in this slice's plan
scheduled building it — it's real future design/feature work, deliberately
deferred and out of scope for P6, not a defect. The spec has been corrected to
describe the shipped synchronized behavior. Two related code paths in
`deliverPendingCalls` — the delivery-tick-based expiry check and the
per-recipient revision-supersession check — are correct as written for that
future case but are currently unreachable: synchronized delivery plus a
monotonically increasing per-side revision counter means neither branch's
guarded condition can occur under anything this slice ships.

Reference the plan file:
`docs/superpowers/plans/2026-09-18-block-i-p6-phase-graph-conditional-calls.md`.

## 2026-09-18 — Block I P7: personal IGL attention cost

**Decision:** Implemented per
`docs/superpowers/plans/2026-09-18-block-i-p7-personal-igl-cost.md`.

**The mechanism:** being the designated IGL now carries a constant, explicit
personal attention cost, paid entirely inside `DuelModel.tReact`. When a
combatant is flagged `designatedIgl`, `tReact` computes an *effective*
GameSense for that combatant — the real `attributes().gameSense()` reduced by
a fraction that scales with the same combatant's `leadership`: 0.35 lost at
`leadership == 0`, down to 0.25 lost at `leadership == 100`, linearly
interpolated between the two (`IGL_ATTENTION_COST_MAX`/`_MIN`, both unsourced
placeholders pending P10 calibration). Every other input to `tReact` — the
stored `Reaction` attribute, expectation-driven surprise, the flash-penalty
multiplier — is untouched, and the effective-GameSense substitution only ever
happens for a designated IGL; a non-designated combatant's `tReact` is
byte-identical to the pre-P7 formula regardless of their own leadership. At
`gameSense == 0` the cost has no term to act on and vanishes by construction,
independent of designation or leadership — asserted directly rather than left
to formula inspection. `tAim`'s own separate GameSense read (`preAimFactor`)
is out of scope for this slice and was not touched.

**Why `leadership` was reused as the scaling attribute rather than adding a new
one:** it already exists on `Attributes`, and P5 already spends it on
recommendation/decision quality — how reliably a designated IGL's own
preferred plan survives the noisy selection draw. P7's use is a second,
mechanically distinct consequence of the same underlying concept ("how good a
leader are you") rather than a redundant attribute invented to cover one
formula: a strong leader is both a more reliable decision-maker (P5) and less
personally burdened by the act of calling (P7), and both draw on the same
number instead of forcing two attributes to be kept in sync by hand.

**The three-level compatibility-constructor pattern, and why it was chosen
over a narrower single-site change:** `Combatant` gained a trailing
`designatedIgl` record component, `Player` gained a mirrored
`isDesignatedIgl` field, and `RoundSetup.PlayerSetup` gained the same field
one level further out — each as a new canonical constructor, with every
existing shorter constructor preserved and now defaulting the new field to
`false`. This is the identical shape `RoundSetup` already established for
`gameplanZoneObjectives`, not a new convention: stack a canonical constructor,
default outward through the old ones, so every pre-P7 call site — test
fixtures, `viewer.LiveRound`, batch tooling — keeps compiling and keeps its
exact prior behavior with zero edits. The full regression suite staying green
across all three levels is the verification of that claim, not a separate
check. The single point where the flag actually crosses from `Player` into
`Combatant` is `RoundSimulator.toCombatant`, the one production path that
builds a `Combatant` from live match state; `StandardRound.assemble` is the
mirrored crossing point one level up, from `RoundSetup.PlayerSetup` into
`Player`.

**The deliberate scope boundary:** this slice proves the attention-cost
mechanism against a designation supplied directly by a test or by
`RoundSetup.PlayerSetup.isDesignatedIgl`, not against a real selector-driven
production designation — there is still no code path that decides, from
roster/strategy state, who a side's IGL actually is. This mirrors how P6
shipped a proven-but-not-yet-reachable phase-graph/call-delivery mechanism
ahead of any production wiring that exercises it, and matches §12's own
framing of P6 and P7 as independent slices that happen to share an input
concept (IGL designation) rather than a producer/consumer pair where one
depends on the other's completion.

**Verification:** the full project suite (`engine`, `batch`, `viewer`,
`tools`) passes after this slice, `engine` alone at 589 tests — unchanged
from immediately before this task, since Task 6 added no new tests of its
own, only this decisions-log entry.

---

## 2026-09-22 — Executable tactics belong to the shared round contract

**Decision:** RoundSetup carries immutable RoundTactics; Engine consumes its existing
RNG for cached T/CT recommendations at RoundStart. Accepted plan IDs retain complete
phase graphs, initial utility requests and authored roles. Engine installs the phase
executor around its normal facing/diagnostic driver. Batch, viewer and replay all
use this path. Acknowledge accepts the cached suggestion where one exists.

**Rationale:** Flattening decisions to zones lost utility and conditional phases,
and consumer-owned recommendations consumed RNG outside replay. The old rule against
core importing tactics was a package convention, not the enforced module boundary.
We deliberately relax it; engine remains pure Java with no project dependencies.
Replay schema 2 embeds tactic content and checks canonical hashes of map, weapon,
weights, roles and players. Old replay schemas fail explicitly rather than silently
replaying with different policy. No frames or secondary RNG are introduced.

**Utility:** Current received requests are matched to actual own-team throw IDs,
kind and landing zone. Bloom/detonation comes from the physical simulator, including
flashes with zero victims. Time alone cannot create readiness. Superseded intent
cannot erase airborne effects. Directly seen enemy throws create dated SIGHT evidence
about the thrower's observed zone, never the hidden intended landing position.
Absence of a fresh observation yields UNKNOWN. Readiness waits need a terminal
pre-agreed timeout. The existing 50-tick phase floor and 5-tick delivery delay remain
unsourced placeholders; short flash windows can therefore be missed by a poorly
staged plan. This is exposed rather than cured with invented readiness.

**Local calls:** A received utility request uses the existing Discipline-scaled role
preference machinery with a provisional +0.35 kind preference. It does not bypass
positive local opportunity, inventory, friendly-exposure or overlap costs, and it
adds no independent obedience roll. Diagnostics distinguish infeasible/no inventory,
rule-declined, and delayed choices; delayed does not imply disobedience. Delivered
zone goals count as friendly movement intent for local utility costs.

**Scope:** SequenceRunner remains an experimental seed+i sequence of dependent,
fixed-loadout rounds. Its learned site tendency now actually changes subsequent CT
selection. J must supply match-owned RNG and clock, economy, side swaps and match
replay; this integration does not claim those capabilities.

**Follow-up, 2026-09-23:** The real A→B learning experiment exposed a competing-action
bypass: Plant preparation always approached the nearest site. Plant now uses its
latest received destination, including staging until a later site call, and cannot
plant at another site encountered en route. Choosing Plant is still the existing
local AI decision; this adds no forced selection or extra obedience draw. No-plan
nearest-site behavior is unchanged and matches the frozen calibration control on
120 paired checks. Earlier active-plan measurements are retained as pre-correction
diagnostics; final acceptance uses new seed ranges after the correction.

## 2026-09-23 — Accept the pre-J foundation, retain calibration limits

The full repeated G/H5 protocol and fresh final active-IGL/learning experiments are
complete; [acceptance](data/calibration/2026-09-22-pre-j/ACCEPTANCE.md) states the
measured scope. J can start. This does not close G3 professional-distribution
acceptance or §13.5's fire/effect-fitting/full-match gates. Preserve the baseline
weights: the selected training candidate failed held-out validation and independent
confirmation. Adverse Consistency/Communication/Discipline contexts and failed
Map1 plans remain reported. Do not tune combat or reverse an attribute to erase them.


## 2026-09-24 — Start J with stable identity and a frozen simulator rules contract

The user accepted `J-prework.md` and authorized implementation. J-00 now has a frozen
JSON design snapshot under `data/match-rules/`, with explicit money/reset/veto/rating
semantics and source notes. Only the cited historical loss mechanism is independently
primary-source checked; other amounts are project choices, not verified current CS2
constants. This snapshot does not enable gameplay before its typed consumers exist.

J-01 adds `TeamId`, `TeamRoster`, `SideAssignment`, `MatchFormat`, `FullMatchSetup` and
`FullMatchManifest`. Team identity is independent of side; canonical player order is
team A's five roster slots followed by team B's five. Round templates must preserve
that order and stable player attributes/dispositions/IGL designation across maps.
Starting sides and spawn positions may differ. Map pool order is explicit and preserved.
The setup validates overlaps, duplicates, split teams and unknown role/objective owners.
Legacy single-round constructors and execution remain unchanged.

The manifest serializes identities, lifecycle bounds and actual `RoundContent` hashes,
then resolves external round templates by ID and validates hashes on load. It is a
strict setup manifest, not full-match replay: there is no seed, journal or embedded
round content. That distinction avoids claiming schema-3 replay before the J lifecycle
exists. Unknown fields, fractional integers and mismatched content are errors.

Critical review moved new round/event/journal context types to their lifecycle wiring
rather than adding unused event variants now. J-01 remains in progress until that
integration; J-02 will repeatedly assemble rounds in the same Engine, with one RNG
and a monotonic clock. No economy, armor, buy AI or combat changes were made in this
first contract slice. Review and validation evidence: `docs/j/J-01-review.md`.


## 2026-09-24 — Repeated rounds share the existing Engine, with explicit clock domains

J-02 uses the named `Engine.fixedLoadoutRounds` diagnostic factory instead of extending
batch's seed+i SequenceRunner or making a second simulation loop. FullMatchSetup owns
the roster identities and map pool; this first execution mode selects one map and
keeps sides/loadout fixed. One MatchState, RNG and event stream survive all rounds.
Fresh assemblies drop all transient actors, beliefs, utility and combat state.

RoundContext carries map/round index, global preparation tick and persistent sides.
Inputs use that context and TeamId; stale context and side-only submission are rejected.
MatchAcceptedInput records the resolved decisions in team A/B order. Recommendation
draws still occur in T/CT order at barrier opening. RoundLifecycle supplies STARTED,
COMPLETED and explicit safety ABORTED events. Round-only statistics/export reject these
streams rather than accidentally combining multiple rounds into one denominator.

Critical review found that GameplanPhaseExecutor's zero initial entry time and
RestrictedRoundView's single clock were unsafe after the first round. Phase entry now
uses attachment time; the restricted view has both elapsed and absolute ticks. Elapsed
tactic deadlines use round time, while timestamped beliefs/utility observations age
against the global clock. Compatibility constructors preserve first-round behavior.

Only current-round public plant evidence updates tendency, once on completion; a
later no-plant round cannot reobserve an old event. Memory is explicitly fixed-side in
this diagnostic; side-conditioned halftime ownership remains J-06. This is not economy,
regulation or full-match replay. Review and regression evidence: `docs/j/J-02-review.md`.


## 2026-09-24 — J-03 economy is an immutable, validated domain transaction

`EconomyRules` projects the frozen snapshot's economy/equipment sections into typed
values, rejects unsupported policy variants, and fingerprints actual snapshot plus
firearm-catalog content. Unrelated lifecycle/veto/rating sections remain for their own
consumers, rather than claiming a complete rules interpreter. No numeric rule changed.

`EconomyLedger` has BUY/LIVE/SETTLED states and returns immutable successors. It uses
private drafts to validate the entire two-team buy barrier in A/B order before returning
any result. Purchases charge the named payer and allocate equipment to the recipient;
abstract gifts support firearms only, while armor/kits/grenades are personal purchases.
This bounds the no-ground-items transfer model. Prices and purchase sides come from the
actual catalog; no request can supply its own price or borrow another player's money.

Round settlement consumes complete typed facts, not arbitrary reward deltas. Deaths
and survivors must partition the roster; duplicate deaths and inconsistent outcomes or
objective attribution fail. Loss progression belongs to persistent teams, while timeout
survivor exclusion applies to individual T accounts. Each ledger line retains nominal
and applied deltas plus resulting balance; long intermediates avoid integer overflow.
Posthumous fire attribution is valid arithmetic without enabling fire AI/export.

Ordinary next-round carry is restricted to actual survivors and cannot create equipment.
Death/reset supplies a side-correct default pistol and no purchased gear. Explicit
lifecycle resets log balance adjustments; the economy layer does not invent a competing
halftime/OT score state machine. The future Engine owner must atomically replace its
ledger once per accepted transition. Reusing an old immutable value creates a branch,
not a second award to the current owner.

The existing one-round/repeated-round combat paths remain unchanged. Live equipment,
actual utility consumption, armor damage and completed-defuse attribution belong to the
next reviewed J-04 slice. Evidence and worked examples: `docs/j/J-03-review.md`.


### J-04 — physical equipment and economic round ownership (2026-09-24)

Rules v2 corrects the planted-and-defused T team award to 600 per player, following
[Valve’s May 23, 2024 notes](https://store.steampowered.com/news/posts/?appids=730&enddate=1719355135&feed=steam_community_announcements).
Keep v1 unchanged for historical identity. A 1900 loss award plus this bonus is 2500,
excluding existing cash and personal rewards.

The existing Engine owns buy acceptance, immutable-ledger replacement, physical
loadout attachment, actual round settlement and survivor carry. Both teams commit
one atomic purchase batch at BuyStart; waiting consumes neither ticks nor RNG.
Per-player weapons determine actual damage, cadence and event identity; equipped
grenades replace free diagnostic inventories, and kits determine defuse duration.
Capture the actual completing defuser rather than guessing from roster order.

Preserve the existing expected head/body combat model and RNG consumption. Finite
armor absorbs eligible expected damage, bounded by remaining armor, with an explicit
0.5 armor cost and integer ceiling. This is an unverified simulator policy, not a
CS2-calibrated hit model. Keep that evidence gate open. No AI weights are tuned to
make controlled equipment tests succeed. Buy planning, restricted own-team equipment
selection context, regulation and complete replay remain later slices.

Review, fixture limitations and validation: `docs/j/J-04-review.md`.


### J-05 — deterministic buy planner (2026-09-24)

`BuyPlanner` and its versioned `data/match-rules/buy-policy-v1.json` implement full/
force/eco/save as one deterministic greedy construction per computed mode, not a search
over enumerated team packages (J-prework &#167;7 warns against unbounded combinatorial
search). Mode thresholds compare per-player self-sufficiency/force-capability against
the actual catalog's cheapest rifle/SMG/pistol price and the exact armor/helmet cost the
ledger itself would charge, never hardcoded weapon IDs.

`Role`'s javadoc warns the behavioral rule engine should never pattern-match a role's
name; `BuyPlanner` still matches `role().name().equals("AWPer")`, deliberately, because
this is a different layer (buy planning, not `RoleRule` scoring) and the exact hook
`data/roles.json`'s own metadata reserved for "Block J's economy." The designated sniper
is offered the best sniper their own money affords; only when they can't afford any
sniper does the planner look for the single richest teammate (stable tie-break: highest
money, then lowest `PlayerId`) to fund one outright as an explicit single-payer gift —
never pooled across multiple payers, since one `Purchase` has exactly one payer. The
sniper is processed first in that team's per-buy-barrier order specifically so gift
eligibility reads pre-spend team money, not whatever a fixed roster order leaves over.
Sniper gifting and kit purchases apply to FULL (and kits also FORCE) mode only.

`BuyStart` gets its own decision protocol — `AcceptBuyRecommendation`/`ExplicitPurchases`
via `Engine.submitBuyDecisions` — mirroring `Acknowledge`/`GameplanChoice` without reusing
`Decision`, matching `AcceptedPurchases`'s own prior note that buy/veto need their own
typed journal contracts. `AcceptedPurchases` gained an `Origin` field for reporting only;
replay still reexecutes the journaled purchase list directly, never by recomputing a
recommendation from a possibly-changed planner. `Engine.submitPurchases` is unchanged
and still journals `OVERRIDE`.

Review, critique log and evidence: `docs/j/J-05-review.md`.


### J-06 — score-driven regulation, halftime, overtime and side-conditioned memory (2026-09-24)

`Engine.regulationRounds` runs a single map until the score decides it, not a
caller-supplied round count: `MatchScore` tracks cumulative map wins and, separately,
one overtime block's own local score, both keyed by `TeamId`, never `Side` — score must
never transfer between teams at a side swap. Swap boundaries exactly follow the frozen
`overtimeFirstSide: RETAIN_REGULATION_SECOND_HALF` / `nextOvertimeFirstSide:
RETAIN_PREVIOUS_BLOCK_SECOND_HALF` policy: one swap at regulation halftime, one at every
overtime half boundary, **no** swap entering overtime and **no** swap between overtime
blocks — only the economy reset (`Reset.HALFTIME`/`.OVERTIME`) fires at every one of
those boundaries regardless of whether a swap also happens.

Simply reassigning `SideAssignment` does not make a side swap real: `RoundSetup
.players()` bakes each player's `side()` and `spawn` in at template-authoring time, and
`StandardRound.assemble` reads them directly with no dynamic zone re-derivation.
`Engine.currentSidePlayers` rebuilds all ten `PlayerSetup`s every round from the current
assignment, pairing each team's own stable roster order with whichever template slot's
spawn/side the new side calls for — round one reproduces the template unchanged, a
built-in regression check. Opponent site-commitment memory moved from Engine's single
fixed-side field to a `Map<TeamId, SiteCommitmentTendency>`: updates and reads both key
off whichever team currently holds T, so a swap can never blend two teams' habits into
one belief — the exact bug a naive "just swap `SideAssignment`" implementation would
have shipped silently.

Scripting deterministic round winners for the truth-table tests took three attempts:
an unrestrained T "autonomously pushes and plants" only *sometimes* (confirmed by
running the same fixture across several seeds, not trusting the first one that passed);
giving T an explicit zone objective and waiting for arrival is still only a scoring
bias, not a committed path, and also stalled on some seeds. The fixture that held up
forces the planter's own arrival directly through `Mover.followPath`/`advanceOneTick`
(real path arithmetic, just not re-decided every tick) before calling `startPlant`
explicitly — verified across seven distinct seeds before committing to one. `RoundTactics
.profiles` staying keyed by `Side` (not team) is the same identity-bug class as the
tendency fix, left open here since its type is used pervasively outside this slice;
recorded as a retained limit rather than silently patched.

Review, critique log and evidence: `docs/j/J-06-review.md`.


### J-07 — series veto and multi-map play, placeholder pool (2026-09-24)

`Engine.series` runs the frozen BO1/BO3/BO5 veto scripts (`VetoRules`, its own
independent loader for the shared snapshot's "veto" section, matching `EconomyRules`'s
"other sections validated by their future consumer" note) then plays each selected map
through J-06's regulation lifecycle unchanged — one Engine, one RNG, no nested
construction, per J-prework &#167;4.1. `VetoPlanner` is a deterministic baseline controller
(bans least-preferred, picks most-preferred remaining map from a team's declared
static ranking, stable `MapId` tie-breaks) and `VetoDecision`/`AcceptVetoRecommendation`/
`ExplicitMapChoice` mirror J-05's buy-decision duality for the map-choice barrier; a
side choice is submitted directly as a `Side` (binary, no preference data to recommend
from, unlike map choice). Play order is adopted as veto-resolution order (each pick,
then the automatic `REMAINING` map) — an explicit documented convention, not derived
from any frozen rule.

The frozen scripts assume a seven-map pool; only four maps exist (`control_01`,
`arena_01`, `combat_lab`, `Map1`), and authoring three more is real map-design "S" work
this slice cannot and should not do. Per explicit instruction, J-07 implements and
tests the veto/series *mechanism* against a placeholder seven-entry pool (identical
harmless-combat geometry, distinct `MapId`s only); the gap is flagged in `roadmap.md`
for the outstanding human map-design decision, not silently absorbed into "J-07 done."

One real bug was found and fixed, not just diagnosed: `isFinished()` used
`roundSetup == null` to mean "legacy engine, not yet started" — true for a series
engine too, briefly, in the gap between the last veto submission committing and
`startFirstSeriesMap()` actually running (originally wired to fire lazily on the next
`advanceToNextDecisionPoint()` call). A fully reasonable "drive veto to completion,
then check `isFinished()`" caller got back `true`, one call early, because `phase`
happened to equal `RESOLVED` from an unrelated prior submission. Fixed twice,
deliberately redundant: `isFinished()` now explicitly returns `false` during that gap,
and `submitSideChoice()` triggers `startFirstSeriesMap()` eagerly the instant veto
fully resolves, so the gap itself no longer exists. Separately, `Engine.series`'s
original construction reused the legacy `Engine(MatchSetup, long)` constructor, which
sets `driverFactory = null` since a legacy engine never assembles a round — the first
submitted `RoundStart` threw a `NullPointerException`. A new package-private
`Engine(MatchSetup, long, BiFunction)` constructor fixes this: round-aware from
construction, real driver ready, but no `RoundSetup` yet, since the first map isn't
known until veto decides it.

Review, critique log and evidence: `docs/j/J-07-review.md`.


### J-08 — full-series replay and event-derived statistics (2026-09-24)

`FullMatchReplay` (`engine.replay`) is a genuinely new schema, not an extension of
`ReplayWriter`/`ReplayLoader`'s single-round schema 2 — scoped to `Engine.series`, the
flow the roadmap's own definition of done names ("a full BO3 ... replaying the accepted
input sequence"). It fingerprints every referenced content set (map pool via the
existing `FullMatchManifest`, weapon catalog, role catalog, AI weights, economy rules,
veto rules) but only embeds the seed and the four journals J-05/J-06/J-07 already
built. Replay drives a real `Engine.series` through exactly those journals in the
engine's own decision-point order, so a tampered entry is rejected by the engine's own
live validation (e.g. `MapVetoStart`'s "still in the remaining pool" check), never a
bespoke replay-side check.

One real bug, the same *class* as J-07's `isFinished()` fix but in a different method:
a replay driver that unconditionally calls `advanceToNextDecisionPoint()` after
submitting the match's very last round's decisions gets an `IllegalStateException`
("no further decision points defined yet") instead of a graceful "now finished" —
ticking during that call can drive `roundPhase` straight to terminal `FINISHED`, a
phase none of `advanceToNextDecisionPoint()`'s branches match. Fixed by ticking
manually after `RoundStart` submission and checking `isFinished()` immediately after,
the same pattern `SeriesEngineTest`/`RegulationLifecycleEngineTest` already use.
Separately, `write()` originally only recorded `finalEventHash` for a non-aborted
completion, treating "no winner" as invalid data rather than the legitimate,
deterministic outcome J-prework &#167;13 already insists it is; fixed to record the hash
for any `isFinished()` completion, aborted or not.

`MatchStatistics` (`batch`) is a new, J-aware reducer — the pre-J `Statistics`
explicitly rejects `EconomyAdjusted`/`RoundLifecycle` and keeps its own bare 1–10
`PlayerId` convention, so a J stream literally cannot be fed to it. Trades reuse
`Statistics`'s own existing team-aware, window-based definition (versioned, not
silently redefined); `Kill.wasTrade()` is a *different*, engine-internal "was the
victim themselves a recent killer" flag with no team awareness and was deliberately not
substituted in, despite the tempting name match. `RatingRules` (`engine.core`) loads
the frozen snapshot's "rating" section, mirroring `VetoRules`'s own precedent of one
loader per section, each validated by its own future consumer. Fire damage is tracked
but deliberately excluded from ADR/rating inputs, per J-prework &#167;10.1's own fire/HE
readiness gate. The neutral Python analysis-adapter reconciliation J-prework &#167;10.1
asks for is explicitly not done here — `tools/refstats` is a substantial pre-J
ecosystem built around different conventions; reconciling an equivalent J-aware Python
reducer is real, separately-scoped work, flagged rather than silently skipped.

Review, critique log and evidence: `docs/j/J-08-review.md`.


### J-09 — bounded match pressure and Composure (2026-09-24)

Composure is the tenth implemented stable skill, with neutral value 50. It scales only
existing tactical score-noise pressure: `baseline + pressure * 0.15 * (2 - composure/50)`.
Consistency/GameSense retain their baseline and the same single Gaussian draw remains
in the same candidate loop. No new duel noise, leadership effect, discipline multiplier,
experience proxy or tournament input is invented.

The engine captures public side-mapped score and active-stage score at round assembly.
OT map point uses the current block's wins; new maps and blocks reset importance through
the existing lifecycle. Context importance combines late/close score, map point and OT;
it is bounded and explicitly uncalibrated. Combine it with numeric disadvantage only
for noise, since replacing the existing `pressureOf` globally would also alter utility
preferences and role adherence. Those independent mechanics are deliberately unchanged.

Roster schema 1/older Java constructors default to 50; roster schema 2 requires explicit
Composure. Attribute changes and actual pressure-policy content enter fingerprints.
Single-round replay becomes schema 3; full-series replay and setup manifest become
schema 2. Reject previous schemas with a pinned-engine message rather than promise
identical old-series behavior after adding new match pressure. Exact zero-pressure
behavior and the old neutral numeric-only slope remain tested.

A bounded, predeclared 128-pair held-out pilot replaces the proposed 1,000-pair
performance campaign for this mechanism slice, with its low precision explicitly
reported. Map samples reuse seeds, so pooled uncertainty clusters by seed across maps.
No win-rate superiority or realism gate is inferred from noise-scale ordering. Preserve
raw outcomes and adverse/null effects; broader calibration remains J-11. Review and
results: `docs/j/J-09-review.md`, `data/calibration/2026-09-24-j09/README.md`.


### J-10 — shared full-series consumers and explicit diagnostic pool (2026-09-25)

`MatchSession` lives in batch, which viewer already depends on. It owns one existing
series engine and caches pending barriers; running rounds advance by bounded tick
budgets. There is no engine playback mode and no per-round reseeding. Human team A
and bot team B are stable identities across side swaps. Decision screens receive only
own-team ledger/recommendation projections; the optional full-state map is visibly
labeled omniscient debug. Original round-debugger ownership remains separate.

Paced replay applies recorded choices through engine validators. Schema-2 decision
contexts serialize map/round indices, so those are validated against the current
barrier; sides and ticks come from reconstructed lifecycle state. Saving is restricted
to pending barriers or completion. Complete replay verifies the final hash and rejects
missing/unused journals; a valid prefix pauses and requires an explicit resume.

The shipped pool explicitly aliases two existing geometries into seven diagnostic
slots. This unblocks real BO1/3/5 consumer integration without inventing human map
approval. Non-diagnostic configs require authored IDs and distinct geometry hashes.
Route reports use actual assigned spawns, first row-major site cells and movement
speed, with a midpoint-exclusion alternative probe; this is not a disjoint-route or
playability proof. Missing T B-site execute coverage is reported, not silently authored.
Review and retained evidence: `docs/j/J-10-review.md`.

### J-11 — independent technical acceptance before the authored map pool (2026-09-25)

The user is authoring maps concurrently and authorized the independent acceptance
work now. Do not modify those maps or promote the repeated diagnostic geometry to a
real-pool acceptance. Use a fixed 20-series BO3 smoke cohort, not the proposed larger
behavioral/calibration sample sizes; outcomes are diagnostic, with no tuning or
independent-round inference. Map-specific policy/pressure/G/H5 confirmation and human
play-feel acceptance remain deferred.

An opt-in raw full-event export in batch feeds a separate Python reducer, preserving
all events, stable identity/context, canonical text and final engine ledger/score
truth. Java expectations are a separate file. The independent reducer checks complete
round and aggregate metrics plus signed cash arithmetic, rather than comparing two
renderings of the same Java statistics. Existing pre-J reference adapters remain intact.

The smoke runner freezes installed jars before sampling, compares serial, bounded
parallel independent-series and one-tick replay signatures, and retains failures.
Canonical signatures include full accepted-input replay hashes. CI must compare
same-workflow Linux/Windows/macOS artifacts; local Mac checks cannot close that gate.

This stricter replay comparison exposed loss of reporting provenance: replay used
explicit input APIs, rewriting RECOMMENDED origins as OVERRIDE. New recorded-input
entry points reuse the same legality/atomic-commit path while retaining recorded
origins. Origins remain metadata; recommendations are never regenerated for replay.
Both paced and immediate consumers use this path. No event/RNG/format version change
is needed because resolved gameplay and serialized schema are unchanged. Prefix
resume now retains the original prefix's origins when saved again.

Acceptance also covers zero-round safety aborts: exports retain an aborted status,
empty player rows and real ledger/event evidence instead of calling a reducer that
requires at least one completed round. Neither case justifies inventing a winner.
Review, protocol and results: `docs/j/J-11-review.md`.

A final J-11 audit also aligned immediate replay with paced replay: a nonblank final
hash forbids a missing-input prefix; any unused/partial journal suffix is invalid;
side-choice records must target the actual pending map. Valid hashless prefixes remain
supported. The change tightens validation without changing valid-recording semantics;
its post-cohort build and regression evidence are recorded separately from the original
frozen 20-series executable.


### Active pool selection and A–J closure checklist (2026-09-25)

The user selected Map1–Map7 as the active pool and explicitly deferred map checks.
CLI/desktop blank configuration now selects `active-v1.json`. No geometry, zone,
spawn or gameplay validation was run as part of selection; runtime validation remains
intact. Existing Map1 tactics are retained; new maps have explicit empty tactic lists
until authored, with no invented tactical coverage.

All seven editor files currently use internal ID `untitled`. Explicit pool-slot IDs
now remap loaded copies in both diagnostic and active configurations, leaving authored
files unchanged. This supersedes J-10's restriction that non-diagnostic slot IDs equal
authored IDs; real pools still require distinct geometry at runtime. The explicit
`diagnostic` selector preserves the old regression pool and is pinned in acceptance
runners/tests. Historical evidence is not relabeled as Map1–Map7 acceptance.

`docs/j/THROUGH-J-COMPLETION.md` consolidates remaining acceptance through J, including
the older F7/G3/H5, D6 capability/performance and armor/effect evidence gates. Scope
limits remain explicit; neither a failed fit nor map selection counts as acceptance.

---

## 2026-09-26 — Dense, sampled T/CT contact field as separate offline research data

**Decision:** Added `DenseContactFieldComputer`, a second, deliberately exhaustive
contact-timing computation alongside the existing `ContactPointComputer`. Where
`ContactPointComputer` only checks visibility between T/CT site-entry staging points,
`DenseContactFieldComputer` samples every walkable cell `(x, y)` on the map where
`x % 3 == 0 && y % 3 == 0` and checks line of sight for every pair drawn from that same
sampled set (including a candidate paired with itself). Output is stored via a new,
separate `DenseContactFieldJson` codec — unstamped, no SHA-256/staleness gate — under a
new `data/maps/analysis/dense-contact/` subdirectory, regenerated only by a new,
explicit `:tools:regenerateDenseContactField` Gradle task (`RegenerateDenseContactFieldCli`).
Neither `ContactPointComputer`, `MapAnalysis`, `MapAnalysisJson`, nor `MapAnalyzer.analyze`
was touched; nothing in the editor or match-loading path reads the new files.

**Alternatives:** Extend `ContactPointComputer`/`MapAnalysis` itself to also carry the
dense field. Sample every cell (stride 1) instead of every third. Fold the new codec's
helpers into `MapAnalysisJson`.

**Rationale:** The gate-2 design doc's own §2.9 cost note is explicit that full
exhaustive LOS checking over every cell pair is too expensive for the fast path that
`MapAnalyzer.analyze` runs on every editor Analysis-view refresh and every match load —
that's exactly why `ContactPointComputer` was bounded to staging points in the first
place. The project owner wants the denser dataset anyway, but explicitly only as an
offline, run-by-choice artifact for a future facing-integration follow-up — wiring
richer "who can see whom, when" data into `engine.core.KnowledgeBasedFacing` (see
`FACING-prework.md` and this gate's design doc §0/§2.6, which computes approach-lane/
contact geometry in this gate but explicitly defers wiring it into facing). Keeping it
as a wholly separate class/codec/Gradle task means the fast path's cost, correctness and
schema are untouched — no risk of slowing down the editor or match loading, and no risk
of the per-match stamped `MapAnalysis` bloating with data no current consumer needs.
Sampling every 3rd cell in both axes (the owner's explicit choice) keeps the exhaustive
pairwise check to roughly the sampled cell count squared — about 1/81st of the full
O(n^2) cost of checking every cell against every cell — while still being dense enough
across the whole map (not just near sites) to be useful research data: a real run against
`data/maps/` produced 412–14,121 contact points per map (0 for the sparse `combat_lab`
test map, which also has 0 site entries and 0 fast contact points, confirming this is
real map geometry rather than a bug) in well under a second total for all ten bundled
maps. A separate, simpler, unstamped codec was chosen over extending `MapAnalysisJson`
because this data isn't safety-critical the way live match routing is — there is nothing
to go stale against, since nothing reads it automatically — and this project's other
JSON codecs (`MapAnalysisJson`, `engine.tactics.TacticsJson`) already each keep their
own small encode/decode helpers rather than sharing one implementation, a convention the
new `DenseContactFieldJson` follows rather than breaks.

---

## 2026-09-26 — A dead designated IGL keeps receiving relayed reports

**Decision:** Narrowed three delivery/relay recipient checks — `perception.Comms.relay`'s
recipient loop, `RoundSimulator.relaySight`'s teammate filter, and
`RoundSimulator.deliverPendingComms`'s delivery guard — from "recipient is alive" to
"recipient is alive OR is their side's designated IGL." A dead non-IGL teammate's
behavior is completely unchanged: still never queued, never delivered. A dead
designated IGL now keeps receiving relayed sighting reports from living teammates, with
the exact same delay/drop/Communication-discount math any living recipient gets.

**Alternatives:** Leave the dead IGL's delivery path closed, matching every other dead
player (the status quo before this change). Build a real spectator/limited-report
contract for a dead commander (`IGL-prework.md` §7.3's "dead-IGL calling from limited
team reports" alternative) rather than just reopening the existing delivery filter.

**Rationale:** Resolves the product decision `IGL-prework.md` §7.3 explicitly deferred
("record this as a product decision before implementing it; do not accidentally create
an omniscient dead commander") — see also
`docs/superpowers/specs/2026-09-25-gate2-organic-tactics-design.md` §5. The designated
IGL's own belief state keeps decaying exactly as it did at the moment of death; nothing
new feeds it except the same relayed reports a living recipient would get, on the same
timing/drop terms. Explicitly no spectator vision was added: no new read path into live
`RoundState`, other players' perception, or anything else was introduced — only an
existing "is this player allowed to receive this delivery" filter was narrowed, in the
three places that filter is checked, all still driven by the one existing
`PendingComm`/`Comms.relay` mechanism. This also changes RNG consumption order for any
round where the designated IGL dies mid-round: a dead designated IGL now reaches
`Comms.relay`'s `rng.nextDouble()` draw per relay where they previously never did
(skipped via `continue` before the draw) — documented at the `rng` parameter's Javadoc
as a deliberate, not accidental, change.

## 2026-09-26 — Diagnostic-pool baseline invalidated by the dead-IGL RNG shift; retune, don't reseed defensively

**Decision:** Accept that the change above invalidates the diagnostic pool's recorded
hash/round-count baseline in `docs/j/THROUGH-J-COMPLETION.md` (flagged there directly,
not left implicit), rather than trying to preserve it. Where that shift broke real
tests — 4 `batch`-module tests that hardcoded a specific seed and asserted a specific
downstream outcome (`MatchSessionTest.allPacingModesAndResetHaveIdenticalEventsAndJournals`,
`MatchAcceptanceTest.rejectedInputsAndReversedArrivalPreserveWholeSeriesAndRng`,
`SequenceRunnerTest.overlappingSeedRangesReplayIdenticalRoundsAndDoubleCountTheSameObservation`,
`SequenceRunnerTest.resumingASequenceContinuesRoundIndexingWithoutThrowing`) — fixed each
by the most durable available mechanism for that test, not by chasing a specific seed:
the two full-match tests got a wider `maxRoundsPerMap` safety margin (8→20; the exact
round-cap value was never what either test was actually verifying), and the two
`SequenceRunner` tests got a fresh seed via the seed-search procedure their own doc
comments already prescribed for exactly this situation ("re-run the search if this
fixture, or engine combat/AI, changes").

**Alternatives:** Design Task 24's change to avoid touching the shared RNG stream at all
(e.g. a separate RNG instance for comms-to-a-dead-IGL) so no downstream sequence would
shift. Freeze the diagnostic pool's format/margins defensively ahead of time, anticipating
RNG-order sensitivity, rather than fixing tests reactively when they break.

**Rationale:** A second RNG instance would violate roadmap 1.1's "exactly one RNG
instance per match" rule for a purely cosmetic goal (stable diagnostic-pool hashes across
unrelated code changes) — not worth breaking a non-negotiable invariant over. Defensive
margin-widening ahead of time isn't possible in general: any test that hardcodes a seed
and asserts a specific outcome is *inherently* coupled to the exact RNG-consumption
sequence in force at the time it was written, and no fixed margin is safe against every
future consumption-order change; the correct response is exactly what the `SequenceRunner`
authors already documented — treat a broken hardcoded seed as a signal to re-tune, not as
a regression to chase away. This is the same phenomenon Task 25's before/after batch
comparison surfaced at the diagnostic-pool level (all 20 series' hashes changed, far more
broadly than the plan anticipated) and the 4 broken unit tests exposed at the assertion
level — one root cause, confirmed by bisecting to the exact commit (`10e056e`) that
introduces it. No leakage bug and no new non-determinism were found: the same seed on the
same code still reproduces byte-identically (re-confirmed via the same pacing/reset/replay
tests once retuned), and `GameplanPhaseExecutor.buildView`/`MidRoundCaller` were
independently traced and confirmed to read only decayed belief state, never live enemy
position, so the shift is exactly what changing RNG consumption order is documented to do
— nothing more.

## 2026-09-28 — §2.1-E facing: anchor identity persists across movement, the dwell lock does not

**Decision:** `GeometryFacingPlanner` now keys attention on a stable world-cell anchor ID
(row-major, equal to `SpatialAtlas.cellId`) and keeps a retained anchor across observer
cell changes while it stays statically visible and within range, protected by the
existing `SWITCH_MARGIN`. The `MIN_DWELL_TICKS` lock (and its `STRONG_EVIDENCE`
interrupt) keeps its pre-§2.1-E scope: it applies only while the observer is still in
the cell the anchor was selected from. Smoke preference reads a per-player
`HazardKnowledge` snapshot (own-team smokes; enemy smokes only after actual prior-cone +
LOS observation while not fully blind, retained 30 ticks after the last sighting); live
blockers stay the only input to observation credit, teammate coverage and detection.
Fire is no longer a facing preference input at all (its capability gate has not passed).
The candidate set is now each observer cell's nearest corner per angular bin plus the
static atlas's directional approach anchors; the pre-§2.1-E "farthest open sample" filler
for bins with no corner is gone (the atlas approaches supply the open directions, from
the same static features position evaluation scores).

**Alternatives:** Carry the dwell lock across movement too (the literal reading of
"preserve dwell across cell changes"); keep resetting attention on every cell change.

**Rationale:** Measured on the frozen active-map fixtures (Task 5 report,
`docs/j/spatial-2-1/task-5-facing/`): carrying the dwell lock across movement raised
back-turn kills (victim facing >135° from its killer) to 14.5% over 28 BO1s, against
12.6% before §2.1-E (560/4445, the first 28 rows of the 56-BO1 before-file) and 12.7%
for the adopted variant on the same 28 seeds (≈2.5 SE);
scoping the lock to the selection cell keeps the rate at the pre-change level (56 BO1s:
12.8% before vs 13.1% after, within noise) while keeping anchor identity. The dwell constant's own purpose was always stationary
oscillation. Fire preference was removed rather than filtered because the only permitted
source for it would be observation, and the capability gate keeps fire preference
disabled regardless; route policy already treats fire the same way.

**Correction (2026-09-28, post-trace-2):** the 14.5% / 12.6% / 12.7% / 12.8% / 13.1%
figures above came from `FacingKillBearingAcceptanceTest` before a measurement bug was
fixed in `7727a82` (respawned players' default 0.0° facing was misattributed to
round-ending kills as if it were the victim's kill-tick facing). The bias is estimated at
roughly 0.4–0.6 percentage points (see `docs/j/spatial-2-1/task-5-facing/trace2-investigation/README.md`,
§0), which is probably not enough to flip this decision's conclusion (the ≈2.5 SE gap
motivating the scoped-dwell choice is well above that margin), but these specific numbers
are unverified against the corrected tool and should not be cited as-is. Corrected figures
for the *shipped* config exist for later revisions (see `../trace2-investigation/README.md`
and the §2.1-E dwell-interrupt entry below), not for this entry's rejected
carry-dwell-across-movement alternative.

## 2026-09-28 — §2.1-E facing: the dwell interrupt reads belief strength, not shared evidence

**Decision:** `GeometryFacingPlanner` scores each candidate with the shared route evidence
`confidence · share · alignment` (unchanged), but the `STRONG_EVIDENCE` (0.70) dwell
interrupt now compares against a separate per-candidate *strength*
`confidence · (share / largest share of that belief) · alignment`, maximized over beliefs
and routes. For a single-route belief, and for the most plausible route of a split
belief, this is exactly the pre-§2.1-E `confidence · alignment`; a less plausible route
keeps its relative discount (route weights lie in [0.5, 1]).

**Alternatives:** (a) Keep comparing the shared evidence and record the reduced
reachability as intentional. (b) Plain unshared `confidence · alignment` for every route,
ignoring route plausibility. (c) Lower the threshold for split beliefs.

**Rationale:** Route shares are `w_i / Σw` with `w_i ∈ [0.5, 1]`, so with two or more
separated routes the largest share is at most 1/1.5 ≈ 0.667 and shared evidence is at most
0.667 · confidence < 0.70. The interrupt was therefore unreachable for every multi-route
belief, although the spec requires "timely evidence interrupts" (Task 5 review, finding 1;
reproduced by `FacingAttentionTest.strongMultiRouteEvidenceInterruptsDwellForAStationaryObserver`,
which failed with `kept:dwell` before this change), so (a) was rejected. Splitting a belief
over routes answers "where along its routes is it most likely to come", not "how strongly
do I believe it is coming": the latter is what should break the dwell lock. The
no-duplication property is kept because strength is only a gate on the candidate that
already won the (shared-evidence) ranking — it is never added to any score, and it is a
max, not a sum, so one belief can never count twice. (b) was rejected because a marginal
route at the edge of the slack would interrupt as strongly as the shortest one; (c) is an
arbitrary per-count fudge. The switch margin and the non-interrupt dwell behaviour are
unchanged (`weakEvidenceDoesNotInterruptDwellForAStationaryObserver`).

Measured (56 BO1s, `docs/j/spatial-2-1/task-5-facing/results-8seeds-after-fix1.txt`):
back-turn kills 1218/8971 = 13.6%, against 13.1% for the pre-fix Task 5 code (≈0.9 SE) and
12.8% before §2.1-E (≈1.5 SE). The `fresh` bucket (the share facing could address) is 40,
against 38 pre-fix, so the weakened interrupt did not cause the earlier 24 → 38 rise.

**Correction (2026-09-28, post-trace-2):** the 13.6% / 13.1% / 12.8% figures above also
came from `FacingKillBearingAcceptanceTest` before the round-ending-kill measurement bug
was fixed in `7727a82` (see the correction note on the previous entry, and
`docs/j/spatial-2-1/task-5-facing/trace2-investigation/README.md` §0). The corrected
56-BO1 rate for this HEAD (`4030142`, which reproduces `results-8seeds-after-fix1.txt`
with the old tool) is 13.0% (1168/8971), against a corrected pre-§2.1-E baseline of 12.4%
(1099/8879). The bias is estimated at roughly 0.4–0.6 percentage points, which is
probably not enough to flip the ≈0.9 SE / ≈1.5 SE conclusions above, but the original
figures are now superseded and should not be cited as current evidence. Separately, the
trace-2 investigation found that this same route-preview-intent mechanism raises the
>135° back-turn proxy without changing the share of kills from outside the victim's view
cone (statistically unchanged) — see the trace2-investigation README for the full,
narrower finding before treating "back-turn rate" as a proxy for unseen-killer frequency.
Trajectories shift, so the hard-coded seeds in `SequenceRunnerTest` and `LiveRoundTest`
were re-tuned (the arena_01 fixture now plants in 14/200 seeds, against 21/200 before).

## 2026-09-28 — Hazard knowledge: one simulator-owned snapshot, shared by route and facing

**Decision:** Each player's permitted `HazardKnowledge` is one snapshot owned by
`RoundSimulator` (`hazardKnowledgeOf(PlayerId)`), no longer a map inside
`KnowledgeBasedFacing`. `RoundSimulator.advanceOneTick` rebuilds every living player's
`OWN_TEAM` entries once (`refreshOwnTeamHazardKnowledge`), immediately before the round
driver runs, carrying the previous `OBSERVED` entries forward unchanged. Inside the driver
phase, `TacticalAi`'s route policy reads the snapshot's `ownTeam()` entries (plan cost and
the `own-smoke` route invalidation); afterwards `KnowledgeBasedFacing` completes the same
snapshot with the enemy smokes the player actually observed, through the package-private
`recordObservedHazards`, which accepts only `OBSERVED` entries and keeps the own-team
entries as the exact instances that tick's refresh built. `RoutePolicy` now takes
`HazardKnowledge.KnownSmoke` rather than `TeamSmoke` and refuses any entry that is not
`OWN_TEAM`. Route cost stays own-team-only.

**Alternatives:** (a) `KnowledgeBasedFacing` pushes its finished snapshot into
`TacticalAi` at the end of each tick, which route reads on the next tick. (b) `TacticalAi`
holds a read-only provider that `KnowledgeBasedFacing` sets at construction. (c) Extend
route cost to observed enemy smoke at the same time.

**Rationale:** The driver order was checked against the code: `RoundSimulator.advanceOneTick`
calls `ai.advanceOneTick(round)` (the outermost driver). `KnowledgeBasedFacing.advanceOneTick`
calls `wrapped.advanceOneTick(round)` (TacticalAi, and with it route policy) *first*, and
refreshes knowledge afterwards. Physical smoke activity only changes later in the tick
(`advanceUtility`). Options (a) and (b), which read facing's snapshot, would therefore
price an own-team smoke one tick later than Task 4 does, changing route behaviour.
They also leave route with no knowledge at all when `TacticalAi` runs without the facing
decorator, as `RoutePolicyTest`'s fixtures and several other `TacticalAi` tests do. Moving
facing's observation step before the wrapped driver was rejected too, because observation
would then use the pre-move position, which changes Task 5 facing.

The simulator already owns every other per-player permitted-knowledge store (`BeliefState`),
and it is the only component that runs before the driver on every tick. Splitting the
refresh there makes one computation feed both consumers with no lag, and it works with or
without the facing decorator. The own-team smoke list is not frozen by the split: it is
exactly the physical list, which cannot change during the driver phase. Route consumption
is unchanged byte-for-byte: 12 BO1 series from the active Map1–Map7 pool and a 60-round event export are
identical before and after this change, including each series' `eventHash`.

(c) is a separate behavioural change that the spec's "shared" wording does not require.
The snapshot is shared, and each consumer reads the part it is permitted to use. Pricing
observed enemy smoke in route cost would make route more informed than Task 4 intended,
and it would need its own design and batch evidence, so it is deferred and not decided
here. `RoutePolicy` rejects `OBSERVED` entries, so extending it later has to be deliberate.
`RoundSimulator.activeTeamSmokes` remains as physical truth for tests and diagnostics only.
Fire stays excluded, because its capability gate still has not passed.

## 2026-09-28 — Spatial-AI §2.1 performance budget: peak footprint, not literal max-RSS, is the operative memory metric

**Decision:** For the spatial-AI §2.1 memory acceptance budget ("peak RSS at most
baseline +128 MiB"), the operative metric is `/usr/bin/time -l`'s **peak memory
footprint**, measured as the median of at least 3 repeated runs under the frozen
protocol (`docs/j/spatial-2-1/baseline/protocol.json`), not the literal **maximum
resident set size** the same tool also reports. Full evidence:
`docs/j/spatial-2-1/task-6-performance-fix/SUMMARY.md`.

**State at decision time:** After the `c6fb239`/`37e9620` cold-load JSON-parsing fix
(compiling validation regexes once instead of per-number; sharing one `String` per
repeated JSON key instead of reallocating), CPU/wall per tick passes comfortably on
every fixture (0.66–1.08x baseline, budget 1.35x) and atlas retained memory passes
(30.0 MiB vs 32 MiB). Peak footprint passes on the median of 3 runs, +124.4 MiB against
the +128 MiB budget — a thin 3.6 MiB margin, with one individual run
(`after-37e9620-run2`, +130.4 MiB) exceeding budget on its own. Peak max-RSS does not
pass: +195.6 to +225.3 MiB over baseline, well past +128 MiB (down from +495.3 MiB
before this fix — real, substantial improvement, just not enough to clear the literal
bar). The remaining gap's larger driver (+48 to +87 MiB) is genuinely higher per-tick
Java heap allocation in the AI code Tasks 3–5 added (`SpatialEvaluator.score`,
`GeometryFacingPlanner.desiredFacing`, `TacticalAi.reviewDestination` are the
identified hot methods); JIT/C2 compiler arena growth is real but small by comparison
(~+19 MiB).

**Alternatives:** (a) keep max-RSS as the metric and accept the literal breach as an
open, documented gap without further work. (b) dispatch further `engine/ai`-scoped
work now to reduce per-tick allocation in the identified hot paths, closing the gap at
the code level rather than by changing which metric governs acceptance. (c) change the
protocol's JVM flags (e.g. a garbage collector better suited to reclaiming freed native
pages promptly) rather than either re-defining the metric or touching AI code.

**Rationale (project owner, 2026-09-28):** macOS keeps freed native memory resident
(`MADV_FREE_REUSABLE`) until the kernel actually reclaims it, so `ru_maxrss` counts
pages that are logically free but not yet returned — this is confirmed by the retained
evidence showing RSS-minus-footprint ranging from −4 to +184 MiB across
behaviorally-identical runs, and baseline-code max-RSS alone spanning 309–378 MiB
run-to-run. A single max-RSS sample (or even a same-code-state median) is a noisy gate
on this platform for a process whose measured behavior is otherwise byte-identical
across runs (event hashes, round counts, everything else match). Peak footprint is
Apple's own steadier accounting metric and a legitimate reading of the budget's actual
intent ("don't make the process use much more real memory"), not a loosening chosen to
make a number pass — it still only clears budget by a thin margin, and one individual
run does exceed it, which is recorded honestly rather than rounded away. Option (b)
remains the most substantive further lever if the margin needs to be less thin later,
but it is real `ai/`-scoped optimization work requiring the same explicit go-ahead as
any other change to that code, not a quick follow-up to this fix — deferred, not done
here. Option (c) was not pursued because it would change the frozen measurement
protocol itself, making this and all prior spatial-AI measurements non-comparable.

*Amended by the 2026-09-29 entry "Spatial-AI §2.1 footprint budget: the pooled baseline governs" below (baseline sample, the `89799d9` result, the allocation fix). The metric choice above stands; the history above is not rewritten.*

## 2026-09-29 — Spatial-AI §2.1 footprint budget: the pooled baseline governs; `89799d9` failed, `a14f6e8` + `2c3dff0` pass

**Decision:** Amends the 2026-09-28 budget entry above. (1) The memory metric remains
peak memory **footprint** (`/usr/bin/time -l`), median of at least 3 runs under the frozen
protocol. The original spec's wording "total process peak RSS at most baseline +128 MiB"
([spec §Predeclared budget and acceptance](docs/superpowers/specs/2026-09-27-spatial-ai-design.md))
is interpreted as peak footprint, as recorded on 2026-09-28. (2) The comparison baseline
is the **pooled** identical-code baseline: all 7 runs of `47c89c7` (4 `rebaseline-47c89c7`
plus the 3 controls in `docs/j/spatial-2-1/task-6-final/perf/`, not the allocation-session controls), median **272.9 MiB**, so the limit is 400.9 MiB. The earlier
4-run rebaseline median (279.8 MiB) is superseded: the same code's two sample medians
differ by 7.4 MiB across sessions (279.8 vs 272.4), so a single small sample is not a
reliable reference against a thin margin. Pooling all 10 baseline runs (7 plus the 3
controls of the allocation task) gives 274.7 MiB. (3) **`89799d9` FAILED** this budget:
median 404.9 MiB, +132.0 MiB vs 272.9, over by 4.0 MiB. That reading is recorded as a
failure, and the earlier "+125.1 MiB, passes by 2.9 MiB" reading against the 279.8 sample
is not the verdict. (4) The scoped allocation reduction then landed: `a14f6e8` (incremental
line-of-sight stepping) and `2c3dff0` (release an ended round's static-geometry memo
caches), both behavior-neutral (all 8 fixture event hashes, ticks, rounds and completion
identical to `89799d9`). Final median **364.2 MiB** (runs 368.1 / 364.2 / 363.0), **+91.3
MiB** vs 272.9, budget +128, margin 36.7 MiB, every individual run passing (+95.2 / +91.3 /
+90.0). Evidence: `docs/j/spatial-2-1/task-6-allocation/README.md` and
`docs/j/spatial-2-1/task-6-allocation/perf/comparison.txt`. (5) The **literal max-RSS
reading still exceeds the budget**: final median 516.0 MiB, +160.9 MiB vs the pooled
baseline max-RSS median 355.2. It is reported only, not the operative metric, per the
2026-09-28 entry.

**Alternatives:** (a) keep the 279.8 MiB rebaseline as the reference and record a pass by
2.9 MiB (rejected: it hid a fail under the pooled sample). (b) use the same-session control
median only (rejected: retained runs of the same code range from 266.1 to 290.8 across sessions,
so it is equally sample-dependent; for reference the final median is +75.8 MiB against it,
also a pass). (c) accept the `89799d9` fail through an explicit scope decision (not
chosen: an optimization path was available and within the option (b) lever already on
record).

**Rationale (project owner, 2026-09-29):** the pooled baseline uses every retained
identical-code run, so the verdict no longer depends on which session's small sample is
picked, and the `89799d9` result is a fail under it. Rather than waive the breach, the
owner authorized the scoped allocation reduction (option (b) of the 2026-09-28 entry) and
required the metric to be reported against the pooled baseline. The fix passes with a
36.7 MiB margin and every run passing, so it does not rest on a thin or single-sample
result. The literal max-RSS breach stays open as reported information because macOS
retention of freed native pages makes it a noisy gate for byte-identical behavior (see the
2026-09-28 rationale). The profile found that the footprint gap was promotion of dead
per-session state into the old generation, not per-tick allocation volume, and that
`SpatialEvaluator.score`, `TacticalAi.reviewDestination` and `ZoneIndex.buildRepresentatives`,
named as suspects beforehand, were not the promotion source and were not changed. The
`LineOfSight` change is in `engine/map`, outside the named `ai/` scope, and the `Engine`
gained a round-end hook to release the caches; both are behavior-neutral and are covered by
the equivalence tests and identical fixture hashes.

## 2026-09-29 — Spatial-AI §2.1 behavioral residuals and placeholder constants are routed to gate 4 by explicit scope decision

**Decision:** Three items that §2.1 leaves open are carried to gate 4 (post-J behavioral
acceptance) by explicit project-owner decision. They are behaviorally open, not fixed, and
this decision does not claim gate 4, 5 or 6 acceptance. (1) **Trace 2 survival
significance.** Route-preview intent shifts unseen-killer deaths toward the >135° bucket
(corrected 56-BO1 back-turn proxy 12.4% to 13.0%, 11.0% with intent ablated) while the
overall share of kills from outside the view cone is unchanged (40.8% vs 40.6%). Whether
that matters for survival needs turn-time or round/win-outcome data, which gate 4's
opening-victim/angle measurement is to provide. Evidence:
`docs/j/spatial-2-1/task-5-facing/trace2-investigation/README.md` (finding 3) and the two
2026-09-28 §2.1-E correction notes above. (2) **The 11 exploded rounds with at least 2 CTs alive at plant and none approaching within 6 cells of the bomb (the probe does not separate holds from late rotations or deaths)** (final code, seven frozen BO1s,
down from 62 at `47c89c7`). Most first post-plant actions keep a pre-plant team call, which
is team-call/action-selection scope, not spatial realization; a few are late rotations.
Not root-caused. Evidence: `docs/j/spatial-2-1/task-6-final/README.md` (active-map
post-plant CT reaction). The controlled post-plant tests cover on-site and uncontested
cases only (`PostPlantReactionAcceptanceTest`); the off-site case is the residual. (3)
**Calibration of the uncalibrated constants §2.1 introduced.** Marked "Placeholder" or
"unsourced" in the added code: `RoutePolicy.RISK_COST_PER_CELL` and
`RoutePolicy.OWN_SMOKE_COST_PER_CELL`; `SpatialEvaluator.TRAVEL_NORM_CELLS`; the per-profile
term weights in `SpatialProfile`; `TacticalAi.DEFUSE_SAFETY_MARGIN_TICKS`;
`HazardKnowledge.OBSERVED_SMOKE_RETENTION_TICKS`. Hand-picked but not explicitly marked:
`SpatialEvaluator.SWITCH_MARGIN` and `SpatialEvaluator.REPOSITION_STICKY_MARGIN`, the
`RoutePolicy` norm and detour constants (`RISK_RANGE_NORM_CELLS`, `RISK_SECTOR_NORM`,
`MAX_DETOUR_FACTOR`, `MAX_DETOUR_SLACK_CELLS`, `MIN_RISK_REDUCTION`), and the belief-route
and horizon constants in `GeometryFacingPlanner.MAX_BELIEF_ROUTES`, `BELIEF_ROUTE_SEPARATION_DEGREES`, `BELIEF_ROUTE_SLACK_FRACTION`, `BELIEF_ROUTE_MIN_SLACK_CELLS`, `ROUTE_PREVIEW_CELLS`, `MIN_ANCHOR_CELLS` and `UNCHECKED_HORIZON_TICKS`. (`GeometryFacingPlanner.SMOKE_DISCOUNT`
is also a placeholder but predates §2.1.) These stay at their current values until gate 4
provides distribution-level evidence; changing them invalidates affected acceptance
evidence.

**Alternatives:** (a) word the items as "proposed" gate-4 work without a recorded decision
(rejected by the owner in favor of formal routing). (b) fix the off-site residual or
re-weight facing inside §2.1 (rejected: neither is root-caused, and the
team-call/action-selection scope is outside the spatial slice). (c) leave
the constants undocumented (rejected: they would read as calibrated).

**Rationale (project owner, 2026-09-29):** the owner chose formal routing over "proposed"
wording so that the residuals cannot be mistaken for closed. Gate 4 already owns
distribution-level evaluation of movement, positioning and facing, and it is the place where
matched baseline/slice comparisons can show whether these observations matter. Implementation
readiness for §2.1 is closed on that basis, with the three items listed in gate 4's own
checklist.

## 2026-09-29 — Gate 3 retains exact CS2 armor evidence

**Decision (project owner):** Retain the original J-04/Gate 3 requirement for controlled
primary evidence of actual CS2 armor coverage, penetration and depletion. Do not replace
it with acceptance of the simulator's expected-hit, finite-armor approximation. The
approximation remains an explicitly unverified implementation choice; the Gate 3 armor
item stays open until the controlled evidence is captured and compared with a declared
rounding tolerance. The 40-demo observational analysis in
`docs/j/gate-3-armor.md` is supporting evidence, not the required controlled test.

**Alternatives:** Accept expected-hit armor as the manager-game DoD with separately
declared error tolerances (rejected by the owner). Treat selected professional demo
hit observations as proof of exact CS2 mechanics (rejected because weapon mode,
helmet, surfaces and other conditions were not controlled).

**Next evidence:** Identify the game build and weapon data, fix weapon/mode, distance,
health, armor quantity, helmet, hitgroup and unobstructed impact in controlled CS2
trials, including legs and sequential depletion. Preserve the demo and event/pre-post
state export, then compare per-hit health and armor changes against the simulator's
expected-damage policy. Do not alter combat coefficients to hide a mismatch. The
configured Steam library on this development Mac contains no Counter-Strike install
as checked on 2026-09-29, so that primary capture cannot be performed here yet.

## 2026-09-29 — Gate 3 armor evidence threshold revised

**Decision (project owner, superseding the earlier Gate 3 armor decision above):**
Accept the 40-demo primary-observation audit together with the July 2026 Memorin
damage-event analysis and the build-14183 weapon-data extraction as sufficient
evidence for the manager game's Gate 3 armor scope. A new controlled CS2 capture is
no longer required for this gate. Close the armor evidence item under this revised
Definition of Done, while keeping the simulator's expected-hit armor arithmetic
explicitly an approximation. This decision does not assert exact per-shot CS2
equivalence, a verified low-armor depletion rule, or validation of shots through
surfaces. The original controlled protocol remains in `docs/j/gate-3-armor.md` for
future accuracy work; it is no longer a release gate. Grenade-effect and D6
comparability items remain open independently.

**Basis and limit:** The local archive has content-addressed CS2 `player_hurt`
observations for armor coverage and depletion, and selected chest-hit comparisons
against the declared simulator model. [Memorin's original analysis](https://memorin.app/mechanics/bullet-damage)
reports 29/30 integer-exact damage results including its armored rows, but does not
publish the raw event rows or controlled low-armor trials. The
[live weapon-data dump](https://github.com/scros22/cs2-universal-offsets/blob/main/include/weapons/weapons.json)
provides current-build parameters, not observed damage outcomes. These limits are
accepted for Gate 3; they must remain visible in any claim about model fidelity.

## 2026-09-29 — Gate 3 D6 accepted as a capability audit

**Decision (project owner, superseding the earlier D6 comparison requirement for Gate 3):**
Accept the completed J capability audit, exact post-buy loadout observer and shared
demo/simulator reducer as the Gate 3 D6 deliverable. Preserve every unsupported or
unmatched professional comparison as `N/A`; the current J cohort has no all-ten
armored rifle/sniper rounds and its custom maps are not Mirage. Do not claim a
nine-metric fit or CS2 distributional realism from the diagnostic run. Close the
Gate 3 D6 item under this manager-game scope. Distribution-level realism and buy
policy evaluation remain in Gate 4. This does not close the independent grenade
effect gate or retrospectively satisfy D6's original same-map fit criterion.

**Basis:** The reconciled J BO3 retained its event hash after loadout capture;
the comparison checks both metric definitions and exact gear eligibility.
`docs/j/gate-3-d6.md` records the zero eligible J rounds and the gear-overlap
audit against 235 professional Mirage non-pistol rounds. A further download of
professional Mirage demos cannot remove the simulator map/gear mismatch.

## 2026-09-29 — Gate 3 grenade effects accepted as explicit simulator assumptions

**Decision (project owner, superseding the controlled effect-fitting requirement for
Gate 3):** Accept the integrated flash/smoke behavior as the manager game's
declared approximation, supported by controlled simulator tests and labelled
observational CS2 evidence. A new paired CS2 demo/victim-view recording and a
conditional fit are no longer required to close Gate 3. This is a scope decision,
not a finding that the assumed constants or exposure curves match CS2. The
original protocol in `docs/j/gate-3-external-input.md` remains available for an
optional future fidelity study; do not silently promote its findings or change
effect constants without a separate review.

**Accepted assumptions:** A flash applies only when its detonation is in the
victim's 90-degree sight cone with clear line of sight, including active smoke
as a blocker. Its full-blind and fade windows each scale linearly with distance
to zero at 1,600 game units, from maxima of 50 and 30 ticks. A later flash takes
the maximum of the existing and new window endpoints; it does not add durations.
A smoke flies by the abstract travel-time rule, blooms for 15 ticks without
blocking, then fully blocks sight within 4.5 cells for 180 ticks; overlapping
active clouds block the union of their sightlines. These are implementation
rules at 100 ms per tick, not measured CS2 mechanics. They omit gradual opacity,
volumetric smoke behavior, and angle-within-cone falloff.

**Evidence and limit:** `docs/j/gate-3-effects.md` records fixed-seed,
integrated round-simulator tests for facing, distance, static and smoke LOS,
flash overlap and smoke overlap/expiry. The 40-demo archive supports only
exploratory flash associations and a measured smoke detonation-to-expiry
interval; neither validates effective victim visibility. Gate 4 still owns
behavioral plausibility and policy-driven exposure. Fire/Molotov statistics,
neutral export and AI use retain their separate §13.5 gates.


## 2026-10-05 — Gate 4 coarse attribute budget and verified batching

**Decision (project owner):** Replace the remaining nine-value / 366,300-unit attribute campaign with a fresh three-value / 49,500-unit study: 50/70/90 across all eleven team/IGL axes, 200 paired BO1s per map and 100 paired BO3s per value. The owner rejected a twenty-day runtime and selected the three-value alternative. Fine five-point-step curve acceptance is replaced by coarse effect characterization, with small effects explicitly allowed to remain unresolved. This does not waive the other Gate 4 requirements or establish behavioral acceptance.

**Execution:** Reuse unchanged frozen Java producers with their existing multiple-match COUNT argument, after exact live/replay, retained-signature, independent-export and parallel pilots. Style batching is separately authorized at its unchanged full 40,700-unit budget; controlled pressure retains 6,000 executions. Keep one RNG per match and no concurrency within a match.

**Evidence and cost:** [Protocol and precision review](docs/j/gate4-batching/PROTOCOL.md), [immutable replacement card](docs/j/gate4-batching/attribute-campaign.json). Fresh blocks start at 4230000000; partial original Composure results remain historical and excluded from replacement estimates. The original manifest/source/runtime remain intact. Conservative paired-map precision can be as wide as approximately ±13.9 percentage points at 200 seeds; missing resolution must be reported rather than hidden. No constants, policy, maps or atlases are changed.

## 2026-10-10 — Gate 4 accepted baseline with documented limitations

**Decision (project owner):** Explicitly accept the unchanged baseline and close Gate 4 with Leadership/AWPing exposure, support/utility usefulness and uncalibrated constants deferred. Calibration and held-out proof are not established or claimed. Completed attribute/style/pressure studies, rejected candidates and all adverse/null outcomes remain retained in the [closure ledger](data/calibration/2026-09-29-gate4/ACCEPTANCE.md). Retake attrition remains separately owner-deferred; no engine or coefficient changes accompany closure. Gate 5 technical acceptance and Gate 6 human review remain separate.

## 2026-10-10 — Gate 5 local platform and full-match performance scope

**Decision (project owner):** Accept local macOS technical closure, explicitly deferring real Linux/Windows/macOS CI artifact comparison because authenticated repository CI access is unavailable in this session. This is not a cross-platform pass; configured CI and its original comparison requirement remain retained for a later verification run.

**Performance decision (project owner):** Retire the obsolete 10,000-full-matches / five-minute target, previously demonstrated only for single rounds. Close performance acceptance against the existing spatial CPU/tick, peak-footprint, retained-atlas and offline-generation budgets, plus measured complete BO1/BO3 and bounded manager-workload costs. No 10,000-full-match throughput claim is made. Commands, hardware, final identities, lifecycle checks and measured results belong in `docs/j/gate5/`.

**Final evidence:** Local checks and unchanged spatial budgets passed; closure evidence and remaining viewer responsiveness limits are recorded in [Gate 5 report](docs/j/gate5/REPORT.md). No cross-OS or obsolete throughput result is claimed.

## 2026-10-10 — Active roadmap moves to Manager (K+)

**Decision (project owner):** Continue in [roadmap2manager.md](roadmap2manager.md), which expands the original roadmap K–Q. Begin with the existing-engine adapter and an eight-team, four-week season prototype. The original [roadmap](roadmap.md) retains authority for engine architecture, determinism and module boundaries; manager planning does not add dependencies to `engine`.

**Acceptance boundary:** Gate 4 is accepted with limitations and Gate 5 closed locally on macOS. Cross-OS verification remains deferred; Gate 6 human review remains outstanding in the [A–J checklist](docs/j/THROUGH-J-COMPLETION.md). Moving the active roadmap does not constitute that review or a blanket A–J completion claim.

**Documentation:** Supporting balance history moves to `docs/balance/`; former Block I/J and facing prework moves to `docs/archive/`, with historical content retained. Root roadmaps, README, operational rules and this decision log remain discoverable. [Documentation index](docs/README.md).

## 2026-10-16 — SQLite savegames in a separate `persistence` module

**Decision (project owner):** Pull the savegame database forward (Step 5, Part A) instead of waiting for Step 7. SQLite is stored through `org.xerial:sqlite-jdbc` 3.47.1.0, and **only the Gradle module `persistence`** depends on it. `engine` stays dependency-free and `manager` gets no JDBC; the in-memory immutable `CareerState` remains the runtime truth and the database is only its atomic, versioned, queryable store. This lifts the earlier "no new library / no SQLite" constraint of the Step 3/4 plans for that module alone. Rule cards and canonical evidence exports stay JSON.

**Why:** the Step 4 career is memory-only; transfers, contracts and ledgers need queryable history, and a 50-team world multiplies the data. Plan: [Step 5](docs/superpowers/plans/2026-10-16-manager-step-5-persistence-economy-world.md).

## 2026-10-17 — Step 5B economy: sponsors, 90 % target, AI insolvency direction

**Decision (project owner):** Fix the measured economy collapse ([economy design](docs/superpowers/specs/2026-10-17-manager-step-5-economy-design.md)) with **sponsor contracts** (alternative A); the normal money card must let ≥ 90 % of 16 harness seeds play 3 seasons. AI clubs that cannot pay should first try to raise money by selling all or part of their roster and replacing players with cheaper ones; if a club still becomes insolvent it is deleted and replaced by a new club with a cash injection so that it can sign new players. The replacement-club and selling mechanics are implemented as a reproducible rule with a marked injection booking; prices and amounts remain review proposals.

## 2026-10-18 — Step 5C large world: tiers, calendar, tournaments, history

**Decision (project owner):** 50 clubs; tiers are consecutive blocks of ten in the *current* ranking (S, Tier 1–4) and only steer invitations and prize pools. Ranking points are whole numbers with a hard cap of 1000, a loser always loses at least one point, equal points keep the earlier order, the start spread is 1000 (strongest) down to 100. The season has 26 weeks: a 3-week transfer break, 20 tournament weeks (at most four tournaments, one tier resting in rotation, two blocks per week, adjacent tiers in different blocks) and a 3-week Major with frozen seeding. Standard tournaments have 12 teams (two Swiss groups of six over three BO1 rounds, top three advance, group winners go straight to the semifinals); big tournaments have 16 (playoffs only) or 24 teams; the Major has three Swiss phases of 16 teams and eight-team playoffs. Invitations are drawn at random inside the tier one week ahead, guests are always invited, a declined seat goes to the next club of the same tier. No entry fee. Prize pools: Major 2 M, S big 1.5 M, S 1 M; lower tiers proposed (T1 500 k/800 k, T2 250 k/400 k, T3 120 k/200 k, T4 60 k/100 k). Hidden potential for every player, a free-agent surplus of 20 (ages 16–34), value-based sale fees, and a database record of every series with every `MatchStatistics` field, placements and titles.

**Engineering choices made on the owner's behalf:** the legacy 8-team month stays as the same code path (`PrototypeRules.world()` empty); the large world is opt-in through `data/manager/world-v1.json`. Every series runs on the real engine in the product; the deterministic stand-in `FastSeries` exists only in test sources. Series between AI clubs keep a compact replay marker because their snapshot and seed reproduce them. The large world uses its own market card (`transfers-world-v1.json`) whose minimum wage grows 11 % per skill point above 60, sponsors are signed for a whole season and scaled by ranking percentile, and the opening cash is 1.5 M: with the linear legacy wage and the owner's prize pools the measured economy collapsed in season 1 (90–135 AI reboots), with these numbers 16 seeds play six seasons without a reboot.

**Why:** the owner wants climbing chances through guests and big events, rich and poor clubs that can still survive rough patches, and a history to query. Plan: [Step 5C](docs/superpowers/plans/2026-10-18-manager-step-5c-large-world.md); spec: [world, calendar, tournaments](docs/superpowers/specs/2026-10-18-manager-step-5-world-calendar-design.md); evidence: [Step 5C acceptance](docs/manager/STEP-5C-ACCEPTANCE.md).

## 2026-10-18 — Wage asks depend on titles and on the rank of the signing club

**Decision (project owner):** A player's asked wage is no longer a function of his attributes alone. It rises with the titles he has won (+4 % per title point, a Major counting three, capped at ten points) because he is proven good, and it depends on the rank of the club he signs with: −10 % for the best-ranked club up to +15 % for the worst, linear by ranking position, because a good team attracts players. One rule for human and AI clubs, free agents and renewals, and for the opening contracts. Titles are entered in the career the moment a final is decided and are saved with it.

**Consequence:** the extra wage cost (proven players concentrate at strong clubs; weak clubs pay more) had to be paid for in the large-world market card: the skill part of the wage is 6,400 cents per point (base 90,000) instead of 7,500 (base 100,000). When all rounds and remedies still leave an AI club without five entitled players, it is dissolved and restarted with fresh capital as the last resort (previously only a stagnation step did this). Evidence: [Step 5C acceptance](docs/manager/STEP-5C-ACCEPTANCE.md).

## 2026-10-29 — Step 6: parallel series, no LOD

**Decision (project owner delegated, implemented as proposed):** The real engine stays the only source of series results. Measured with full-length series, a tournament week of the large world costs 139 s sequentially (engine 99 %, manager 1 %), so the speed-up is parallelism across matches, which the determinism rules allow: ready series are simulated ahead on a pool and consumed in the canonical order, guarded by the snapshot hash, so the career is byte-identical to a sequential run. No quick result model (LOD) is built. Load time (3.5 s) and file size (64 MB per season) are accepted for now. Evidence: [Step 6 acceptance](docs/manager/STEP-6-ACCEPTANCE.md).


## 2026-10-30 — Step 7/8: scouting department, scouting orders, inbox

**Decision (project owner delegated, implemented as proposed):** Other clubs' players are shown as estimate intervals (±10 at the start). The human club buys a scouting department (levels 0–3) and pays for orders (50 k € each, Operations pot); each week an order narrows the interval to a floor set by the level (±4 … ±1). The real value is never revealed exactly, and nothing about scouting reaches the engine. Own players stay exact. The inbox is derived from state, not stored.

**Why:** it gives Operations money a use, keeps hidden information meaningful, and stays out of the deterministic engine. All numbers live in `data/manager/management-v1.json`. HQ/equipment match bonuses remain an open owner question. Evidence: [STEP-7-8-ACCEPTANCE](docs/manager/STEP-7-8-ACCEPTANCE.md).

## 2026-10-30 — Step 9: opponent report, board goals with cash bonuses, one tactic set for all

**Decision (project owner):** The board sets three season goals (finish one rank better than last season, win ≥ 40 % of series, end with positive cash and no debt); each goal met when the season ends pays a cash bonus (150 k / 100 k / 50 k €, `management-v1.json`). Every club uses the same tactics for now: no tactic selection and no engine change (the engine picks plans per side, not per team). A derived opponent report shows the next opponent's standing, form, head-to-head and scouted roster.

**Why:** rewards the managing decisions without touching the calibrated AI economy or the deterministic engine. Evidence: [STEP-9-ACCEPTANCE](docs/manager/STEP-9-ACCEPTANCE.md).

## 2026-10-31 — Step 10: headquarters training facility

**Decision (project owner accepted the proposal):** The headquarters are a four-level training facility of the human club (300 k / 600 k / 1.2 M / 2 M €, Operations). Each level adds +10 coaching quality to the club's frozen training week (≈ +2 % development gain per level, +8 % at the top, on top of a coach). They have no effect on matches; match bonuses from equipment stay undecided and would need an engine input path.

**Why:** gives Operations money a lasting use without touching the deterministic engine. The bonus is added where the training week freezes, so saves and development digests stay consistent. Evidence: [STEP-10-ACCEPTANCE](docs/manager/STEP-10-ACCEPTANCE.md).

## 2026-10-31 — Manager UI overhaul: one playable shell

**Decision (project owner asked for a complete, playable manager UI):** The prototype tab dump is replaced by a shell with left navigation (Dashboard, Squad, Training, Transfers, Club, Finances, Competition, Inbox, Reports), a top bar with one Continue button, tables instead of text areas and a dark theme. The three match modes sit on the dashboard. View layer only: no rule, state, engine, save or journal changed.

**Why:** the owner wants to play and test. A real-window screenshot tool (`:viewer:uiShots`) makes layout reviewable without a person at the screen. Evidence: [UI-OVERHAUL](docs/manager/UI-OVERHAUL.md).

## 2026-10-31 — Review follow-up: scouting noise, frozen management card, severance, AI sale repair

**Decisions (project owner):** (1) Scouting intervals shown to the human club are off-centre by a seeded shift (≤ 60 % of the margin; true value inside; zero when fully scouted). (2) The AI "sell instead of release" remedy uses the club-aware minimum wage; the real cause of remedy-sale chains and reboots after a sale was the repair counter judging contracts for the wrong week, now fixed; calibration re-run 16 × 6 seasons without any AI reboot. (3) The management rule card is frozen into the career at its first decision. (4) AI clubs consent to a sale only on their own terms (large world). (5) Club-rank wage factor stays exact and only the final wage is rounded. (6) The human club pays up to four weeks of wage as severance when releasing a player; AI releases stay free.

**Why:** see [CODE-REVIEW-2026-10-31](docs/manager/CODE-REVIEW-2026-10-31.md).

## 2026-11-01 — Names: fixed club names, generated player names

**Decision (project owner):** Clubs have one fixed list of 50 fictional names (club 7 is the same club in every world; strength still varies by seed). Every generated player has a first name, a family name and a gamertag. Tables and messages show the gamertag, detail views show `First "Tag" Last`.

**How:** `NameGenerator` and `data/manager/names-v1.json`; names are drawn from their own seeded stream (`names-v1`), region by region so given and family name fit, with gamertags unique per world. Skills, ages and personalities are bit-identical to before (frozen generation hashes unchanged). `CareerPlayer.firstName/lastName` are optional in saves; older saves keep their old names.
