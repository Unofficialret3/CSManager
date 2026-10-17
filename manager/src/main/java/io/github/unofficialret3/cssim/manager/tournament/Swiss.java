package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Swiss-system standings and pairings for one stage of a tournament, derived only from decided series so the result never depends on iteration order. */
final class Swiss {
    /** Statics only. */
    private Swiss() { }
    /** One team's record inside a stage.
     * @param club team
     * @param seed position in the frozen field, 0 = best
     * @param wins series won in the stage
     * @param losses series lost in the stage
     * @param buchholz sum of the wins of all opponents faced
     */
    record Row(ClubId club,int seed,int wins,int losses,int buchholz) { }
    /** Order of standings: more wins, then higher Buchholz, then better seed. */
    static final Comparator<Row> STANDING=Comparator.comparingInt((Row r)->-r.wins()).thenComparingInt(r->-r.buchholz()).thenComparingInt(Row::seed);
    /** Computes the table of a stage.
     * @param teams the stage's teams, best seed first; a team's seed is its position in the whole tournament field
     * @param field the whole field in seed order
     * @param fixtures all fixtures of the tournament
     * @param prefix stage prefix such as {@code gA:} or {@code p2:}
     * @return rows in the order of {@code teams}
     */
    static List<Row> table(List<ClubId> teams,List<ClubId> field,List<Fixture> fixtures,String prefix) {
        var wins=new LinkedHashMap<ClubId,Integer>();var losses=new LinkedHashMap<ClubId,Integer>();var opponents=new LinkedHashMap<ClubId,List<ClubId>>();
        for(var t:teams) { wins.put(t,0);losses.put(t,0);opponents.put(t,new ArrayList<>()); }
        for(var f:fixtures) {
            if(!f.stage().startsWith(prefix)||f.winner().isEmpty())continue;
            var w=f.winner().get();var l=f.loser().get();
            if(!wins.containsKey(w)||!wins.containsKey(l))continue;
            wins.merge(w,1,Integer::sum);losses.merge(l,1,Integer::sum);opponents.get(w).add(l);opponents.get(l).add(w);
        }
        var rows=new ArrayList<Row>();
        for(var t:teams) { int b=0;for(var o:opponents.get(t))b+=wins.get(o);rows.add(new Row(t,field.indexOf(t),wins.get(t),losses.get(t),b)); }
        return rows;
    }
    /** Pairs the first round: the better half against the worse half in seed order.
     * @param teams the stage's teams, best seed first, an even number
     * @return pairs (better seed first)
     */
    static List<List<ClubId>> firstRound(List<ClubId> teams) {
        int half=teams.size()/2;var out=new ArrayList<List<ClubId>>();
        for(int i=0;i<half;i++)out.add(List.of(teams.get(i),teams.get(i+half)));
        return out;
    }
    /** Pairs the next round among the teams still in play: sorted by standing, each team plays the lowest-placed team of its own record it has not met, otherwise the nearest other team it has not met.
     * In the rare case where earlier rounds left no pairing without a rematch, the same pairing order with rematches allowed is used instead.
     * @param alive teams still in play with their current rows
     * @param fixtures all fixtures of the tournament
     * @param prefix stage prefix
     * @param sameRecordOnly whether teams may only meet teams with the same record (knockout-style Swiss phases, where every record group has an even size); fixed-round group stages pass false
     * @return pairs, the better-placed team first
     * @throws IllegalStateException if the number of teams is odd
     */
    static List<List<ClubId>> next(List<Row> alive,List<Fixture> fixtures,String prefix,boolean sameRecordOnly) {
        var met=new LinkedHashSet<String>();
        for(var f:fixtures)if(f.stage().startsWith(prefix)&&f.clubA().isPresent()&&f.clubB().isPresent())met.add(key(f.clubA().get(),f.clubB().get()));
        var sorted=new ArrayList<>(alive);sorted.sort(STANDING);
        var result=new ArrayList<List<ClubId>>();
        if(sorted.size()%2!=0)throw new IllegalStateException("A Swiss round needs an even number of teams");
        if(!dfs(sorted,new boolean[sorted.size()],met,result,sameRecordOnly)) { result.clear();if(!dfs(sorted,new boolean[sorted.size()],Set.of(),result,sameRecordOnly))throw new IllegalStateException("No Swiss pairing exists"); }
        return result;
    }
    /** Depth-first search with backtracking: fix the first unpaired team and try its candidate partners in preference order. */
    private static boolean dfs(List<Row> sorted,boolean[] used,Set<String> met,List<List<ClubId>> out,boolean sameOnly) {
        int i=0;while(i<used.length&&used[i])i++;
        if(i==used.length)return true;
        used[i]=true;var a=sorted.get(i);var candidates=new ArrayList<Integer>();
        for(int j=sorted.size()-1;j>i;j--)if(!used[j]&&sameRecord(a,sorted.get(j)))candidates.add(j);
        if(!sameOnly)for(int j=i+1;j<sorted.size();j++)if(!used[j]&&!sameRecord(a,sorted.get(j)))candidates.add(j);
        for(int j:candidates) {
            var b=sorted.get(j);if(met.contains(key(a.club(),b.club())))continue;
            used[j]=true;out.add(List.of(a.club(),b.club()));
            if(dfs(sorted,used,met,out,sameOnly))return true;
            out.removeLast();used[j]=false;
        }
        used[i]=false;return false;
    }
    private static boolean sameRecord(Row a,Row b) { return a.wins()==b.wins()&&a.losses()==b.losses(); }
    /** Symmetric identity of a pairing. */
    static String key(ClubId a,ClubId b) { return a.compareTo(b)<0?a.value()+"|"+b.value():b.value()+"|"+a.value(); }
}
