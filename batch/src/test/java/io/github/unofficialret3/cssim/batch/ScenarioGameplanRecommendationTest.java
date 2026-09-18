package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanLoader;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Proves Block I P5's full pipeline: a Roster's designation/profile, through
 *  Scenario.toRoundSetup(Rng), reaches a real StandardRound's TacticalAi decision. */
class ScenarioGameplanRecommendationTest {

    private static GameplanDefinition load(String fileName, GridMap map) {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GameplanLoader.load(dataDir.resolve("tactics/" + fileName), map, Inputs.roles()::contains);
    }

    private static Roster.Member plainMember(String name) {
        return new Roster.Member(name, Attributes.AVERAGE);
    }

    private static Roster designatedRoster(String iglName, IglProfile iglProfile, double leadership) {
        List<Roster.Member> members = List.of(
                new Roster.Member(iglName, new Attributes(50, 50, 50, 50, 50, 50, 50, 50, leadership),
                        Disposition.NEUTRAL, "", "", iglProfile),
                plainMember("p2"), plainMember("p3"), plainMember("p4"), plainMember("p5"));
        return new Roster("Team A", members, iglName);
    }

    @Test
    void toRoundSetupWithoutRngIsUnaffectedByDesignationOrCandidatePlans() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = load("mid-push-t.json", map);
        IglProfile prefersMidControl = new IglProfile(List.of(TacticArchetype.MID_CONTROL, TacticArchetype.RUSH), 0.5, 0.5);
        Roster a = designatedRoster("igl", prefersMidControl, 90);
        Roster b = Inputs.roster("", false);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), List.of(midPush));

        RoundSetup setup = scenario.toRoundSetup();

        assertTrue(setup.gameplanZoneObjectives().isEmpty());
    }

    @Test
    void toRoundSetupWithRngAppliesTheEvaluatorsRecommendation() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = load("mid-push-t.json", map);
        GameplanDefinition measuredDefault = load("measured-default-t.json", map);
        IglProfile prefersMidControl = new IglProfile(List.of(TacticArchetype.MID_CONTROL, TacticArchetype.RUSH), 0.5, 0.5);
        Roster a = designatedRoster("igl", prefersMidControl, 100);
        Roster b = Inputs.roster("", false);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""),
                List.of(midPush, measuredDefault));

        RoundSetup setup = scenario.toRoundSetup(new Rng(1L));

        assertFalse(setup.gameplanZoneObjectives().isEmpty());
        assertEquals(new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"),
                setup.gameplanZoneObjectives().get(new PlayerId(1)));
    }

    @Test
    void toRoundSetupWithRngDoesNothingWhenNoIglIsDesignated() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition midPush = load("mid-push-t.json", map);
        Roster a = Inputs.roster("", true);
        Roster b = Inputs.roster("", false);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), List.of(midPush));

        RoundSetup setup = scenario.toRoundSetup(new Rng(1L));

        assertTrue(setup.gameplanZoneObjectives().isEmpty());
    }

    @Test
    void varyingPreservesIglNameAndProfile() {
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        Roster a = designatedRoster("igl", profile, 90);
        Roster b = Inputs.roster("", false);
        GridMap map = Inputs.map("arena_01");
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T);

        Scenario varied = scenario.varying(Skill.AIM, 75);

        assertEquals("igl", varied.a().iglName());
        assertEquals(profile, varied.a().players().get(0).iglProfile());
        assertEquals(75, varied.a().players().get(0).attributes().aim());
    }

    @Test
    void toRoundSetupWithRngDesignatesTeamBCorrectlyOnCtSide() {
        GridMap map = Inputs.map("arena_01");
        GameplanDefinition ctHold = new GameplanDefinition("ct-hold", "rev-1", map.mapId(), Side.CT, "CT Hold",
                java.util.Set.of(TacticArchetype.DEFAULT),
                java.util.List.of(
                        new io.github.unofficialret3.cssim.engine.tactics.GameplanSlot("", new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"), java.util.Optional.empty()),
                        new io.github.unofficialret3.cssim.engine.tactics.GameplanSlot("", new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"), java.util.Optional.empty()),
                        new io.github.unofficialret3.cssim.engine.tactics.GameplanSlot("", new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"), java.util.Optional.empty()),
                        new io.github.unofficialret3.cssim.engine.tactics.GameplanSlot("", new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"), java.util.Optional.empty()),
                        new io.github.unofficialret3.cssim.engine.tactics.GameplanSlot("", new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"), java.util.Optional.empty())));
        IglProfile profile = new IglProfile(List.of(TacticArchetype.DEFAULT), 0.0, 0.0);
        Roster a = Inputs.roster("", true);
        Roster b = designatedRoster("igl", profile, 100);
        Scenario scenario = new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), List.of(ctHold));

        RoundSetup setup = scenario.toRoundSetup(new Rng(1L));

        assertEquals(new io.github.unofficialret3.cssim.engine.map.ZoneId("MID"), setup.gameplanZoneObjectives().get(new PlayerId(6)));
        assertNull(setup.gameplanZoneObjectives().get(new PlayerId(1)));
    }
}
