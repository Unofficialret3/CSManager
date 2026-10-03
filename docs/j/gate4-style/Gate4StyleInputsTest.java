package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;

/** Standalone experiment-input isolation fixtures using the accepted active pool. */
public final class Gate4StyleInputsTest {
    /** Static fixture entry point only. */
    private Gate4StyleInputsTest() { }
    /** Checks active maps, phases and unchanged fields before any style outcomes.
     * @param args unused
     * @throws Exception if content or any isolation assertion fails
     */
    public static void main(String[] args) throws Exception {
        var base=MatchInputs.load("data/match-pools/active-v1.json",1);
        check(base.equals(Gate4StyleInputs.vary(base,"BASELINE")),"baseline");
        for(var axis:new String[]{"AGGRESSION","INDEPENDENCE","UTILITY_FOCUS"}) for(var direction:new String[]{"LOW","HIGH"}) {
            double expectedValue=direction.equals("HIGH")?.8:-.8;
            var changed=Gate4StyleInputs.vary(base,axis+"_"+direction);
            for(int i=0;i<7;i++) {
                var a=base.setup().mapPool().get(i);var b=changed.setup().mapPool().get(i);
                check(a.tactics().equals(b.tactics()),"disposition graphs");
                for(int p=0;p<10;p++) {
                    var old=a.players().get(p);var now=b.players().get(p);
                    check(old.attributes().equals(now.attributes()),"attributes");
                    check(old.isDesignatedIgl()==now.isDesignatedIgl(),"caller designation");
                    var d=old.disposition();var n=now.disposition();
                    check(n.aggression()==(p<5&&axis.equals("AGGRESSION")?expectedValue:d.aggression()),"aggression");
                    check(n.independence()==(p<5&&axis.equals("INDEPENDENCE")?expectedValue:d.independence()),"independence");
                    check(n.utilityFocus()==(p<5&&axis.equals("UTILITY_FOCUS")?expectedValue:d.utilityFocus()),"utilityFocus");
                }
            }
        }
        for(var direction:new String[]{"LOW","HIGH"}) {
        var patient=Gate4StyleInputs.vary(base,"PATIENCE_"+direction);
        for(int i=0;i<7;i++) {
            var a=base.setup().mapPool().get(i);var b=patient.setup().mapPool().get(i);
            check(a.players().equals(b.players()),"caller attributes/dispositions");
            check(a.tactics().plans().equals(b.tactics().plans()),"caller graphs");
            check(a.tactics().profiles().size()==2,"two participating callers");
            for(var side:Side.values()) {
                var old=a.tactics().profiles().get(side);var now=b.tactics().profiles().get(side);
                check(now.patience()==(direction.equals("HIGH")?.8:.2),"caller patience");
                check(old.tagPreferenceOrder().equals(now.tagPreferenceOrder())&&old.riskTolerance()==now.riskTolerance()
                    &&old.adaptability()==now.adaptability(),"other caller axes");
            }
        }
        }
        for(var role:new String[]{"ENTRY","SUPPORT"}) {
            var transformed=Gate4StyleInputs.vary(base,"ROLE_"+role);
            for(int i=0;i<7;i++) {
                var a=base.setup().mapPool().get(i);var b=transformed.setup().mapPool().get(i);
                check(a.players().equals(b.players()),"role players");
                check(a.tactics().profiles().equals(b.tactics().profiles()),"role caller");
                b.tactics().validate(b);
                for(int p=0;p<a.tactics().plans().size();p++) {
                    var old=a.tactics().plans().get(p);var now=b.tactics().plans().get(p);
                    check(old.id().equals(now.id())&&old.startPhaseId().equals(now.startPhaseId()),"graph identity");
                    for(int f=0;f<old.phases().size();f++) {
                        var before=old.phases().get(f);var after=now.phases().get(f);
                        check(before.transitions().equals(after.transitions()),"transitions");
                        check(before.definition().tags().equals(after.definition().tags()),"tags");
                        var oldSlots=before.definition().slots();var slots=after.definition().slots();
                        check(slots.get(0).role().equals(role.equals("ENTRY")?"Entry":"Support"),"active role");
                        check(oldSlots.get(0).zoneObjective().equals(slots.get(0).zoneObjective())
                            &&oldSlots.get(0).utilityObjective().equals(slots.get(0).utilityObjective()),"slot objective");
                        check(oldSlots.subList(1,5).equals(slots.subList(1,5)),"other slots");
                    }
                }
            }
        }
        try {Gate4StyleInputs.vary(base,"UNKNOWN");throw new AssertionError("unknown style accepted");}
        catch(IllegalArgumentException expected) { }
        System.out.println("STYLE_INPUT_ISOLATION_OK all seven maps, every phase, all independent axes");
    }
    /** Internal fail-closed fixture assertion. */
    private static void check(boolean ok,String message) {if(!ok)throw new AssertionError(message);}
}
