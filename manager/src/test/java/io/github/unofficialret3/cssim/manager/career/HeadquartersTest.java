package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.management.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.persistence.ManagementCodec;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.view.HqView;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
public class HeadquartersTest {
    static final ClubId ME=new ClubId("club-25");
    @Test void upgradingCostsMoneyStopsAtTheTopAndTheViewShowsIt() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));var rules=ManagementService.rules(c);
        assertEquals(0,HqView.of(c).level());assertEquals(rules.hqMaxLevel(),HqView.of(c).levels().size());
        long cash=c.season().finance().ledger(ME).cash();
        var up=CareerCoordinator.apply(c,new CareerCommand.UpgradeHq("h1",c.revision()));
        assertEquals(1,up.management().hqLevel());assertEquals(cash-rules.hqCostCents().get(0),up.season().finance().ledger(ME).cash());
        assertSame(up,CareerCoordinator.apply(up,new CareerCommand.UpgradeHq("h1",c.revision())),"a repeated id changes nothing");
        assertEquals(rules.hqQualityPerLevel(),HqView.of(up).qualityBonus());assertTrue(HqView.of(up).levels().getFirst().built());
        assertTrue(HqView.of(up).xpBonusPercent()>0);
        var noClub=LargeWorldCareerTest.start(Optional.empty());assertFalse(HqView.of(noClub).available());
        assertThrows(IllegalArgumentException.class,()->ManagementService.upgradeHq(noClub));
    }
    @Test void theStateRoundTripsAndEarlierDocumentsStillDecode() {
        var s=new ManagementState(1,List.of(),List.of(),3);
        var wire=JsonParser.parse(JsonWriter.write(ManagementCodec.encode(s)));assertEquals(s,ManagementCodec.decode(wire));
        assertFalse(ManagementCodec.encode(new ManagementState(1,List.of(),List.of())).containsKey("hqLevel"),"without headquarters the document is unchanged");
        assertEquals(0,ManagementCodec.decode(JsonParser.parse(JsonWriter.write(ManagementCodec.encode(new ManagementState(2,List.of(),List.of()))))).hqLevel());
    }
    @Test void theFrozenTrainingWeekCarriesTheHeadquartersBonusForTheHumanClubOnly() throws Exception {
        var content=ScriptedMarket.shortInputs();
        var plain=ParallelSeriesTest.toWeekFour(ParallelSeriesTest.start(3,Optional.of(ME),content));
        var upgraded=CareerCoordinator.apply(plain,new CareerCommand.UpgradeHq("h",plain.revision()));
        var a=ParallelSeriesTest.play(plain,content,new FastSeries(),1);var b=ParallelSeriesTest.play(upgraded,content,new FastSeries(),1);
        assertTrue(b.season().trainingFrozen());
        assertTrue(a.season().trainingCoaches().stream().noneMatch(x->x.club().equals(ME)),"no coach and no headquarters: no assignment");
        var mine=b.season().trainingCoaches().stream().filter(x->x.club().equals(ME)).toList();
        assertEquals(1,mine.size());assertEquals(ManagementService.rules(b).hqQualityPerLevel(),mine.getFirst().quality());
        assertEquals(a.season().trainingCoaches().size()+1,b.season().trainingCoaches().size(),"only the human club is affected");
    }
}
