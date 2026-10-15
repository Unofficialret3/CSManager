package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.development.DevelopmentService;
import java.util.*;
/** Turns paid coach contracts into the neutral inputs development reads; without an effective paid contract there is no bonus. */
public final class StaffService {
    /** Stateless service. */
    private StaffService() { }
    /** Lists the coach assignments effective in a week, one per club, sorted by club.
     * @param state contracts
     * @param absoluteWeek career week
     * @return assignments carrying quality and specialty of each hired candidate
     * @throws NullPointerException if state is null
     * @throws IllegalArgumentException if a contract names an unknown candidate
     */
    public static List<DevelopmentService.CoachAssignment> assignments(ContractState state,int absoluteWeek) {
        var catalog=CoachCandidate.catalog();var list=new ArrayList<DevelopmentService.CoachAssignment>();
        for(var c:state.coaches().stream().sorted(Comparator.comparing(x->x.club().value())).toList()) {
            if(!c.effectiveAt(absoluteWeek))continue;
            var candidate=catalog.stream().filter(x->x.id().equals(c.coachId())).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown coach: "+c.coachId()));
            list.add(new DevelopmentService.CoachAssignment(c.club(),candidate.quality(),Optional.of(candidate.specialty()),candidate.specialtyQuality()));
        }
        return List.copyOf(list);
    }
}
