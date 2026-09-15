package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds a candidate for this role's assigned zone if one isn't already there (roadmap F6
 * catalog, "Map Control" pass 1) — the piece the catalog was missing before it could
 * express "hold down a part of the map" honestly. {@code TacticalAi.candidatesFor} only
 * ever generates {@link Push}/{@link Hold} candidates for the match's two configured
 * bomb sites; a role assigned to any other zone (e.g. {@code MID}) would otherwise have
 * nothing to hold at all — {@link ForbidElsewhereRule} would still (correctly) forbid
 * both site-pushes as "elsewhere," but there'd be no legitimate candidate for
 * {@link PreferZoneRule} to reward, since the assigned zone was never offered as an
 * option in the first place.
 *
 * <p>Only supports {@link Push}/{@link Hold} — the two actions this gap actually
 * affects; every other action already gets its candidates from context-sensitive logic
 * (a fresh belief, a bomb drop, standing on a site), not a fixed two-zone list, so
 * there's nothing to inject for them. Checks for an existing candidate at the same
 * (action, zone) first, so assigning this role to an already-offered zone (a real site)
 * never creates a duplicate — two identical candidates would each draw independent F3
 * noise, silently giving that zone two chances to win the argmax instead of one.
 *
 * @param actionName {@code "Push"} or {@code "Hold"}
 */
public record InjectZoneCandidateRule(String actionName) implements RoleRule {

    @Override
    public List<TacticalAction> filterCandidates(List<TacticalAction> candidates, RoleAssignment assignment, TacticalContext ctx, Rng rng) {
        if (assignment.zone().isEmpty()) {
            return candidates;
        }
        ZoneId zone = assignment.zone().get();
        boolean alreadyOffered = candidates.stream().anyMatch(candidate ->
                TacticalAi.actionName(candidate).equals(actionName)
                        && candidate instanceof ZoneObjective objective
                        && objective.zone().equals(zone));
        if (alreadyOffered) {
            return candidates;
        }
        TacticalAction injected = switch (actionName) {
            case "Push" -> new Push(zone);
            case "Hold" -> new Hold(zone);
            default -> throw new IllegalArgumentException("InjectZoneCandidateRule only supports Push/Hold, was " + actionName);
        };
        List<TacticalAction> withInjected = new ArrayList<>(candidates);
        withInjected.add(injected);
        return withInjected;
    }
}
