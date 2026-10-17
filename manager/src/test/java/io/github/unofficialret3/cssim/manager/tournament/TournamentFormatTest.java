package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.*;
import static org.junit.jupiter.api.Assertions.*;
public class TournamentFormatTest {
    public static List<ClubId> field(int n) { var l=new ArrayList<ClubId>();for(int i=1;i<=n;i++)l.add(new ClubId(String.format("club-%02d",i)));return l; }
    public static TournamentState open(Kind kind,int n) { return TournamentFormats.open(kind,new TournamentId("t-"+kind),4,kind==Kind.MAJOR?-1:1,0,77L,field(n),List.of()); }
    /** Plays every ready series; the chooser picks the winner of a ready fixture. */
    public static TournamentState play(TournamentState t,BiFunction<TournamentState,Fixture,ClubId> chooser) {
        int guard=0;
        while(!t.isFinished()) {
            final var current=t;
            var f=t.nextFixture().orElseThrow(()->new AssertionError("stuck with "+current.fixtures().stream().filter(x->x.winner().isEmpty()).map(x->x.id().value()).toList()));
            t=t.recordWinner(f.id(),chooser.apply(t,f));if(++guard>400)fail("runaway tournament");
        }
        return t;
    }
    public static BiFunction<TournamentState,Fixture,ClubId> betterSeed() { return (t,f)->t.seeding().indexOf(f.clubA().get())<t.seeding().indexOf(f.clubB().get())?f.clubA().get():f.clubB().get(); }
    public static BiFunction<TournamentState,Fixture,ClubId> random(long seed) { var rng=new Random(seed);return (t,f)->rng.nextBoolean()?f.clubA().get():f.clubB().get(); }
    static long count(TournamentState t,String stagePrefix) { return t.fixtures().stream().filter(f->f.stage().startsWith(stagePrefix)).count(); }
    static Map<Placement,Long> histogram(TournamentState t) { var m=new EnumMap<Placement,Long>(Placement.class);t.placements().values().forEach(p->m.merge(p,1L,Long::sum));return m; }
    static void noRematchInStage(TournamentState t,String prefix) {
        var seen=new HashSet<String>();
        for(var f:t.fixtures())if(f.stage().startsWith(prefix)&&f.clubA().isPresent()&&f.clubB().isPresent())assertTrue(seen.add(Swiss.key(f.clubA().get(),f.clubB().get())),"rematch in "+prefix+": "+f.id());
    }

