package io.github.unofficialret3.cssim.manager.world;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WorldStateTest {
    static CareerPlayer player(int n) {
        return new CareerPlayer(new CareerPlayerId("player-"+n), "Player "+n, 20,
            new Attributes(60,60,60,60,60,60,60,60,60,60), new Disposition(0,0,0.5),
            new Personality(50,50,50), IglProfile.NEUTRAL);
    }
    static WorldState world() {
        var players=new ArrayList<CareerPlayer>();var clubs=new ArrayList<Club>();
        for(int c=0;c<8;c++) {
            var ids=new ArrayList<CareerPlayerId>();
            for(int j=1;j<=5;j++){var p=player(c*5+j);players.add(p);ids.add(p.id());}
            clubs.add(new Club(new ClubId("club-"+(c+1)),"Club "+c,ids,ids.getFirst()));
        }
        return new WorldState(clubs,players);
    }
    @Test void validatesOwnershipAndCopiesInputs() {
        var valid=world();var clubs=new ArrayList<>(valid.clubs());var players=new ArrayList<>(valid.players());
        var copy=new WorldState(clubs,players);clubs.clear();players.clear();assertEquals(8,copy.clubs().size());
        var duplicate=new ArrayList<>(valid.players());duplicate.set(39,duplicate.getFirst());
        assertThrows(IllegalArgumentException.class,()->new WorldState(valid.clubs(),duplicate));
        var overlapping=new ArrayList<>(valid.clubs());var first=overlapping.getFirst();
        overlapping.set(1,new Club(overlapping.get(1).id(),"Other",first.activeRoster(),first.designatedIgl()));
        assertThrows(IllegalArgumentException.class,()->new WorldState(overlapping,valid.players()));
        assertThrows(IllegalArgumentException.class,()->new WorldState(valid.clubs().subList(0,7),valid.players()));
        assertThrows(IllegalArgumentException.class,()->new WorldState(valid.clubs(),valid.players().subList(0,39)));
    }
    @Test void rejectsInvalidRosterAndForeignIgl() {
        var ids=world().clubs().getFirst().activeRoster();
        assertThrows(IllegalArgumentException.class,()->new Club(new ClubId("c"),"C",ids.subList(0,4),ids.getFirst()));
        var six=new ArrayList<>(ids);six.add(new CareerPlayerId("extra"));
        assertThrows(IllegalArgumentException.class,()->new Club(new ClubId("c"),"C",six,ids.getFirst()));
        assertThrows(IllegalArgumentException.class,()->new Club(new ClubId("c"),"C",ids,new CareerPlayerId("foreign")));
        assertThrows(IllegalArgumentException.class,()->new ClubId(" "));
        assertThrows(IllegalArgumentException.class,()->new Personality(Double.NaN,50,50));
    }
}
