package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.transfer.ContractOffer;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.*;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** The market: free agents, other clubs' players, open offers and recent decisions. Strangers are shown only as scouting estimates. */
final class TransfersPage extends VBox implements Page {
    private final ManagerHost host;
    private final Label marketState=Ui.label("","muted");
    private final TableView<Cand> free=Ui.table("No free agents on the market"),clubPlayers=Ui.table("This club has no registered players");
    private final TextField search=new TextField(),faWage=new TextField(),faWeeks=new TextField("8"),buyFee=new TextField("0,00"),buyWage=new TextField(),buyWeeks=new TextField("8");
    private final Label faVerdict=Ui.label("","muted"),buyVerdict=Ui.label("","muted"),faSelected=Ui.label("Select a free agent","strong"),buySelected=Ui.label("Select a player","strong");
    private final ComboBox<ClubId> clubBox=new ComboBox<>();
    private final TableView<Offer> offers=Ui.table("No open offers");
    private final TableView<io.github.unofficialret3.cssim.manager.transfer.OfferOutcome> recent=Ui.table("Nothing decided yet");
    private final Button send=Ui.primary("Send offer"),buy=Ui.primary("Offer to buy"),withdraw=Ui.button("Withdraw"),sale=Ui.button("Accept sale"),terms=Ui.button("Player agrees"),complete=Ui.primary("Complete transfer");
    private final Label feedback=Ui.para("","strong");
    private final Map<String,String> described=new HashMap<>();
    private TransferView view;
    private boolean loading;
    private int attention;

    /** A player as shown in a market table.
     * @param estimate scouting estimate
     * @param asks minimum weekly wage in cents
     * @param club employer or empty
     */
    private record Cand(PlayerEstimate estimate,long asks,Optional<ClubId> club,long askFee,Optional<String> refusal) {
        Cand(PlayerEstimate estimate,long asks,Optional<ClubId> club) { this(estimate,asks,club,0,Optional.empty()); }
        double low() { return estimate.attributes().stream().mapToDouble(PlayerEstimate.Interval::low).average().orElse(0); }
        double high() { return estimate.attributes().stream().mapToDouble(PlayerEstimate.Interval::high).average().orElse(0); }
        String range(int i) { var a=estimate.attributes().get(i);return Math.round(a.low())+"–"+Math.round(a.high()); }
    }
    /** An open offer row.
     * @param mail the post item
     * @param kind direction label
     * @param player player name
     * @param other counter party
     */
    private record Offer(TransferView.Mail mail,String kind,String player,String other) {
        String status() { var o=mail.offer();return o.seller().isEmpty()?"waiting for the decision":"club "+(mail.sellerAccepted()?"agreed":"open")+" · player "+(mail.playerAccepted()?"agreed":"open"); }
    }

