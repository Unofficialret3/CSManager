import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import java.nio.file.*;
import java.util.*;
/** Standalone acceptance helper for a recorded active-pool seed-42 series. */
class ReplayCheck {
    /** Rebuilds the original input and checks replay pacing parity.
     * @param args one path to the recorded first-series replay JSON
     * @throws Exception if input cannot be loaded or replay validation fails
     */
    public static void main(String[] args) throws Exception {
        var state=SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty());var fixture=state.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(state.world(),fixture,Optional.empty(),MatchInputs.load("",3),0);
        String recorded=Files.readString(Path.of(args[0]));var replay=MatchSession.replay(prepared.inputs(),recorded);
        while(!replay.engine().isFinished())replay.advance(17,true);
        var loaded=io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.read(recorded,prepared.inputs().availableContent(),prepared.inputs().economy(),prepared.inputs().veto(),prepared.inputs().weapons(),prepared.inputs().roles(),prepared.inputs().weights());
        if(!loaded.finalEventHash().equals(replay.engine().state().eventStream().contentHash()))throw new AssertionError("Replay mismatch");
        var original=MatchSession.replay(prepared.inputs(),recorded);while(!original.engine().isFinished())original.advance(1000,true);
        var teams=new LinkedHashMap<PlayerId,TeamId>();prepared.inputs().setup().teamA().players().forEach(p->teams.put(p,prepared.inputs().setup().teamA().id()));prepared.inputs().setup().teamB().players().forEach(p->teams.put(p,prepared.inputs().setup().teamB().id()));
        var stats=MatchStatistics.aggregate(MatchStatistics.reduceRounds(replay.engine().state().eventStream().events(),teams),Optional.of(prepared.inputs().rating()));
        var otherStats=MatchStatistics.aggregate(MatchStatistics.reduceRounds(original.engine().state().eventStream().events(),teams),Optional.of(prepared.inputs().rating()));
        if(!replay.engine().seriesWinner().equals(original.engine().seriesWinner())
            || !replay.engine().seriesScore().equals(original.engine().seriesScore()))throw new AssertionError("Score/winner mismatch");
        if(!stats.equals(otherStats)||stats.size()!=10)throw new AssertionError("Stats mismatch");
        System.out.println("PASS active recorded BO3: replay budgets 17/1000, full event hash, winner/score and ten statlines; eventHash="+loaded.finalEventHash());
    }
}
