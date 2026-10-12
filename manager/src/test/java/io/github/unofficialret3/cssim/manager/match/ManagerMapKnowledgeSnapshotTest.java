package io.github.unofficialret3.cssim.manager.match;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.replay.FullMatchManifest;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.MapTarget;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Career snapshot tests exercise the real adapter and official command boundary. */
class ManagerMapKnowledgeSnapshotTest {
    @Test void allSevenMapsJoinByCareerAndMapId() throws Exception {
        // Catches slot-based career joins, pool-index joins, rounding and incomplete pre-veto snapshots.
        var base=nonsequentialInputs();var state=season(base);var world=state.world();
        for(var club:world.clubs()) {
            var roster=new ArrayList<>(club.activeRoster());Collections.rotate(roster,2);
            world=world.withClub(new Club(club.id(),club.name(),roster,club.designatedIgl()));
        }
        var development=distinctKnowledge(world,state.development());
        var fixture=state.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(world,development,fixture,Optional.of(fixture.clubB().orElseThrow()),base,0);
        assertEquals(fixture.clubB().orElseThrow(),prepared.clubA());assertEquals(7,prepared.inputs().setup().mapPool().size());
        var order=new ArrayList<>(world.club(prepared.clubA()).activeRoster());order.addAll(world.club(prepared.clubB()).activeRoster());
        assertEquals(order,new ArrayList<>(prepared.playerIds().values()));
        for(int m=0;m<7;m++)for(var actor:prepared.inputs().setup().mapPool().get(m).players()) {
            var career=prepared.playerIds().get(actor.id());int careerIndex=state.world().players().stream().map(CareerPlayer::id).toList().indexOf(career);
            assertEquals(careerIndex*1.25+m*2.125+0.375,prepared.inputs().setup().mapPool().get(m).mapKnowledge().value(actor.id()));
            assertEquals(world.player(career).attributes(),actor.attributes());
        }
    }

