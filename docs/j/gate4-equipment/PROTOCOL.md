# Gate 4 physical end-round equipment observer

The existing Gate 4 match-only report can see equipment immediately after
buy, but not the inventory physically left on survivors at round end. This
read-only observer replays the already frozen seven-map BO1 and active BO3
control campaign without changing any decision or JSON input. It records
ten player rows at each completed round's final tick, in player-ID order,
including alive state, side, primary/secondary weapon, remaining armor,
helmet, kit, smoke and flash counts. Survivor equipment is derived only
from rows marked alive. No dead-player inventory is counted as carry.

For every one of the 3,700 declared series, require the same seed and exact
canonical event hash as the frozen control signature, zero aborts, the
original `data/**/*.json` fingerprint, one group of ten ordered rows for
each independently exported round-loadout context, and a SHA-256 digest of
the gzip sidecar. The final report also reconciles each player's count of
physical alive rows with the frozen, independently checked `players.csv`
survival total. A missing or orphan sidecar fails closed. The unit for
uncertainty remains the complete match or BO3 series; any later summary
must resample those units, not individual player-rounds. This observer does
not measure armor *at impact*, visibility, utility effectiveness or whether
a survivor's current inventory was actually carried into the next map.

The first implementation pilot failed its round-count check: it captured
only the final round of a 53-round BO3 although the match event hash matched.
`MatchSession.advance(1, false)` can cross a completed-round boundary before
returning. The corrected helper steps `Engine.advanceOneTick()` directly
while the round runs and reads physical gear before calling the session
again for the next decision. Repeated pilots now match exact control event
hashes and capture 29/29 Map1 BO1 rounds and 53/53 active BO3 rounds, with
ten sorted player rows per round and nonnegative physical quantities. The
BO3's 159 physical survivor rows also equal the independent event reducer's
159 survivors, round by round. The
failed pilot outputs remain disposable `/tmp` artifacts and are excluded
from evidence. The full campaign uses
[`capture-equipment.py`](capture-equipment.py) and
[`Gate4EquipmentBatch.java`](Gate4EquipmentBatch.java).
