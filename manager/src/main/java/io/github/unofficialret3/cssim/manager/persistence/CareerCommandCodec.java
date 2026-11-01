package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.career.CareerCommand;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Codec of the career-level journal. Season commands are journaled by their season and never reach this codec. */
public final class CareerCommandCodec {
    /** Statics only. */
    private CareerCommandCodec() { }
    /** Encodes one journaled career command.
     * @param c command
     * @return JSON-ready object
     * @throws IllegalArgumentException for {@code ApplySeason}, which is not part of the career journal
     */
    public static Map<String,Object> encode(CareerCommand c) {
        return switch(c) {
            case CareerCommand.ApplySeason x -> throw new IllegalArgumentException("Season commands are journaled by their season");
            case CareerCommand.StartNextSeason x -> obj("type","StartNextSeason","id",x.id(),"revision",x.revision());
            case CareerCommand.SetActiveRoster x -> obj("type","SetActiveRoster","id",x.id(),"revision",x.revision(),"club",x.club().value(),"order",x.order().stream().map(CareerPlayerId::value).toList(),"igl",x.igl().value());
            case CareerCommand.SubmitOffer x -> obj("type","SubmitOffer","id",x.id(),"revision",x.revision(),"offer",TransferCodec.encodeOffer(x.offer()));
            case CareerCommand.WithdrawOffer x -> obj("type","WithdrawOffer","id",x.id(),"revision",x.revision(),"offer",x.offerId());
            case CareerCommand.ResolveOffers x -> obj("type","ResolveOffers","id",x.id(),"revision",x.revision());
            case CareerCommand.AcceptSale x -> obj("type","AcceptSale","id",x.id(),"revision",x.revision(),"offer",x.offerId());
            case CareerCommand.AcceptPlayerTerms x -> obj("type","AcceptPlayerTerms","id",x.id(),"revision",x.revision(),"offer",x.offerId());
            case CareerCommand.CompleteTransfer x -> obj("type","CompleteTransfer","id",x.id(),"revision",x.revision(),"offer",x.offerId());
            case CareerCommand.SignCoach x -> obj("type","SignCoach","id",x.id(),"revision",x.revision(),"club",x.club().value(),"coach",x.coachId(),"weekly",x.weeklyCents(),"weeks",x.durationWeeks());
            case CareerCommand.ReleasePlayer x -> obj("type","ReleasePlayer","id",x.id(),"revision",x.revision(),"club",x.club().value(),"player",x.player().value());
            case CareerCommand.RebootClub x -> obj("type","RebootClub","id",x.id(),"revision",x.revision(),"club",x.club().value());
            case CareerCommand.SetVetoPreferences x -> obj("type","SetVetoPreferences","id",x.id(),"revision",x.revision(),"bans",x.bans(),"picks",x.picks());
            case CareerCommand.UpgradeHq x -> obj("type","UpgradeHq","id",x.id(),"revision",x.revision());
            case CareerCommand.UpgradeScouting x -> obj("type","UpgradeScouting","id",x.id(),"revision",x.revision());
            case CareerCommand.OrderScouting x -> obj("type","OrderScouting","id",x.id(),"revision",x.revision(),"player",x.player().value());
            case CareerCommand.CancelScouting x -> obj("type","CancelScouting","id",x.id(),"revision",x.revision(),"player",x.player().value());
            case CareerCommand.ReleaseCoach x -> obj("type","ReleaseCoach","id",x.id(),"revision",x.revision(),"club",x.club().value());
        };
    }
    /** Decodes one journaled career command.
     * @param v parsed JSON
     * @return command
     * @throws IllegalArgumentException on shape violations or an unknown type
     */
    public static CareerCommand decode(Object v) {
        if(!(v instanceof Map<?,?> probe))throw new IllegalArgumentException("Expected command object");
        return switch(String.valueOf(probe.get("type"))) {
            case "StartNextSeason" -> { var m=exact(v,"type","id","revision");yield new CareerCommand.StartNextSeason(str(m,"id"),lng(m,"revision")); }
            case "SetActiveRoster" -> { var m=exact(v,"type","id","revision","club","order","igl");yield new CareerCommand.SetActiveRoster(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),strings(m,"order").stream().map(CareerPlayerId::new).toList(),new CareerPlayerId(str(m,"igl"))); }
            case "SubmitOffer" -> { var m=exact(v,"type","id","revision","offer");yield new CareerCommand.SubmitOffer(str(m,"id"),lng(m,"revision"),TransferCodec.decodeOffer(m.get("offer"))); }
            case "WithdrawOffer" -> { var m=exact(v,"type","id","revision","offer");yield new CareerCommand.WithdrawOffer(str(m,"id"),lng(m,"revision"),str(m,"offer")); }
            case "ResolveOffers" -> { var m=exact(v,"type","id","revision");yield new CareerCommand.ResolveOffers(str(m,"id"),lng(m,"revision")); }
            case "AcceptSale" -> { var m=exact(v,"type","id","revision","offer");yield new CareerCommand.AcceptSale(str(m,"id"),lng(m,"revision"),str(m,"offer")); }
            case "AcceptPlayerTerms" -> { var m=exact(v,"type","id","revision","offer");yield new CareerCommand.AcceptPlayerTerms(str(m,"id"),lng(m,"revision"),str(m,"offer")); }
            case "CompleteTransfer" -> { var m=exact(v,"type","id","revision","offer");yield new CareerCommand.CompleteTransfer(str(m,"id"),lng(m,"revision"),str(m,"offer")); }
            case "SignCoach" -> { var m=exact(v,"type","id","revision","club","coach","weekly","weeks");yield new CareerCommand.SignCoach(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),str(m,"coach"),lng(m,"weekly"),integer(m,"weeks")); }
            case "ReleasePlayer" -> { var m=exact(v,"type","id","revision","club","player");yield new CareerCommand.ReleasePlayer(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),new CareerPlayerId(str(m,"player"))); }
            case "RebootClub" -> { var m=exact(v,"type","id","revision","club");yield new CareerCommand.RebootClub(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club"))); }
            case "SetVetoPreferences" -> { var m=exact(v,"type","id","revision","bans","picks");yield new CareerCommand.SetVetoPreferences(str(m,"id"),lng(m,"revision"),strings(m,"bans"),strings(m,"picks")); }
            case "UpgradeHq" -> { var m=exact(v,"type","id","revision");yield new CareerCommand.UpgradeHq(str(m,"id"),lng(m,"revision")); }
            case "UpgradeScouting" -> { var m=exact(v,"type","id","revision");yield new CareerCommand.UpgradeScouting(str(m,"id"),lng(m,"revision")); }
            case "OrderScouting" -> { var m=exact(v,"type","id","revision","player");yield new CareerCommand.OrderScouting(str(m,"id"),lng(m,"revision"),new CareerPlayerId(str(m,"player"))); }
            case "CancelScouting" -> { var m=exact(v,"type","id","revision","player");yield new CareerCommand.CancelScouting(str(m,"id"),lng(m,"revision"),new CareerPlayerId(str(m,"player"))); }
            case "ReleaseCoach" -> { var m=exact(v,"type","id","revision","club");yield new CareerCommand.ReleaseCoach(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club"))); }
            default -> throw new IllegalArgumentException("Unknown career command type");
        };
    }
}
