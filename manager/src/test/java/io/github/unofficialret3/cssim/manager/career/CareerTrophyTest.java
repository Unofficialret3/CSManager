package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.season.Trophy;
import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CareerTrophyTest {
    static CareerState career() throws Exception { return CareerState.initial(1,PrototypeRulesJson.bundled(),Optional.empty(),DevelopmentRulesJson.bundled(),List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7")); }
    @Test void aFreshCareerHasNoTitlesAndTrophyPointsSumPerPlayerWithMajorsCountingThree() throws Exception {
        var c=career();var p=new CareerPlayerId("player-001");var q=new CareerPlayerId("player-002");
        assertEquals(0,c.trophyPoints(p));assertTrue(c.season().earnedTrophies().isEmpty());assertTrue(c.trophies().isEmpty());
        var d=c.withTrophies(List.of(new Trophy(p,new TournamentId("s1-t1"),1,1),new Trophy(p,new TournamentId("s1-major"),1,3),new Trophy(q,new TournamentId("s1-t1"),1,1)));
        assertEquals(4,d.trophyPoints(p));assertEquals(1,d.trophyPoints(q));assertEquals(0,d.trophyPoints(new CareerPlayerId("player-003")));
        assertEquals(d.trophies(),d.withSeasonInPlace(d.season()).trophies(),"replacing the season keeps the titles");
        assertEquals(d.trophies(),d.withTransfers(d.transfers()).trophies(),"replacing the market keeps the titles");
    }
    @Test void aTrophyNeedsAPositiveSeasonAndPoints() {
        assertThrows(IllegalArgumentException.class,()->new Trophy(new CareerPlayerId("p"),new TournamentId("t"),0,1));
        assertThrows(IllegalArgumentException.class,()->new Trophy(new CareerPlayerId("p"),new TournamentId("t"),1,0));
    }
}
