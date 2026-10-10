package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.tactics.RoundTactics;
import io.github.unofficialret3.cssim.engine.replay.FullMatchManifest;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Builds immutable engine snapshots and translates only valid terminal series. */
public final class ManagerMatchAdapter {
    /** Stateless adapter; runtime match ownership is in MatchSession. */
    private ManagerMatchAdapter() { }
    /** Prepares seven maps without changing content, route policy or RNG consumption.
     * @param world career world
     * @param fixture ready official fixture
     * @param controlledClub human club if it participates
     * @param base loaded pool, catalogs and lifecycle format
     * @param revision world revision at preparation
     * @return frozen mapped series
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException if fixture or controlled club is invalid
     */
    public static PreparedMatch prepare(WorldState world,Fixture fixture,Optional<ClubId> controlledClub,MatchInputs base,long revision) {
        Objects.requireNonNull(controlledClub);Objects.requireNonNull(base);
        if(!fixture.ready())throw new IllegalArgumentException("Fixture not ready");
        controlledClub.ifPresent(world::club);
        var a=fixture.clubA().orElseThrow();var b=fixture.clubB().orElseThrow();
        if(controlledClub.filter(b::equals).isPresent()||controlledClub.filter(a::equals).isEmpty()&&a.compareTo(b)>0){var temp=a;a=b;b=temp;}
        var clubA=world.club(a);var clubB=world.club(b);var order=new ArrayList<CareerPlayerId>(clubA.activeRoster());order.addAll(clubB.activeRoster());
        // Local IDs retain template role/objective ownership; career identity stays explicit.
        var local=new ArrayList<>(base.setup().teamA().players());local.addAll(base.setup().teamB().players());
        var mapping=new LinkedHashMap<PlayerId,CareerPlayerId>();for(int i=0;i<10;i++)mapping.put(local.get(i),order.get(i));
        var maps=new ArrayList<RoundSetup>();
        for(var template:base.setup().mapPool()) {
            var players=new ArrayList<RoundSetup.PlayerSetup>();
            for(int i=0;i<10;i++){var old=template.players().get(i);var player=world.player(order.get(i));var club=i<5?clubA:clubB;players.add(new RoundSetup.PlayerSetup(old.id(),old.side(),old.spawn(),player.attributes(),player.disposition(),player.id().equals(club.designatedIgl())));}
            var sideA=players.getFirst().side();var sideB=players.get(5).side();
            var profiles=new LinkedHashMap<Side,io.github.unofficialret3.cssim.engine.igl.IglProfile>();
            profiles.put(sideA,world.player(clubA.designatedIgl()).iglProfile());profiles.put(sideB,world.player(clubB.designatedIgl()).iglProfile());
            var tactics=new RoundTactics(template.tactics().plans(),profiles,Optional.empty(),template.tactics().roles());
            maps.add(new RoundSetup(template.map(),template.weapon(),players,template.roleAssignments(),template.aiWeights(),template.gameplanZoneObjectives(),tactics));
        }
        var setup=new FullMatchSetup(new TeamRoster(new TeamId("manager_a"),local.subList(0,5)),new TeamRoster(new TeamId("manager_b"),local.subList(5,10)),maps,base.setup().format());
        var inputs=base.withSetup(setup);
        String hash=snapshotHash(fixture.id(),fixture.seed(),a,b,mapping,inputs);
        return new PreparedMatch(fixture.id(),revision,fixture.seed(),a,b,mapping,inputs,hash);
    }
    /** Recomputes the portable snapshot identity including career mapping and all policies.
     * @param fixture official identity
     * @param seed fixture seed
     * @param clubA first career club
     * @param clubB second career club
     * @param mapping ordered local-to-career mapping
     * @param inputs frozen engine input
     * @return SHA-256 digest
     * @throws NullPointerException if input is null
     */
    public static String snapshotHash(FixtureId fixture,long seed,ClubId clubA,ClubId clubB,Map<PlayerId,CareerPlayerId> mapping,MatchInputs inputs) {
        var parts=new ArrayList<String>();parts.add(fixture.value());parts.add(Long.toString(seed));parts.add(clubA.value());parts.add(clubB.value());
        mapping.forEach((k,v)->parts.add(k.value()+":"+v.value()));
        parts.add(FullMatchManifest.write(inputs.setup()));parts.add(inputs.economy().contentHash());parts.add(inputs.veto().contentHash());
        parts.add(inputs.buys().contentHash());parts.add(inputs.rating().contentHash());parts.add(inputs.weapons().revision());parts.add(inputs.roles().revision());parts.add(inputs.weights().revision());
        try {var digest=MessageDigest.getInstance("SHA-256");for(String part:parts){byte[] bytes=part.getBytes(StandardCharsets.UTF_8);digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());digest.update(bytes);}return HexFormat.of().formatHex(digest.digest());}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    /** Translates a completed, nonaborted live session and verifies its setup and seed.
     * @param prepared original snapshot
     * @param session completed live session
     * @return official career-associated outcome
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the session is unfinished, aborted or unrelated
     */
    public static CompletedSeries complete(PreparedMatch prepared,MatchSession session) {
        if(!session.engine().isFinished()||session.engine().isAborted()||session.replaying()||!session.inputs().equals(prepared.inputs()))throw new IllegalArgumentException("No matching terminal live series");
        String replay=session.saveReplay();var json=(Map<?,?>)JsonParser.parse(replay);
        if(!Long.toString(prepared.seed()).equals(json.get("seed")))throw new IllegalArgumentException("Wrong series seed");
        var setup=prepared.inputs().setup();var engine=session.engine();var winner=engine.seriesWinner().orElseThrow(()->new IllegalArgumentException("No series winner"));
        int scoreA=engine.seriesScore().wins(setup.teamA().id()),scoreB=engine.seriesScore().wins(setup.teamB().id());
        if(StrictMath.max(scoreA,scoreB)!=setup.format().mapsToWin()||StrictMath.min(scoreA,scoreB)>=setup.format().mapsToWin())throw new IllegalArgumentException("Invalid terminal score");
        var teams=new LinkedHashMap<PlayerId,TeamId>();for(var id:setup.teamA().players())teams.put(id,setup.teamA().id());for(var id:setup.teamB().players())teams.put(id,setup.teamB().id());
        var stats=MatchStatistics.aggregate(MatchStatistics.reduceRounds(engine.state().eventStream().events(),teams),Optional.of(prepared.inputs().rating()));
        var players=new ArrayList<CompletedSeries.PlayerResult>();for(var id:prepared.playerIds().keySet()){var stat=stats.stream().filter(s->s.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Missing player statistics"));players.add(new CompletedSeries.PlayerResult(prepared.playerIds().get(id),stat));}
        return new CompletedSeries(prepared.fixtureId(),prepared.snapshotHash(),winner.equals(setup.teamA().id())?prepared.clubA():prepared.clubB(),scoreA,scoreB,players,engine.state().eventStream().contentHash(),replay);
    }
}
