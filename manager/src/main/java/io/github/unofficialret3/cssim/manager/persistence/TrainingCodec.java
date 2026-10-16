package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.manager.development.DevelopmentService.CoachAssignment;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of training plans, concrete weekly orders and coach assignments. */
public final class TrainingCodec {
    /** Statics only. */
    private TrainingCodec() { }
    /** Encodes a slot plan.
     * @param p plan
     * @return JSON-ready object
     */
    public static Map<String,Object> encodePlan(TrainingPlan p) { return obj("week",p.week(),"allocations",p.allocations().stream().map(a->obj("category",a.category().name(),"slots",a.slots())).toList()); }
    /** Decodes a slot plan.
     * @param v parsed JSON
     * @return plan
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static TrainingPlan decodePlan(Object v) {
        var m=exact(v,"week","allocations");var list=new ArrayList<TrainingAllocation>();
        for(var a:list(m,"allocations")) { var x=exact(a,"category","slots");list.add(new TrainingAllocation(Category.valueOf(str(x,"category")),integer(x,"slots"))); }
        return new TrainingPlan(integer(m,"week"),list);
    }
    private static Map<String,Object> encodeTarget(TrainingTarget t) {
        return switch(t) {
            case AttributeTarget a -> obj("kind","ATTRIBUTE","player",a.player().value(),"value",a.attribute().name());
            case DispositionTarget d -> obj("kind","DISPOSITION","player",d.player().value(),"value",d.axis().name(),"target",d.target());
            case MapTarget m -> obj("kind","MAP","player",m.player().value(),"value",m.mapId());
        };
    }
    private static TrainingTarget decodeTarget(Object v) {
        if(!(v instanceof Map<?,?> probe))throw new IllegalArgumentException("Expected target object");
        return switch(String.valueOf(probe.get("kind"))) {
            case "ATTRIBUTE" -> { var m=exact(v,"kind","player","value");yield new AttributeTarget(new CareerPlayerId(str(m,"player")),AttributeKey.valueOf(str(m,"value"))); }
            case "DISPOSITION" -> { var m=exact(v,"kind","player","value","target");yield new DispositionTarget(new CareerPlayerId(str(m,"player")),DispositionAxis.valueOf(str(m,"value")),dbl(m,"target")); }
            case "MAP" -> { var m=exact(v,"kind","player","value");yield new MapTarget(new CareerPlayerId(str(m,"player")),str(m,"value")); }
            default -> throw new IllegalArgumentException("Unknown target kind");
        };
    }
    /** Encodes a concrete weekly order.
     * @param o order
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeOrder(WeeklyTrainingOrder o) { return obj("club",o.club().value(),"absoluteWeek",o.absoluteWeek(),"allocation",encodePlan(o.allocation()),"targets",o.targets().stream().map(TrainingCodec::encodeTarget).toList()); }
    /** Decodes a concrete weekly order.
     * @param v parsed JSON
     * @return order
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static WeeklyTrainingOrder decodeOrder(Object v) {
        var m=exact(v,"club","absoluteWeek","allocation","targets");var targets=new ArrayList<TrainingTarget>();for(var t:list(m,"targets"))targets.add(decodeTarget(t));
        return new WeeklyTrainingOrder(new ClubId(str(m,"club")),integer(m,"absoluteWeek"),decodePlan(m.get("allocation")),targets);
    }
    /** Encodes a coach assignment.
     * @param c assignment
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeCoach(CoachAssignment c) { return obj("club",c.club().value(),"quality",c.quality(),"specialty",c.specialty().map(Enum::name).orElse(null),"specialtyQuality",c.specialtyQuality()); }
    /** Decodes a coach assignment.
     * @param v parsed JSON
     * @return assignment
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static CoachAssignment decodeCoach(Object v) {
        var m=exact(v,"club","quality","specialty","specialtyQuality");
        return new CoachAssignment(new ClubId(str(m,"club")),dbl(m,"quality"),optStr(m,"specialty").map(Category::valueOf),dbl(m,"specialtyQuality"));
    }
}
