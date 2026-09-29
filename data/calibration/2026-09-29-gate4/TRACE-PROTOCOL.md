# Gate 4 round-trace reading protocol

Declared before reviewing control-campaign round outcomes. Read at least 20
complete round event logs, with their same-tick spatial sidecars and post-buy
loadouts. Select by ascending arm seed, then map index and round index. An
already selected round cannot fill a second slot; choose the next eligible
round instead. A missing category stays missing and is reported, not replaced
with a favorable case.

1. For each Map1–Map7 BO1 arm, select its first T win and first CT win: 14
   rounds across all active maps and both sides.
2. From the BO3 arm, select the first two defuses, first two explosions with
   at least two CTs alive at plant and no sampled CT within six bomb cells,
   first round with an enemy flash exposure, and first overtime round: six
   additional rounds. If no eligible overtime round occurs, use the longest
   completed regulation round and label that substitution explicitly.

For each selected round, record its exact seed, map, round, sides, post-buy
gear, outcome and canonical event hash. Read the full ordered events and
time-aligned spatial observations, then write one concise observation about
support/trades, crossfire, rotation/retake, attention, passivity, repeated
routes/positions and style legibility. The active roster JSON does not assign
explicit player roles or dispositions, so role/disposition **differences**
must be inspected in additional paired assigned-role/disposition sweep traces;
the 20 control rounds cannot establish that criterion. Distinguish an
unobserved signal from a negative finding. The text review is independent
of aggregate win rate and cannot erase adverse examples.
