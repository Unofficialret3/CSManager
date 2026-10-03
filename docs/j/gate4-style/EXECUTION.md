# Full style capture

The predeclared `campaign.json` retains 88 arms and 40,700 complete series: eleven styles, 500 BO1s per map and 200 active-pool BO3s per style. Each style shares the same fresh seed vector. The accepted engine and protected source stay unchanged.

Run from the repository root:

```sh
python3 docs/j/gate4-style/style_capture.py docs/j/gate4-style/campaign.json generated/gate4-style-pilot generated/gate4-style >generated/gate4-style-capture.log 2>&1
```

Before fresh capture, the runner independently rechecks all 44 excluded pilot executions. Complete parsed event records must match across duplicates; JSON object key order is neutral, array order and all values remain significant. Exact raw export hashes are retained individually. Canonical replay hashes, independent statistics, equipment joins and all exact input contracts must match.

The runner copies the pilot's exact executable inventory. It pins current runner/card/producer/verifier and production source, pilot/report identities, Java runtime, executable inventory and all supplied JSON content. Source changes during capture fail closed. Two workers own distinct arms; no parallel execution occurs within a match. An exclusive PID lock prevents duplicate campaign owners. Resumption independently verifies every retained unit; complete orphans are reconciled and partial evidence is retained for audit. Disk space below 15 GiB stops additional capture. A worker failure stops further units while active units finish verification.

Five focused Python checks cover complete matched budgets, malformed cards, competing owners, failure evidence retention and complete parsed event comparison. Independent code review found no blocking findings. Preflight covers all 44 complete pilot executions. This is full live plus canonical replay verification at the existing producer pacing; no one-tick pacing claim is made.

Full population reduction and readable preselected phase/role/action/support traces remain required. Capture or pilots alone do not close style acceptance, imply policy superiority, or complete Gate 4.