    @Test void officialStartRejectsForgedKnowledge() throws Exception {
        // A content hash authenticates the payload, but cannot authorize invented career knowledge.
        var base=ManagerMatchAdapterTest.shortInputs();var state=season(base);var development=distinctKnowledge(state.world(),state.development());
        state=withDevelopment(state,development);var fixture=state.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(state.world(),development,fixture,Optional.empty(),base,0);
        var maps=new ArrayList<>(prepared.inputs().setup().mapPool());var first=maps.getFirst();var victim=first.players().get(3).id();
        maps.set(0,first.withMapKnowledge(new MapKnowledge(first.map().mapId(),first.mapKnowledge().players().stream()
                .map(e->new MapKnowledge.Entry(e.playerId(),e.value()+(e.playerId().equals(victim)?0.25:0))).toList())));
        var setup=prepared.inputs().setup();var inputs=prepared.inputs().withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),maps,setup.format()));
        var forged=new PreparedMatch(prepared.fixtureId(),prepared.revision(),prepared.seed(),prepared.clubA(),prepared.clubB(),prepared.playerIds(),inputs,
                ManagerMatchAdapter.snapshotHash(prepared.fixtureId(),prepared.seed(),prepared.clubA(),prepared.clubB(),prepared.playerIds(),inputs));
        var original=state;
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(original,new SeasonCommand.BeginMatch("forged",0,forged)));
        assertTrue(original.activeMatch().isEmpty());assertFalse(original.trainingFrozen());assertTrue(original.commands().isEmpty());
        var running=SeasonCoordinator.apply(original,new SeasonCommand.BeginMatch("valid",0,prepared));
        assertSame(prepared,running.activeMatch().orElseThrow());
    }

    @Test void missingMapOrCareerIdentityRejectsWithoutStarting() throws Exception {
        // Unknown identities cannot acquire neutral values through the explicit development overload.
        var base=ManagerMatchAdapterTest.shortInputs();var state=season(base);var old=state.development();
        var maps=new ArrayList<>(old.mapIds());maps.set(2,"unknown-map");
        var unknownMap=new DevelopmentState(old.schemaVersion(),old.rulesHash(),old.worldSeed(),maps,old.players());
        var fixture=state.nextFixture().orElseThrow();
        // Force the absent career into this fixture's mapping, independent of the tournament draw.
        var participant=state.world().club(fixture.clubA().orElseThrow()).activeRoster().getFirst();
        var absent=old.players().stream().map(p->p.id().equals(participant)?new PlayerDevelopment(new CareerPlayerId("unknown-career"),p.startAge(),p.startWeek(),p.targets(),p.mapKnowledge(),p.load(),p.morale()):p).toList();
        var badCareer=new DevelopmentState(old.schemaVersion(),old.rulesHash(),old.worldSeed(),old.mapIds(),absent);
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.prepare(state.world(),unknownMap,fixture,Optional.empty(),base,0));
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.prepare(state.world(),badCareer,fixture,Optional.empty(),base,0));
        assertTrue(state.activeMatch().isEmpty());assertTrue(state.commands().isEmpty());assertFalse(state.trainingFrozen());
        var shortPool=base.setup();var six=base.withSetup(new FullMatchSetup(shortPool.teamA(),shortPool.teamB(),shortPool.mapPool().subList(0,6),shortPool.format()));
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.prepare(state.world(),old,fixture,Optional.empty(),six,0));
    }

    @Test void activeRestartIgnoresLaterDevelopment() throws Exception {
        // Saved inputs own knowledge, while the next snapshot receives only the newly trained map/player.
        var base=ManagerMatchAdapterTest.shortInputs();var state=season(base);var old=distinctKnowledge(state.world(),state.development());
        var fixture=state.nextFixture().orElseThrow();var prepared=ManagerMatchAdapter.prepare(state.world(),old,fixture,Optional.empty(),base,0);
        var session=new MatchSession(prepared.inputs(),prepared.seed());ManagerMatchAdapterTest.finish(session,10000);
        var completed=ManagerMatchAdapter.complete(prepared,session);var manifest=FullMatchManifest.write(prepared.inputs().setup());
        var career=prepared.playerIds().values().iterator().next();var club=state.world().club(prepared.clubA());var trainedMap=base.setup().mapPool().get(2).map().mapId().value();
        var plan=new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.MAP_KNOWLEDGE,1)));
        var order=new WeeklyTrainingOrder(club.id(),1,plan,club.activeRoster().stream().map(id->(TrainingTarget)new MapTarget(id,trainedMap)).toList());
        var trained=PreferenceDevelopment.apply(state.world().player(career),old.player(career),order,old.mapIds(),state.seed(),state.developmentRules(),1,1);
        var later=old.withPlayers(state.world(),old.players().stream().map(p->p.id().equals(career)?new PlayerDevelopment(p.id(),p.startAge(),p.startWeek(),p.targets(),trained.mapKnowledge(),p.load(),p.morale()):p).toList());
        assertNotEquals(old.player(career).mapKnowledge(),later.player(career).mapKnowledge());
        var next=ManagerMatchAdapter.prepare(state.world(),later,fixture,Optional.empty(),base,1);
        assertNotEquals(prepared.snapshotHash(),next.snapshotHash());
        for(var map:prepared.inputs().setup().mapPool())for(var entry:map.mapKnowledge().players()) {
            var after=next.inputs().setup().mapPool().stream().filter(m->m.map().mapId().equals(map.map().mapId())).findFirst().orElseThrow();
            if(map.map().mapId().value().equals(trainedMap)&&prepared.playerIds().get(entry.playerId()).equals(career))assertTrue(after.mapKnowledge().value(entry.playerId())>entry.value());
            else assertEquals(entry.value(),after.mapKnowledge().value(entry.playerId()));
        }
        var replay=MatchSession.replay(prepared.inputs(),completed.replayJson());ManagerMatchAdapterTest.finish(replay,17);
        var restart=new MatchSession(prepared.inputs(),prepared.seed());ManagerMatchAdapterTest.finish(restart,10000);
        assertEquals(completed.eventHash(),replay.engine().state().eventStream().contentHash());
        assertEquals(completed.eventHash(),restart.engine().state().eventStream().contentHash());
        assertEquals(manifest,FullMatchManifest.write(replay.inputs().setup()));assertEquals(manifest,FullMatchManifest.write(prepared.inputs().setup()));
        assertEquals(prepared.snapshotHash(),ManagerMatchAdapter.snapshotHash(prepared.fixtureId(),prepared.seed(),prepared.clubA(),prepared.clubB(),prepared.playerIds(),prepared.inputs()));
    }

    @Test void headlessAndViewerPassDevelopment() throws Exception {
        // Later headless weeks must freeze trained values, rather than repeating neutral compatibility inputs.
        var report=SeasonRunner.run(33,PrototypeRulesJson.bundled(),ManagerMatchAdapterTest.shortInputs());
        var snapshots=report.state().commands().stream().filter(SeasonCommand.BeginMatch.class::isInstance).map(SeasonCommand.BeginMatch.class::cast).toList();
        assertEquals(28,snapshots.size());
        assertTrue(snapshots.stream().skip(7).anyMatch(b->b.match().inputs().setup().mapPool().stream().anyMatch(m->!m.mapKnowledge().isNeutral())));
        var last=snapshots.getLast().match();var replay=MatchSession.replay(last.inputs(),report.state().results().getLast().replayJson());
        ManagerMatchAdapterTest.finish(replay,10000);assertEquals(report.state().results().getLast().eventHash(),replay.engine().state().eventStream().contentHash());
    }

    @Test void legacyAliasMigrationIsNeutralWithCustomInitialKnowledge() throws Exception {
        // Compatibility aliases must stay engine-neutral even when new explicit careers use another initial value.
        var base=ManagerMatchAdapterTest.shortInputs();var coefficients=new LinkedHashMap<>(DevelopmentRulesJson.bundled().coefficients());
        coefficients.put("initialMapKnowledge",12.5);var custom=new DevelopmentRules(1,coefficients);var rules=PrototypeRulesJson.bundled();
        var actual=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var placeholders=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
        var legacy=SeasonState.initial(33,rules,Optional.empty(),false,custom,placeholders);
        var migrated=SeasonCoordinator.reconcileMapPool(legacy,actual);
        assertEquals(Collections.nCopies(7,50.),migrated.development().players().getFirst().mapKnowledge());
        assertEquals(actual,migrated.mapIds());assertEquals(legacy.revision(),migrated.revision());assertFalse(migrated.trainingFrozen());
        var mixed=new ArrayList<>(actual);mixed.set(0,"Map1");
        var partlyKnown=SeasonCoordinator.reconcileMapPool(legacy,mixed);
        assertEquals(List.of(12.5,50.,50.,50.,50.,50.,50.),partlyKnown.development().players().getFirst().mapKnowledge());
        var explicit=SeasonState.initial(33,rules,Optional.empty(),false,custom,actual);
        assertSame(explicit,SeasonCoordinator.reconcileMapPool(explicit,actual));
        var prepared=ManagerMatchAdapter.prepare(explicit.world(),explicit.development(),explicit.nextFixture().orElseThrow(),Optional.empty(),base,0);
        for(var map:prepared.inputs().setup().mapPool())for(var actor:map.players())assertEquals(12.5,map.mapKnowledge().value(actor.id()));
    }

    @Test void neutralSnapshotHashUnchanged() throws Exception {
        // Independent pre-seam golden fixes the legacy digest, not just equality between two new builders.
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var fixture=io.github.unofficialret3.cssim.manager.tournament.TournamentPlanner.regular(1,world,42).nextFixture().orElseThrow();
        var base=MatchInputs.load("",3);var setup=base.setup();base=base.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(3,1,1,120,500000)));
        var old=ManagerMatchAdapter.prepare(world,fixture,Optional.of(fixture.clubB().orElseThrow()),base,0);
        var development=DevelopmentState.initial(world,42,setup.mapPool().stream().map(m->m.map().mapId().value()).toList(),DevelopmentRulesJson.bundled());
        var explicit=ManagerMatchAdapter.prepare(world,development,fixture,Optional.of(fixture.clubB().orElseThrow()),base,0);
        assertEquals("ec12bdb04467d5e80f5f2a9f017c989de3387059d03e1312ce31f081a502b2ff",old.snapshotHash());
        assertEquals(old.snapshotHash(),explicit.snapshotHash());assertEquals(FullMatchManifest.write(old.inputs().setup()),FullMatchManifest.write(explicit.inputs().setup()));
    }

    /** Fixture construction keeps the actual pool explicit; its identity order is later permuted independently. */
    private static SeasonState season(MatchInputs base) throws Exception {
        return SeasonState.initial(33,PrototypeRulesJson.bundled(),Optional.empty(),false,DevelopmentRulesJson.bundled(),base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
    }
    /** Assigns fractional values by stable career and map identity, then reverses storage columns. */
    private static DevelopmentState distinctKnowledge(WorldState world,DevelopmentState old) {
        var reversed=new ArrayList<>(old.mapIds());Collections.reverse(reversed);var players=new ArrayList<PlayerDevelopment>();
        for(int i=0;i<world.players().size();i++) {
            var p=old.player(world.players().get(i).id());var values=new ArrayList<Double>();
            for(String map:reversed)values.add(i*1.25+old.mapIds().indexOf(map)*2.125+0.375);
            players.add(new PlayerDevelopment(p.id(),p.startAge(),p.startWeek(),p.targets(),values,p.load(),p.morale()));
        }
        return new DevelopmentState(old.schemaVersion(),old.rulesHash(),old.worldSeed(),reversed,players);
    }
    /** Replaces only development in an immutable official fixture. */
    private static SeasonState withDevelopment(SeasonState s,DevelopmentState d) {
        return new SeasonState(s.world(),s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),s.trainingPlans(),d,s.developmentRules(),d.mapIds(),s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen());
    }
    /** Nonsequential local identities retain authored roster order without assuming numeric slots. */
    private static MatchInputs nonsequentialInputs() throws Exception {
        var base=ManagerMatchAdapterTest.shortInputs();var setup=base.setup();var ids=List.of(83,17,201,9,61,307,22,405,31,110).stream().map(PlayerId::new).toList();
        var replacements=new LinkedHashMap<PlayerId,PlayerId>();var original=new ArrayList<>(setup.teamA().players());original.addAll(setup.teamB().players());
        for(int i=0;i<10;i++)replacements.put(original.get(i),ids.get(i));var maps=new ArrayList<RoundSetup>();
        for(var map:setup.mapPool()) {
            var players=map.players().stream().map(p->new RoundSetup.PlayerSetup(replacements.get(p.id()),p.side(),p.spawn(),p.attributes(),p.disposition(),p.isDesignatedIgl())).toList();
            var roles=new LinkedHashMap<PlayerId,io.github.unofficialret3.cssim.engine.ai.RoleAssignment>();map.roleAssignments().forEach((k,v)->roles.put(replacements.get(k),v));
            var objectives=new LinkedHashMap<PlayerId,io.github.unofficialret3.cssim.engine.map.ZoneId>();map.gameplanZoneObjectives().forEach((k,v)->objectives.put(replacements.get(k),v));
            maps.add(new RoundSetup(map.map(),map.weapon(),players,roles,map.aiWeights(),objectives,map.tactics()));
        }
        return base.withSetup(new FullMatchSetup(new TeamRoster(setup.teamA().id(),ids.subList(0,5)),new TeamRoster(setup.teamB().id(),ids.subList(5,10)),maps,setup.format()));
    }
}
