# Active rule correction — 2026-09-24

Use **`simulator-mr12-v2.json`** for new runs. It corrects the planted-and-defused T
bonus from 800 to **600 per player**, in addition to the normal loss award. With a
1900 loss award that is 2500 per player, plus any personal rewards and existing cash.
The planter's separate 300 award remains separate. v1 is retained as superseded
historical content, not the active default.

[Valve's May 23, 2024 release notes](https://store.steampowered.com/news/posts/?appids=730&enddate=1719355135&feed=steam_community_announcements)
explicitly reduced this bonus from 800 to 600. This source was checked on 2026-09-24;
the earlier review should have found it instead of adopting 800 as a project choice.
v2 changes this value and provenance only; unverified values remain labeled as such.

# J-00 frozen simulator rules — 2026-09-24

`simulator-mr12-v1.json` is the first frozen **simulator design snapshot**. J-03 now
loads its economy/equipment sections through `EconomyRules`; this is not a claim of
current CS2 fidelity. The snapshot itself is unchanged from J-00. Numeric fields not listed as
historically verified in its provenance object are adopted simulator choices. This
includes familiar-looking money/reward amounts: familiarity is not verification.
The user accepted the J plan and authorized starting implementation on 2026-09-24.

## Sources and limits

Primary source checked 2026-09-24:
[Valve, March 13, 2019 release notes](https://blog.counter-strike.net/it/2019/03/23521/).
The historical update lists loss tiers 1400/1900/2400/2900/3400, an initial half loss
count of one, and reduction by one after a win. This supports the historical mechanism;
it does not establish today's CS2 settings. The original search-result URL redirected
to unrelated older content; the linked localized release-note page contains the relevant
English text. No third-party economy guide is used as primary verification.

All other amounts are deliberately frozen project choices, pending controlled source
verification before any claim of game equivalence. Existing firearm prices retain their
existing provenance in [weapon-sources.md](../weapon-sources.md). This does not promote
that community catalog into a verified Valve snapshot. MR12/MR3, 10,000 OT money, all
reward/penalty amounts, equipment prices, caps, veto scripts and rating constants are
simulator choices here. No tournament-rule compliance is claimed.

## Exact interpretation for implementers

- A loss pays the current tier and then increments it, capped at index four. A win
  reduces the tier by one, floored at zero. Reset starts at index one. Thus a new
  half's consecutive losses pay 1900, 2400, 2900, 3400, 3400. This ordering is an
  explicit project interpretation; implement and test the examples, not prose guesses.
- Kill override by weapon ID takes precedence over category, then default. P90 gets
  300 despite the 600 SMG category. CZ75-Auto and AWP get 100. Unsupported knife and
  shotgun simulation receives no invented catalog entry. Fire rewards remain dormant
  until the fire/export gate is met.
- Rewards accrue as round facts and become spendable at settlement. Apply kills in
  event order, then personal objectives, then team result awards, then planted-loss
  awards. Clamp each entry to [0, 16000], recording nominal and applied delta. One
  terminal death has one attribution. Teamkill penalty is charged to the killer.
- A living T on an unplanted timeout receives no loss award. Other losing teammates
  do. The team's loss tier still advances once. No other survivor penalty is applied.
- Plant reward is personal and once per round; planted-loss award goes to every T
  when a planted round is lost. Defuse personal award belongs only to the defuser.
  Win awards apply to every winning player, living or dead. Bomb/environment deaths
  grant no kill award. Round outcome cannot also receive an elimination win award.
- Regulation halftime resets money, gear and loss state to the start defaults.
  Every OT half resets money to 10000, gear to default pistol/no armor/no utility,
  and loss index to one. New maps reset to regulation defaults. OT block first side
  continues the preceding half's side; each block swaps after three rounds. Another
  tied block continues on the side used for the previous block's second half.
- Armor refill costs 650 even when partially depleted. A player with full armor and
  no helmet pays 350 for helmet upgrade. A player without a helmet and with depleted
  armor pays the full 1000 package. Existing helmet is retained on armor-only refill.
  Armor replacement cannot exceed 100 or refund prior spend. Kit purchase is CT-only.
- Free default pistol is issued on death/reset only when no carried secondary exists;
  carrying a primary does not create a second free primary. Alive players keep their
  terminal gear, with health restored next round. No ground pickup/post-round damage.
- Grenade total capacity is four, but the initial supported smoke/flash combination
  reaches only three. The fourth slot is not a license to buy an unsupported grenade.
- Gifts spend the payer's balance and consume recipient slots. Validate a whole team's
  purchase batch before applying any entry. Buying restrictions use the payer's current
  side (all teammates share it); possession of a carried weapon is not a purchase.
- Existing round timings remain explicit future loader inputs. Kit timing is 50 ticks
  against 100 without; neither value is activated by this snapshot alone. Armor damage
  formula remains the separately reviewed J-04 hit-model task, not a money rule.
- Veto pool size is seven for these scripts. No duplicate maps. Final remaining-map
  side chooser is team B. Smaller diagnostic pools do not implement these scripts.
- `project-rating-v1` uses the formula in J-prework §10. Zero rounds is unavailable;
  aggregate underlying counts before calculating a series value.

The safety limits abort a run; they never decide a winner. They are operational choices,
not regulatory draws. Any behavior change requires a new rules revision and content
hash. J-03 now provides strict economy/equipment schema and domain validation. Lifecycle,
veto and rating sections await their own typed consumers; the economy loader retains
them in its content hash but does not claim to validate their gameplay semantics.

## Capabilities still gated

J-01 adds identity/format manifests; J-02 adds shared-owner fixed-loadout rounds.
J-03 provides an immutable economic ledger and purchase validator. These domain
operations are connected by J-04’s `Engine.economyRounds`: explicit buy barriers,
physical weapons/armor/kits/grenades, actual settlement and survivor carry. This API
runs a declared number of fixed-side rounds, without regulation score progression.
See [J-04 review](../../docs/j/J-04-review.md) for the uncalibrated armor approximation.
Buy AI, series and full-match replay remain later slices. FullMatchManifest explicitly
requires external RoundSetup content and does not serialize accepted inputs or RNG.


## J-03 domain API

Load `EconomyRules` with this snapshot and the actual `WeaponCatalog`. Its content
fingerprint includes both, so changing prices under the same revision changes identity.
`EconomyLedger.start` opens a buy phase for persistent teams and a `RoundContext`.
`buy` takes exactly one ordered list per team, evaluates team A before team B, and
returns a LIVE successor only after every transaction validates. Personal equipment
(armor, helmet, kit, grenades) is self-buy only; the abstract payer/recipient transfer
models firearms. This explicitly bounds the transfer model before ground items exist.

`settle` takes complete `RoundEconomyFacts`, not caller-computed rewards. It returns a
SETTLED successor. `nextRound` accepts only the prior survivors' depleted inventory for
ordinary carry, or an empty carry map for a reset. The owning lifecycle authorizes
halftime/OT timing; the ledger does not duplicate score progression. Do not expose reset
selection or terminal fact construction to a player-controlled purchase request.

All transitions are immutable: retain the predecessor on failure and replace the
owner's current ledger with the returned successor on success. Reusing a SETTLED state
for settlement, a LIVE state for buying, or a stale context fails. Reusing an old
immutable predecessor creates a diagnostic branch; callers must never merge branches
as additional awards. J-04 owns that state replacement in the engine.

Settlement validates a full death/survivor partition. Missing defuser attribution is an
error; the legacy event stream alone does not supply completed defuser identity.
The J-04 adapter captures the actual completing actor from the simulator’s bomb state.
No index-based guess is permitted. Fire rewards are testable domain arithmetic only;
this does not enable fire purchases/AI or remove the existing fire-export gate.
