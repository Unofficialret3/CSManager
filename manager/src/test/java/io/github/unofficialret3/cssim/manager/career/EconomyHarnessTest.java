package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.transfer.TransferRulesJson;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class EconomyHarnessTest {
    static EconomyHarness.Variant normal() throws Exception { return new EconomyHarness.Variant("normal-card",PrototypeRulesJson.bundled(),TransferRulesJson.bundled()); }
    static EconomyHarness.Variant funded() throws Exception { return new EconomyHarness.Variant("funded-card",ScriptedMarket.fundedCard(),TransferRulesJson.bundled()); }
    @Test void theNormalCardCollapsesReproduciblyWithItsKnownCauseForEverySeed() throws Exception {
        var content=ScriptedMarket.shortInputs();var a=EconomyHarness.run(normal(),List.of(3L,5L),content,2,1);var b=EconomyHarness.run(normal(),List.of(5L,3L),content,2,2);
        assertEquals(a.canonicalJson(),b.canonicalJson(),"independent of order and parallelism");
        assertEquals(0,a.survivors());
        for(var o:a.outcomes()) { assertTrue(o.collapse().isPresent(),"seed "+o.seed());assertTrue(o.collapse().get().reason().contains("cannot replace"),o.collapse().get().reason());assertEquals(1,o.collapse().get().season()); }
        assertEquals(List.of(3L,5L),a.outcomes().stream().map(EconomyHarness.SeedOutcome::seed).toList());
    }
    @Test void aFundedCardSurvivesAndItsMoneyReconcilesWithTheRules() throws Exception {
        var content=ScriptedMarket.shortInputs();var r=EconomyHarness.run(funded(),List.of(42L),content,2,1);
        assertEquals(1,r.survivors(),r.canonicalJson());var o=r.outcomes().getFirst();assertEquals(2,o.seasons().size());
        var f=PrototypeRulesJson.bundled().finance();
        long prizePerSeason=3*(f.regularWinner()+f.regularFinalist()+2*f.regularSemifinalist())+(f.majorWinner()+f.majorFinalist()+2*f.majorSemifinalist());
        for(var s:o.seasons()) { assertEquals(prizePerSeason,s.prizes(),"season "+s.season());assertTrue(s.wages()>0);assertEquals(0,s.clubsBelowZero()); }
        assertEquals(r.canonicalJson(),EconomyHarness.run(funded(),List.of(42L),content,2,1).canonicalJson());
    }
}
