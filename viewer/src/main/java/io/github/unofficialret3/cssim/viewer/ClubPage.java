package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.contracts.CoachCandidate;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.*;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Everything about running the club's people and facilities: contracts and staff, the scouting department and the headquarters. */
final class ClubPage extends VBox implements Page {
    private final ManagerHost host;
    private final TabPane tabs=new TabPane();
    private int attention;
    // contracts and staff
    private final VBox todo=new VBox(6);
    private final TableView<ContractView.Row> contracts=Ui.table("No contracts");
    private final TextField renewWage=new TextField(),renewWeeks=new TextField("26");
    private final Button renew=Ui.primary("Offer renewal"),releasePlayer=Ui.button("Release player…","danger");
    private final Label renewVerdict=Ui.label("","muted"),sponsorLabel=Ui.label("","muted"),coachLabel=Ui.label("","strong"),reserveLabel=Ui.label("","muted");
    private final TableView<TransferView.CoachRow> coaches=Ui.table("No coaches");
    private final TextField coachWage=new TextField("750,00"),coachWeeks=new TextField("8");
    private final Button hire=Ui.primary("Hire coach"),release=Ui.button("Release coach","danger");
    // scouting
    private final Label scoutHeader=Ui.label("","strong");
    private final Button scoutUpgrade=Ui.primary("Upgrade department"),scoutOrder=Ui.primary("Order scouting"),scoutCancel=Ui.button("Cancel selected order");
    private final TableView<ScoutCand> scoutTable=Ui.table("No players found");
    private final TableView<ScoutingView.OrderRow> orderTable=Ui.table("No running orders");
    private final TableView<ScoutingView.ReportRow> reportTable=Ui.table("Nothing scouted yet");
    private final TextField scoutSearch=new TextField();
    // headquarters
    private final Label hqHeader=Ui.label("","strong"),hqEffect=Ui.label("","muted");
    private final Button hqBuild=Ui.primary("Build next level");
    private final TableView<HqView.LevelRow> hqLevels=Ui.table("No levels");
    // map veto
    private static final String NO_PREF="No preference",BAN="Always ban",PICK="Prefer to pick";
    private final javafx.collections.ObservableList<VetoRow> vetoRows=javafx.collections.FXCollections.observableArrayList();
    private final TableView<VetoRow> vetoTable=Ui.table("No maps");
    private final Button vetoSave=Ui.primary("Save veto preferences"),vetoUp=Ui.button("Move up"),vetoDown=Ui.button("Move down"),vetoReset=Ui.button("Reset to the saved ones");
    private final Label vetoSummary=Ui.para("","muted");
    private boolean vetoDirty;
    private boolean loading;
    /** One map in the veto table.
     * @param map map id
     * @param pref preference text
     */
    private record VetoRow(String map,javafx.beans.property.SimpleStringProperty pref) { }

    /** A scoutable player.
     * @param id player
     * @param name name
     * @param club club name or "Free agent"
     * @param age age
     * @param margin current half-width of the estimate
     */
    private record ScoutCand(CareerPlayerId id,String name,String club,int age,int margin) { }

