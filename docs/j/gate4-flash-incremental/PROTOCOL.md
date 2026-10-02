# Ordered marginal flash windows

Reuse exact physically attributed flash sidecars and every neutral control event.
Require the existing full flash reconciliation before calculating anything new.
Follow `Player.applyFlash`: full-blind and fade endpoints independently take the
maximum of their previous deadline and the new candidate. Reconstruct windows in
ordered event order for every victim, including friendly/self exposures, resetting
only at round start. Physical smoke/flash IDs still exclude legacy molotov throws.

For each exposure, allocate only new full-blind intervals and new any-effect
endpoint intervals after the current tick. Clip both to the completed round and
victim's sampled living lifetime. Same-tick firearm death retains its interval;
pre-sample fire death does not. Count a released flash once per relation if it
allocates either kind of interval to any living enemy/friendly player. Retain every
released flash as a denominator, including overlap-only, no-effect and undetonated
throws. Friendly/self allocation is separate from enemy allocation. Overlapping
identical flashes do not receive repeated marginal duration.

Full-blind and any-effect endpoint intervals overlap and must never be added.
Endpoint extension is not a count of fade-only or reaction-penalty intervals.
Changing the full-blind deadline can rebase an existing fade curve even when no
new sampled interval is allocated; this metric deliberately does not measure
reaction-penalty intensity. Window allocation is an ordered accounting convention
on the fixed observed trajectory, not a causal match outcome without that flash,
strategic usefulness or CS2 fidelity. Later deaths truncate opportunity but are
not held fixed under a true counterfactual match.

Freeze the additive reducer and exact input/source identities, first require
excluded original Map1/BO3 pipeline pilots, then independently reverify all 3,700
control series once the full primary flash report is complete. Report all map/side
cells, original complete-series bootstrap units (2,000 resamples), missing maps,
numerators, throw denominators and limitations. Do not modify the running capture's
frozen reducer or reinterpret positive-exposure findings as marginal duration.
