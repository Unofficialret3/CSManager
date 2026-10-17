package io.github.unofficialret3.cssim.manager.data;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WorldRulesTest {
    @Test void theBundledWorldCardHasFiftyTeamsInFiveTiersOfTenAndTheOwnerPools() throws Exception {
        var r=PrototypeRulesJson.bundledWorld();var w=r.world().orElseThrow();
        assertEquals(50,r.teams());assertEquals(26,r.weeks());assertEquals(26,w.seasonWeeks());assertEquals(4,w.firstTournamentWeek());assertTrue(r.largeWorld());
        assertEquals(5,w.tiers());assertEquals(10,w.tierSize());assertEquals(4,w.maxTournamentsPerWeek());assertEquals(java.util.List.of(0,1,0,1,0),w.tierBlocks());
        assertEquals(1000,w.rankingCap());assertEquals(100,w.rankingBottomStart());assertEquals(20,w.freeAgentExtras());assertEquals(16,w.freeAgentMinAge());assertEquals(34,w.freeAgentMaxAge());
        assertEquals(200_000_000L,w.majorPoolCents());assertEquals(100_000_000L,w.standardPoolCents().getFirst());assertEquals(150_000_000L,w.bigPoolCents().getFirst());
        assertEquals(java.util.List.of(100_000_000L,50_000_000L,25_000_000L,12_000_000L,6_000_000L),w.standardPoolCents());
    }
    @Test void theCardRoundTripsStrictlyAndTheLegacyCardHasNoWorld() throws Exception {
        var r=PrototypeRulesJson.bundledWorld();assertEquals(r,PrototypeRulesJson.read(PrototypeRulesJson.write(r)));assertEquals(PrototypeRulesJson.write(r),PrototypeRulesJson.write(PrototypeRulesJson.read(PrototypeRulesJson.write(r))));
        var legacy=PrototypeRulesJson.bundled();assertTrue(legacy.world().isEmpty());assertFalse(legacy.largeWorld());assertEquals(8,legacy.teams());assertEquals(4,legacy.weeks());
        assertFalse(PrototypeRulesJson.write(legacy).contains("\"world\""));
    }
    @Test void unknownMissingOrInconsistentWorldFieldsAreRejected() throws Exception {
        String json=PrototypeRulesJson.write(PrototypeRulesJson.bundledWorld());
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"tierSize\":10,","")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"tierSize\":10,","\"tierSize\":10,\"extra\":1,")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"teams\":50","\"teams\":48")),"teams must equal tiers times tier size");
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"tournamentWeeks\":20","\"tournamentWeeks\":19")),"weeks must equal the calendar");
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"tierBlocks\":[0,1,0,1,0]","\"tierBlocks\":[0,1,0]")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"cap\":1000","\"cap\":\"1000\"")));
    }
}
