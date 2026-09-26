package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TemplateJsonTest {

    private static final String PUSH_TEMPLATE_JSON = """
            {
              "schemaVersion": 1,
              "id": "t-push",
              "side": "T",
              "perSite": true,
              "tags": ["RUSH", "FAST_TEMPO"],
              "startPhaseId": "execute",
              "phases": [
                {
                  "id": "execute",
                  "slotGroups": [
                    { "size": 5, "target": { "kind": "site" },
                      "utility": { "kind": "FLASH", "target": { "kind": "entry", "index": 0 } } }
                  ],
                  "transitions": []
                }
              ]
            }
            """;

    @Test
    void decodesASimpleSinglePhaseTemplate() {
        GameplanTemplate template = TemplateJson.decode(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(PUSH_TEMPLATE_JSON));
        assertEquals("t-push", template.id());
        assertEquals(Side.T, template.side());
        assertTrue(template.perSite());
        assertEquals(1, template.phases().size());
        TemplateSlotGroup group = template.phases().get(0).slotGroups().get(0);
        assertEquals(5, group.size());
        assertInstanceOf(TemplateZoneRef.Site.class, group.target());
        assertTrue(group.utility().isPresent());
        assertInstanceOf(TemplateZoneRef.Entry.class, group.utility().get().target());
        assertEquals(0, ((TemplateZoneRef.Entry) group.utility().get().target()).index());
    }

    private static final String DEFAULT_WITH_CALLER_ISSUED_JSON = """
            {
              "schemaVersion": 1,
              "id": "t-default",
              "side": "T",
              "perSite": false,
              "tags": ["DEFAULT", "SLOW_TEMPO"],
              "startPhaseId": "gather",
              "phases": [
                {
                  "id": "gather",
                  "slotGroups": [ { "size": 5, "target": { "kind": "spawn", "side": "T" } } ],
                  "transitions": [
                    { "target": "push-a-execute", "kind": "CALLER_ISSUED",
                      "predicate": { "type": "survivors", "comparison": "AT_LEAST", "threshold": 3 } }
                  ]
                }
              ]
            }
            """;

    @Test
    void decodesACallerIssuedTransitionToAnUnknownPhaseId() {
        // "push-a-execute" is not a phase of THIS template - allowed, since Task 17
        // resolves CALLER_ISSUED targets against the merged plan, not this template alone.
        GameplanTemplate template = TemplateJson.decode(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(DEFAULT_WITH_CALLER_ISSUED_JSON));
        TemplateTransition transition = template.phases().get(0).transitions().get(0);
        assertEquals("push-a-execute", transition.targetPhaseId());
        assertEquals(TransitionKind.CALLER_ISSUED, transition.kind());
        assertInstanceOf(TemplatePredicate.Literal.class, transition.predicate());
        assertInstanceOf(OwnSurvivorCount.class, ((TemplatePredicate.Literal) transition.predicate()).predicate());
    }

    private static final String RETAKE_WITH_ZONE_REF_PREDICATE_JSON = """
            {
              "schemaVersion": 1,
              "id": "ct-retake",
              "side": "CT",
              "perSite": true,
              "tags": ["RETAKE_ORIENTED"],
              "startPhaseId": "light-hold",
              "phases": [
                {
                  "id": "light-hold",
                  "slotGroups": [ { "size": 5, "target": { "kind": "staging", "entryIndex": 0 } } ],
                  "transitions": [
                    { "target": "retake-execute", "kind": "CALLER_ISSUED",
                      "predicate": { "type": "bombPlantedAt", "zone": { "kind": "site" } } }
                  ]
                },
                { "id": "retake-execute",
                  "slotGroups": [ { "size": 5, "target": { "kind": "site" } } ], "transitions": [] }
              ]
            }
            """;

    @Test
    void decodesAZoneRefPredicate() {
        GameplanTemplate template = TemplateJson.decode(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(RETAKE_WITH_ZONE_REF_PREDICATE_JSON));
        TemplateTransition transition = template.phases().get(0).transitions().get(0);
        assertInstanceOf(TemplatePredicate.BombPlantedAt.class, transition.predicate());
        assertInstanceOf(TemplateZoneRef.Site.class, ((TemplatePredicate.BombPlantedAt) transition.predicate()).zone());
    }
}
