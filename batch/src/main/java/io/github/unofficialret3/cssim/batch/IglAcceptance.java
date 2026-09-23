package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.stream.IntStream;

/** Reproducible pre-J experiments through the production engine; no decision logic lives in this runner. */
public final class IglAcceptance {
    private IglAcceptance() { }
    /** Runs a paired, ordered experiment matrix, parallelizing independent rounds only.
     * @param args output directory, samples per arm, first seed, optional map and optional arm prefix
     * @throws IOException if inputs/output cannot be read/written
     * @throws IllegalArgumentException for invalid arguments or existing output
     */
    public static void main(String[] args) throws IOException {
        if(args.length<3) throw new IllegalArgumentException("Usage: IglAcceptance OUT N SEED [MAP] [ARM_PREFIX]");
        Path out=Path.of(args[0]);int n=Integer.parseInt(args[1]);long seed=Long.parseLong(args[2]);
        if(n<2 || Files.exists(out)) throw new IllegalArgumentException("Need N >= 2 and a fresh output directory");
        Files.createDirectories(out);
        var maps=args.length>3 ? List.of(args[3]) : List.of("arena_01","control_01","data/maps/Map1.json");
        var arms=new ArrayList<>(List.of("style-fast","style-slow","cost-off","cost-on","utility-good-50","utility-good-90","utility-poor-50","utility-poor-90","discipline-50","discipline-90"));
        for(int leadership=50;leadership<=90;leadership+=5) arms.add("quality-"+leadership);
        if(args.length>4) arms.removeIf(arm -> !arm.startsWith(args[4]));
        for(String map:maps) for(String arm:arms) {
            var scenario=scenario(map,arm);
            long familyOffset=arm.startsWith("style")?0:arm.startsWith("cost")?10_000:
                    arm.startsWith("utility")?20_000:arm.startsWith("discipline")?30_000:40_000;
            var rows=IntStream.range(0,n).parallel().mapToObj(i -> sample(scenario,arm,seed+familyOffset+i)).toList();
            Path destination=out.resolve(Path.of(map).getFileName().toString().replace(".json","")+"-"+arm+".csv");
            Files.writeString(destination,"seed,arm,map,winner,duration_s,contact_s,opening_s,plant_s,selected_t,selected_ct,igl_kills,igl_damage,throws,enemy_blinds,friendly_blinds,self_blinds,calls,release_tick,fallbacks,infeasible,delayed,declined,request_throws,request_effects,throw_detail,event_hash\n"+String.join("",rows));
            System.out.println(destination+" "+n+" rounds");
        }
    }
    /** Builds controlled fixtures; historical no-IGL calibration rosters remain separate. */
    private static Scenario scenario(String mapName,String arm) {
        var map=Inputs.map(mapName);
        List<GameplanPlan> plans=new ArrayList<>(TacticsJson.load(Path.of("data/tactics/phase-plans"),map,Inputs.roles()));
        plans.addAll(TacticsJson.load(Path.of("data/tactic-experiments"),map,Inputs.roles()));
        var wanted=arm.startsWith("style") ? List.of("hit-a","default-a","stack-a")
                : arm.startsWith("utility-poor") ? List.of("hit-a","poor-cover-a")
                : arm.startsWith("utility") || arm.startsWith("discipline") ? List.of("hit-a","cover-a")
                : arm.startsWith("quality") ? List.of("hit-a","stack-a","stack-b") : List.of("hit-a","stack-a");
        plans=plans.stream().filter(p -> wanted.contains(p.id())).toList();
        return new Scenario(roster(true,arm),roster(false,arm),map,Inputs.weapons(""),"ak_47",Side.T,Inputs.aiWeights(""),List.of(),plans);
    }
    /** Changes only the declared axis; roster identities/other skills stay fixed. */
    private static Roster roster(boolean teamA,String arm) {
        var source=Inputs.roster("",teamA);var members=new ArrayList<Roster.Member>();
        for(int i=0;i<5;i++) {
            double leadership=!teamA && arm.startsWith("quality") ? Double.parseDouble(arm.substring(8)) : 80;
            double consistency=!teamA && arm.startsWith("utility") ? Double.parseDouble(arm.substring(arm.lastIndexOf('-')+1)) : 80;
            double discipline=!teamA && arm.startsWith("discipline") ? Double.parseDouble(arm.substring(arm.lastIndexOf('-')+1)) : 80;
            var profile=teamA && arm.equals("style-fast") ? new IglProfile(List.of(TacticArchetype.RUSH,TacticArchetype.FAST_TEMPO),0.8,0.5)
                    : teamA && arm.equals("style-slow") ? new IglProfile(List.of(TacticArchetype.DEFAULT,TacticArchetype.SLOW_TEMPO,TacticArchetype.MID_CONTROL),-0.2,0.5) : IglProfile.NEUTRAL;
            members.add(new Roster.Member(source.players().get(i).name(),new Attributes(80,80,80,80,80,consistency,80,discipline,leadership),
                    Disposition.NEUTRAL,"","",profile));
        }
        return new Roster(source.name(),members,members.getFirst().name());
    }
    /** One round, with no shared mutable state between samples. */
    private static String sample(Scenario scenario,String arm,long seed) {
        var base=scenario.toRoundSetup();var config=base.tactics();
        if(arm.startsWith("quality")) config=new RoundTactics(config.plans(),config.profiles(),
                Optional.of(new SiteCommitmentTendency(Side.T,base.map().mapId(),4,0.75,3)),config.roles());
        var players=base.players();
        if(arm.startsWith("cost")) {
            config=new RoundTactics(config.plans(),Map.of(),Optional.empty(),config.roles());
            if(arm.equals("cost-off")) players=players.stream().map(p -> new RoundSetup.PlayerSetup(p.id(),p.side(),p.spawn(),p.attributes(),p.disposition(),p.isDesignatedIgl() && p.side()==Side.CT)).toList();
        }
        var setup=new RoundSetup(base.map(),base.weapon(),players,base.roleAssignments(),base.aiWeights(),base.gameplanZoneObjectives(),config);
        var engine=new Engine(setup,seed);engine.advanceToNextDecisionPoint();engine.submit(new Acknowledge());engine.advanceToNextDecisionPoint();
        engine.submit(Side.T,arm.startsWith("cost") ? GameplanChoice.select("hit-a") : new Acknowledge());
        engine.submit(Side.CT,arm.startsWith("cost") ? GameplanChoice.select("stack-a") : new Acknowledge());
        while(!engine.isFinished()) engine.advanceOneTick();
        var stream=engine.state().eventStream();var stats=Statistics.analyze(0,seed,scenario,stream);
        double contact=-1,opening=-1,plant=-1;int throwsCount=0,enemy=0,friendly=0,self=0,calls=0,release=-1,fallback=0,infeasible=0,delayed=0,declined=0;
        String tChoice="",ctChoice="";
        int requestThrows=0,requestEffects=0;
        var throwDetail=new ArrayList<String>();
        Side measuredSide=arm.startsWith("utility") || arm.startsWith("discipline") ? Side.CT : Side.T;
        for(var event:stream.events()) {
            if(event instanceof CombatActivity c && c.kind()==CombatActivity.Kind.ACQUIRED && contact<0) contact=c.tickIndex()*0.1+c.offsetMs()/1000;
            if(event instanceof Kill k && opening<0) opening=k.tickIndex()*0.1;
            if(event instanceof BombPlanted p) plant=p.tickIndex()*0.1;
            if(event instanceof UtilityThrown u) {
                throwsCount++;
                throwDetail.add(u.tickIndex()+":"+u.thrower().value()+":"+u.kind()+":"+scenario.map().cellAt(u.target().x(),u.target().y()).zoneId());
            }
            if(event instanceof PlayerBlinded p) {
                if(p.thrower().equals(p.victim())) self++;
                else if((p.thrower().value()<=5)==(p.victim().value()<=5)) friendly++;
                else enemy++;
            }
            if(event instanceof TacticEvent t) {
                if(t.kind()==TacticEvent.Kind.UTILITY_THROWN)requestThrows++;
                if(t.kind()==TacticEvent.Kind.UTILITY_EFFECT)requestEffects++;
                if(t.kind()==TacticEvent.Kind.SELECTED) { if(t.side()==Side.T)tChoice=t.detail().split(" ")[0];else ctChoice=t.detail().split(" ")[0]; }
                if(t.kind()==TacticEvent.Kind.CALL_DELIVERED) { calls++;if(t.side()==measuredSide)release=t.tickIndex();if(t.detail().equals("fallback"))fallback++; }
                if(t.kind()==TacticEvent.Kind.UTILITY_INFEASIBLE || t.kind()==TacticEvent.Kind.UTILITY_NO_INVENTORY) infeasible++;
                if(t.kind()==TacticEvent.Kind.UTILITY_DELAYED) delayed++;
                if(t.kind()==TacticEvent.Kind.UTILITY_DECLINED) declined++;
            }
        }
        var igl=stats.players().get(arm.startsWith("quality") || measuredSide==Side.CT ? 5 : 0);
        return Csv.row(List.of(seed,arm,scenario.map().mapId().value(),stats.winner(),stats.ticks()*0.1,contact,opening,plant,tChoice,ctChoice,
                igl.kills(),igl.damage(),throwsCount,enemy,friendly,self,calls,release,fallback,infeasible,delayed,declined,requestThrows,requestEffects,String.join(";",throwDetail),stream.contentHash()));
    }
}
