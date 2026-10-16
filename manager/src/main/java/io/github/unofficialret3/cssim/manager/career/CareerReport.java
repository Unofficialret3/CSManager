package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.season.SeasonReport;
import io.github.unofficialret3.cssim.manager.world.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Canonical evidence of a whole career, distinct from a savegame: clock, rules, ranking, every career, contracts, offers, development digests, ledgers, loans and a digest of each finished season.
 * Contains no wall-clock values. A terminated career carries its reason instead of pretending to be stable.
 * @param career final career state
 * @param seasons finished seasons in order, including the last one if it is finished
 * @param collapse reason, season and week if the world could not be financed any further
 */
public record CareerReport(CareerState career,List<SeasonReport> seasons,Optional<CareerRunner.Collapse> collapse) {
    /** Copies the season list.
     * @throws NullPointerException if input is null
     */
    public CareerReport { Objects.requireNonNull(career);seasons=List.copyOf(seasons);Objects.requireNonNull(collapse); }
    /** Produces the canonical, reproducible career summary.
     * @return JSON without timing or paths
     */
    public String canonicalJson() {
        var s=career.season();var root=new LinkedHashMap<String,Object>();
        root.put("schemaVersion",1);root.put("worldSeed",Long.toString(s.seed()));
        root.put("clock",object("season",career.clock().seasonIndex(),"week",career.clock().weekInSeason(),"absoluteWeek",career.clock().absoluteWeek()));
        root.put("phase",career.phase().name());root.put("revision",career.revision());
        root.put("ruleHashes",object("prototype",sha(PrototypeRulesJson.write(s.rules())),"development",s.developmentRules().contentHash(),"transfers",career.transfers().rules().contentHash(),"economy",s.economy().contentHash()));
        root.put("ranking",s.ranking().ordered().stream().map(e->object("club",e.club().value(),"rating",e.rating())).toList());
        root.put("rankingFixtures",s.ranking().history().size());
        root.put("seasons",seasons.stream().map(r->object("seasonIndex",r.state().seasonIndex(),"summarySha256",sha(r.canonicalJson()),"series",r.state().results().size(),
            "eventHashes",r.state().results().stream().map(x->x.eventHash()).toList())).toList());
        root.put("clubs",s.world().clubs().stream().map(c->object("id",c.id().value(),"active",c.activeRoster().stream().map(CareerPlayerId::value).toList(),"igl",c.designatedIgl().value(),"registered",c.registeredRoster().stream().map(CareerPlayerId::value).toList())).toList());
        root.put("players",s.world().players().stream().sorted(Comparator.comparing(CareerPlayer::id)).map(p->object("id",p.id().value(),"name",p.name(),"age",p.age(),
            "attributes",List.of(p.attributes().aim(),p.attributes().rifling(),p.attributes().awping(),p.attributes().reaction(),p.attributes().gameSense(),p.attributes().consistency(),p.attributes().communication(),p.attributes().discipline(),p.attributes().leadership(),p.attributes().composure()),
            "club",s.world().ownerOf(p.id()).map(ClubId::value).orElse(null),"retired",career.archivedPlayer(p.id()).orElse(null))).toList());
        root.put("contracts",object("active",s.contracts().active().stream().map(CareerReport::contract).toList(),"ended",s.contracts().ended().stream().map(CareerReport::contract).toList(),
            "coaches",s.contracts().coaches().stream().map(CareerReport::coach).toList(),"endedCoaches",s.contracts().endedCoaches().stream().map(CareerReport::coach).toList(),
            "sponsors",s.contracts().sponsors().stream().map(CareerReport::sponsor).toList(),"endedSponsors",s.contracts().endedSponsors().stream().map(CareerReport::sponsor).toList()));
        root.put("offers",object("open",career.transfers().open().stream().map(o->object("id",o.id(),"buyer",o.buyer().value(),"player",o.player().value(),"weekly",o.weeklyCents(),"weeks",o.durationWeeks(),"seller",o.seller().map(ClubId::value).orElse(null),"fee",o.feeCents(),"submitted",o.submittedWeek(),"expires",o.expiresWeek(),"revision",o.revision())).toList(),
            "history",career.transfers().history().stream().map(h->object("offer",h.offerId(),"accepted",h.accepted(),"reason",h.reason(),"week",h.week())).toList()));
        root.put("retirements",s.retirements().stream().map(r->object("player",r.player().value(),"week",r.week(),"reason",r.reason())).toList());
        root.put("development",s.development().reports().stream().map(r->object("absoluteWeek",r.absoluteWeek(),"inputDigest",r.inputDigest())).toList());
        var f=s.finance();
        root.put("finance",object("gameOver",f.gameOver().orElse(null),"clubs",f.ledgers().stream().map(l->object("club",l.club().value(),"cash",l.cash(),"allocation",List.of(l.allocation().transfers(),l.allocation().salaries(),l.allocation().operations()),
            "entries",l.entries().stream().map(e->object("id",e.id(),"week",e.week(),"kind",e.kind().name(),"amount",e.amount())).toList())).toList(),
            "loans",f.loans().stream().map(l->object("id",l.id(),"club",l.club().value(),"payout",l.payout(),"repayment",l.repayment(),"takenWeek",l.takenWeek(),"dueWeek",l.dueWeek(),"repaid",l.repaid())).toList()));
        root.put("collapse",collapse.map(c->object("season",c.season(),"week",c.week(),"reason",c.reason())).orElse(null));
        return JsonWriter.write(root);
    }
    /** Serializes one player contract. */
    private static Object contract(io.github.unofficialret3.cssim.manager.contracts.PlayerContract c) { return object("id",c.id(),"player",c.player().value(),"club",c.club().value(),"start",c.startWeek(),"end",c.endWeek(),"weekly",c.weeklyCents()); }
    /** Serializes one coach contract. */
    private static Object coach(io.github.unofficialret3.cssim.manager.contracts.CoachContract c) { return object("id",c.id(),"coach",c.coachId(),"club",c.club().value(),"start",c.startWeek(),"end",c.endWeek(),"weekly",c.weeklyCents()); }
    private static Object sponsor(io.github.unofficialret3.cssim.manager.contracts.SponsorContract c) { return object("id",c.id(),"club",c.club().value(),"start",c.startWeek(),"end",c.endWeek(),"weekly",c.weeklyCents(),"rank",c.signedRankTenths()); }
    /** Explicit field order. */
    private static Map<String,Object> object(Object... pairs) { var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m; }
    /** Lowercase SHA-256 of UTF-8 text.
     * @param text content
     * @return hex digest
     */
    public static String sha(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    /** Writes a fresh artifact tree: one directory per finished season plus the canonical career summary; never overwrites.
     * @param directory fresh output directory
     * @throws java.io.IOException if the directory exists or a write fails
     * @throws NullPointerException if directory is null
     */
    public void write(java.nio.file.Path directory) throws java.io.IOException {
        Objects.requireNonNull(directory);if(java.nio.file.Files.exists(directory))throw new java.io.IOException("Output already exists: "+directory);
        java.nio.file.Files.createDirectories(directory.toAbsolutePath().getParent());java.nio.file.Files.createDirectory(directory);
        for(var r:seasons)r.write(directory.resolve("season-"+r.state().seasonIndex()));
        java.nio.file.Files.writeString(directory.resolve("career-summary.json"),canonicalJson()+"\n");
    }
}
