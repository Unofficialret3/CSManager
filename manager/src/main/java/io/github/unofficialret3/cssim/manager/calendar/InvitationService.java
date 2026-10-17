package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.data.WorldRules;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Chooses who is invited to a scheduled tournament and who replaces a club that declines.
 * <p>Invitations are drawn at random inside each tier from the clubs that are free in that tournament's block; the randomness is derived from the planning seed and the tournament identity,
 * so the same career always draws the same field. The field is seeded by the ranking at the moment of the draw; a replacement inherits the seed slot of the club it replaces,
 * so later ranking changes never reshuffle an announced bracket.</p>
 * <p>A standard tournament takes 9 or 10 clubs of its host tier, one guest from the tier above and the rest from the tier below (the top tier takes two from below, the bottom tier two from above);
 * a sixteen-team playoff takes the whole host tier plus six guests from the neighbouring tier; a twenty-four-team event adds guests from both neighbours; the Major takes ranks 1 to 32.
 * A shortage is filled outward through the lower tiers first, then the higher ones.</p> */
public final class InvitationService {
    /** Statics only. */
    private InvitationService() { }
    /** Draws the field of a scheduled tournament and opens it.
     * @param scheduled calendar entry
     * @param seasonIndex one-based season
     * @param ranking ranking at the draw, which also decides seeding and tiers
     * @param rules world rules
     * @param unavailable clubs already booked in an overlapping block of the same week
     * @param planningSeed seed of the season calendar
     * @return tournament with the invited field in seed order and its first round
     * @throws NullPointerException if an argument is null
     * @throws IllegalStateException if the world has too few free clubs for the format
     */
    public static TournamentState invite(ScheduledTournament scheduled,int seasonIndex,RankingTable ranking,WorldRules rules,Set<ClubId> unavailable,long planningSeed) {
        var id=scheduled.id(seasonIndex);var order=ranking.ordered().stream().map(RankingEntry::club).toList();
        var chosen=new LinkedHashSet<ClubId>();
        if(scheduled.kind()==Kind.MAJOR)chosen.addAll(order.subList(0,Kind.MAJOR.teams()));
        else {
            var rng=new Random(SeedDerivation.derive(planningSeed,"invitation-v1",id.value()));var pools=new ArrayList<List<ClubId>>();
            for(int t=0;t<rules.tiers();t++) { var list=new ArrayList<>(Tiers.clubsOf(ranking,rules,t));list.removeIf(unavailable::contains);Collections.shuffle(list,rng);pools.add(list); }
            int host=scheduled.tier();boolean above=host>0,below=host<rules.tiers()-1;int size=scheduled.kind().teams();
            switch(scheduled.kind()) {
                case STANDARD -> {
                    int own=!above||!below?10:9+rng.nextInt(2);
                    take(chosen,pools.get(host),own);
                    if(above)take(chosen,pools.get(host-1),!below?size-own:1);
                    if(below)take(chosen,pools.get(host+1),size-chosen.size());
                }
                case BIG16 -> { take(chosen,pools.get(host),rules.tierSize());take(chosen,pools.get(above?host-1:host+1),size-chosen.size()); }
                case BIG24 -> { take(chosen,pools.get(host),rules.tierSize());if(above)take(chosen,pools.get(host-1),7);if(below)take(chosen,pools.get(host+1),7); }
                default -> throw new IllegalArgumentException("Not a large-world format");
            }
            fill(chosen,pools,host,size);
        }
        if(chosen.size()!=scheduled.kind().teams())throw new IllegalStateException("Cannot invite "+scheduled.kind().teams()+" clubs to "+id.value()+": only "+chosen.size()+" are free");
        var seeding=chosen.stream().sorted(Comparator.comparingInt(order::indexOf)).toList();
        return TournamentFormats.open(scheduled.kind(),id,scheduled.week(),scheduled.tier(),scheduled.block(),planningSeed,seeding,List.of());
    }
    /** Takes up to {@code n} not-yet-chosen clubs from the front of a shuffled pool. */
    private static void take(Set<ClubId> chosen,List<ClubId> pool,int n) {
        int taken=0;for(var c:pool) { if(taken>=n)break;if(chosen.add(c))taken++; }
    }
    /** Fills a shortage outward from the host tier: tiers below first, then above, nearest first. */
    private static void fill(Set<ClubId> chosen,List<List<ClubId>> pools,int host,int size) {
        for(int d=1;d<pools.size()&&chosen.size()<size;d++) {
            if(host+d<pools.size())take(chosen,pools.get(host+d),size-chosen.size());
            if(chosen.size()<size&&host-d>=0)take(chosen,pools.get(host-d),size-chosen.size());
        }
        if(chosen.size()<size)take(chosen,pools.get(host),size-chosen.size());
    }
    /** Replaces a club that declined its invitation.
     * The replacement is the next not-yet-invited club of the declining club's tier; if the tier has none left, of the next lower tier, and so on, finally of the higher tiers.
     * Clubs that already declined or are booked in an overlapping block are skipped. The replacement inherits the declined club's seed slot.
     * @param tournament tournament that has not started
     * @param club invited club that declines
     * @param ranking current ranking, which decides the tier of the declining club
     * @param rules world rules
     * @param unavailable clubs booked in an overlapping block of the same week
     * @return tournament with the replacement in the field and the decliner recorded
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club is not in the field
     * @throws IllegalStateException if the tournament has started or no club can replace the decliner
     */
    public static TournamentState decline(TournamentState tournament,ClubId club,RankingTable ranking,WorldRules rules,Set<ClubId> unavailable) {
        int slot=tournament.seeding().indexOf(club);if(slot<0)throw new IllegalArgumentException("Club is not invited");
        int home=Tiers.tierOf(ranking,rules,club);
        var rng=new Random(SeedDerivation.derive(tournament.planningSeed(),"replacement-v1",tournament.id().value()+"/"+tournament.declined().size()));
        var chain=new ArrayList<Integer>();for(int t=home;t<rules.tiers();t++)chain.add(t);for(int t=home-1;t>=0;t--)chain.add(t);
        for(int tier:chain) {
            var candidates=new ArrayList<>(Tiers.clubsOf(ranking,rules,tier));
            candidates.removeIf(c->tournament.seeding().contains(c)||tournament.declined().contains(c)||c.equals(club)||unavailable.contains(c));
            if(candidates.isEmpty())continue;
            Collections.shuffle(candidates,rng);
            var seeding=new ArrayList<>(tournament.seeding());seeding.set(slot,candidates.getFirst());
            var declined=new ArrayList<>(tournament.declined());declined.add(club);
            return tournament.withField(seeding,declined);
        }
        throw new IllegalStateException("No club can replace "+club.value());
    }
}
