import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.MovementState;
import java.util.List;
import java.util.Optional;

/** Hand-counted aggregate fixture; does not duplicate sight computation. */
public final class Gate4SightAggregateTest {
    /** Static fixture entry point only. */
    private Gate4SightAggregateTest() { }
    /**
     * Requires one overlapping smoke direction and one exposed stopping interval.
     * @param args unused
     */
    public static void main(String[] args) {
        var t = new PlayerId(0); var ct = new PlayerId(5);
        var aggregate = new Gate4SightBatch.Aggregate(0, 0, 10);
        aggregate.accept(new DynamicSightObservation(10,
                List.of(new DynamicSightObservation.Actor(t, Side.T, MovementState.JUST_STOPPED),
                        new DynamicSightObservation.Actor(ct, Side.CT, MovementState.STANDING)),
                List.of(new DynamicSightObservation.DirectedSight(t, ct, false, true, List.of(0, 1), false),
                        new DynamicSightObservation.DirectedSight(ct, t, true, true, List.of(), false)),
                Optional.empty()));
        var result = aggregate.row();
        var players = (List<?>) result.get("players");
        var first = (java.util.Map<?, ?>) players.get(0);
        require(result.get("ticks").equals(1L));
        require(first.get("exposedJustStoppedTicks").equals(1L));
        require(first.get("smokeOccludedPairTicks").equals(1L));
        require(((List<?>) result.get("smokes")).size() == 2);
        try {
            aggregate.accept(new DynamicSightObservation(12, List.of(), List.of(), Optional.empty()));
            throw new AssertionError("Accepted skipped tick");
        } catch (IllegalArgumentException expected) { }
        System.out.println("Sight aggregate fixture passed");
    }
    /** Internal fixture failure makes the command fail. */
    private static void require(boolean condition) { if (!condition) throw new AssertionError(); }
}