    /** Builds the page.
     * @param host window services
     */
    ClubPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);tabs.setId("club-tabs");VBox.setVgrow(tabs,Priority.ALWAYS);
        tabs.getTabs().addAll(new Tab("Contracts & staff",contractsTab()),new Tab("Scouting",scoutingTab()),new Tab("Headquarters",hqTab()),new Tab("Map veto",vetoTab()));
        getChildren().addAll(Ui.title("Club"),tabs);
    }
    @Override public String key() { return "club"; }
    @Override public String title() { return "Club"; }
    @Override public Node node() { return this; }
    @Override public int attention() { return attention; }

    private Node contractsTab() {
        contracts.setId("contracts-list");todo.setId("contracts-warnings");reserveLabel.setId("contracts-reserve");coachLabel.setId("contracts-coach");
        Ui.col(contracts,"Player",170,ContractView.Row::name);Ui.col(contracts,"Role",80,r->r.inLineup()?"Lineup":"Bench");Ui.col(contracts,"Wage / week",120,r->ManagerHost.money(r.weeklyCents()));
        Ui.col(contracts,"From week",80,r->Integer.toString(r.startWeek()));Ui.col(contracts,"Until week",90,r->Integer.toString(r.endWeek()-1));Ui.col(contracts,"Weeks left",90,r->r.entitled()?Integer.toString(r.weeksLeft()):"—");Ui.col(contracts,"Status",120,r->r.entitled()?"":"not effective");
        contracts.setPrefHeight(230);Ui.onDoubleClick(contracts,r->host.openPlayer(r.player()));Ui.onDoubleClick(scoutTable,r->host.openPlayer(r.id()));contracts.getSelectionModel().selectedItemProperty().addListener((o,a,r)->{if(!loading&&r!=null){renewWage.setText(plain(host.controller().askingWage(r.player())));verdict();}});
        renewWage.setId("contracts-renew-wage");renewWeeks.setId("contracts-renew-weeks");renew.setId("contracts-renew");renewVerdict.setWrapText(true);
        for(var f:List.of(renewWage,renewWeeks))f.textProperty().addListener((o,a,b)->{if(!loading)verdict();});
        renew.setOnAction(e->{var r=contracts.getSelectionModel().getSelectedItem();if(r!=null)host.run(()->{host.controller().offer(r.player(),Ui.euros(renewWage.getText()),Ui.whole(renewWeeks.getText(),"number of weeks"));host.controller().resolveOffers();});});
        releasePlayer.setId("contracts-release-player");
        releasePlayer.setOnAction(e->{var r=contracts.getSelectionModel().getSelectedItem();if(r==null)return;
            long sev=host.controller().severanceFor(r.player());
            if(Ui.confirm("Release "+r.name()+"? "+(sev>0?"His severance of "+ManagerHost.money(sev)+" is paid now.":"No severance is due.")+" His contract ends and, if he plays, his lineup slot must be filled again.","Release player"))host.run(()->{host.controller().releasePlayer(r.player());}); });
        Ui.col(coaches,"Coach",120,c->CoachCandidate.nameOf(c.id()));Ui.col(coaches,"Specialty",160,TransferView.CoachRow::specialty);Ui.col(coaches,"Asks at least / week",160,c->ManagerHost.money(c.minimumWeeklyCents()));coaches.setPrefHeight(150);
        coaches.getSelectionModel().selectedItemProperty().addListener((o,a,c)->{if(!loading&&c!=null)coachWage.setText(plain(c.minimumWeeklyCents()));});
        coachWage.setId("contracts-wage");coachWeeks.setId("contracts-weeks");hire.setId("contracts-hire");release.setId("contracts-release");
        hire.setOnAction(e->{var c=coaches.getSelectionModel().getSelectedItem();if(c!=null)host.run(()->{host.controller().signCoach(c.id(),Ui.euros(coachWage.getText()),Ui.whole(coachWeeks.getText(),"number of weeks"));});});
        release.setOnAction(e->host.run(()->{host.controller().releaseCoach();}));
        var contractCard=Ui.card("Player contracts — soonest end first",contracts,Ui.row(Ui.label("Renew selected: wage € / week","muted"),renewWage,Ui.label("weeks","muted"),renewWeeks,renew,Ui.grow(),releasePlayer),renewVerdict);
        var staffCard=Ui.card("Coach and sponsor",coachLabel,sponsorLabel,Ui.label("A coach only helps development while the paid contract is effective. Releasing ends future wages at once; the week already booked is not refunded.","muted"),coaches,Ui.row(Ui.label("Wage € / week","muted"),coachWage,Ui.label("weeks","muted"),coachWeeks,hire,release));
        var box=new VBox(12,Ui.card("Needs your attention",todo),contractCard,staffCard,reserveLabel);
        var scroll=new ScrollPane(box);scroll.setFitToWidth(true);return scroll;
    }
    private static String plain(long cents) { return ManagerHost.money(cents).replace(" €",""); }
    private void verdict() {
        var r=contracts.getSelectionModel().getSelectedItem();if(r==null) { renewVerdict.setText("Select a contract to renew.");return; }
        try {
            var ctl=host.controller();int now=ctl.state().absoluteWeek();
            var o=new io.github.unofficialret3.cssim.manager.transfer.ContractOffer("preview",ctl.state().controlledClub().orElseThrow(),r.player(),Ui.euros(renewWage.getText()),Ui.whole(renewWeeks.getText(),"number of weeks"),Optional.empty(),0,now,now+1,ctl.career().revision());
            var v=TransferView.preview(ctl.career(),o);renewVerdict.setText(v.accepted()?"✔ This renewal would be accepted.":"✘ Would be rejected — "+v.reason());
            renewVerdict.getStyleClass().removeAll("tone-good","tone-bad");renewVerdict.getStyleClass().add(v.accepted()?"tone-good":"tone-bad");
        } catch(RuntimeException e) { renewVerdict.setText("Enter the wage in euros (e.g. 6.500,00) and the weeks as numbers."); }
    }
    private Node scoutingTab() {
        scoutHeader.setId("scouting-header");scoutTable.setId("scouting-candidates");orderTable.setId("scouting-orders");reportTable.setId("scouting-reports");scoutUpgrade.setId("scouting-upgrade");scoutOrder.setId("scouting-order");scoutCancel.setId("scouting-cancel");
        Ui.col(scoutTable,"Player",170,ScoutCand::name);Ui.col(scoutTable,"Club",150,ScoutCand::club);Ui.col(scoutTable,"Age",50,c->Integer.toString(c.age()));Ui.col(scoutTable,"Known to",90,c->"±"+c.margin());
        scoutTable.setPrefHeight(260);scoutSearch.setPromptText("Search by name or club");scoutSearch.textProperty().addListener((o,a,b)->{if(!loading)refreshScouting();});
        Ui.col(orderTable,"Player",170,ScoutingView.OrderRow::name);Ui.col(orderTable,"Club",150,r->r.club().map(c->host.controller().state().world().club(c).name()).orElse("Free agent"));Ui.col(orderTable,"Weeks",60,r->Integer.toString(r.weeksDone()));Ui.col(orderTable,"Now",70,r->"±"+r.margin());Ui.col(orderTable,"Next week",90,r->"±"+r.nextMargin());orderTable.setPrefHeight(130);
        Ui.col(reportTable,"Player",170,ScoutingView.ReportRow::name);Ui.col(reportTable,"Club",150,r->r.club().map(c->host.controller().state().world().club(c).name()).orElse("Free agent"));Ui.col(reportTable,"Potential",90,r->{var q=host.controller().potential(r.player());return Math.round(q[0])+"–"+Math.round(q[1]);});Ui.col(reportTable,"Known to",90,r->"±"+r.margin());Ui.col(reportTable,"Week",60,r->Integer.toString(r.week()));Ui.col(reportTable,"",90,r->r.complete()?"finished":"");reportTable.setPrefHeight(140);
        scoutUpgrade.setOnAction(e->host.run(()->{host.controller().upgradeScouting();}));
        scoutOrder.setOnAction(e->{var c=scoutTable.getSelectionModel().getSelectedItem();if(c!=null)host.run(()->{host.controller().orderScouting(c.id());});});
        scoutCancel.setOnAction(e->{var o=orderTable.getSelectionModel().getSelectedItem();if(o!=null)host.run(()->{host.controller().cancelScouting(o.player());});});
        var box=new VBox(12,Ui.card("Scouting department",scoutHeader,scoutUpgrade,Ui.label("Scouting only narrows what you know about other players; their real skills never change.","muted")),
            Ui.card("Order scouting",scoutSearch,scoutTable,scoutOrder),Ui.card("Running orders",orderTable,scoutCancel),Ui.card("What you know",reportTable));
        var scroll=new ScrollPane(box);scroll.setFitToWidth(true);return scroll;
    }
    private Node vetoTab() {
        vetoTable.setId("veto-table");vetoTable.setEditable(true);vetoTable.setItems(vetoRows);vetoTable.setPrefHeight(300);
        Ui.col(vetoTable,"Priority",80,r->Integer.toString(vetoRows.indexOf(r)+1));Ui.col(vetoTable,"Map",180,VetoRow::map);
        var pref=new TableColumn<VetoRow,String>("Preference");pref.setPrefWidth(200);pref.setCellValueFactory(d->d.getValue().pref());
        pref.setCellFactory(javafx.scene.control.cell.ComboBoxTableCell.forTableColumn(NO_PREF,BAN,PICK));pref.setEditable(true);pref.setOnEditCommit(e->{e.getRowValue().pref().set(e.getNewValue());vetoDirty=true;vetoTable.refresh();});
        vetoTable.getColumns().add(pref);
        vetoUp.setOnAction(e->moveVeto(-1));vetoDown.setOnAction(e->moveVeto(1));vetoReset.setOnAction(e->{vetoDirty=false;loadVeto();});
        vetoSave.setId("veto-save");vetoSave.setOnAction(e->host.run(()->{
            var bans=vetoRows.stream().filter(r->r.pref().get().equals(BAN)).map(VetoRow::map).toList();var picks=vetoRows.stream().filter(r->r.pref().get().equals(PICK)).map(VetoRow::map).toList();
            host.controller().setVetoPreferences(bans,picks);vetoDirty=false;host.notice("Veto preferences saved.");}));
        var box=new VBox(12,Ui.card("Automatic map veto",Ui.para("Used whenever your series runs in Watch or Instant mode, and as the suggested choice in Control mode. When it is your turn to ban, the first map marked “Always ban” that is still in the pool is banned; when it is your turn to pick, the first map marked “Prefer to pick” is picked. Higher in the list means more important. If none applies, the engine's own recommendation is used.","muted"),
            vetoTable,Ui.row(vetoUp,vetoDown,Ui.grow(),vetoReset,vetoSave),vetoSummary));
        var scroll=new ScrollPane(box);scroll.setFitToWidth(true);return scroll;
    }
    private void moveVeto(int delta) {
        int i=vetoTable.getSelectionModel().getSelectedIndex(),j=i+delta;if(i<0||j<0||j>=vetoRows.size())return;
        var a=vetoRows.get(i);vetoRows.set(i,vetoRows.get(j));vetoRows.set(j,a);vetoTable.getSelectionModel().select(j);vetoDirty=true;vetoTable.refresh();
    }
    /** Shows the saved preferences: marked maps first in their saved order, then the rest in pool order. */
    private void loadVeto() {
        var prefs=host.controller().vetoPreferences();var rows=new ArrayList<VetoRow>();
        for(var m:prefs.bans())rows.add(new VetoRow(m,new javafx.beans.property.SimpleStringProperty(BAN)));
        for(var m:prefs.picks())rows.add(new VetoRow(m,new javafx.beans.property.SimpleStringProperty(PICK)));
        for(var m:host.controller().mapPool())if(rows.stream().noneMatch(r->r.map().equals(m)))rows.add(new VetoRow(m,new javafx.beans.property.SimpleStringProperty(NO_PREF)));
        vetoRows.setAll(rows);
        vetoSummary.setText(prefs.isEmpty()?"No preference saved: the engine's recommendation is used.":"Saved — always ban: "+(prefs.bans().isEmpty()?"nothing":String.join(", ",prefs.bans()))+" · prefer to pick: "+(prefs.picks().isEmpty()?"nothing":String.join(", ",prefs.picks())));
    }
    private Node hqTab() {
        hqHeader.setId("hq-header");hqEffect.setId("hq-effect");hqBuild.setId("hq-upgrade");hqLevels.setId("hq-levels");hqEffect.setWrapText(true);
        Ui.col(hqLevels,"Level",60,r->(r.built()?"✔ ":"")+r.level());Ui.col(hqLevels,"Price",140,r->ManagerHost.money(r.costCents()));Ui.col(hqLevels,"Training quality",140,r->"+"+r.qualityBonus());Ui.col(hqLevels,"Development gain",150,r->String.format("≈ +%.1f %%",r.xpBonusPercent()));hqLevels.setPrefHeight(180);
        hqBuild.setOnAction(e->host.run(()->{host.controller().upgradeHq();}));
        var box=new VBox(12,Ui.card("Training facility",hqHeader,hqEffect,hqLevels,hqBuild));var scroll=new ScrollPane(box);scroll.setFitToWidth(true);return scroll;
    }
    private void refreshScouting() {
        var c=host.controller();var v=c.scouting();var world=c.state().world();
        if(!v.available()) { scoutHeader.setText("Scouting belongs to the large world.");scoutUpgrade.setDisable(true);scoutOrder.setDisable(true);scoutCancel.setDisable(true);scoutTable.getItems().clear();orderTable.getItems().clear();reportTable.getItems().clear();return; }
        scoutHeader.setText("Level "+v.level()+" of "+v.maxLevel()+" · "+v.orders().size()+" of "+v.capacity()+" orders running · an order costs "+ManagerHost.money(v.orderCostCents())+" · cash "+ManagerHost.money(v.cashCents())+v.nextLevelCostCents().map(x->" · next level "+ManagerHost.money(x)).orElse(" · highest level"));
        scoutUpgrade.setDisable(v.nextLevelCostCents().isEmpty());scoutOrder.setDisable(false);scoutCancel.setDisable(false);
        var q=scoutSearch.getText().trim().toLowerCase(Locale.ROOT);var m=c.market();var rows=new ArrayList<ScoutCand>();
        for(var e:m.freeAgents())rows.add(new ScoutCand(e.id(),e.name(),"Free agent",e.age(),(int)Math.round(margin(e))));
        for(var k:m.clubs())for(var e:k.players())rows.add(new ScoutCand(e.id(),e.name(),k.name(),e.age(),(int)Math.round(margin(e))));
        var keep=scoutTable.getSelectionModel().getSelectedItem();
        var shown=rows.stream().filter(r->q.isEmpty()||r.name().toLowerCase(Locale.ROOT).contains(q)||r.club().toLowerCase(Locale.ROOT).contains(q)).sorted(Comparator.comparingInt(ScoutCand::margin).reversed().thenComparing(ScoutCand::name)).limit(200).toList();
        scoutTable.getItems().setAll(shown);if(keep!=null)shown.stream().filter(r->r.id().equals(keep.id())).findFirst().ifPresent(r->scoutTable.getSelectionModel().select(r));
        orderTable.getItems().setAll(v.orders());reportTable.getItems().setAll(v.reports());
    }
    private static double margin(PlayerEstimate e) { var a=e.attributes().getFirst();return (a.high()-a.low())/2; }
    @Override public void refresh() {
        var c=host.controller();if(c.state().controlledClub().isEmpty())return;loading=true;attention=0;
        var v=c.contracts();var keep=contracts.getSelectionModel().getSelectedItem();
        contracts.getItems().setAll(v.contracts());if(keep!=null)v.contracts().stream().filter(r->r.contractId().equals(keep.contractId())).findFirst().ifPresent(r->contracts.getSelectionModel().select(r));
        todo.getChildren().clear();var all=new ArrayList<>(v.rosterIssues());all.addAll(v.warnings());
        for(var w:all) { var l=Ui.label("• "+w,"tone-warn");l.setWrapText(true);todo.getChildren().add(l);attention++; }
        if(all.isEmpty())todo.getChildren().add(Ui.label("Nothing to do.","muted"));
        reserveLabel.setText("Liquidity reserve through week "+v.reserveThroughWeek()+": "+ManagerHost.money(v.reserveCents())+" — every offer and hire is checked against it; income is never counted.");
        sponsorLabel.setText(v.sponsor().map(x->"Sponsor: "+ManagerHost.money(x.weeklyCents())+" per week, weeks "+x.startWeek()+"–"+(x.endWeek()-1)).orElse("No sponsor."));
        coachLabel.setText(v.coach().map(x->"Coach "+CoachCandidate.nameOf(x.coachId())+": "+ManagerHost.money(x.weeklyCents())+" per week, weeks "+x.startWeek()+"–"+(x.endWeek()-1)).orElse("No coach — development has no coaching bonus."));
        release.setDisable(v.coach().isEmpty());hire.setDisable(false);
        var keepCoach=coaches.getSelectionModel().getSelectedItem();coaches.getItems().setAll(c.market().coaches());
        if(!coaches.getItems().isEmpty()) { var again=keepCoach==null?null:coaches.getItems().stream().filter(x->x.id().equals(keepCoach.id())).findFirst().orElse(null);coaches.getSelectionModel().select(again!=null?again:coaches.getItems().getFirst()); }
        refreshScouting();if(vetoRows.isEmpty()||!vetoDirty)loadVeto();
        var hq=c.hq();
        if(!hq.available()) { hqHeader.setText("The headquarters belong to the large world.");hqEffect.setText("");hqBuild.setDisable(true);hqLevels.getItems().clear(); }
        else { hqHeader.setText("Level "+hq.level()+" of "+hq.maxLevel()+" · cash "+ManagerHost.money(hq.cashCents())+hq.nextCostCents().map(x->" · next level "+ManagerHost.money(x)).orElse(" · highest level"));
            hqEffect.setText("Your whole squad trains with +"+hq.qualityBonus()+" coaching quality (≈ +"+String.format("%.1f",hq.xpBonusPercent())+" % development gain), on top of a hired coach. No effect on the matches themselves.");
            hqBuild.setDisable(hq.nextCostCents().isEmpty());hqLevels.getItems().setAll(hq.levels()); }
        loading=false;verdict();
    }
}
