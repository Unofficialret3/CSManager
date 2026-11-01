package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Development-only acceptance harness; hypothetical practice inputs never create official matches or wins. */
public final class DevelopmentRunner {
    /** Internal utility constructor prevents stateful runners. */
    private DevelopmentRunner() { }
    /** Internal map labels describe harness knowledge dimensions, never production map effects. */
    private static final List<String> MAPS=List.of("harness-map-1","harness-map-2","harness-map-3","harness-map-4","harness-map-5","harness-map-6","harness-map-7");

    /** One unrounded weekly observation after applying the actual pure calculators.
     * @param week absolute input week
     * @param ageBefore age when training starts
     * @param ageAfter age at next week's start
     * @param changes raw calculator changes; hard-cap comparisons separately clamp the resulting attributes
     * @param attributes resulting ten skills in canonical order
     * @param disposition resulting aggression, independence and utility focus
     * @param mapKnowledge seven resulting map knowledge dimensions
     * @param load next week's load
     * @param morale next week's morale; no hypothetical wins or losses are credited
     * @param attributeZeroProgress whether all raw training and practice gains are zero
     * @param dispositionZeroProgress whether booked coaching made no change
     */
    public record Sample(int week,int ageBefore,int ageAfter,List<AttributeChange> changes,
                         List<Double> attributes,List<Double> disposition,List<Double> mapKnowledge,
                         double load,double morale,boolean attributeZeroProgress,boolean dispositionZeroProgress) {
        /** Copies all observation lists.
         * @throws NullPointerException if a list or element is null
         */
        public Sample {changes=List.copyOf(changes);attributes=List.copyOf(attributes);disposition=List.copyOf(disposition);mapKnowledge=List.copyOf(mapKnowledge);}
    }

    /** A controlled harness profile, starting from one real generated career identity.
     * @param profile stable comparison name
     * @param initial generated career data with explicitly exported harness overrides
     * @param targets soft references; only the named target comparison overrides generated targets
     * @param practiceInput hypothetical 0, 1 or 3 series per week, never official participation
     * @param training whether the 2/1/1/1 attribute/disposition/map/recovery allocation is booked
     * @param coachFactor multiplier supplied to the real calculators
     * @param hardCap whether the harness-only comparison clamps skills to targets
     * @param samples ascending weekly observations
     */
    public record Trajectory(String profile,CareerPlayer initial,List<Double> targets,int practiceInput,
                             boolean training,double coachFactor,boolean hardCap,List<Sample> samples) {
        /** Copies targets and the trajectory.
         * @throws NullPointerException if a required value or element is null
         */
        public Trajectory {Objects.requireNonNull(profile);Objects.requireNonNull(initial);targets=List.copyOf(targets);samples=List.copyOf(samples);}
    }

    /** Canonical development-only evidence, containing no tournament or match results.
     * @param seed career world seed
     * @param weeks number of simulated weeks
     * @param rulesHash actual calculator coefficient digest
     * @param rules complete frozen coefficient card
     * @param trajectories controlled profiles in stable order
     */
    public record Run(long seed,int weeks,String rulesHash,DevelopmentRules rules,List<Trajectory> trajectories) {
        /** Copies profile observations.
         * @throws NullPointerException if rules, digest, trajectories or an element is null
         */
        public Run {Objects.requireNonNull(rulesHash);Objects.requireNonNull(rules);trajectories=List.copyOf(trajectories);}
        /** Serializes complete unrounded input/output evidence with stable field and profile order.
         * @return canonical JSON, excluding timing and process data
         */
        public String canonicalJson() {
            return JsonWriter.write(object("schemaVersion",1,"kind","harness-only development; practice inputs are hypothetical, no official results",
                    "seed",Long.toString(seed),"weeks",weeks,"rulesHash",rulesHash,"rules",JsonParser.parse(DevelopmentRulesJson.write(rules)),
                    "mapIds",MAPS,"attributeKeys",DevelopmentRules.ATTRIBUTE_KEYS,"targetGenerationDomain","development-target-v1",
                    "trajectories",trajectories.stream().map(t->object("profile",t.profile(),"careerId",t.initial().id().value(),"name",t.initial().name(),
                        "initialAge",t.initial().age(),"initialAttributes",values(t.initial().attributes()),"initialDisposition",axes(t.initial().disposition()),
                        "personality",List.of(t.initial().personality().determination(),t.initial().personality().professionalism(),t.initial().personality().ambition()),
                        "targets",t.targets(),"practiceInput",t.practiceInput(),"training",t.training(),"coachFactor",t.coachFactor(),"hardCapHarnessOnly",t.hardCap(),
                        "allocation",t.training()?List.of(2,1,1,1):List.of(0,0,0,0),"targetAttribute","AIM","targetAxis","AGGRESSION","targetDisposition",1,
                        "targetMap",MAPS.getFirst(),"samples",t.samples().stream().map(s->object("week",s.week(),"ageBefore",s.ageBefore(),"ageAfter",s.ageAfter(),
                            "changes",s.changes().stream().map(a->object("attribute",a.attribute().name(),"before",a.before(),"training",a.training(),"practice",a.practice(),"decline",a.decline(),"after",a.after())).toList(),
                            "attributes",s.attributes(),"disposition",s.disposition(),"mapKnowledge",s.mapKnowledge(),"load",s.load(),"morale",s.morale(),
                            "attributeZeroProgress",s.attributeZeroProgress(),"dispositionZeroProgress",s.dispositionZeroProgress())).toList())).toList()));
        }
    }