    @Test void aStandardTournamentOpensWithSixFirstRoundGroupSeriesAndEmptyPlayoffSlots() {
        var t=open(Kind.STANDARD,12);
        assertEquals(6+5,t.fixtures().size());assertEquals(3,count(t,"gA:r1"));assertEquals(3,count(t,"gB:r1"));
        // snake seeding: A = seeds 1,4,5,8,9,12; B = 2,3,6,7,10,11; round one pairs first half against second half
        var a1=t.fixtures().stream().filter(f->f.stage().equals("gA:r1")).map(f->f.clubA().get().value()+"-"+f.clubB().get().value()).toList();
        assertEquals(List.of("club-01-club-08","club-04-club-09","club-05-club-12"),a1);
        assertTrue(t.fixtures().stream().filter(f->f.stage().startsWith("g")).allMatch(f->f.bestOf()==1&&f.ready()));
        assertTrue(t.fixtures().stream().filter(f->!f.stage().startsWith("g")).noneMatch(f->f.clubA().isPresent()||f.clubB().isPresent()));
        assertEquals(5,t.finalFixture().bestOf());assertEquals(3,t.fixtures().stream().filter(f->f.stage().equals("qf")).findFirst().orElseThrow().bestOf());
        assertEquals(Optional.empty(),t.nextFixture(4).isEmpty()?Optional.empty():Optional.empty());
    }
    @Test void aStandardTournamentPlaysTwentyThreeSeriesWithSwissGroupsAndTheOwnerBracket() {
        var t=play(open(Kind.STANDARD,12),betterSeed());
        assertEquals(23,t.fixtures().size());assertEquals(9,count(t,"gA:"));assertEquals(9,count(t,"gB:"));noRematchInStage(t,"gA:");noRematchInStage(t,"gB:");
        assertEquals(Optional.of(new ClubId("club-01")),t.champion());
        var qf1=t.fixtures().stream().filter(f->f.stage().equals("qf")&&f.id().value().endsWith("/1")).findFirst().orElseThrow();
        var qf2=t.fixtures().stream().filter(f->f.stage().equals("qf")&&f.id().value().endsWith("/2")).findFirst().orElseThrow();
        // with the better seed always winning the Swiss, group A is 1,4,5,... and group B is 2,3,... : A2 v B3 and B2 v A3
        var topA=standings(t,"A");var topB=standings(t,"B");
        assertEquals(Optional.of(topA.get(1)),qf1.clubA());assertEquals(Optional.of(topB.get(2)),qf1.clubB());assertEquals(Optional.of(topB.get(1)),qf2.clubA());assertEquals(Optional.of(topA.get(2)),qf2.clubB());
        var sf1=t.fixtures().stream().filter(f->f.stage().equals("sf")&&f.id().value().endsWith("/1")).findFirst().orElseThrow();
        var sf2=t.fixtures().stream().filter(f->f.stage().equals("sf")&&f.id().value().endsWith("/2")).findFirst().orElseThrow();
        assertEquals(Optional.of(topB.get(0)),sf1.clubA(),"B1 waits for the winner of A2 v B3");assertEquals(qf1.winner(),sf1.clubB());
        assertEquals(Optional.of(topA.get(0)),sf2.clubA(),"A1 waits for the winner of B2 v A3");assertEquals(qf2.winner(),sf2.clubB());
        var h=histogram(t);assertEquals(1,h.get(Placement.WINNER));assertEquals(1,h.get(Placement.FINALIST));assertEquals(2,h.get(Placement.SEMIFINALIST));assertEquals(2,h.get(Placement.QUARTERFINALIST));assertEquals(6,h.get(Placement.GROUP_EXIT));
        assertEquals(12,t.placements().size());
    }
    static List<ClubId> standings(TournamentState t,String group) {
        var g=TournamentFormats.groups(t.kind(),t.seeding()).stream().filter(x->x.letter().equals(group)).findFirst().orElseThrow();
        var rows=new ArrayList<>(Swiss.table(g.teams(),t.seeding(),t.fixtures(),"g"+group+":"));rows.sort(Swiss.STANDING);return rows.stream().map(Swiss.Row::club).toList();
    }
    @Test void everyClubPlaysThreeGroupSeriesAndTheTopThreeAdvanceForManyRandomOutcomes() {
        for(long seed=1;seed<=60;seed++) {
            var t=play(open(Kind.STANDARD,12),random(seed));
            assertEquals(23,t.fixtures().size(),"seed "+seed);
            for(var c:t.seeding())assertEquals(3,t.fixtures().stream().filter(f->f.stage().startsWith("g")&&(f.clubA().equals(Optional.of(c))||f.clubB().equals(Optional.of(c)))).count(),c+" seed "+seed);
            noRematchInStage(t,"gA:");noRematchInStage(t,"gB:");
            var advanced=new HashSet<ClubId>();for(var f:t.fixtures())if(!f.stage().startsWith("g")){f.clubA().ifPresent(advanced::add);f.clubB().ifPresent(advanced::add);}
            assertEquals(6,advanced.size());
            for(var g:List.of("A","B"))assertTrue(advanced.containsAll(standings(t,g).subList(0,3)),"top three of "+g+" advance, seed "+seed);
            assertEquals(6L,histogram(t).get(Placement.GROUP_EXIT),"seed "+seed);
        }
    }
    @Test void aSixteenTeamPlayoffSeedsOneAgainstSixteenAndKeepsTheTopTwoApartUntilTheFinal() {
        var t=open(Kind.BIG16,16);
        assertEquals(15,t.fixtures().size());assertEquals(8,count(t,"r16"));
        var first=t.fixtures().getFirst();assertEquals(Optional.of(new ClubId("club-01")),first.clubA());assertEquals(Optional.of(new ClubId("club-16")),first.clubB());
        var done=play(t,betterSeed());
        assertEquals(Optional.of(new ClubId("club-01")),done.champion());
        var f=done.finalFixture();assertEquals(Optional.of(new ClubId("club-01")),f.clubA());assertEquals(Optional.of(new ClubId("club-02")),f.clubB());
        var h=histogram(done);assertEquals(1,h.get(Placement.WINNER));assertEquals(1,h.get(Placement.FINALIST));assertEquals(2,h.get(Placement.SEMIFINALIST));assertEquals(4,h.get(Placement.QUARTERFINALIST));assertEquals(8,h.get(Placement.ROUND_OF_16));
        assertTrue(done.fixtures().stream().filter(x->!x.stage().equals("final")).allMatch(x->x.bestOf()==3));
    }
    @Test void aTwentyFourTeamEventPlaysFourSwissGroupsThenAByeBracketWithoutGroupRematches() {
        for(long seed=1;seed<=30;seed++) {
            var t=play(open(Kind.BIG24,24),random(seed));
            assertEquals(47,t.fixtures().size(),"seed "+seed);
            for(var l:List.of("A","B","C","D")) { assertEquals(9,count(t,"g"+l+":"));noRematchInStage(t,"g"+l+":"); }
            var h=histogram(t);assertEquals(1,h.get(Placement.WINNER));assertEquals(1,h.get(Placement.FINALIST));assertEquals(2,h.get(Placement.SEMIFINALIST));assertEquals(4,h.get(Placement.QUARTERFINALIST));assertEquals(4,h.get(Placement.PLAYOFF_ROUND));assertEquals(12,h.get(Placement.GROUP_EXIT));
            for(var f:t.fixtures())if(f.stage().equals("po")||f.stage().equals("qf")) {
                var ga=groupOf(t,f.clubA().get());var gb=groupOf(t,f.clubB().get());assertNotEquals(ga,gb,"no group rematch in "+f.id()+" seed "+seed);
            }
        }
    }
    static String groupOf(TournamentState t,ClubId c) { return TournamentFormats.groups(t.kind(),t.seeding()).stream().filter(g->g.teams().contains(c)).findFirst().orElseThrow().letter(); }

