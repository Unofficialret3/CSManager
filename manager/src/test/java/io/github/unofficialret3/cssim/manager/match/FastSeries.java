package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.batch.MatchStatistics;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.career.CareerRunner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
/** Test stand-in for the engine in large-world lifecycle tests: it decides a series from the strength of the two ten-player snapshots and the fixture seed, without simulating rounds.
 * The product always uses the real engine; this exists only so that thousands of series can run in a unit test. Results are valid terminal results of the frozen snapshot. */
public final class FastSeries implements CareerRunner.SeriesPlayer {
    /** Plays one series quickly and deterministically.
     * @param prepared frozen snapshot
     * @return terminal result built through the package-private constructor
     */
    @Override public CompletedSeries play(PreparedMatch prepared) {
        var setup=prepared.inputs().setup();var teamA=setup.teamA();var teamB=setup.teamB();var rng=new Random(prepared.seed());
        double a=0,b=0;var first=setup.mapPool().getFirst();
        for(int i=0;i<10;i++) { var x=first.players().get(i).attributes();double m=(x.aim()+x.rifling()+x.awping()+x.reaction()+x.gameSense()+x.consistency()+x.communication()+x.discipline()+x.leadership()+x.composure())/10.0;if(i<5)a+=m;else b+=m; }
        double pA=1.0/(1.0+Math.pow(10.0,(b-a)/40.0));boolean aWins=rng.nextDouble()<pA;
        int need=setup.format().mapsToWin();int loserMaps=rng.nextInt(need);int scoreA=aWins?need:loserMaps,scoreB=aWins?loserMaps:need;
        var players=new ArrayList<CompletedSeries.PlayerResult>();var order=new ArrayList<>(prepared.playerIds().entrySet());
        for(int i=0;i<10;i++) {
            var e=order.get(i);var team=i<5?teamA.id():teamB.id();boolean winnerSide=(i<5)==aWins;
            int kills=winnerSide?18+rng.nextInt(10):10+rng.nextInt(10);int deaths=winnerSide?12+rng.nextInt(8):16+rng.nextInt(8);
            players.add(new CompletedSeries.PlayerResult(e.getValue(),new MatchStatistics.PlayerMatchStats(e.getKey(),team,24,kills,0,deaths,rng.nextInt(6),kills*80.0,24-deaths,rng.nextInt(4),Map.of(2,rng.nextInt(3)),rng.nextInt(3),rng.nextInt(2),Optional.of(0.8+rng.nextDouble()*0.6))));
        }
        String event=sha(prepared.snapshotHash()+"|"+scoreA+":"+scoreB);
        return new CompletedSeries(prepared.fixtureId(),prepared.snapshotHash(),aWins?prepared.clubA():prepared.clubB(),scoreA,scoreB,players,event,CompletedSeries.COMPACT_REPLAY);
    }
    private static String sha(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); } catch(Exception e) { throw new AssertionError(e); }
    }
}
