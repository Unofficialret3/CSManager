package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Read-only projection of one tournament for display: header, field in seed order, Swiss tables and every series stage by stage. Names come from the world; nothing is computed that the tournament does not already know.
 * @param id tournament identity
 * @param title readable title such as "Tier 2 · Standard · weeks 8"
 * @param status {@code upcoming}, {@code running} or {@code finished}
 * @param field club names in seed order
 * @param tables Swiss tables by stage prefix ({@code gA:}, {@code p2:}...), each line readable
 * @param stages every created series grouped by stage label, in creation order
 * @param champion champion name, empty while undecided
 */
public record TournamentView(TournamentId id,String title,String status,List<String> field,Map<String,List<String>> tables,Map<String,List<String>> stages,Optional<String> champion) {
    /** Copies collections.
     * @throws NullPointerException if input is null
     */
    public TournamentView { field=List.copyOf(field);tables=Collections.unmodifiableMap(new LinkedHashMap<>(tables));stages=Collections.unmodifiableMap(new LinkedHashMap<>(stages));Objects.requireNonNull(champion); }
    /** Projects a tournament of the season.
     * @param state official season
     * @param tournament tournament identity
     * @return view
     * @throws IllegalArgumentException if the tournament is unknown
     */
    public static TournamentView of(SeasonState state,TournamentId tournament) {
        var t=state.tournaments().stream().filter(x->x.id().equals(tournament)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown tournament"));
        java.util.function.Function<Optional<ClubId>,String> name=c->c.map(x->state.world().club(x).name()).orElse("tbd");
        var tables=new LinkedHashMap<String,List<String>>();
        var prefixes=new LinkedHashSet<String>();for(var f:t.fixtures())if(f.stage().matches("[gp][A-D1-3]:.*"))prefixes.add(f.stage().substring(0,3));
        for(var prefix:prefixes) {
            var lines=new ArrayList<String>();int rank=1;
            for(var r:TournamentFormats.standings(t,prefix))lines.add(rank++ +". "+state.world().club(r.club()).name()+"  "+r.wins()+"-"+r.losses()+"  (Buchholz "+r.buchholz()+")");
            tables.put(prefix,lines);
        }
        var stages=new LinkedHashMap<String,List<String>>();
        for(var f:t.fixtures())stages.computeIfAbsent(f.stage().isEmpty()?"bracket":f.stage(),k->new ArrayList<>()).add(name.apply(f.clubA())+" vs "+name.apply(f.clubB())+(f.bestOf()>0?" (BO"+f.bestOf()+")":"")+f.winner().map(w->"  → "+name.apply(Optional.of(w))).orElse(""));
        String status=t.isFinished()?"finished":t.fixtures().stream().anyMatch(f->f.winner().isPresent())||t.week()<=state.week()?"running":"upcoming";
        String kind=switch(t.kind()) { case STANDARD->"Standard";case BIG16->"Big 16";case BIG24->"Big 24";case MAJOR->"Major";case KNOCKOUT8->"Knockout";case KNOCKOUT8_MAJOR->"Major (8)"; };
        String tier=t.tier()<0?"":io.github.unofficialret3.cssim.manager.calendar.Tiers.name(t.tier())+" · ";
        return new TournamentView(t.id(),tier+kind+" · week "+t.week()+(t.endWeek()>t.week()?"-"+t.endWeek():""),status,t.seeding().stream().map(c->state.world().club(c).name()).toList(),tables,stages,t.champion().map(c->state.world().club(c).name()));
    }
}
