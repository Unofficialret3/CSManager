package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.view.*;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** The report of a finished tournament for the human club, the button that opens the next week, the season summary and the played-history database. */
final class ReportsPage extends VBox implements Page {
    private final ManagerHost host;
    private final HistoryPane history;
    private final VBox weekCard=Ui.card("");
    private final Button next=Ui.primary("Open next week");
    private final ComboBox<TournamentId> tournaments=new ComboBox<>();
    private final Ui.Kpi place=Ui.kpi("PLACEMENT"),prize=Ui.kpi("PRIZE MONEY"),wages=Ui.kpi("WAGES THAT WEEK"),rating=Ui.kpi("RATING"),cash=Ui.kpi("CASH");
    private final TableView<TournamentReport.Match> series=Ui.table("No series played in this tournament");
    private final TableView<TournamentReport.PlayerLine> players=Ui.table("No player statistics");
    private final TableView<SeasonSummary.ClubLine> clubs=Ui.table("No clubs");
    private final Label summaryHeader=Ui.label("","muted");
    private final TabPane tabs=new TabPane();
    private boolean loading;

    /** Builds the page.
     * @param host window services
     * @param history history pane shown as its own tab
     */
    ReportsPage(ManagerHost host,HistoryPane history) {
        super(14);this.host=host;this.history=history;getStyleClass().add("page");setPadding(new Insets(16));
        next.setId("report-next");tournaments.setId("report-tournament");next.setOnAction(e->host.run(()->{host.controller().nextWeek();}));
        tournaments.valueProperty().addListener((o,a,b)->{if(!loading)render();});
        Ui.col(series,"Opponent",220,m->host.controller().state().world().club(m.opponent()).name());Ui.col(series,"Maps",80,m->m.mapsFor()+" : "+m.mapsAgainst());Ui.col(series,"Result",90,m->m.mapsFor()>m.mapsAgainst()?"won":"lost");series.setPrefHeight(190);Ui.onDoubleClick(series,m->host.openSeries(m.fixture()));Ui.onDoubleClick(players,l->host.openPlayer(l.player()));
        Ui.col(players,"Player",170,p->host.controller().state().world().player(p.player()).name());Ui.col(players,"Series",70,p->Integer.toString(p.series()));Ui.col(players,"Rounds",70,p->Integer.toString(p.rounds()));Ui.col(players,"Kills",70,p->Integer.toString(p.kills()));Ui.col(players,"Deaths",70,p->Integer.toString(p.deaths()));Ui.col(players,"Assists",70,p->Integer.toString(p.assists()));
        Ui.col(players,"K/D",70,p->p.deaths()==0?"—":String.format("%.2f",p.kills()/(double)p.deaths()));players.setPrefHeight(210);
        Ui.col(clubs,"Club",230,l->host.controller().state().world().club(l.club()).name());Ui.col(clubs,"Rating",80,l->Integer.toString(l.rating()));Ui.col(clubs,"Cash",150,l->ManagerHost.money(l.cash()));Ui.col(clubs,"Open debt",130,l->l.openDebt()>0?ManagerHost.money(l.openDebt()):"");clubs.setPrefHeight(300);
        var reportTab=new Tab("Tournament report",new VBox(12,weekCard,Ui.row(Ui.label("Tournament","muted"),tournaments),new HBox(14,tile(place),tile(prize),tile(wages),tile(rating),tile(cash)),Ui.card("Your series — double-click for the match report",series),Ui.card("Your players — statistics only, no causal claims",players)));
        var summaryTab=new Tab("Season summary",new VBox(12,summaryHeader,Ui.card("All clubs",clubs)));
        var historyTab=new Tab("History database",history);
        tabs.getTabs().addAll(reportTab,summaryTab,historyTab);tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);tabs.setId("reports-tabs");VBox.setVgrow(tabs,Priority.ALWAYS);
        getChildren().addAll(Ui.title("Reports"),tabs);
    }
    /** Brings the tournament report tab to the front, as the Continue button does after a week. */
    void showReport() { tabs.getSelectionModel().select(0); }
    private static Node tile(Ui.Kpi k) { var c=Ui.card("",k);HBox.setHgrow(c,Priority.ALWAYS);c.setPrefWidth(160);return c; }
    @Override public String key() { return "reports"; }
    @Override public String title() { return "Reports"; }
    @Override public Node node() { return this; }
    @Override public int attention() { return host.controller().state().phase()==SeasonPhase.TOURNAMENT_REPORT?1:0; }
    private void render() {
        var c=host.controller();var s=c.state();var id=tournaments.getValue();
        if(s.controlledClub().isEmpty()||id==null) { for(var k:List.of(place,prize,wages,rating,cash))k.set("–","");series.getItems().clear();players.getItems().clear();return; }
        var r=c.report(id);place.set(String.valueOf(r.placement()),"");prize.set(ManagerHost.money(r.prize()),r.prize()>0?"good":"");wages.set(ManagerHost.money(r.wagesPaid()),"");rating.set(r.ratingBefore()+" → "+r.ratingAfter(),r.ratingAfter()>r.ratingBefore()?"good":r.ratingAfter()<r.ratingBefore()?"bad":"");cash.set(ManagerHost.money(r.cash()),r.cash()<0?"bad":"");
        series.getItems().setAll(r.matches());players.getItems().setAll(r.players());
    }
    @Override public void refresh() {
        var c=host.controller();var s=c.state();loading=true;
        var mine=s.controlledClub();var done=s.tournaments().stream().filter(t->t.isFinished()&&(!s.rules().largeWorld()||mine.filter(t.seeding()::contains).isPresent())).map(t->t.id()).toList();var keep=tournaments.getValue();
        tournaments.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(TournamentId t) { return t==null?"":s.rules().largeWorld()?TournamentView.of(s,t).title():t.value(); } @Override public TournamentId fromString(String x) { throw new UnsupportedOperationException(); } });
        tournaments.getItems().setAll(done);tournaments.setValue(done.contains(keep)?keep:done.isEmpty()?null:done.getLast());loading=false;render();
        var kids=weekCard.getChildren();kids.clear();
        if(s.phase()==SeasonPhase.TOURNAMENT_REPORT) {
            kids.addAll(Ui.label("WEEK "+s.week()+" IS OVER","card-title"),Ui.para(s.isBreakWeek()?"This was a transfer break. Use the market and your roster, then open the next week.":"Read the report below, then open the next week. Wages and prize money have been booked.",""),next);next.setDisable(false);
        } else { kids.addAll(Ui.label("WEEK "+s.week(),"card-title"),Ui.para("The next week opens once all series of this week are played.","muted"),next);next.setDisable(true); }
        var sum=SeasonSummary.of(s);var sb=new StringBuilder("Phase: "+sum.phase().name().replace('_',' ').toLowerCase());
        sum.gameOver().ifPresent(g->sb.append(" — GAME OVER: ").append(g));
        if(!sum.champions().isEmpty()) { sb.append("\nChampions: ");sum.champions().forEach((t,w)->sb.append(s.world().club(w).name()).append("  "));}
        summaryHeader.setText(sb.toString());clubs.getItems().setAll(sum.clubs().stream().sorted(Comparator.comparingInt(SeasonSummary.ClubLine::rating).reversed()).toList());
        history.refresh();
    }
}
