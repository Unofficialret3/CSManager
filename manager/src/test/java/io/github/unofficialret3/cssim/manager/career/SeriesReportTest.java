package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.view.SeriesReportView;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class SeriesReportTest {
    @Test void everyFinishedSeriesHasAScoreboardForBothTeamsAndAResultThatMatchesTheOfficialOne() throws Exception {
        var r=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),ScriptedMarket.shortInputs(),1,x->{},c->c,new FastSeries());var c=r.career();
        for(var res:c.season().results().subList(0,Math.min(20,c.season().results().size()))) {
            var rep=SeriesReportView.of(c,res.fixtureId());
            assertEquals(res.scoreA(),rep.mapsA());assertEquals(res.scoreB(),rep.mapsB());assertEquals(res.winner(),rep.winner());
            assertEquals(5,rep.teamA().size());assertEquals(5,rep.teamB().size());
            assertEquals(res.isCompact(),!rep.vetoNote().isEmpty()||rep.veto().isEmpty()&&res.isCompact());
        }
        assertThrows(IllegalArgumentException.class,()->SeriesReportView.of(c,new io.github.unofficialret3.cssim.manager.tournament.FixtureId("nope")));
    }
}