    /** Runs ten controlled profiles using actual manager attribute and preference calculators.
     * The first generated career player and its domain-separated soft targets are reused.
     * Personality, old-age and target/cap overrides are explicit harness inputs. No coordinator,
     * completed series, ranking, money or match RNG participates.
     * @param seed career world seed
     * @param weeks positive duration, bounded to 520 weeks for this acceptance harness
     * @param rules actual validated calculator rules
     * @return immutable canonical trajectories
     * @throws NullPointerException if rules is null
     * @throws IllegalArgumentException if duration is outside [1,520]
     * @throws IOException if bundled world generation rules cannot be read
     */
    public static Run run(long seed,int weeks,DevelopmentRules rules) throws IOException {
        Objects.requireNonNull(rules);if(weeks<1||weeks>520)throw new IllegalArgumentException("Harness weeks must be in [1,520]");
        var world=WorldGenerator.generate(seed,PrototypeRulesJson.bundled());var player=world.players().getFirst();
        var development=DevelopmentState.initial(world,seed,MAPS,rules).player(player.id());
        var result=new ArrayList<Trajectory>();
        for(int practice:new int[]{0,1,3})result.add(simulate("practice-"+practice,player,development,practice,true,1,false,weeks,seed,rules));
        result.add(simulate("untrained",player,development,0,false,1,false,weeks,seed,rules));
        for(int trait:new int[]{0,100}) {
            var changed=new CareerPlayer(player.id(),player.name(),player.age(),player.attributes(),player.disposition(),new Personality(trait,trait,player.personality().ambition()),player.iglProfile()).namedLike(player);
            result.add(simulate(trait==0?"personality-low":"personality-high",changed,development,0,true,1,false,weeks,seed,rules));
        }
        result.add(simulate("coach-boost",player,development,0,true,1.25,false,weeks,seed,rules));
        var equalTarget=new ArrayList<>(development.targets());equalTarget.set(0,player.attributes().aim());
        var soft=new PlayerDevelopment(player.id(),player.age(),1,equalTarget,development.mapKnowledge(),development.load(),development.morale());
        result.add(simulate("soft-target",player,soft,0,true,1,false,weeks,seed,rules));
        result.add(simulate("hard-cap-comparison",player,soft,0,true,1,true,weeks,seed,rules));
        var old=new CareerPlayer(player.id(),player.name(),29,player.attributes(),player.disposition(),player.personality(),player.iglProfile()).namedLike(player);
        var oldDevelopment=new PlayerDevelopment(player.id(),29,1,development.targets(),development.mapKnowledge(),development.load(),development.morale());
        result.add(simulate("old-age-decline",old,oldDevelopment,0,true,1,false,weeks,seed,rules));
        return new Run(seed,weeks,rules.contentHash(),rules,result);
    }

