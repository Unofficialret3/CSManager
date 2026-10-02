# Gate 4 exact firearm-impact capture

The [observer design](../../superpowers/specs/2026-10-02-gate4-impact-observer.md)
defines the read-only impact boundary. The complete campaign reexecutes the
existing seven 500-match BO1 arms and 200 active BO3 series. It changes no
policy, tactics, roster, map geometry or atlas. The new observer is disabled
by default and enabled only by this standalone consumer.

At each expected landed firearm hit, record physical target armor before
consumption, armor used, helmet, capped health damage, directed target-to-shooter
visibility and living target-side teammates who see the shooter. These are
actual impact-boundary observations. A firearm quantum is not a physical
bullet count; visible support does not prove an intended crossfire or a trade.
The observer keeps only the latest tick. The helper drains every engine tick
before a session barrier can replace the round, including its final tick.

The Python driver freezes current built jars, helper classes, Java version,
content fingerprints, source commit and exact observer/reducer/source hashes
under the generated output. This is an observer-enabled runtime, with different
jar bytes from the original control. Every series must nevertheless match
the original event, statistics and canonical replay hashes exactly, finish
without an abort, and pass independent event/statistics reconciliation.

The reducer joins each sidecar row one-to-one, in order, to
`CombatActivity.FIRED` and `Damage`, including offset within the tick. Target
side comes from persistent roster identity and the round's lifecycle sides.
Armor must begin at the exact post-buy quantity and decrease by each recorded
consumption. Support IDs must be unique, ordered, living and on the target's
team. Missing, orphan, wrong-side, out-of-order and depleted-armor mismatches
fail closed. Each ledger retains exact sidecar and post-buy file hashes.
Map identity is the lifecycle's **pool index**, resolved against the setup
in the exact-hash canonical replay file; it is not the order in which maps
were played. A replay-file hash mismatch rejects the map labels.

Opening visibility uses only the lethal impact for the **first death of a
round**, provided that death is firearm-attributed. Fire-first rounds and
rounds without deaths remain separately counted. A first firearm death after
a fire death is not an opening. Directed visibility includes current facing,
physical blockers and full blindness; it is not a new perception detection.

Report all forced-map arms and the active BO3 arm, victim side, known armor
coverage, positive-versus-zero armor health damage per impact, and opening
visibility/support. Retain each played map's separate cells within BO3 and
list registered maps that were never played. Each map cell retains all
complete BO3 units, including units that did not play that map, and reports
how many did. Pointwise 95% intervals use 2,000 bootstrap resamples of
complete matches or BO3 series, including units with empty cells. An empty
eligible cell is null. Damage strata are descriptive and can differ in gun,
range, remaining health and other contexts; they do not estimate a causal
armor intervention or fit CS2 damage mechanics.

The [pipeline pilots](../../../data/calibration/2026-09-29-gate4/IMPACT-PILOT.md)
are excluded from population estimates. The complete campaign is accepted
as measurement evidence only after all 3,700 units pass the final report's
fresh signature, source, runtime, content, event and armor-continuity checks.

```sh
python3 docs/j/gate4-impact/capture-impacts.py data/calibration/2026-09-29-gate4/CONTROL.json generated/gate4-control generated/gate4-impact-control --workers 4
python3 docs/j/gate4-impact/report-impacts.py data/calibration/2026-09-29-gate4/CONTROL.json generated/gate4-control generated/gate4-impact-control
```
