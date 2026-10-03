package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.tactics.*;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

/** Experiment-only input contrasts; no simulator policy or runtime changes. */
public final class Gate4StyleInputs {
    /** Static input transformer only. */
    private Gate4StyleInputs() { }

    /** Copies only a declared disposition, caller patience or active slot-zero role axis.
     * @param inputs accepted active-pool content
     * @param style BASELINE, one disposition axis LOW/HIGH, PATIENCE_LOW/HIGH or ROLE_ENTRY/SUPPORT
     * @return validated inputs with remaining fields preserved
     * @throws NullPointerException if inputs or style is null
     * @throws IllegalArgumentException if style is undeclared, callers are missing or graphs are invalid
     */
    public static MatchInputs vary(MatchInputs inputs,String style) {
        Objects.requireNonNull(inputs);Objects.requireNonNull(style);
        var allowed=List.of("BASELINE","AGGRESSION_LOW","AGGRESSION_HIGH","INDEPENDENCE_LOW",
            "INDEPENDENCE_HIGH","UTILITY_FOCUS_LOW","UTILITY_FOCUS_HIGH","PATIENCE_LOW",
            "PATIENCE_HIGH","ROLE_ENTRY","ROLE_SUPPORT");
        if(!allowed.contains(style))throw new IllegalArgumentException("Undeclared style: "+style);
        if(style.equals("BASELINE"))return inputs;
        var setup=inputs.setup();var maps=new ArrayList<RoundSetup>();
        for(var map:setup.mapPool()) {
            var players=map.players();var tactics=map.tactics();
            if(style.startsWith("PATIENCE_")) {
                var profiles=new EnumMap<Side,IglProfile>(Side.class);
                for(var side:Side.values()) {
                    var old=tactics.profiles().get(side);
                    if(old==null)throw new IllegalArgumentException("Missing participating caller for "+side);
                    profiles.put(side,new IglProfile(old.tagPreferenceOrder(),old.riskTolerance(),
                        old.adaptability(),style.endsWith("HIGH")?.8:.2));
                }
                tactics=new RoundTactics(tactics.plans(),profiles,tactics.tendency(),tactics.roles());
            } else if(style.startsWith("ROLE_")) {
                String role=style.equals("ROLE_ENTRY")?"Entry":"Support";
                tactics.roles().require(role);var plans=new ArrayList<GameplanPlan>();
                for(var plan:tactics.plans()) {
                    var phases=new ArrayList<GameplanPhase>();
                    for(var phase:plan.phases()) {
                        var d=phase.definition();var slots=new ArrayList<>(d.slots());var old=slots.get(0);
                        slots.set(0,new GameplanSlot(role,old.zoneObjective(),old.utilityObjective()));
                        var definition=new GameplanDefinition(d.id(),d.revision()+"-gate4-"+style,d.mapId(),
                            d.side(),d.displayName(),d.tags(),slots);
                        phases.add(new GameplanPhase(phase.id(),definition,phase.transitions()));
                    }
                    plans.add(new GameplanPlan(plan.id(),plan.revision()+"-gate4-"+style,plan.mapId(),
                        plan.side(),plan.displayName(),phases,plan.startPhaseId()));
                }
                tactics=new RoundTactics(plans,tactics.profiles(),tactics.tendency(),tactics.roles());
            } else {
                double value=style.endsWith("HIGH")?.8:-.8;
                players=players.stream().map(p -> {
                    if(!setup.teamA().players().contains(p.id()))return p;
                    var old=p.disposition();var d=new Disposition(
                        style.startsWith("AGGRESSION_")?value:old.aggression(),
                        style.startsWith("INDEPENDENCE_")?value:old.independence(),
                        style.startsWith("UTILITY_FOCUS_")?value:old.utilityFocus());
                    return new RoundSetup.PlayerSetup(p.id(),p.side(),p.spawn(),p.attributes(),d,p.isDesignatedIgl());
                }).toList();
            }
            var changed=new RoundSetup(map.map(),map.weapon(),players,map.roleAssignments(),map.aiWeights(),
                map.gameplanZoneObjectives(),tactics);
            tactics.validate(changed);maps.add(changed);
        }
        return inputs.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),maps,setup.format()));
    }
}
