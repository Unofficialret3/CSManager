package io.github.unofficialret3.cssim.manager.training;

import io.github.unofficialret3.cssim.manager.development.DevelopmentState;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;

/** Deterministic weekly planning using only the training club's own player values. */
public final class AiTrainingPlanner {
    /** Restricts construction because planning has no mutable runtime state. */
    private AiTrainingPlanner() { }

    /** Allocates three attribute slots, one map slot and one recovery slot to the entire club.
     * Attribute ties use {@link AttributeKey} order; map ties use the supplied content pool order.
     * Knowledge is looked up by map identity, independently of the knowledge storage order.
     * @param world current career world
     * @param development canonical development values
     * @param club club whose own training roster is planned
     * @param localWeek week in the four-week season
     * @param absoluteWeek positive career week
     * @param mapIds seven loaded map identities in content order
     * @return complete validated order in sorted player order
     * @throws NullPointerException if an argument or pool entry is null
     * @throws IllegalArgumentException if the club, development membership, map pool or calendar is invalid
     */
    public static WeeklyTrainingOrder plan(WorldState world, DevelopmentState development, ClubId club,
                                           int localWeek, int absoluteWeek, List<String> mapIds) {
        Objects.requireNonNull(world);Objects.requireNonNull(development);mapIds=List.copyOf(mapIds);
        if(mapIds.size()!=7||mapIds.stream().distinct().count()!=7||!development.mapIds().containsAll(mapIds))
            throw new IllegalArgumentException("AI training requires the complete known map pool");
        var allocation=new TrainingPlan(localWeek,List.of(new TrainingAllocation(Category.ATTRIBUTE,3),
                new TrainingAllocation(Category.MAP_KNOWLEDGE,1),new TrainingAllocation(Category.RECOVERY,1)));
        var targets=new ArrayList<TrainingTarget>();
        for(var id:world.club(club).registeredRoster().stream().sorted().toList()) {
            var a=world.player(id).attributes();
            double[] values={a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure()};
            int weakest=0;for(int i=1;i<values.length;i++)if(values[i]<values[weakest])weakest=i;
            targets.add(new AttributeTarget(id,AttributeKey.values()[weakest]));
            var knowledge=development.player(id).mapKnowledge();String map=mapIds.getFirst();
            for(String candidate:mapIds)if(knowledge.get(development.mapIds().indexOf(candidate))<knowledge.get(development.mapIds().indexOf(map)))map=candidate;
            targets.add(new MapTarget(id,map));
        }
        var order=new WeeklyTrainingOrder(club,absoluteWeek,allocation,targets);order.validate(world,mapIds);return order;
    }
}