    /** Internal loop keeps the harness's hypothetical practice out of official result settlement. */
    private static Trajectory simulate(String name,CareerPlayer initial,PlayerDevelopment reference,int practice,
                                       boolean training,double coach,boolean hardCap,int weeks,long seed,DevelopmentRules rules) {
        var player=initial;var development=reference;var samples=new ArrayList<Sample>();
        for(int week=1;week<=weeks;week++) {
            var allocation=new TrainingPlan((week-1)%4+1,training?List.of(new TrainingAllocation(Category.ATTRIBUTE,2),new TrainingAllocation(Category.DISPOSITION,1),new TrainingAllocation(Category.MAP_KNOWLEDGE,1),new TrainingAllocation(Category.RECOVERY,1)):List.of());
            var targets=training?List.<TrainingTarget>of(new AttributeTarget(player.id(),AttributeKey.AIM),new DispositionTarget(player.id(),Disposition.DispositionAxis.AGGRESSION,1),new MapTarget(player.id(),MAPS.getFirst())):List.<TrainingTarget>of();
            var order=new WeeklyTrainingOrder(new ClubId("harness-club"),week,allocation,targets);
            var changes=AttributeDevelopment.apply(player,development,order,practice,seed,rules,coach);
            var preferences=PreferenceDevelopment.apply(player,development,order,MAPS,seed,rules,coach,coach);
            var attributes=new ArrayList<Double>();for(int i=0;i<changes.size();i++)attributes.add(hardCap?Math.min(changes.get(i).after(),reference.targets().get(i)):changes.get(i).after());
            double load=PreferenceDevelopment.load(development.load(),practice,training?4:0,training?1:0,training?0:5,rules);
            double morale=PreferenceDevelopment.morale(development.morale(),0,0,training?1:0,load,rules);
            samples.add(new Sample(week,reference.ageAt(week),reference.ageAt(week+1),changes,attributes,axes(preferences.disposition()),preferences.mapKnowledge(),load,morale,
                    changes.stream().allMatch(a->a.training()==0&&a.practice()==0),preferences.dispositionZeroProgress()));
            player=new CareerPlayer(player.id(),player.name(),reference.ageAt(week+1),attributes(attributes),preferences.disposition(),player.personality(),player.iglProfile()).namedLike(player);
            development=new PlayerDevelopment(player.id(),reference.startAge(),reference.startWeek(),reference.targets(),preferences.mapKnowledge(),load,morale);
        }
        return new Trajectory(name,initial,reference.targets(),practice,training,coach,hardCap,samples);
    }

    /** Writes one deterministic JSON file per seed into a fresh directory.
     * @param args paired --seeds, --weeks and required --out options
     * @throws IOException if rules are unavailable, output exists or writing fails
     * @throws IllegalArgumentException if options, seeds or duration are invalid
     * @throws NullPointerException if args or an option is null
     */
    public static void main(String[] args) throws IOException {
        Objects.requireNonNull(args);var options=new LinkedHashMap<String,String>();
        for(int i=0;i<args.length;i+=2)if(i+1>=args.length||!List.of("--seeds","--weeks","--out").contains(args[i])||options.put(args[i],args[i+1])!=null)
            throw new IllegalArgumentException("Usage: --seeds 7,42,99 --weeks 520 --out DIRECTORY");
        if(!options.containsKey("--out"))throw new IllegalArgumentException("--out is required");
        var seeds=Arrays.stream(options.getOrDefault("--seeds","7,42,99").split(",",-1)).map(Long::parseLong).toList();
        if(seeds.stream().distinct().count()!=seeds.size())throw new IllegalArgumentException("Duplicate seeds");
        int weeks=Integer.parseInt(options.getOrDefault("--weeks","520"));if(weeks<1||weeks>520)throw new IllegalArgumentException("Harness weeks must be in [1,520]");
        Path output=Path.of(options.get("--out")).toAbsolutePath();if(Files.exists(output))throw new IOException("Output already exists: "+output);
        var rules=DevelopmentRulesJson.bundled();Files.createDirectories(output.getParent());Files.createDirectory(output);
        for(long seed:seeds)Files.writeString(output.resolve("seed-"+seed+".json"),run(seed,weeks,rules).canonicalJson()+"\n");
        System.out.println("Harness-only development: "+seeds.size()+" seeds × "+weeks+" weeks; no official matches; artifacts: "+output);
    }
    /** Internal skill mapping preserves canonical calculator order. */
    private static Attributes attributes(List<Double> v) {return new Attributes(v.get(0),v.get(1),v.get(2),v.get(3),v.get(4),v.get(5),v.get(6),v.get(7),v.get(8),v.get(9));}
    /** Internal skill export preserves fractions. */
    private static List<Double> values(Attributes a) {return List.of(a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure());}
    /** Internal preference export preserves existing axis order. */
    private static List<Double> axes(Disposition d) {return List.of(d.aggression(),d.independence(),d.utilityFocus());}
    /** Internal ordered object builder avoids unordered canonical exports. */
    private static Map<String,Object> object(Object... pairs) {var result=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)result.put((String)pairs[i],pairs[i+1]);return result;}
}
