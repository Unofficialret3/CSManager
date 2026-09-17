package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioTest {

    @Test
    void toRoundSetupCarriesDispositionsRolesWeaponAndWeightsThrough() {
        var base = BatchRunnerTest.scenario();
        var disposition = new Disposition(.8, .4, .3);
        var members = base.a().players().stream()
                .map(p -> new Roster.Member(p.name(), p.attributes(), disposition, "Entry", "A_SITE"))
                .toList();
        var weights = new AiWeights("test-scenario-round-setup", Map.of("Push", Map.of("teamBalance", 1.0)));
        var scenario = new Scenario(new Roster("roles", members), base.b(), base.map(), base.weapons(),
                base.weaponId(), base.aSide(), weights);

        var setup = scenario.toRoundSetup();

        assertEquals(10, setup.players().size());
        assertEquals(5, setup.players().stream().filter(p -> p.side() == Side.T).count());
        assertEquals(5, setup.players().stream().filter(p -> p.side() == Side.CT).count());

        var firstA = setup.players().stream().filter(p -> p.id().equals(new PlayerId(1))).findFirst().orElseThrow();
        assertEquals(disposition, firstA.disposition());
        assertEquals(members.getFirst().attributes(), firstA.attributes());

        assertEquals(5, setup.roleAssignments().size());
        RoleAssignment assignment = setup.roleAssignments().get(new PlayerId(1));
        assertNotNull(assignment);
        assertEquals(new ZoneId("A_SITE"), assignment.zone().orElseThrow());

        assertEquals(weights, setup.aiWeights());
        assertEquals(scenario.weapons().require(scenario.weaponId()), setup.weapon());
        assertEquals(scenario.map(), setup.map());
    }

    @Test
    void toRoundSetupOmitsRoleAssignmentsForBlankRoles() {
        var scenario = BatchRunnerTest.scenario();
        assertTrue(scenario.toRoundSetup().roleAssignments().isEmpty());
    }

    @Test
    void toRoundSetupOrdersPlayersOneThroughTenAscending() {
        var scenario = BatchRunnerTest.scenario();
        var players = scenario.toRoundSetup().players();
        assertEquals(10, players.size());
        for (int i = 0; i < 10; i++) {
            assertEquals(new PlayerId(i + 1), players.get(i).id());
        }
    }
}