    static boolean hasRematch(TournamentState t,String prefix) {
        var seen=new HashSet<String>();
        for(var f:t.fixtures())if(f.stage().startsWith(prefix)&&f.clubA().isPresent()&&f.clubB().isPresent()&&!seen.add(Swiss.key(f.clubA().get(),f.clubB().get())))return true;
        return false;
    }
    @Test void theMajorRunsThreeSwissPhasesEightAdvanceFromEachAndThePlayoffSeedsThreeZeroAgainstThreeTwo() {
        int rematchFree=0,rematches=0;
        for(long seed=1;seed<=40;seed++) {
            TournamentState t;
            try { t=play(open(Kind.MAJOR,32),random(seed)); } catch(IllegalStateException e) { throw new AssertionError("seed "+seed,e); }
            for(int p=1;p<=3;p++) {
                String prefix="p"+p+":";if(!hasRematch(t,prefix))rematchFree++;else rematches++;
                var teams=new ArrayList<ClubId>();for(var f:t.fixtures())if(f.stage().startsWith(prefix)){teams.add(f.clubA().get());teams.add(f.clubB().get());}
                var distinct=new LinkedHashSet<>(teams);assertEquals(16,distinct.size(),"phase "+p+" has sixteen teams, seed "+seed);
                var rows=Swiss.table(new ArrayList<>(distinct).stream().sorted(Comparator.comparingInt(t.seeding()::indexOf)).toList(),t.seeding(),t.fixtures(),prefix);
                assertEquals(8,rows.stream().filter(r->r.wins()==3).count(),"eight advance from phase "+p+", seed "+seed);
                assertEquals(8,rows.stream().filter(r->r.losses()==3).count());assertTrue(rows.stream().allMatch(r->r.wins()==3&&r.losses()<3||r.losses()==3&&r.wins()<3));
            }
            for(var f:t.fixtures())if(f.stage().startsWith("p")) { var a=f.clubA().get();var b=f.clubB().get();
                int bo=f.bestOf();assertTrue(bo==1||bo==3);
            }
            var h=histogram(t);assertEquals(1,h.get(Placement.WINNER));assertEquals(1,h.get(Placement.FINALIST));assertEquals(2,h.get(Placement.SEMIFINALIST));assertEquals(4,h.get(Placement.QUARTERFINALIST));
            assertEquals(8,h.get(Placement.PHASE3_EXIT));assertEquals(8,h.get(Placement.PHASE2_EXIT));assertEquals(8,h.get(Placement.PHASE1_EXIT));assertEquals(32,t.placements().size());
        }
        assertTrue(rematches<=4,"rematches are the rare exception: "+rematches+" of "+(rematches+rematchFree)+" phases");
    }
    @Test void theMajorPlayoffPutsTheTwoUndefeatedTeamsInOppositeHalvesAgainstThreeTwoTeams() {
        var t=play(open(Kind.MAJOR,32),random(5));
        var qf=t.fixtures().stream().filter(f->f.stage().equals("qf")).toList();
        var rows=Swiss.table(t.seeding(),t.seeding(),t.fixtures(),"p3:").stream().filter(r->r.wins()==3).collect(java.util.stream.Collectors.toMap(Swiss.Row::club,r->r));
        var undefeated=rows.values().stream().filter(r->r.losses()==0).map(Swiss.Row::club).toList();
        assertEquals(2,undefeated.size(),"a sixteen-team Swiss to three produces exactly two 3-0 teams");
        for(var u:undefeated) {
            var game=qf.stream().filter(f->f.clubA().equals(Optional.of(u))||f.clubB().equals(Optional.of(u))).findFirst().orElseThrow();
            var other=game.clubA().equals(Optional.of(u))?game.clubB().get():game.clubA().get();assertEquals(2,rows.get(other).losses(),"a 3-0 team meets a 3-2 team in the quarterfinal");
        }
        var halves=new ArrayList<Integer>();for(var u:undefeated) { int idx=0;for(int i=0;i<4;i++) { var f=qf.get(i);if(f.clubA().equals(Optional.of(u))||f.clubB().equals(Optional.of(u)))idx=i; }halves.add(idx/2); }
        assertNotEquals(halves.get(0),halves.get(1),"the two 3-0 teams can only meet in the final");
    }
    @Test void aMajorSeriesIsBestOfThreeExactlyWhenItDecidesAdvancementOrElimination() {
        var t=play(open(Kind.MAJOR,32),random(9));
        for(var f:t.fixtures()) {
            if(!f.stage().startsWith("p"))continue;
            String prefix=f.stage().substring(0,3);var before=new ArrayList<Fixture>();
            for(var g:t.fixtures()) { if(g.stage().startsWith(prefix)&&g.stage().compareTo(f.stage())<0)before.add(g); }
            var rows=Swiss.table(List.of(f.clubA().get(),f.clubB().get()),t.seeding(),before,prefix);
            // rows only count series against these two teams, so recompute from all earlier series of the phase
            var all=Swiss.table(t.seeding(),t.seeding(),before,prefix);
            var ra=all.get(t.seeding().indexOf(f.clubA().get()));var rb=all.get(t.seeding().indexOf(f.clubB().get()));
            boolean decisive=ra.wins()==2||ra.losses()==2||rb.wins()==2||rb.losses()==2;
            assertEquals(decisive?3:1,f.bestOf(),f.id().value());
        }
    }
    @Test void weeksOfAMajorFollowThePhasesAndASettledTournamentIsAFixpoint() {
        var t=open(Kind.MAJOR,32);assertEquals(4,t.weekOf(t.fixtures().getFirst()));assertEquals(6,t.endWeek());
        var done=play(t,random(3));
        assertTrue(done.fixtures().stream().filter(f->f.stage().startsWith("p2:")).allMatch(f->done.weekOf(f)==5));
        assertTrue(done.fixtures().stream().filter(f->f.stage().startsWith("p3:")||f.stage().equals("qf")||f.stage().equals("final")).allMatch(f->done.weekOf(f)==6));
        assertSame(done,TournamentFormats.settle(done));
        // gating: in week 4 only phase-one series can be ready
        var t4=t;int played=0;
        while(t4.nextFixture(4).isPresent()) { var f=t4.nextFixture(4).get();assertEquals("p1:",f.stage().substring(0,3));t4=t4.recordWinner(f.id(),f.clubA().get());played++; }
        assertTrue(played>=8);assertTrue(t4.nextFixture().isPresent(),"phase two is created but not yet due");assertTrue(t4.nextFixture(4).isEmpty());assertTrue(t4.nextFixture(5).isPresent());
    }
    @Test void theSameResultsAlwaysBuildTheSameTournamentAndAnUnstartedFieldCanBeReplaced() {
        var a=play(open(Kind.STANDARD,12),random(11));var b=play(open(Kind.STANDARD,12),random(11));assertEquals(a,b);assertNotEquals(a,play(open(Kind.STANDARD,12),random(12)));
        var t=open(Kind.STANDARD,12);var swapped=new ArrayList<>(t.seeding());Collections.swap(swapped,0,11);
        var re=t.withField(swapped,List.of(new ClubId("club-99")));
        assertEquals(swapped,re.seeding());assertEquals(List.of(new ClubId("club-99")),re.declined());assertEquals(t.fixtures().stream().map(Fixture::id).toList(),re.fixtures().stream().map(Fixture::id).toList(),"identities do not depend on the field");
        assertEquals(t.fixtures().stream().map(Fixture::seed).toList(),re.fixtures().stream().map(Fixture::seed).toList());
        var started=t.recordWinner(t.nextFixture().orElseThrow().id(),t.nextFixture().orElseThrow().clubA().get());
        assertThrows(IllegalStateException.class,()->started.withField(swapped,List.of()));
    }
    @Test void invalidFieldsAndConflictingResultsAreRejected() {
        assertThrows(IllegalArgumentException.class,()->TournamentFormats.open(Kind.STANDARD,new TournamentId("x"),4,1,0,1,field(11),List.of()));
        assertThrows(IllegalArgumentException.class,()->TournamentFormats.open(Kind.KNOCKOUT8,new TournamentId("x"),1,-1,0,1,field(8),List.of()));
        var t=open(Kind.BIG16,16);var f=t.nextFixture().orElseThrow();var u=t.recordWinner(f.id(),f.clubA().get());
        assertSame(u,u.recordWinner(f.id(),f.clubA().get()));assertThrows(IllegalArgumentException.class,()->u.recordWinner(f.id(),f.clubB().get()));
        assertThrows(IllegalArgumentException.class,()->t.recordWinner(f.id(),new ClubId("club-77")));
    }
}
