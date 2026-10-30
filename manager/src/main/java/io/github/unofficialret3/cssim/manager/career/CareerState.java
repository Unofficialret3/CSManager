package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.contracts.ContractService;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRules;
import io.github.unofficialret3.cssim.manager.management.ManagementState;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.transfer.TransferState;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Immutable multi-season career: the running season, archived finished seasons and lifecycle journal.
 * @param season current season, including world, money, ranking and development
 * @param archive finished seasons in order; immutable evidence
 * @param commands accepted career-level commands (season changes of season commands live in the season journal)
 * @param transfers market rules, open offers and decided offers
 * @param trophies titles won so far (large world only), entered the moment a final is decided
 * @param management what the human club has scouted and its scouting department (large world only)
 */
public record CareerState(SeasonState season,List<SeasonReport> archive,List<CareerCommand> commands,TransferState transfers,List<Trophy> trophies,ManagementState management) {
    /** Creates a career that has scouted nothing.
     * @param season current season
     * @param archive finished seasons
     * @param commands accepted career commands
     * @param transfers market state
     * @param trophies titles won so far
     */
    public CareerState(SeasonState season,List<SeasonReport> archive,List<CareerCommand> commands,TransferState transfers,List<Trophy> trophies) { this(season,archive,commands,transfers,trophies,ManagementState.initial()); }
    /** Creates a career without earlier titles.
     * @param season current season
     * @param archive finished seasons
     * @param commands accepted career commands
     * @param transfers market state
     */
    public CareerState(SeasonState season,List<SeasonReport> archive,List<CareerCommand> commands,TransferState transfers) { this(season,archive,commands,transfers,List.of()); }
    /** Creates a career with an empty market under the bundled rules.
     * @param season current season
     * @param archive finished seasons
     * @param commands accepted career commands
     * @throws IllegalArgumentException if the parts disagree
     * @throws IllegalStateException if the bundled rules are unreadable
     */
    public CareerState(SeasonState season,List<SeasonReport> archive,List<CareerCommand> commands) { this(season,archive,commands,TransferState.initial()); }
    /** Copies journals and validates that the archive covers exactly the completed seasons.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the archive disagrees with the season index or career command ids repeat
     */
    public CareerState {
        Objects.requireNonNull(season);Objects.requireNonNull(transfers);Objects.requireNonNull(management);trophies=List.copyOf(trophies);archive=List.copyOf(archive);commands=List.copyOf(commands);
        if(archive.size()!=season.seasonIndex()-1||commands.stream().map(CareerCommand::id).distinct().count()!=commands.size())throw new IllegalArgumentException("Inconsistent career state");
    }
    /** Starts the first season of a career.
     * @param seed world seed
     * @param rules validated prototype rules
     * @param human human club if any
     * @param developmentRules frozen development coefficients
     * @param mapIds seven loaded map identities in content order
     * @return career at season one, week one
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the club or map pool is invalid
     */
    public static CareerState initial(long seed,PrototypeRules rules,Optional<ClubId> human,DevelopmentRules developmentRules,List<String> mapIds) {
        var economy=io.github.unofficialret3.cssim.manager.contracts.EconomyRules.bundled();
        return initial(seed,rules,human,developmentRules,mapIds,rules.world().map(w->economy.scaled(w.moneyScale()).withSponsorWeeks(w.seasonWeeks())).orElse(economy));
    }
    /** Starts the first season with explicit income rules.
     * @param seed world seed
     * @param rules validated prototype rules
     * @param human human club if any
     * @param developmentRules frozen development coefficients
     * @param mapIds seven loaded map identities in content order
     * @param economy income rules; {@code EconomyRules.none()} reproduces the sponsor-free month model
     * @return career at season one, week one
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the club or map pool is invalid
     */
    public static CareerState initial(long seed,PrototypeRules rules,Optional<ClubId> human,DevelopmentRules developmentRules,List<String> mapIds,io.github.unofficialret3.cssim.manager.contracts.EconomyRules economy) {
        return new CareerState(SeasonState.initial(seed,rules,human,false,developmentRules,mapIds,economy),List.of(),List.of(),worldTransfers(rules));
    }
    /** Starts the first season of a new game with the bundled income and market rules (scaled to the card's money in the large world).
     * @param seed world seed
     * @param rules validated prototype rules
     * @param human human club if any
     * @param devMode whether marked developer money is allowed
     * @param developmentRules frozen development coefficients
     * @param mapIds seven loaded map identities in content order
     * @return career at season one, week one
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the club or map pool is invalid
     */
    public static CareerState initial(long seed,PrototypeRules rules,Optional<ClubId> human,boolean devMode,DevelopmentRules developmentRules,List<String> mapIds) {
        var economy=io.github.unofficialret3.cssim.manager.contracts.EconomyRules.bundled();
        var scaled=rules.world().map(w->economy.scaled(w.moneyScale()).withSponsorWeeks(w.seasonWeeks())).orElse(economy);
        return new CareerState(SeasonState.initial(seed,rules,human,devMode,developmentRules,mapIds,scaled),List.of(),List.of(),worldTransfers(rules));
    }
    /** Starts the first season with explicit market rules, e.g. for economy calibration.
     * @param seed world seed
     * @param rules validated prototype rules
     * @param human human club if any
     * @param developmentRules frozen development coefficients
     * @param mapIds seven loaded map identities in content order
     * @param transfers market rule card to freeze into the career
     * @return career at season one, week one
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the club or map pool is invalid
     */
    public static CareerState initial(long seed,PrototypeRules rules,Optional<ClubId> human,DevelopmentRules developmentRules,List<String> mapIds,io.github.unofficialret3.cssim.manager.transfer.TransferRules transfers) { return initial(seed,rules,human,developmentRules,mapIds,transfers,io.github.unofficialret3.cssim.manager.contracts.EconomyRules.bundled()); }
    /** Starts the first season with explicit market and income rules.
     * @param seed world seed
     * @param rules validated prototype rules
     * @param human human club if any
     * @param developmentRules frozen development coefficients
     * @param mapIds seven loaded map identities in content order
     * @param transfers market rule card to freeze into the career
     * @param economy income rules
     * @return career at season one, week one
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the club or map pool is invalid
     */
    public static CareerState initial(long seed,PrototypeRules rules,Optional<ClubId> human,DevelopmentRules developmentRules,List<String> mapIds,io.github.unofficialret3.cssim.manager.transfer.TransferRules transfers,io.github.unofficialret3.cssim.manager.contracts.EconomyRules economy) {
        var base=SeasonState.initial(seed,rules,human,false,developmentRules,mapIds,economy);
        return new CareerState(base,List.of(),List.of(),new TransferState(Objects.requireNonNull(transfers),List.of(),List.of()));
    }
    /** The market state of a new career: the bundled rules, scaled to the card's money in the large world.
     * @param rules card
     * @return empty market */
    private static TransferState worldTransfers(PrototypeRules rules) {
        var t=TransferState.initial();
        if(rules.world().isEmpty())return t;
        try { return new TransferState(io.github.unofficialret3.cssim.manager.transfer.TransferRulesJson.bundledWorld(),List.of(),List.of()); } catch(java.io.IOException failure) { throw new IllegalStateException("Cannot read the large-world market rules",failure); }
    }
    /** Returns the accepted revision, shared with the current season so it keeps running across seasons.
     * @return revision
     */
    public long revision() { return season.revision(); }
    /** Returns the current career time.
     * @return clock of the current season week; unchanged during the transfer window
     */
    public CareerClock clock() { return CareerClock.of(season.seasonIndex(),season.week(),season.rules().weeks()); }
    /** Derives the career decision boundary.
     * @return phase implied by the season
     */
    public CareerPhase phase() {
        if(season.phase()==SeasonPhase.GAME_OVER)return CareerPhase.GAME_OVER;
        if(season.phase()==SeasonPhase.SEASON_FINISHED)return CareerPhase.TRANSFER_WINDOW;
        if(season.phase()==SeasonPhase.MATCH_PENDING&&season.controlledClub().filter(c->!rosterReady(c)).isPresent())return CareerPhase.ROSTER_DECISION;
        return CareerPhase.IN_SEASON;
    }
    /** Tells whether all five active players of a club are registered and under an effective contract this week.
     * @param club club to inspect
     * @return true if the club could start a match as far as employment goes
     * @throws IllegalArgumentException if the club is unknown
     */
    public boolean rosterReady(ClubId club) {
        return season.world().club(club).activeRoster().stream().allMatch(p->ContractService.eligible(season.contracts(),club,p,season.absoluteWeek())&&season.world().ownerOf(p).equals(Optional.of(club)));
    }
    /** Internal transition helper restricted to the coordinator and tests of this package.
     * @param replacement new season
     * @return career with the same archive and journal
     */
    CareerState withSeason(SeasonState replacement) { return new CareerState(replacement,archive,commands,transfers,trophies,management); }
    /** Internal helper for coordinators publishing one revision for several steps; same meaning as {@code withSeason}.
     * @param replacement new season, normally with an unchanged revision
     * @return career with the same archive, journal and market
     */
    public CareerState withSeasonInPlace(SeasonState replacement) { return withSeason(replacement); }
    /** Replaces the market state, keeping everything else.
     * @param replacement new market state
     * @return career with the new market
     */
    public CareerState withTransfers(TransferState replacement) { return new CareerState(season,archive,commands,replacement,trophies,management); }
    /** Replaces the titles of finished seasons, keeping everything else.
     * @param replacement titles in award order
     * @return career with the new list
     */
    public CareerState withTrophies(List<Trophy> replacement) { return new CareerState(season,archive,commands,transfers,replacement,management); }
    /** Replaces the scouting knowledge and department, keeping everything else.
     * @param replacement new management state
     * @return career with the new state
     */
    public CareerState withManagement(ManagementState replacement) { return new CareerState(season,archive,commands,transfers,trophies,replacement); }
    /** Sums the title points of one career.
     * @param player career identity
     * @return points: one per ordinary title, three per Major
     * @throws NullPointerException if player is null
     */
    public int trophyPoints(CareerPlayerId player) {
        Objects.requireNonNull(player);int sum=0;
        for(var t:trophies)if(t.player().equals(player))sum+=t.points();
        return sum;
    }
    /** Looks up a career that has left the game.
     * @param player career identity
     * @return the departure reason, empty for a career still in the game
     * @throws NullPointerException if player is null
     */
    public Optional<String> archivedPlayer(CareerPlayerId player) { return season.retirements().stream().filter(r->r.player().equals(Objects.requireNonNull(player))).map(Retirement::reason).findFirst(); }
    /** Reports the first week of a career's current contractless stretch.
     * @param player career without club and contract
     * @return the end of the latest contract, or the week the career first existed
     * @throws IllegalArgumentException if the career is under contract or unknown
     */
    public int freeSinceWeek(CareerPlayerId player) {
        season.world().player(player);
        if(season.world().ownerOf(player).isPresent()||season.contracts().active().stream().anyMatch(c->c.player().equals(player)))throw new IllegalArgumentException("Player is under contract");
        return WindowService.freeSince(season.contracts(),season.development(),player);
    }
}
