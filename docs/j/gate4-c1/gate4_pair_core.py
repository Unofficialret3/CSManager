"""Paired whole-series estimates for a frozen Gate 4 candidate.

The retained analysis is kept beside the C1 manifest so its source hash is
recorded without changing the frozen engine or batch executable fingerprint.
"""
import random


def series_totals(round_facts, spatial_rounds):
    """Join one verified series' event and spatial rounds into endpoint totals."""
    facts = {(row["mapIndex"], row["roundIndex"]): row for row in round_facts}
    observed = {(row["mapIndex"], row["roundIndex"]): row for row in spatial_rounds}
    if not facts or len(facts) != len(round_facts) or set(facts) != set(observed):
        raise ValueError("Incomplete or duplicate event/spatial round join")
    rows = [(fact, observed[key]) for key, fact in facts.items()]
    exploded_eligible = [(fact, spatial["postPlantCt"]) for fact, spatial in rows
                         if fact["outcomeReason"] == "BOMB_EXPLODED"
                         and spatial["postPlantCt"]["classification"] != "ineligible"]
    planted_eligible = [(fact, spatial["postPlantCt"]) for fact, spatial in rows
                        if fact["plantEligible"]
                        and spatial["postPlantCt"]["classification"] != "ineligible"]
    plan = [spatial for _, spatial in rows if spatial["cachedPlanDetourSamples"]]
    return {
        "noSixRate": (sum(not post["anyCtWithinSixCellsPostPlant"] for _, post in exploded_eligible),
                      len(exploded_eligible)),
        "noSixExplosionPerEligiblePlant": (sum(not post["anyCtWithinSixCellsPostPlant"]
                                                for _, post in exploded_eligible),
                                           len(planted_eligible)),
        "withinSixGivenEligiblePlant": (sum(post["anyCtWithinSixCellsPostPlant"]
                                            for _, post in planted_eligible),
                                       len(planted_eligible)),
        "twoCtAtPlantRate": (len(planted_eligible),
                             sum(fact["plantEligible"] for fact, _ in rows)),
        "ctWinRate": (sum(fact["ctWin"] for fact, _ in rows), len(rows)),
        "plantRate": (sum(fact["plantEligible"] for fact, _ in rows), len(rows)),
        "defuseGivenPlant": (sum(fact["defused"] for fact, _ in rows),
                             sum(fact["plantEligible"] for fact, _ in rows)),
        "tradedDeathRate": (sum(fact["tradedDeaths"] for fact, _ in rows),
                            sum(fact["deaths"] for fact, _ in rows)),
        "openingMeanSeconds": (sum(fact["openingSecondsTotal"] for fact, _ in rows),
                               sum(fact["openingObserved"] for fact, _ in rows)),
        "durationMeanSeconds": (sum(fact["durationSeconds"] for fact, _ in rows), len(rows)),
        "cachedPlanDetourMean": (sum(spatial["cachedPlanDetourMean"] * spatial["cachedPlanDetourSamples"]
                                     for spatial in plan),
                                 sum(spatial["cachedPlanDetourSamples"] for spatial in plan)),
    }


def action_series_totals(action_rounds):
    """Count planted-site Hold timing by complete series without censoring as zero."""
    eligible = [row for row in action_rounds if row["ctAtPlant"] >= 2]
    observed_delay = [row["firstSiteHoldDelayTicks"] for row in eligible
                      if row["firstSiteHoldDelayTicks"] is not None]
    no_six = [row for row in eligible if row["noSixExplosion"]]
    return {
        "allOffsiteAtPlantRate": (sum(row["allInitialCtHoldOtherZone"] for row in eligible),
                                  len(eligible)),
        "siteHoldTenRate": (sum(row["siteHoldFirstTenSeconds"] for row in eligible),
                            len(eligible)),
        "siteHoldTenGivenNoSix": (sum(row["siteHoldFirstTenSeconds"] for row in no_six),
                                  len(no_six)),
        "firstSiteHoldDelaySecondsObserved": (sum(observed_delay) / 10, len(observed_delay)),
        "siteHoldEverRate": (sum(row["siteHoldEver"] for row in eligible), len(eligible)),
    }


def paired_rate_delta(pairs, bootstrap_samples=2000, bootstrap_seed=20260930):
    """Compare paired numerator/denominator totals, resampling complete pairs.

    Each item is ((baseline numerator, denominator), (candidate numerator,
    denominator)). A missing denominator makes that draw ineligible; the point
    estimate stays unavailable if either complete arm has no eligible events.
    """
    if not pairs or bootstrap_samples < 0:
        raise ValueError("Need paired complete series and nonnegative draws")
    if any(len(pair) != 2 or any(len(cell) != 2 or cell[1] < 0 or cell[0] < 0
                                 for cell in pair) for pair in pairs):
        raise ValueError("Invalid paired totals")
    def ratio(items, arm):
        numerator = sum(pair[arm][0] for pair in items)
        denominator = sum(pair[arm][1] for pair in items)
        return (numerator / denominator if denominator else None,
                numerator, denominator)

    before, before_n, before_d = ratio(pairs, 0)
    after, after_n, after_d = ratio(pairs, 1)
    estimates = []
    rng = random.Random(bootstrap_seed)
    for _ in range(bootstrap_samples):
        sampled = [pairs[rng.randrange(len(pairs))] for _ in pairs]
        base = ratio(sampled, 0)[0]
        treatment = ratio(sampled, 1)[0]
        if base is not None and treatment is not None:
            estimates.append(treatment - base)
    estimates.sort()
    return {
        "unit": "paired complete series", "seriesPairs": len(pairs),
        "bootstrapSamples": bootstrap_samples,
        "baseline": {"numerator": before_n, "denominator": before_d, "value": before},
        "treatment": {"numerator": after_n, "denominator": after_d, "value": after},
        "delta": after - before if before is not None and after is not None else None,
        "ci95": [estimates[int(.025 * (len(estimates) - 1))],
                 estimates[int(.975 * (len(estimates) - 1))]]
        if len(pairs) > 1 and estimates else None,
    }