    /** Builds the page.
     * @param host window services
     */
    TransfersPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));
        marketState.setId("transfer-status");
        candidateColumns(free,true);candidateColumns(clubPlayers,false);Ui.col(clubPlayers,"Will sell?",200,c->c.refusal().map(r->"no — "+r).orElse("yes, at the asking fee"));Ui.col(clubPlayers,"Club asks (fee)",130,c->ManagerHost.money(c.askFee()));free.setId("transfer-candidates");clubPlayers.setId("transfer-club-players");Ui.onDoubleClick(free,c->host.openPlayer(c.estimate().id()));Ui.onDoubleClick(clubPlayers,c->host.openPlayer(c.estimate().id()));
        search.setPromptText("Search by name");search.setId("transfer-search");search.textProperty().addListener((o,a,b)->{if(!loading)refresh();});
        faWage.setId("transfer-wage");faWeeks.setId("transfer-weeks");buyFee.setId("transfer-fee");buyWage.setId("transfer-buy-wage");buyWeeks.setId("transfer-buy-weeks");faVerdict.setId("transfer-preview");buyVerdict.setId("transfer-buy-preview");
        faVerdict.setWrapText(true);buyVerdict.setWrapText(true);
        free.getSelectionModel().selectedItemProperty().addListener((o,a,c)->{if(!loading&&c!=null){faSelected.setText(host.controller().state().world().player(c.estimate().id()).fullName()+" · "+c.estimate().age()+" years · asks at least "+ManagerHost.money(c.asks())+" / week");faWage.setText(plain(c.asks()));verdict(c,Optional.empty(),0,faWage,faWeeks,faVerdict);}});
        clubPlayers.getSelectionModel().selectedItemProperty().addListener((o,a,c)->{if(!loading&&c!=null){buySelected.setText(host.controller().state().world().player(c.estimate().id()).fullName()+" · "+c.estimate().age()+" years · asks at least "+ManagerHost.money(c.asks())+" / week");buyWage.setText(plain(c.asks()));buyFee.setText(plain(host.controller().askingFee(c.club().orElseThrow(),c.estimate().id())));verdict(c,c.club(),safeEuros(buyFee),buyWage,buyWeeks,buyVerdict);}});
        for(var f:List.of(faWage,faWeeks))f.textProperty().addListener((o,a,b)->{if(!loading)verdict(free.getSelectionModel().getSelectedItem(),Optional.empty(),0,faWage,faWeeks,faVerdict);});
        for(var f:List.of(buyFee,buyWage,buyWeeks))f.textProperty().addListener((o,a,b)->{var c=clubPlayers.getSelectionModel().getSelectedItem();if(!loading&&c!=null)verdict(c,c.club(),safeEuros(buyFee),buyWage,buyWeeks,buyVerdict);});
        feedback.setId("transfer-feedback");feedback.setVisible(false);feedback.setManaged(false);
        send.setId("transfer-send");send.setOnAction(e->{var c=free.getSelectionModel().getSelectedItem();if(c!=null)host.run(()->guard(()->{
            var offer=host.controller().offer(c.estimate().id(),Ui.euros(faWage.getText()),Ui.whole(faWeeks.getText(),"number of weeks"));
            described.put(offer.id(),c.estimate().name()+" (free agent)");
            host.controller().resolveOffers();
            report(offer.id(),c.estimate().name(),"The offer is decided at once for free agents.");}));});
        buy.setId("transfer-buy");buy.setOnAction(e->{var c=clubPlayers.getSelectionModel().getSelectedItem();if(c!=null)host.run(()->guard(()->{
            var offer=host.controller().offerTransfer(c.estimate().id(),c.club().orElseThrow(),Ui.euros(buyFee.getText()),Ui.euros(buyWage.getText()),Ui.whole(buyWeeks.getText(),"number of weeks"));
            described.put(offer.id(),c.estimate().name()+" from "+host.controller().state().world().club(c.club().get()).name());
            host.controller().askClubs();
            report(offer.id(),c.estimate().name(),"Open the Offers tab to follow it.");}));});
        clubBox.setId("transfer-seller");clubBox.valueProperty().addListener((o,a,b)->{if(!loading)showClub();});
        var resolve=Ui.button("Resolve free-agent offers now");resolve.setId("transfer-resolve");resolve.setOnAction(e->host.run(()->{host.controller().resolveOffers();}));
        var faTab=new Tab("Free agents",new VBox(10,Ui.row(search,Ui.grow(),resolve),free,Ui.card("Make an offer",faSelected,Ui.row(Ui.label("Wage € / week","muted"),faWage,Ui.label("Weeks","muted"),faWeeks,send),faVerdict)));
        VBox.setVgrow(free,Priority.ALWAYS);
        var clubsTab=new Tab("Other clubs",new VBox(10,Ui.row(Ui.label("Club","muted"),clubBox),clubPlayers,Ui.card("Buy a player (transfer window only)",buySelected,Ui.row(Ui.label("Fee €","muted"),buyFee,Ui.label("Wage € / week","muted"),buyWage,Ui.label("Weeks","muted"),buyWeeks,buy),buyVerdict)));
        VBox.setVgrow(clubPlayers,Priority.ALWAYS);
        offers.setId("transfer-mail");Ui.col(offers,"Type",110,o->o.kind());Ui.col(offers,"Player",170,Offer::player);Ui.col(offers,"Club",150,Offer::other);
        Ui.col(offers,"Fee",110,o->o.mail().offer().seller().isPresent()?ManagerHost.money(o.mail().offer().feeCents()):"—");Ui.col(offers,"Wage / week",110,o->ManagerHost.money(o.mail().offer().weeklyCents()));Ui.col(offers,"Weeks",60,o->Integer.toString(o.mail().offer().durationWeeks()));
        Ui.col(offers,"Status",230,Offer::status);offers.getSelectionModel().selectedItemProperty().addListener((o,a,b)->{if(!loading)buttons();});offers.setPrefHeight(230);
        withdraw.setId("transfer-withdraw");sale.setId("transfer-sale");terms.setId("transfer-terms");complete.setId("transfer-complete");
        withdraw.setOnAction(e->act(id->host.controller().withdrawOffer(id)));sale.setOnAction(e->act(id->host.controller().acceptSale(id)));terms.setOnAction(e->act(id->host.controller().acceptPlayerTerms(id)));complete.setOnAction(e->act(id->host.controller().completeTransfer(id)));
        var ask=Ui.button("Ask clubs for answers");ask.setId("transfer-ask");ask.setOnAction(e->host.run(()->{host.controller().askClubs();}));
        Ui.col(recent,"Week",60,o->Integer.toString(o.week()));Ui.col(recent,"Offer",260,o->described.getOrDefault(o.offerId(),o.offerId()));Ui.col(recent,"Result",90,o->o.accepted()?"accepted":"rejected");Ui.col(recent,"Reason",400,o->o.accepted()?"":o.reason());recent.setId("transfer-outcomes");recent.setPrefHeight(180);
        var offersTab=new Tab("Offers",new VBox(10,offers,Ui.row(withdraw,sale,terms,complete,Ui.grow(),ask),Ui.label("Free-agent offers are decided when you press “Resolve”. Club transfers need both the selling club and the player to agree, then you complete them.","muted"),Ui.label("RECENT DECISIONS","card-title"),recent));
        var tabs=new TabPane(faTab,clubsTab,offersTab);tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);tabs.setId("transfer-tabs");VBox.setVgrow(tabs,Priority.ALWAYS);
        getChildren().addAll(Ui.title("Transfers"),marketState,feedback,tabs);
    }
    @Override public String key() { return "transfers"; }
    @Override public String title() { return "Transfers"; }
    @Override public Node node() { return this; }
    @Override public int attention() { return attention; }
    private static String plain(long cents) { return ManagerHost.money(cents).replace(" €",""); }
    private static long safeEuros(TextField f) { try { return Ui.euros(f.getText()); } catch(RuntimeException e) { return 0; } }
    private void candidateColumns(TableView<Cand> t,boolean withClub) {
        Ui.col(t,"Player",170,c->c.estimate().name());Ui.col(t,"Age",50,c->Integer.toString(c.estimate().age()));Ui.col(t,"OVR",80,c->Math.round(c.low())+"–"+Math.round(c.high()));Ui.col(t,"Potential",80,c->{var q=host.controller().potential(c.estimate().id());return Math.round(q[0])+"–"+Math.round(q[1]);});
        for(int i=0;i<5;i++) { final int k=i;Ui.col(t,new String[]{"Aim","Rifle","AWP","React","Sense"}[i],72,c->c.range(k)); }
        Ui.col(t,"Asks / week",120,c->ManagerHost.money(c.asks()));
    }
    private void verdict(Cand c,Optional<ClubId> seller,long fee,TextField wage,TextField weeks,Label out) {
        if(c==null) { out.setText("");return; }
        try {
            var ctl=host.controller();var club=ctl.state().controlledClub().orElseThrow();int now=ctl.state().absoluteWeek();
            var o=new ContractOffer("preview",club,c.estimate().id(),Ui.euros(wage.getText()),Ui.whole(weeks.getText(),"number of weeks"),seller,fee,now,now+1,ctl.career().revision());
            var v=TransferView.preview(ctl.career(),o);
            String clubHint=seller.isPresent()?ctl.sellerRefusal(seller.get(),c.estimate().id(),fee).map(r->" The club will not answer: "+r+".").orElse(" The club would agree to this fee."):"";
            out.setText((v.accepted()?"✔ This offer would be accepted by the rules.":"✘ This offer would be rejected — "+v.reason())+clubHint+"  Cash "+ManagerHost.money(ctl.office().cash())+", liquidity reserve "+ManagerHost.money(v.reserveCents())+", new wages in the horizon "+ManagerHost.money(v.commitmentCents())+".");
            out.getStyleClass().removeAll("tone-good","tone-bad");out.getStyleClass().add(v.accepted()?"tone-good":"tone-bad");
        } catch(RuntimeException e) { out.setText("Enter the wage in euros (e.g. 6.500,00) and the weeks as numbers.");out.getStyleClass().removeAll("tone-good","tone-bad"); }
    }
    /** Runs an offer action; a rule that refuses it is shown here, next to the form, and then rethrown for the footer. */
    private void guard(Runnable action) {
        try { action.run(); }
        catch(RuntimeException failure) { feedback.setText("✘ Not sent — "+failure.getMessage());feedback.getStyleClass().removeAll("tone-good","tone-bad","tone-warn");feedback.getStyleClass().add("tone-bad");feedback.setVisible(true);feedback.setManaged(true);throw failure; }
    }
    /** Tells the player what became of an offer just made: decided (with the reason) or still open (with who must still agree). */
    private void report(String offerId,String player,String hint) {
        var m=host.controller().market();var outcome=m.recent().stream().filter(o->o.offerId().equals(offerId)).findFirst();
        String text;String tone;
        if(outcome.isPresent()) { var o=outcome.get();text=o.accepted()?"✔ "+player+" accepted — the contract is signed.":"✘ "+player+" rejected the offer — "+o.reason();tone=o.accepted()?"tone-good":"tone-bad"; }
        else { var open=m.mail().stream().filter(x->x.offer().id().equals(offerId)).findFirst();
            text=open.map(x->"Offer for "+player+" sent. Club: "+(x.sellerAccepted()?"agreed":"no answer yet")+" · player: "+(x.playerAccepted()?"agreed":"no answer yet")+". "+hint).orElse("Offer for "+player+" sent. "+hint);tone="tone-warn";
            if(open.isPresent()&&open.get().offer().seller().isPresent()&&!open.get().sellerAccepted()) {
                var why=host.controller().sellerRefusal(open.get().offer().seller().get(),open.get().offer().player(),open.get().offer().feeCents());
                text+=why.map(r->" The club will not answer because "+r+". Withdraw the offer in the Offers tab or try another player.").orElse(" The club answers shortly."); } }
        feedback.setText(text);feedback.getStyleClass().removeAll("tone-good","tone-bad","tone-warn");feedback.getStyleClass().add(tone);feedback.setVisible(true);feedback.setManaged(true);host.notice(text);
    }
    private void act(java.util.function.Consumer<String> action) {
        var o=offers.getSelectionModel().getSelectedItem();if(o==null)return;host.run(()->{action.accept(o.mail().offer().id());});
    }
    private void buttons() {
        var o=offers.getSelectionModel().getSelectedItem();boolean sel=o!=null;
        var mail=sel?o.mail():null;boolean club=sel&&mail.offer().seller().isPresent();boolean selling=sel&&club&&mail.key().startsWith("sell:");
        withdraw.setDisable(!sel||selling);sale.setDisable(!selling||mail.sellerAccepted());terms.setDisable(!club||mail.playerAccepted());complete.setDisable(!club||!(mail.sellerAccepted()&&mail.playerAccepted()));
    }
    private void showClub() {
        if(view==null)return;var id=clubBox.getValue();clubPlayers.getItems().clear();if(id==null)return;
        view.clubs().stream().filter(k->k.club().equals(id)).findFirst().ifPresent(k->clubPlayers.getItems().setAll(k.players().stream().map(p->{ long fee=host.controller().askingFee(id,p.id());return new Cand(p,host.controller().askingWage(p.id()),Optional.of(id),fee,host.controller().sellerRefusal(id,p.id(),fee)); }).toList()));
    }
    @Override public void refresh() {
        var c=host.controller();if(c.state().controlledClub().isEmpty())return;view=c.market();loading=true;attention=0;
        marketState.setText((view.marketOpen()?"Market open":"Market closed while a series runs")+(view.clubTransfersOpen()?" · transfer window: you can buy players from clubs":" · buying from clubs is only possible in the transfer window (between seasons and in break weeks)"));
        var q=search.getText().trim().toLowerCase(Locale.ROOT);var keep=free.getSelectionModel().getSelectedItem();
        var rows=view.freeAgents().stream().filter(e->q.isEmpty()||e.name().toLowerCase(Locale.ROOT).contains(q)).map(e->new Cand(e,c.askingWage(e.id()),Optional.empty())).sorted(Comparator.comparingDouble((Cand x)->x.low()).reversed()).toList();
        free.getItems().setAll(rows);if(keep!=null)rows.stream().filter(r->r.estimate().id().equals(keep.estimate().id())).findFirst().ifPresent(r->free.getSelectionModel().select(r));
        var keepClub=clubBox.getValue();var names=new HashMap<ClubId,String>();view.clubs().forEach(k->names.put(k.club(),k.name()));
        clubBox.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(ClubId id) { return id==null?"":names.getOrDefault(id,id.value()); } @Override public ClubId fromString(String s) { throw new UnsupportedOperationException(); } });
        clubBox.getItems().setAll(view.clubs().stream().map(TransferView.ClubRow::club).toList());clubBox.setValue(keepClub!=null&&clubBox.getItems().contains(keepClub)?keepClub:clubBox.getItems().isEmpty()?null:clubBox.getItems().getFirst());showClub();
        var world=c.state().world();var os=new ArrayList<Offer>();
        for(var m:view.mail()) { var o=m.offer();boolean sell=m.key().startsWith("sell:");
            String kind=o.seller().isEmpty()?(world.ownerOf(o.player()).equals(Optional.of(o.buyer()))?"Renewal":"Free agent"):sell?"Selling":"Buying";
            String other=o.seller().isEmpty()?"":world.club(sell?o.buyer():o.seller().get()).name();os.add(new Offer(m,kind,world.player(o.player()).name(),other)); }
        var keepOffer=offers.getSelectionModel().getSelectedItem();offers.getItems().setAll(os);recent.getItems().setAll(view.recent());
        if(keepOffer!=null)os.stream().filter(o->o.mail().key().equals(keepOffer.mail().key())).findFirst().ifPresent(o->offers.getSelectionModel().select(o));
        attention+=(int)os.stream().filter(o->o.mail().key().startsWith("sell:")&&!o.mail().sellerAccepted()).count();
        loading=false;buttons();verdict(free.getSelectionModel().getSelectedItem(),Optional.empty(),0,faWage,faWeeks,faVerdict);
    }
}
