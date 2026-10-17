package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Market: free agents, strangers' estimates, offers with a live acceptance preview, club transfers with both consents and the window.
 * Strangers are shown only as estimates; every button is exactly one career command. */
final class TransferPane extends VBox {
    private final ManagerHost host;
    private final ComboBox<CareerPlayerId> freeAgent=new ComboBox<>(),target=new ComboBox<>();
    private final ComboBox<ClubId> seller=new ComboBox<>();
    private final TextField wage=new TextField("1.500,00"),weeks=new TextField("8"),fee=new TextField("0,00");
    private final TextArea candidates=new TextArea(),mail=new TextArea(),outcomes=new TextArea();
    private final TextField offerId=new TextField();
    private final Label preview=new Label(),status=new Label(),reject=new Label();
    private TransferView view;
    private boolean loading;

    /** Builds the pane.
     * @param host window services
     */
    TransferPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        freeAgent.setId("transfer-free-agent");target.setId("transfer-target");seller.setId("transfer-seller");wage.setId("transfer-wage");weeks.setId("transfer-weeks");fee.setId("transfer-fee");
        candidates.setId("transfer-candidates");mail.setId("transfer-mail");outcomes.setId("transfer-outcomes");offerId.setId("transfer-offer-id");preview.setId("transfer-preview");status.setId("transfer-status");reject.setId("transfer-reject");
        for(var t:List.of(candidates,mail,outcomes))t.setEditable(false);candidates.setPrefRowCount(9);mail.setPrefRowCount(5);outcomes.setPrefRowCount(4);
        preview.setWrapText(true);reject.setWrapText(true);reject.setStyle("-fx-text-fill: #f3ae82;");
        var send=new Button("Send free-agent / renewal offer");send.setId("transfer-send");send.setOnAction(e->host.run(()->guard(()->host.controller().offer(freeAgent.getValue(),ContractPane.euros(wage.getText()),Integer.parseInt(weeks.getText().trim())))));
        var resolve=new Button("Resolve offers now");resolve.setId("transfer-resolve");resolve.setOnAction(e->host.run(()->guard(()->host.controller().resolveOffers())));
        var buy=new Button("Offer to buy from club");buy.setId("transfer-buy");buy.setOnAction(e->host.run(()->guard(()->host.controller().offerTransfer(target.getValue(),seller.getValue(),ContractPane.euros(fee.getText()),ContractPane.euros(wage.getText()),Integer.parseInt(weeks.getText().trim())))));
        var withdraw=new Button("Withdraw offer");withdraw.setId("transfer-withdraw");withdraw.setOnAction(e->host.run(()->guard(()->host.controller().withdrawOffer(offerId.getText().trim()))));
        var ask=new Button("Ask clubs");ask.setId("transfer-ask");ask.setOnAction(e->host.run(()->guard(()->host.controller().askClubs())));
        var sale=new Button("Accept sale (own player)");sale.setId("transfer-sale");sale.setOnAction(e->host.run(()->guard(()->host.controller().acceptSale(offerId.getText().trim()))));
        var terms=new Button("Player accepts terms");terms.setId("transfer-terms");terms.setOnAction(e->host.run(()->guard(()->host.controller().acceptPlayerTerms(offerId.getText().trim()))));
        var complete=new Button("Complete transfer");complete.setId("transfer-complete");complete.setOnAction(e->host.run(()->guard(()->host.controller().completeTransfer(offerId.getText().trim()))));
        var next=new Button("Start next season");next.setId("transfer-next-season");next.setOnAction(e->host.run(()->guard(()->host.controller().startNextSeason())));
        seller.setOnAction(e->{if(!loading)reloadTargets();});
        for(var c:List.of(freeAgent,target,seller)) c.valueProperty().addListener((o,a,b)->{if(!loading)updatePreview();});
        for(var f:List.of(wage,weeks,fee))f.textProperty().addListener((o,a,b)->{if(!loading)updatePreview();});
        getChildren().addAll(status,new Label("Free agents and strangers are shown as estimates (true value ±10, never potential)"),candidates,
            new HBox(8,new Label("Free agent"),freeAgent,new Label("Wage €/week"),wage,new Label("Weeks"),weeks,send,resolve),
            new HBox(8,new Label("Club"),seller,new Label("Player"),target,new Label("Fee €"),fee,buy),preview,reject,
            new Label("Offers and consents (buyer post buy:… and seller post sell:… share the offer id)"),mail,
            new HBox(8,new Label("Offer id"),offerId,withdraw,ask,sale,terms,complete),new Label("Recent decisions"),outcomes,next);
        refresh();
    }
    /** Runs a market action and shows its rejection reason in place. */
    private void guard(Runnable action) { try { action.run();reject.setText("");host.changed(); } catch(RuntimeException f) { reject.setText("Rejected: "+f.getMessage());throw f; } }
    /** Describes an estimate without exact values. */
    private static String text(PlayerEstimate e) {
        var sb=new StringBuilder(e.name()+" ("+e.age()+")  ");
        for(var i:e.attributes())sb.append(i.attribute(),0,Math.min(4,i.attribute().length())).append(' ').append((int)i.low()).append('–').append((int)i.high()).append("  ");
        return sb.toString();
    }
    /** Fills the player combo for the chosen club. */
    private void reloadTargets() {
        loading=true;target.getItems().clear();
        if(view!=null&&seller.getValue()!=null)view.clubs().stream().filter(c->c.club().equals(seller.getValue())).findFirst().ifPresent(c->target.getItems().setAll(c.players().stream().map(PlayerEstimate::id).toList()));
        if(!target.getItems().isEmpty())target.setValue(target.getItems().getFirst());loading=false;updatePreview();
    }
    /** Shows the acceptance verdict of the form with exactly the rules and reserve acceptance uses. */
    private void updatePreview() {
        try {
            var c=host.controller();var club=c.state().controlledClub().orElse(null);if(club==null||freeAgent.getValue()==null){preview.setText("");return;}
            int now=c.state().absoluteWeek();long w=ContractPane.euros(wage.getText());int n=Integer.parseInt(weeks.getText().trim());
            var o=new io.github.unofficialret3.cssim.manager.transfer.ContractOffer("preview",club,freeAgent.getValue(),w,n,Optional.empty(),0,now,now+1,c.career().revision());
            var v=TransferView.preview(c.career(),o);
            preview.setText("Free-agent offer: "+(v.accepted()?"would be accepted":"would be rejected — "+v.reason())+". Reserve "+ManagerHost.money(v.reserveCents())+", new wages in horizon "+ManagerHost.money(v.commitmentCents())+", cash "+ManagerHost.money(c.office().cash())+".");
        } catch(RuntimeException ignored) { preview.setText("Enter wage in euros and weeks as numbers."); }
    }
    /** Re-renders from the controller. */
    void refresh() {
        var c=host.controller();if(c.state().controlledClub().isEmpty())return;view=c.market();
        status.setText((view.marketOpen()?"Market open":"Market closed while a series runs or the world is paused")+(view.clubTransfersOpen()?" — transfer window: club transfers with fees are possible":" — club transfers only in the transfer window"));
        var sb=new StringBuilder();for(var e:view.freeAgents())sb.append(text(e)).append("  — asks at least ").append(ManagerHost.money(host.controller().askingWage(e.id()))).append("/week\n");candidates.setText(sb.length()==0?"No free agents.":sb.toString());
        var names=new LinkedHashMap<CareerPlayerId,String>();view.freeAgents().forEach(e->names.put(e.id(),e.name()));view.clubs().forEach(k->k.players().forEach(e->names.put(e.id(),e.name())));
        loading=true;var keepFa=freeAgent.getValue();freeAgent.getItems().setAll(view.freeAgents().stream().map(PlayerEstimate::id).toList());
        freeAgent.setValue(keepFa!=null&&freeAgent.getItems().contains(keepFa)?keepFa:freeAgent.getItems().isEmpty()?null:freeAgent.getItems().getFirst());
        var conv=new javafx.util.StringConverter<CareerPlayerId>() { @Override public String toString(CareerPlayerId id) { return id==null?"":names.getOrDefault(id,c.state().world().player(id).name()); } @Override public CareerPlayerId fromString(String s) { throw new UnsupportedOperationException(); } };
        freeAgent.setConverter(conv);target.setConverter(conv);
        var keepClub=seller.getValue();seller.getItems().setAll(view.clubs().stream().map(TransferView.ClubRow::club).toList());
        var clubNames=new HashMap<ClubId,String>();view.clubs().forEach(k->clubNames.put(k.club(),k.name()));
        seller.setConverter(new javafx.util.StringConverter<ClubId>() { @Override public String toString(ClubId id) { return id==null?"":clubNames.getOrDefault(id,id.value()); } @Override public ClubId fromString(String s) { throw new UnsupportedOperationException(); } });
        seller.setValue(keepClub!=null&&seller.getItems().contains(keepClub)?keepClub:seller.getItems().isEmpty()?null:seller.getItems().getFirst());loading=false;reloadTargets();
        var m=new StringBuilder();
        for(var x:view.mail()) { var o=x.offer();m.append(x.key()).append("  ").append(c.state().world().player(o.player()).name()).append("  wage ").append(ManagerHost.money(o.weeklyCents())).append(" x ").append(o.durationWeeks()).append(" weeks")
            .append(o.seller().map(s->"  from "+s.value()+" fee "+ManagerHost.money(o.feeCents())+"  seller "+(x.sellerAccepted()?"agreed":"open")+", player "+(x.playerAccepted()?"agreed":"open")).orElse("  free agent / renewal")).append('\n'); }
        mail.setText(m.length()==0?"No open offers.":m.toString());
        var h=new StringBuilder();for(var o:view.recent())h.append(o.offerId()).append(": ").append(o.accepted()?"accepted":"rejected — "+o.reason()).append(" (week ").append(o.week()).append(")\n");outcomes.setText(h.length()==0?"Nothing decided yet.":h.toString());
        updatePreview();
    }
}
