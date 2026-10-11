package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.training.WeeklyTrainingOrder;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;

/** Pure disposition coaching and map learning, independent of match RNG and match effects. */
public final class PreferenceDevelopment {
    /** Internal constructor keeps calculation stateless. */
    private PreferenceDevelopment() { }

    /** Result of preference development, retaining untrained axes and maps.
     * @param disposition updated match preferences
     * @param mapKnowledge updated knowledge in the supplied pool order
     * @param dispositionZeroProgress whether the booked disposition coaching made no change
     */
    public record Result(Disposition disposition, List<Double> mapKnowledge, boolean dispositionZeroProgress) {
        /** Copies the knowledge values.
         * @throws NullPointerException if a component or knowledge value is null
         * @throws IllegalArgumentException if map dimensions or values are invalid
         */
        public Result {
            Objects.requireNonNull(disposition); mapKnowledge=List.copyOf(mapKnowledge);
            if(mapKnowledge.size()!=7) throw new IllegalArgumentException("Expected seven knowledge values");
            mapKnowledge.forEach(DevelopmentFactors::bounded);
        }
    }

    /** Develops the player's selected axis and map using week-start age, personality and wellbeing.
     * @param player immutable career values
     * @param development matching player's generation and knowledge data
     * @param order frozen club order; unlisted players receive no targeted training
     * @param mapIds loaded seven-map pool in knowledge order
     * @param worldSeed career seed
     * @param rules validated versioned coefficients
     * @param dispositionCoach positive coaching multiplier for disposition
     * @param mapCoach positive coaching multiplier for map knowledge
     * @return immutable new preferences and knowledge
     * @throws NullPointerException if an object argument or map entry is null
     * @throws IllegalArgumentException if identities, pool, targets or factors are invalid
     */
    public static Result apply(CareerPlayer player, PlayerDevelopment development, WeeklyTrainingOrder order,
                               List<String> mapIds, long worldSeed, DevelopmentRules rules,
                               double dispositionCoach, double mapCoach) {
        Objects.requireNonNull(player); Objects.requireNonNull(development); Objects.requireNonNull(order);
        Objects.requireNonNull(rules); mapIds=List.copyOf(mapIds);
        if (!player.id().equals(development.id()) || mapIds.size()!=7 || mapIds.stream().distinct().count()!=7)
            throw new IllegalArgumentException("Invalid preference identities or map pool");
        int age=development.ageAt(order.absoluteWeek());
        DevelopmentFactors.training(age,player.personality(),development.load(),development.morale(),dispositionCoach,rules);
        DevelopmentFactors.training(age,player.personality(),development.load(),development.morale(),mapCoach,rules);
        DispositionTarget chosenAxis=null; MapTarget chosenMap=null;
        for(var target:order.targets()) {
            if(!target.player().equals(player.id())) continue;
            if(target instanceof DispositionTarget axis) {
                if(chosenAxis!=null || order.allocation().slotsFor(Category.DISPOSITION)==0)
                    throw new IllegalArgumentException("Ambiguous or unbooked disposition target");
                chosenAxis=axis;
            } else if(target instanceof MapTarget map) {
                if(chosenMap!=null || order.allocation().slotsFor(Category.MAP_KNOWLEDGE)==0 || !mapIds.contains(map.mapId()))
                    throw new IllegalArgumentException("Ambiguous, unbooked or foreign map target");
                chosenMap=map;
            }
        }
        double[] axes={player.disposition().aggression(),player.disposition().independence(),player.disposition().utilityFocus()};
        boolean zero=false;
        if(chosenAxis!=null) {
            int i=chosenAxis.axis().ordinal(); double before=axes[i];
            String entity=order.absoluteWeek()+"/"+player.id().value()+"/"+chosenAxis.axis().name();
            double u=new Random(SeedDerivation.derive(worldSeed,"development-disposition-v1",entity)).nextDouble();
            axes[i]=disposition(before,chosenAxis.target(),age,player.personality(),development.load(),development.morale(),
                    order.allocation().slotsFor(Category.DISPOSITION),dispositionCoach,u,rules);
            zero=axes[i]==before;
        }
        var knowledge=new ArrayList<>(development.mapKnowledge());
        if(chosenMap!=null) {
            int i=mapIds.indexOf(chosenMap.mapId());
            knowledge.set(i,mapKnowledge(knowledge.get(i),age,player.personality(),development.load(),development.morale(),
                    order.allocation().slotsFor(Category.MAP_KNOWLEDGE),mapCoach,rules));
        }
        return new Result(new Disposition(axes[0],axes[1],axes[2]),knowledge,zero);
    }

    /** Internal explicit-quantile seam verifies failure threshold and bounded signed movement. */
    static double disposition(double current, double target, int age, Personality personality, double load,
                              double morale, int slots, double coach, double u, DevelopmentRules rules) {
        DevelopmentFactors.slots(slots);
        if(!Double.isFinite(current)||Math.abs(current)>1||!Double.isFinite(target)||Math.abs(target)>1
                ||!Double.isFinite(u)||u<0||u>=1) throw new IllegalArgumentException("Invalid preference or quantile");
        double factor=DevelopmentFactors.training(age,personality,load,morale,coach,rules);
        if(u<rules.dispositionZeroThreshold()) return current;
        double step=Math.min(Math.abs(target-current),rules.dispositionRate()*slots*factor);
        return Math.clamp(current+Math.copySign(step,target-current),-1,1);
    }
    /** Internal map formula is deterministic and credits only the selected map. */
    static double mapKnowledge(double current,int age,Personality personality,double load,double morale,
                               int slots,double coach,DevelopmentRules rules) {
        DevelopmentFactors.bounded(current); DevelopmentFactors.slots(slots);
        return Math.clamp(current+rules.mapRate()*slots*DevelopmentFactors.training(age,personality,load,morale,coach,rules)
                *(1-current/rules.valueMaximum()),0,rules.valueMaximum());
    }
    /** Internal wellbeing settlement caps practice load but counts all valid official outcomes for morale. */
    static double load(double current,int series,int trainingSlots,int recoverySlots,int unusedSlots,DevelopmentRules rules) {
        DevelopmentFactors.bounded(current); DevelopmentFactors.slots(trainingSlots);
        DevelopmentFactors.slots(recoverySlots); DevelopmentFactors.slots(unusedSlots);
        if(series<0 || trainingSlots+recoverySlots+unusedSlots!=5) throw new IllegalArgumentException("Invalid activity allocation");
        return Math.clamp(current+rules.seriesLoad()*Math.min(rules.maximumPracticeSeries(),series)
                +rules.trainingSlotLoad()*trainingSlots-rules.recoveryLoad()*recoverySlots-rules.unusedSlotRecovery()*unusedSlots,
                0,rules.valueMaximum());
    }
    /** Internal morale settlement depends on newly settled load, affecting training only next week. */
    static double morale(double current,int wins,int losses,int recoverySlots,double loadAfter,DevelopmentRules rules) {
        DevelopmentFactors.bounded(current); DevelopmentFactors.bounded(loadAfter); DevelopmentFactors.slots(recoverySlots);
        if(wins<0||losses<0) throw new IllegalArgumentException("Negative official outcomes");
        return Math.clamp(current+rules.winMorale()*wins-rules.lossMorale()*losses+rules.recoveryMorale()*recoverySlots
                -(loadAfter>rules.highLoadThreshold()?rules.highLoadMoralePenalty():0),0,rules.valueMaximum());
    }
}
