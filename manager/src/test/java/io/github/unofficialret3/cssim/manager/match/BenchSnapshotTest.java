package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class BenchSnapshotTest {
    static WorldState withBench(WorldState base,ClubId club) {
        var extra=new ArrayList<>(base.players());var src=base.players().getFirst();
        extra.add(new CareerPlayer(new CareerPlayerId("bench-1"),"Bench",src.age(),src.attributes(),src.disposition(),src.personality(),src.iglProfile()));
        var world=new WorldState(base.clubs(),extra);return RosterService.register(world,club,new CareerPlayerId("bench-1"));
    }
    @Test void benchPlayersGetNoMatchSlotsAndAnUnentitledActiveSelectionBlocksTheStart() throws Exception {
        var state=SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty());var fixture=state.currentTournament().fixtures().getFirst();
        var content=MatchInputs.load("diagnostic",3);var club=fixture.clubA().orElseThrow();
        var world=withBench(state.world(),club);
        var prepared=ManagerMatchAdapter.prepare(world,fixture,Optional.empty(),content,0);
        assertEquals(10,prepared.playerIds().size());assertFalse(prepared.playerIds().containsValue(new CareerPlayerId("bench-1")));
        var stale=RosterService.unregisterForRepair(world,club,world.club(club).activeRoster().getFirst());
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.prepare(stale,fixture,Optional.empty(),content,0));
    }
}
