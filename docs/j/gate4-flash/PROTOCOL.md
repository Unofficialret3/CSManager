# Exact flash effect attribution

The isolated observer adds no policy or RNG change. It copies the existing positive
exposure immediately after each emitted `PlayerBlinded` event, with the existing
round-local smoke/flash progress identity. Legacy unequipped molotov throws do not
enter that progress sequence. The ordinary event schema and replay contract remain
unchanged. Observation is disabled by default; the latest completed tick is an
immutable snapshot, including final-round tick exposures.

The helper directly steps every round, draining observations before accepting a
session barrier. Exact original event, Java-statistics and canonical replay hashes
are required before interpreting any sidecar. The independent reducer verifies
ordered exposure events, known physical flash IDs/throwers, actual-side identity,
living victims, nonzero exposure, unique throw/victim pairs, and complete rounds.
It cannot reconstruct exposure geometry from neutral events; the physical identity
comes from the tested and reviewed observer, whose consistency it checks.

`distinctEnemyExposingThrows` counts each released flash once if one or more living
enemies receives positive full or fade exposure. `flashThrows` retains all released
flashes, including no-effect, friendly-only and not-yet-detonated throws at round
end. `enemyExposureEvents` and `friendlyExposureEvents` count affected-player
exposures separately; self exposure belongs to the friendly column. Actual CT/T
thrower side follows round context, including halftime and OT. This observational
notion of useful effect does not prove a tactically useful decision or a newly
extended blind duration, and must not be substituted for professional CS2 grenade
accuracy. Zero eligible throws yields N/A for a fraction, not a guessed zero.

Freeze the observer runtime/source/content and exact helper/reducer before capture.
First replay original Map1 seed 4204100000 and active BO3 seed 4204200000 as excluded
pipeline pilots. Require exact signatures and independent joins. Then capture all
3,700 untouched control series and retain whole-series bootstrap map/side cells,
empty BO3 map units, throw denominators, sidecar signatures and all exclusions.
Smoke occlusion, exposed stopping, bomb coverage and role legibility remain separate
requirements. A verified observer does not accept any behavioral candidate.
