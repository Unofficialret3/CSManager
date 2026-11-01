package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.manager.match.CompletedSeries;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.world.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Pure atomic weekly development settlement, with canonical evidence and idempotent retry detection. */
public final class DevelopmentService {
    /** Internal constructor keeps the service stateless. */
    private DevelopmentService() { }

    /** Frozen optional club coach; contract costs are handled outside development.
     * @param club career club identity
     * @param quality overall quality in [0,100]
     * @param specialty optional developmental category
     * @param specialtyQuality specialty quality in [0,100]
     */
    public record CoachAssignment(ClubId club,double quality,Optional<Category> specialty,double specialtyQuality) {
        /** Requires bounded qualities and a meaningful developmental specialty.
         * @throws NullPointerException if club or specialty is null
         * @throws IllegalArgumentException if quality is invalid or specialty has no development effect
         */
        public CoachAssignment {
            Objects.requireNonNull(club); Objects.requireNonNull(specialty);
            DevelopmentFactors.bounded(quality); DevelopmentFactors.bounded(specialtyQuality);
            if(specialty.filter(c->c==Category.RECOVERY||c==Category.TACTICS).isPresent())
                throw new IllegalArgumentException("Coach specialty must train a developmental category");
        }
    }

    /** Settles a week whose training roster is still the current world.
     * @param world current immutable career world
     * @param development current player state and completed-week journal
     * @param orders complete frozen order for every club
     * @param results officially completed series explicitly limited to this week by the coordinator
     * @param absoluteWeek positive career week to close
     * @param worldSeed career seed matching the development state
     * @param rules versioned coefficients matching the development state
     * @param coaches frozen optional club assignments
     * @return complete atomic update, or the supplied world/state and prior report on identical retry
     * @throws NullPointerException if an object argument or list element is null
     * @throws IllegalArgumentException if inputs, identities, provenance or a retry disagree
     */
    public static DevelopmentUpdate closeWeek(WorldState world,DevelopmentState development,
            List<WeeklyTrainingOrder> orders,List<CompletedSeries> results,int absoluteWeek,long worldSeed,
            DevelopmentRules rules,List<CoachAssignment> coaches) {
        return closeWeek(world,world,development,orders,results,absoluteWeek,worldSeed,rules,coaches);
    }

