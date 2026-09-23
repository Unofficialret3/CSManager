package io.github.unofficialret3.cssim.engine.tactics;
/** Releases only after a current request's actual smoke bloom or flash detonation.
 * @param slotIndex designated thrower slot
 */
public record UtilityEffectReady(int slotIndex) implements CallPredicate {
    /** Validates the fixed five-player slot.
     * @throws IllegalArgumentException if out of bounds
     */
    public UtilityEffectReady { if(slotIndex<0 || slotIndex>=5) throw new IllegalArgumentException("Invalid slot"); }
    @Override public TriState evaluate(RestrictedRoundView view, GameplanAssignment assignment) {
        var id=assignment.playerBySlot().get(slotIndex);
        return view.utilityReadiness().stream().anyMatch(r -> r.thrower().equals(id) && r.stage()==ReadinessStage.BLOOMED_OR_DETONATED) ? TriState.TRUE : TriState.FALSE;
    }
}
