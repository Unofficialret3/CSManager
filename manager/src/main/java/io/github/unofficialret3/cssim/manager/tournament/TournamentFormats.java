package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Pure construction and progression of the large-world tournament formats.
 * A tournament is opened with its first Swiss round and all playoff slots (empty). {@link #settle} is a fixpoint function of the decided series:
 * it adds the next Swiss round of a stage once the previous one is decided, and fills playoff slots from group tables, phase results and earlier playoff winners.
 * It never reads clocks or random state beyond the seed derived from the planning seed and the fixture name, so replaying the results always rebuilds the same tournament. */
public final class TournamentFormats {
    /** Statics only. */
    private TournamentFormats() { }
    /** Opens a tournament with its first round.
     * @param kind format (not a legacy bracket)
     * @param id tournament identity
     * @param week first calendar week
     * @param tier host tier, or -1 for the Major
     * @param block calendar block, 0 = A
     * @param planningSeed seed of the tournament's calendar
     * @param seeding the field, best seed first, exactly the format's size
     * @param declined clubs that declined an invitation, outside the field
     * @return tournament with the first Swiss round (or the whole first knockout round) ready and all later slots empty
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the format is legacy or the field has the wrong size
     */
    public static TournamentState open(Kind kind,TournamentId id,int week,int tier,int block,long planningSeed,List<ClubId> seeding,List<ClubId> declined) {
        Objects.requireNonNull(kind);Objects.requireNonNull(id);seeding=List.copyOf(seeding);
        if(kind.legacy()||seeding.size()!=kind.teams())throw new IllegalArgumentException("Cannot open "+kind+" with "+seeding.size()+" teams");
        var fx=new ArrayList<Fixture>();
        switch(kind) {
            case STANDARD -> { for(var g:groups(kind,seeding))round(fx,id,planningSeed,"g"+g.letter()+":r1",Swiss.firstRound(g.teams()),r->1);playoffSlots(fx,id,planningSeed,0,2,2); }
            case BIG24 -> { for(var g:groups(kind,seeding))round(fx,id,planningSeed,"g"+g.letter()+":r1",Swiss.firstRound(g.teams()),r->1);slots(fx,id,planningSeed,"po",4,3);playoffSlots(fx,id,planningSeed,0,4,2); }
            case BIG16 -> {
                int[][] order={{1,16},{8,9},{4,13},{5,12},{2,15},{7,10},{3,14},{6,11}};var pairs=new ArrayList<List<ClubId>>();
                for(var o:order)pairs.add(List.of(seeding.get(o[0]-1),seeding.get(o[1]-1)));
                round(fx,id,planningSeed,"r16",pairs,r->3);playoffSlots(fx,id,planningSeed,0,4,2);
            }
            case MAJOR -> { round(fx,id,planningSeed,"p1:r1",Swiss.firstRound(seeding.subList(16,32)),r->1);playoffSlots(fx,id,planningSeed,0,4,2); }
            default -> throw new IllegalArgumentException("Unsupported format");
        }
        return settle(new TournamentState(id,week,kind,tier,block,planningSeed,seeding,fx,declined));
    }
    /** Adds the series that follow from the results so far, repeatedly, until nothing more is determined.
     * @param state tournament of a large-world format
     * @return tournament with new Swiss rounds and filled playoff slots; the same instance if nothing changed
     * @throws IllegalStateException if the results contradict an already filled slot or no Swiss pairing exists
     */
    public static TournamentState settle(TournamentState state) {
        var fx=new ArrayList<>(state.fixtures());boolean any=false,changed;
        do {
            changed=switch(state.kind()) {
                case STANDARD,BIG24 -> groupStep(state,fx);
                case BIG16 -> false;
                case MAJOR -> majorStep(state,fx);
                default -> false;
            };
            changed|=propagate(state,fx);
            any|=changed;
        } while(changed);
        return any?new TournamentState(state.id(),state.week(),state.kind(),state.tier(),state.block(),state.planningSeed(),state.seeding(),fx,state.declined()):state;
    }
    /** One line of a Swiss table.
     * @param club team
     * @param seed position in the frozen field, 0 = best
     * @param wins series won in the stage
     * @param losses series lost in the stage
     * @param buchholz sum of the wins of all opponents faced
     */
    public record Standing(ClubId club,int seed,int wins,int losses,int buchholz) { }
    /** Lists the current Swiss table of a stage, best placed first.
     * @param tournament group-format or Major tournament
     * @param stagePrefix {@code gA:} to {@code gD:} for a group, {@code p1:} to {@code p3:} for a Major phase
     * @return standings ordered by wins, Buchholz, then seed; empty if the stage has no series yet
     * @throws NullPointerException if an argument is null
     */
    public static List<Standing> standings(TournamentState tournament,String stagePrefix) {
        var played=new LinkedHashSet<ClubId>();
        for(var f:tournament.fixtures())if(f.stage().startsWith(stagePrefix)) { f.clubA().ifPresent(played::add);f.clubB().ifPresent(played::add); }
        var teams=tournament.seeding().stream().filter(played::contains).toList();
        var rows=new ArrayList<>(Swiss.table(teams,tournament.seeding(),tournament.fixtures(),stagePrefix));rows.sort(Swiss.STANDING);
        return rows.stream().map(r->new Standing(r.club(),r.seed(),r.wins(),r.losses(),r.buchholz())).toList();
    }
    /** One group of a group format.
     * @param letter group letter
     * @param teams members, best seed first
     */
    record Group(String letter,List<ClubId> teams) { }
    /** Splits the field into snake-seeded groups: twelve teams into A and B (A, B, B, A, ...), twenty-four into A to D (A, B, C, D, D, C, B, A, ...).
     * @param kind group format
     * @param seeding the field, best seed first
     * @return groups in letter order, each member list in seed order
     */
    static List<Group> groups(Kind kind,List<ClubId> seeding) {
        int n=kind==Kind.STANDARD?2:4;var lists=new ArrayList<List<ClubId>>();for(int g=0;g<n;g++)lists.add(new ArrayList<>());
        for(int i=0;i<seeding.size();i++) { int row=i/n,col=i%n;lists.get(row%2==0?col:n-1-col).add(seeding.get(i)); }
        var out=new ArrayList<Group>();for(int g=0;g<n;g++)out.add(new Group(String.valueOf((char)('A'+g)),lists.get(g)));
        return out;
    }
    /** Creates a round of series of one stage. */
    private static void round(List<Fixture> fx,TournamentId id,long seed,String stage,List<List<ClubId>> pairs,java.util.function.IntUnaryOperator bestOf) {
        for(int i=0;i<pairs.size();i++)fx.add(make(id,seed,stage,i+1,Optional.of(pairs.get(i).get(0)),Optional.of(pairs.get(i).get(1)),bestOf.applyAsInt(i)));
    }
    /** Creates empty best-of-three slots of one stage. */
    private static void slots(List<Fixture> fx,TournamentId id,long seed,String stage,int count,int bestOf) {
        for(int i=1;i<=count;i++)fx.add(make(id,seed,stage,i,Optional.empty(),Optional.empty(),bestOf));
    }
    /** Creates the playoff slots: optional round-of-sixteen is created by the caller; quarterfinals (when {@code qf>0}), semifinals and the best-of-five final. */
    private static void playoffSlots(List<Fixture> fx,TournamentId id,long seed,int unused,int qf,int sf) {
        slots(fx,id,seed,"qf",qf,3);slots(fx,id,seed,"sf",sf,3);fx.add(make(id,seed,"final",1,Optional.empty(),Optional.empty(),5));
    }
    /** Builds one fixture whose identity and seed derive from the tournament and its stage. */
    private static Fixture make(TournamentId id,long seed,String stage,int n,Optional<ClubId> a,Optional<ClubId> b,int bestOf) {
        String name=id.value()+"/"+stage+"/"+n;
        return new Fixture(new FixtureId(name),SeedDerivation.derive(seed,"fixture-v1",name),a,b,Optional.empty(),stage,bestOf);
    }
    /** Finds a fixture by stage and number. */
    private static int find(List<Fixture> fx,String stage,int n) {
        for(int i=0;i<fx.size();i++)if(fx.get(i).stage().equals(stage)&&fx.get(i).id().value().endsWith("/"+stage+"/"+n))return i;
        return -1;
    }
    /** Fills the empty sides of a slot; a side that is already filled must agree. */
    private static boolean setSlot(List<Fixture> fx,String stage,int n,Optional<ClubId> a,Optional<ClubId> b) {
        int i=find(fx,stage,n);if(i<0)throw new IllegalStateException("Missing slot "+stage+"/"+n);var f=fx.get(i);
        var na=merge(f.clubA(),a,stage+"/"+n);var nb=merge(f.clubB(),b,stage+"/"+n);
        if(na.equals(f.clubA())&&nb.equals(f.clubB()))return false;
        fx.set(i,f.with(na,nb,f.winner()));return true;
    }
    private static Optional<ClubId> merge(Optional<ClubId> old,Optional<ClubId> add,String where) {
        if(add.isEmpty())return old;if(old.isEmpty())return add;
        if(!old.equals(add))throw new IllegalStateException("Conflicting participant in "+where);return old;
    }
    /** Winner of a slot, empty while undecided. */
    private static Optional<ClubId> winner(List<Fixture> fx,String stage,int n) { int i=find(fx,stage,n);return i<0?Optional.empty():fx.get(i).winner(); }
    /** Moves winners up the knockout tree: quarterfinal pairs feed the semifinals, semifinals feed the final; a sixteen-team round of sixteen feeds the quarterfinals. */
    private static boolean propagate(TournamentState s,List<Fixture> fx) {
        boolean changed=false;
        switch(s.kind()) {
            case BIG16 -> { for(int k=1;k<=4;k++)changed|=setSlot(fx,"qf",k,winner(fx,"r16",2*k-1),winner(fx,"r16",2*k)); }
            default -> { }
        }
        if(s.kind()==Kind.STANDARD) {
            changed|=setSlot(fx,"sf",1,Optional.empty(),winner(fx,"qf",1));changed|=setSlot(fx,"sf",2,Optional.empty(),winner(fx,"qf",2));
        } else {
            changed|=setSlot(fx,"sf",1,winner(fx,"qf",1),winner(fx,"qf",2));changed|=setSlot(fx,"sf",2,winner(fx,"qf",3),winner(fx,"qf",4));
        }
        changed|=setSlot(fx,"final",1,winner(fx,"sf",1),winner(fx,"sf",2));
        return changed;
    }
    /** Progress of the group stages: next Swiss rounds, then the playoff fill. */
    private static boolean groupStep(TournamentState s,List<Fixture> fx) {
        boolean changed=false;var groups=groups(s.kind(),s.seeding());var tops=new LinkedHashMap<String,List<ClubId>>();boolean allDone=true;
        for(var g:groups) {
            String prefix="g"+g.letter()+":";
            int rounds=0;for(int r=1;r<=3;r++)if(!stageFixtures(fx,prefix+"r"+r).isEmpty())rounds=r;
            var last=stageFixtures(fx,prefix+"r"+rounds);boolean decided=last.stream().allMatch(f->f.winner().isPresent());
            if(decided&&rounds<3) {
                var rows=Swiss.table(g.teams(),s.seeding(),fx,prefix);
                round(fx,s.id(),s.planningSeed(),prefix+"r"+(rounds+1),Swiss.next(rows,fx,prefix,false),r->1);changed=true;allDone=false;
            } else if(!decided||rounds<3)allDone=false;
            else {
                var rows=new ArrayList<>(Swiss.table(g.teams(),s.seeding(),fx,prefix));rows.sort(Swiss.STANDING);
                tops.put(g.letter(),rows.subList(0,3).stream().map(Swiss.Row::club).toList());
            }
        }
        if(!allDone||tops.size()!=groups.size())return changed;
        if(s.kind()==Kind.STANDARD) {
            var a=tops.get("A");var b=tops.get("B");
            changed|=setSlot(fx,"qf",1,Optional.of(a.get(1)),Optional.of(b.get(2)));changed|=setSlot(fx,"qf",2,Optional.of(b.get(1)),Optional.of(a.get(2)));
            changed|=setSlot(fx,"sf",1,Optional.of(b.get(0)),Optional.empty());changed|=setSlot(fx,"sf",2,Optional.of(a.get(0)),Optional.empty());
        } else {
            var a=tops.get("A");var b=tops.get("B");var c=tops.get("C");var d=tops.get("D");
            changed|=setSlot(fx,"po",1,Optional.of(a.get(1)),Optional.of(c.get(2)));changed|=setSlot(fx,"po",2,Optional.of(b.get(1)),Optional.of(d.get(2)));
            changed|=setSlot(fx,"po",3,Optional.of(c.get(1)),Optional.of(a.get(2)));changed|=setSlot(fx,"po",4,Optional.of(d.get(1)),Optional.of(b.get(2)));
            changed|=setSlot(fx,"qf",1,Optional.of(a.get(0)),winner(fx,"po",4));changed|=setSlot(fx,"qf",2,Optional.of(b.get(0)),winner(fx,"po",3));
            changed|=setSlot(fx,"qf",3,Optional.of(c.get(0)),winner(fx,"po",2));changed|=setSlot(fx,"qf",4,Optional.of(d.get(0)),winner(fx,"po",1));
        }
        return changed;
    }
    /** Fixtures of one exact stage in creation order. */
    private static List<Fixture> stageFixtures(List<Fixture> fx,String stage) { return fx.stream().filter(f->f.stage().equals(stage)).toList(); }
    /** Teams of a Major phase, best seed first: the winners of the previous phase plus the directly entering ranks. */
    private static List<ClubId> phaseTeams(TournamentState s,List<Fixture> fx,int phase) {
        var field=s.seeding();
        if(phase==1)return field.subList(16,32);
        var previous=phaseTeams(s,fx,phase-1);var advancers=Swiss.table(previous,field,fx,"p"+(phase-1)+":").stream().filter(r->r.wins()>=3).map(Swiss.Row::club).toList();
        var all=new ArrayList<>(advancers);all.addAll(phase==2?field.subList(8,16):field.subList(0,8));
        all.sort(Comparator.comparingInt(field::indexOf));return all;
    }
    /** Progress of the Major: Swiss rounds of each phase until every team has three wins or three losses, then the playoff seeding. */
    private static boolean majorStep(TournamentState s,List<Fixture> fx) {
        boolean changed=false;
        for(int p=1;p<=3;p++) {
            String prefix="p"+p+":";boolean started=fx.stream().anyMatch(f->f.stage().startsWith(prefix));
            if(!started) {
                if(p==1)throw new IllegalStateException("The Major opens with its first phase");
                var before=Swiss.table(phaseTeams(s,fx,p-1),s.seeding(),fx,"p"+(p-1)+":");
                final String previousPrefix="p"+(p-1)+":";
                boolean previousDone=fx.stream().anyMatch(f->f.stage().startsWith(previousPrefix))&&before.stream().noneMatch(r->r.wins()<3&&r.losses()<3);
                if(!previousDone)return changed;
                round(fx,s.id(),s.planningSeed(),prefix+"r1",Swiss.firstRound(phaseTeams(s,fx,p)),r->1);changed=true;
            }
            var teams=phaseTeams(s,fx,p);var rows=Swiss.table(teams,s.seeding(),fx,prefix);
            int rounds=0;for(int r=1;r<=5;r++)if(!stageFixtures(fx,prefix+"r"+r).isEmpty())rounds=r;
            var alive=rows.stream().filter(r->r.wins()<3&&r.losses()<3).toList();
            boolean decided=stageFixtures(fx,prefix+"r"+rounds).stream().allMatch(f->f.winner().isPresent());
            if(!decided)return changed;
            if(!alive.isEmpty()) {
                if(rounds>=5)throw new IllegalStateException("A Swiss phase cannot exceed five rounds");
                var pairs=Swiss.next(alive,fx,prefix,true);var byClub=new LinkedHashMap<ClubId,Swiss.Row>();for(var r:alive)byClub.put(r.club(),r);
                final int number=rounds+1;
                for(int i=0;i<pairs.size();i++) {
                    var ra=byClub.get(pairs.get(i).get(0));var rb=byClub.get(pairs.get(i).get(1));
                    int bo=ra.wins()==2||ra.losses()==2||rb.wins()==2||rb.losses()==2?3:1;
                    fx.add(make(s.id(),s.planningSeed(),prefix+"r"+number,i+1,Optional.of(ra.club()),Optional.of(rb.club()),bo));
                }
                return true;
            }
            if(p==3) {
                var q=new ArrayList<>(rows.stream().filter(r->r.wins()>=3).toList());
                q.sort(Comparator.comparingInt(Swiss.Row::losses).thenComparingInt((Swiss.Row r)->-r.buchholz()).thenComparingInt(Swiss.Row::seed));
                if(q.size()!=8)throw new IllegalStateException("Phase three must qualify eight teams, not "+q.size());
                int[][] pairs={{0,7},{3,4},{1,6},{2,5}};
                for(int k=0;k<4;k++)changed|=setSlot(fx,"qf",k+1,Optional.of(q.get(pairs[k][0]).club()),Optional.of(q.get(pairs[k][1]).club()));
            }
        }
        return changed;
    }
    /** Derives every participant's placement of a finished large-world tournament.
     * @param s finished tournament
     * @return placements in seeding order
     */
    static Map<ClubId,Placement> placements(TournamentState s) {
        var by=new LinkedHashMap<ClubId,Placement>();
        for(var f:s.fixtures()) {
            if(f.winner().isEmpty())continue;
            Placement lost=switch(f.stage().split("[:]")[0]) { case "sf" -> Placement.SEMIFINALIST;case "qf" -> Placement.QUARTERFINALIST;case "r16" -> Placement.ROUND_OF_16;case "po" -> Placement.PLAYOFF_ROUND;case "final" -> Placement.FINALIST;default -> null; };
            if(lost!=null)by.put(f.loser().get(),lost);
            if(f.stage().equals("final"))by.put(f.winner().get(),Placement.WINNER);
        }
        var out=new LinkedHashMap<ClubId,Placement>();
        for(var club:s.seeding()) {
            var p=by.get(club);
            if(p==null)p=s.kind()==Kind.MAJOR?majorExit(s,club):Placement.GROUP_EXIT;
            out.put(club,p);
        }
        return out;
    }
    /** Phase in which a Major team was eliminated: the last phase in which it played. */
    private static Placement majorExit(TournamentState s,ClubId club) {
        int last=1;for(var f:s.fixtures()) {
            if(!f.stage().startsWith("p")||f.stage().startsWith("playoff"))continue;
            if(f.clubA().equals(Optional.of(club))||f.clubB().equals(Optional.of(club)))last=Math.max(last,f.stage().charAt(1)-'0');
        }
        return last==3?Placement.PHASE3_EXIT:last==2?Placement.PHASE2_EXIT:Placement.PHASE1_EXIT;
    }
}
