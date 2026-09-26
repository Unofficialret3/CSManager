package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanTemplateTest {

    private static TemplatePhase simplePhase(String id) {
        return new TemplatePhase(id, List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())),
                List.of());
    }

    @Test
    void slotGroupSizesMustSumToFive() {
        var badPhase = new TemplatePhase("execute",
                List.of(new TemplateSlotGroup(3, new TemplateZoneRef.Site(), Optional.empty())), List.of());
        assertThrows(IllegalArgumentException.class, () -> new GameplanTemplate(
                "t-push", Side.T, true, Set.of(TacticArchetype.RUSH), List.of(badPhase), "execute"));
    }

    @Test
    void validTemplateConstructs() {
        var template = new GameplanTemplate("t-push", Side.T, true, Set.of(TacticArchetype.RUSH),
                List.of(simplePhase("execute")), "execute");
        assertEquals("t-push", template.id());
        assertTrue(template.perSite());
    }

    @Test
    void utilityMustHaveAZoneRefTarget() {
        var utility = new TemplateUtility(UtilityKind.SMOKE, new TemplateZoneRef.CtApproach());
        assertEquals(UtilityKind.SMOKE, utility.kind());
    }

    @Test
    void entryRefRejectsNegativeIndex() {
        assertThrows(IllegalArgumentException.class, () -> new TemplateZoneRef.Entry(-1));
    }

    @Test
    void spawnRefCarriesASide() {
        var ref = new TemplateZoneRef.Spawn(Side.CT);
        assertEquals(Side.CT, ref.side());
    }
}