    /** Settles against a separate frozen training roster, preserving midweek arrivals' ineligibility.
     * Players absent from the frozen roster receive no training or recovery slots, but receive
     * ordinary unused-slot regeneration and actual official practice. Official results must be
     * bounded to this week by the coordinator; CompletedSeries carries no career calendar.
     * @param world current immutable world to replace
     * @param trainingWorld immutable world captured when this week's training roster froze
     * @param development current generation references, wellbeing and journal
     * @param orders complete frozen orders validated against trainingWorld
     * @param results official results associated with current career clubs
     * @param absoluteWeek positive career week to close
     * @param worldSeed career seed matching development
     * @param rules coefficients matching development provenance
     * @param coaches frozen optional coach assignments
     * @return immutable atomic world, development and report update
     * @throws NullPointerException if an object argument or list element is null
     * @throws IllegalArgumentException if membership, complete orders, result associations,
     *         provenance or a completed-week retry disagree
     */
    public static DevelopmentUpdate closeWeek(WorldState world,WorldState trainingWorld,DevelopmentState development,
            List<WeeklyTrainingOrder> orders,List<CompletedSeries> results,int absoluteWeek,long worldSeed,
            DevelopmentRules rules,List<CoachAssignment> coaches) {
        return closeWeek(world,trainingWorld,development,orders,results,absoluteWeek,worldSeed,rules,coaches,Set.of());
    }
    /** Closes a week like the base overload but leaves careers that have left the game frozen at their final values.
     * @param world current world
     * @param trainingWorld world frozen at the first match of the week
     * @param development current development state
     * @param orders every club's frozen order of the week
     * @param results official series of the week
     * @param absoluteWeek positive career week to close
     * @param worldSeed career seed
     * @param rules development coefficients
     * @param coaches frozen coach assignments
     * @param ceased retired careers: unchanged, absent from the report
     * @return atomically replaced world, development state and report
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if provenance or association checks fail
     */
    public static DevelopmentUpdate closeWeek(WorldState world,WorldState trainingWorld,DevelopmentState development,
            List<WeeklyTrainingOrder> orders,List<CompletedSeries> results,int absoluteWeek,long worldSeed,
            DevelopmentRules rules,List<CoachAssignment> coaches,Set<CareerPlayerId> ceased) {
        Objects.requireNonNull(world); Objects.requireNonNull(trainingWorld); Objects.requireNonNull(development);
        Objects.requireNonNull(rules);Objects.requireNonNull(ceased); orders=List.copyOf(orders);results=List.copyOf(results);coaches=List.copyOf(coaches);
        if(absoluteWeek<1||worldSeed!=development.worldSeed()||rules.schemaVersion()!=development.schemaVersion()
                ||!rules.contentHash().equals(development.rulesHash())) throw new IllegalArgumentException("Development provenance disagrees");
        development.withPlayers(world,development.players()); // Validate exact current membership before any calculation.
        var orderByClub=new LinkedHashMap<ClubId,WeeklyTrainingOrder>();
        for(var order:orders) {
            order.validate(trainingWorld,development.mapIds());
            if(order.absoluteWeek()!=absoluteWeek||orderByClub.putIfAbsent(order.club(),canonical(order))!=null)
                throw new IllegalArgumentException("Duplicate or foreign-week order");
        }
        if(orderByClub.size()!=trainingWorld.clubs().size()) throw new IllegalArgumentException("Missing frozen club order");
        var coachByClub=new LinkedHashMap<ClubId,CoachAssignment>();
        for(var coach:coaches) {
            trainingWorld.club(coach.club());
            if(coachByClub.putIfAbsent(coach.club(),coach)!=null) throw new IllegalArgumentException("Duplicate coach assignment");
        }
        var ownership=owners(world);var frozenOwners=owners(trainingWorld);
        var activity=new LinkedHashMap<CareerPlayerId,int[]>();
        var sortedResults=results.stream().sorted(Comparator.comparing(r->r.fixtureId().value())).toList();
        String previousFixture=null;
        for(var result:sortedResults) {
            if(result.fixtureId().value().equals(previousFixture)) throw new IllegalArgumentException("Duplicate official series");
            previousFixture=result.fixtureId().value();
            validateResult(world,ownership,result);
            for(var line:result.players()) {
                var club=ownership.get(line.careerId());var count=activity.computeIfAbsent(line.careerId(),ignored->new int[3]);
                count[0]++;if(club.equals(result.winner())) count[1]++;else count[2]++;
            }
        }
        var sortedOrders=orderByClub.values().stream().sorted(Comparator.comparing(o->o.club().value())).toList();
        var sortedCoaches=coachByClub.values().stream().sorted(Comparator.comparing(c->c.club().value())).toList();
        String digest=digest(absoluteWeek,worldSeed,rules,sortedOrders,sortedCoaches,sortedResults,frozenOwners,development.mapIds());
        for(var prior:development.reports()) {
            if(prior.absoluteWeek()==absoluteWeek) {
                if(!prior.inputDigest().equals(digest)) throw new IllegalArgumentException("Conflicting completed-week input");
                return new DevelopmentUpdate(world,development,prior);
            }
            if(prior.absoluteWeek()>absoluteWeek) throw new IllegalArgumentException("Cannot close a past unjournaled week");
        }
        var players=new ArrayList<CareerPlayer>();var replacements=new ArrayList<PlayerDevelopment>();
        var rows=new ArrayList<DevelopmentReport.PlayerReport>();
        for(var player:world.players().stream().sorted(Comparator.comparing(p->p.id().value())).toList()) {
            var before=development.player(player.id());var frozenClub=frozenOwners.get(player.id());
            if(ceased.contains(player.id())) { players.add(player);replacements.add(before);continue; }
            var order=frozenClub==null?new WeeklyTrainingOrder(ownership.getOrDefault(player.id(),UNATTACHED),absoluteWeek,
                    TrainingPlan.empty((absoluteWeek-1)%4+1),List.of()):orderByClub.get(frozenClub);
            var coach=frozenClub==null?null:coachByClub.get(frozenClub);
            var count=activity.getOrDefault(player.id(),new int[3]);
            int series=Math.min(rules.maximumPracticeSeries(),count[0]);
            var attributes=AttributeDevelopment.apply(player,before,order,series,worldSeed,rules,coachFactor(coach,Category.ATTRIBUTE,rules));
            var preference=PreferenceDevelopment.apply(player,before,order,development.mapIds(),worldSeed,rules,
                    coachFactor(coach,Category.DISPOSITION,rules),coachFactor(coach,Category.MAP_KNOWLEDGE,rules));
            int training=order.allocation().slotsFor(Category.ATTRIBUTE)+order.allocation().slotsFor(Category.DISPOSITION)
                    +order.allocation().slotsFor(Category.MAP_KNOWLEDGE);
            int recovery=order.allocation().slotsFor(Category.RECOVERY),unused=TrainingPlan.MAX_SLOTS-order.allocation().total();
            double load=PreferenceDevelopment.load(before.load(),series,training,recovery,unused,rules);
            double morale=PreferenceDevelopment.morale(before.morale(),count[1],count[2],recovery,load,rules);
            var after=new PlayerDevelopment(player.id(),before.startAge(),before.startWeek(),before.targets(),preference.mapKnowledge(),load,morale);
            double[] a=attributes.stream().mapToDouble(AttributeChange::after).toArray();
            var replacement=new CareerPlayer(player.id(),player.name(),before.ageAt(absoluteWeek),
                    new Attributes(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9]),preference.disposition(),player.personality(),player.iglProfile()).namedLike(player);
            players.add(replacement);replacements.add(after);
            rows.add(new DevelopmentReport.PlayerReport(player.id(),player,replacement,before,after,order,attributes,
                    series,count[1],count[2],preference.dispositionZeroProgress()));
        }
        var report=new DevelopmentReport(absoluteWeek,worldSeed,rules.schemaVersion(),rules.contentHash(),digest,sortedOrders,sortedCoaches,rows);
        var replacementWorld=new WorldState(world.clubs(),players);
        return new DevelopmentUpdate(replacementWorld,development.settled(replacementWorld,replacements,report),report);
    }

    /** Internal sorted ownership keeps frozen eligibility independent of lineup slot order. */
    /** Neutral label of the empty order that free agents and other unattached careers receive. */
    private static final ClubId UNATTACHED=new ClubId("unattached");
    /** Registered ownership snapshot; bench players train with their club, free agents have no entry. */
    private static Map<CareerPlayerId,ClubId> owners(WorldState world) {
        var owners=new LinkedHashMap<CareerPlayerId,ClubId>();
        for(var club:world.clubs().stream().sorted(Comparator.comparing(c->c.id().value())).toList())
            for(var id:club.registeredRoster().stream().sorted().toList()) owners.put(id,club.id());
        return owners;
    }
    /** Internal result validation checks all career/local/team associations before atomically replacing state. */
    private static void validateResult(WorldState world,Map<CareerPlayerId,ClubId> ownership,CompletedSeries result) {
        world.club(result.winner());
        var teamClubs=new LinkedHashMap<String,ClubId>();var teamCounts=new LinkedHashMap<String,Integer>();
        var localIds=new ArrayList<Integer>();
        for(var line:result.players()) {
            var club=ownership.get(line.careerId());var stat=line.stats();
            if(club==null||stat.id()==null||stat.team()==null||stat.roundsPlayed()<=0||localIds.contains(stat.id().value()))
                throw new IllegalArgumentException("Invalid official player association");
            localIds.add(stat.id().value());String team=stat.team().value();
            if(!team.equals("manager_a")&&!team.equals("manager_b")) throw new IllegalArgumentException("Unknown official team association");
            var previous=teamClubs.putIfAbsent(team,club);
            if(previous!=null&&!previous.equals(club)) throw new IllegalArgumentException("Mixed career club in one engine team");
            teamCounts.merge(team,1,Integer::sum);
        }
        if(teamClubs.size()!=2||teamClubs.get("manager_a").equals(teamClubs.get("manager_b"))
                ||teamCounts.get("manager_a")!=5||teamCounts.get("manager_b")!=5
                ||!result.winner().equals(teamClubs.get(result.scoreA()>result.scoreB()?"manager_a":"manager_b")))
            throw new IllegalArgumentException("Official winner or team membership disagrees");
    }
    /** Internal coach projection gives no bonus without an actual frozen assignment. */
    static double coachFactor(CoachAssignment coach,Category category,DevelopmentRules rules) {
        return coach==null?1:rules.coachBase()+coach.quality()/rules.coachQualityDivisor()
                +(coach.specialty().filter(c->c==category).isPresent()?coach.specialtyQuality()/rules.coachSpecialtyDivisor():0);
    }
    /** Internal canonical order normalizes presentation permutations without changing slot or target meaning. */
    private static WeeklyTrainingOrder canonical(WeeklyTrainingOrder order) {
        return new WeeklyTrainingOrder(order.club(),order.absoluteWeek(),new TrainingPlan(order.allocation().week(),
                order.allocation().allocations().stream().sorted(Comparator.comparing(a->a.category().ordinal())).toList()),
                order.targets().stream().sorted(Comparator.comparing((TrainingTarget t)->t.player().value())
                        .thenComparing(t->t.getClass().getSimpleName())).toList());
    }
    /** Internal length-framed digest includes complete evidence; stat histograms are sorted explicitly. */
    private static String digest(int week,long seed,DevelopmentRules rules,List<WeeklyTrainingOrder> orders,
            List<CoachAssignment> coaches,List<CompletedSeries> results,Map<CareerPlayerId,ClubId> frozenOwners,List<String> mapIds) {
        try {
            var hash=MessageDigest.getInstance("SHA-256");
            part(hash,"development-week-input-v1");part(hash,week);part(hash,seed);part(hash,rules.contentHash());
            part(hash,mapIds.size());for(var map:mapIds) part(hash,map);
            part(hash,frozenOwners.size());
            for(var entry:frozenOwners.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                part(hash,entry.getKey().value());part(hash,entry.getValue().value());
            }
            part(hash,orders.size());
            for(var order:orders) {
                part(hash,order.club().value());part(hash,order.absoluteWeek());part(hash,order.allocation().week());
                part(hash,order.allocation().allocations().size());
                for(var allocation:order.allocation().allocations()) {part(hash,allocation.category().name());part(hash,allocation.slots());}
                part(hash,order.targets().size());
                for(var target:order.targets()) {
                    part(hash,target.player().value());
                    switch(target) {
                        case TrainingTarget.AttributeTarget a -> {part(hash,"attribute");part(hash,a.attribute().name());}
                        case TrainingTarget.DispositionTarget d -> {part(hash,"disposition");part(hash,d.axis().name());part(hash,d.target());}
                        case TrainingTarget.MapTarget m -> {part(hash,"map");part(hash,m.mapId());}
                    }
                }
            }
            part(hash,coaches.size());
            for(var coach:coaches) {
                part(hash,coach.club().value());part(hash,coach.quality());part(hash,coach.specialty().map(Enum::name).orElse("none"));
                part(hash,coach.specialtyQuality());
            }
            part(hash,results.size());
            for(var result:results) {
                part(hash,result.fixtureId().value());part(hash,result.snapshotHash());part(hash,result.eventHash());
                part(hash,result.winner().value());part(hash,result.scoreA());part(hash,result.scoreB());part(hash,result.replayJson());
                for(var line:result.players().stream().sorted(Comparator.comparing(p->p.careerId().value())).toList()) {
                    var s=line.stats();part(hash,line.careerId().value());
                    part(hash,s.id().value());part(hash,s.team().value());part(hash,s.roundsPlayed());part(hash,s.enemyKills());
                    part(hash,s.teamKills());part(hash,s.deaths());part(hash,s.assists());part(hash,s.enemyFirearmDamage());
                    part(hash,s.survivedRounds());part(hash,s.tradedDeaths());part(hash,s.clutchAttempts());part(hash,s.clutchWins());
                    part(hash,s.rating().isPresent());if(s.rating().isPresent()) part(hash,s.rating().get());
                    part(hash,s.multiKillHistogram().size());
                    for(var entry:new TreeMap<>(s.multiKillHistogram()).entrySet()) {part(hash,entry.getKey());part(hash,entry.getValue());}
                }
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    /** Internal byte framing makes arbitrary content and identity delimiters unambiguous. */
    private static void part(MessageDigest hash,Object value) {
        byte[] bytes=value.toString().getBytes(StandardCharsets.UTF_8);
        hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array());hash.update(bytes);
    }
}
