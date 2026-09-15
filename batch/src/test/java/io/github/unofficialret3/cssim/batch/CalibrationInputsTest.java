package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Calibration inputs must reach simulation without mutating unrelated sweep inputs. */
class CalibrationInputsTest {
    /** Discipline used to be silently reset to 50 by every other attribute sweep. */
    @Test void preservesAllOtherAttributesAndRoleInputs() {
        var attributes = new Attributes(61,62,63,64,65,66,67,91);
        assertEquals(91, Skill.AIM.replace(attributes,80).discipline());
        assertEquals(new Attributes(61,62,63,64,65,66,67,80), Skill.DISCIPLINE.replace(attributes,80));
        var base = BatchRunnerTest.scenario();
        var members = base.a().players().stream().map(p -> new Roster.Member(p.name(), attributes,
                new Disposition(.7,.5,.3), "Support", "")).toList();
        var scenario = new Scenario(new Roster("roles",members),base.b(),base.map(),base.weapons(),base.weaponId(),base.aSide());
        var varied = scenario.varying(Skill.AIM,85);
        assertEquals(members.getFirst().disposition(),varied.a().players().getFirst().disposition());
        assertEquals("Support",varied.a().players().getFirst().role());
        assertEquals(scenario.aiWeights(),varied.aiWeights());
        assertEquals(BatchRunner.run(scenario,20,42,false),BatchRunner.run(scenario,20,42,true));
        assertNotEquals(BatchRunner.run(base,20,42,false),BatchRunner.run(scenario,20,42,false));
    }

    /** A role-dependent skill must stay inert without a role, yet reach live role rules when assigned. */
    @Test void disciplineRequiresAndReachesTheRoleMechanic() {
        var base = BatchRunnerTest.scenario();
        assertEquals(BatchRunner.run(base.varying(Skill.DISCIPLINE,50),40,42,false),
                BatchRunner.run(base.varying(Skill.DISCIPLINE,90),40,42,false));
        var members = base.a().players().stream().map(p -> new Roster.Member(p.name(),p.attributes(),
                new Disposition(.8,.4,.3),"Entry","A_SITE")).toList();
        var assigned = new Scenario(new Roster("roles",members),base.b(),base.map(),base.weapons(),base.weaponId(),base.aSide());
        assertNotEquals(BatchRunner.run(assigned.varying(Skill.DISCIPLINE,50),40,42,false),
                BatchRunner.run(assigned.varying(Skill.DISCIPLINE,90),40,42,false));
    }

    /** Equivalent weights hash equally regardless of insertion order; changed values do not. */
    @Test void fingerprintsCanonicalWeightContent() {
        var base = BatchRunnerTest.scenario();
        var a = new LinkedHashMap<String, java.util.Map<String,Double>>();
        a.put("Push", java.util.Map.of("teamBalance",1.0)); a.put("Hold",java.util.Map.of("beliefMatch",1.0));
        var b = new LinkedHashMap<String, java.util.Map<String,Double>>();
        b.put("Hold",a.get("Hold")); b.put("Push",a.get("Push"));
        var first = new Scenario(base.a(),base.b(),base.map(),base.weapons(),base.weaponId(),base.aSide(),new AiWeights("test",a));
        var second = new Scenario(base.a(),base.b(),base.map(),base.weapons(),base.weaponId(),base.aSide(),new AiWeights("test",b));
        assertEquals(first.fingerprint(),second.fingerprint());
        assertEquals(BatchRunner.run(first,20,42,false), BatchRunner.run(second,20,42,true));
        assertNotEquals(BatchRunner.run(base,20,42,false), BatchRunner.run(first,20,42,false));
        b.put("Push",java.util.Map.of("teamBalance",2.0));
        var changed = new Scenario(base.a(),base.b(),base.map(),base.weapons(),base.weaponId(),base.aSide(),new AiWeights("test",b));
        assertNotEquals(first.fingerprint(),changed.fingerprint());
        assertEquals(first.aiWeights(),first.varying(Skill.DISCIPLINE,90).aiWeights());
    }

    /** Unknown roles/zones fail before sampling, and optional schema fields stay strict. */
    @Test void validatesRoleInputsAndLoadsEightSkills() throws Exception {
        String source;
        try (var stream = Inputs.class.getResourceAsStream("/rosters/team_a.json")) {
            source = new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        }
        var parsed = Inputs.parseRoster(source.replace("\"aim\": 50", "\"discipline\": 83.5, \"aim\": 50"));
        assertEquals(83.5,parsed.players().getFirst().attributes().discipline());
        String invalid = source.replace("\"aim\": 50", "\"disciplin\": 83.5, \"aim\": 50");
        assertThrows(IllegalArgumentException.class,()->Inputs.parseRoster(invalid));
        var base = BatchRunnerTest.scenario();
        var members = base.a().players().stream().map(p -> new Roster.Member(p.name(),p.attributes(),Disposition.NEUTRAL,"Anchor", "")).toList();
        assertThrows(IllegalArgumentException.class,()->new Scenario(new Roster("bad",members),base.b(),base.map(),base.weapons(),base.weaponId(),base.aSide()));
    }
}
