package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.view.SeasonSummary;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Post-tournament report, season summary and the single acknowledgement that opens the next week. */
final class TournamentReportPane extends VBox {
    private final ManagerHost host;
    private final ComboBox<TournamentId> tournaments=new ComboBox<>();
    private final TextArea report=new TextArea(),summary=new TextArea();
    private final Button next=new Button("Acknowledge report — open next week");
    private boolean loading;

    /** Builds the pane.
     * @param host window services
     */
    TournamentReportPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        tournaments.setId("report-tournament");report.setId("report-text");summary.setId("report-summary");next.setId("report-next");
        report.setEditable(false);summary.setEditable(false);summary.setPrefRowCount(11);VBox.setVgrow(report,Priority.ALWAYS);
        tournaments.setOnAction(e->{if(!loading)render();});
        next.setOnAction(e->host.run(()->{host.controller().nextWeek();host.changed();}));
        getChildren().addAll(new Label("Finished tournaments"),tournaments,report,next,new Label("Season so far (open debt stays visible)"),summary);refresh();
    }
    /** Renders the selected tournament for the human club. */
    private void render() {
        var c=host.controller();if(c.state().controlledClub().isEmpty()||tournaments.getValue()==null){report.setText("");return;}
        var r=c.report(tournaments.getValue());var s=c.state();var sb=new StringBuilder();
        sb.append("Placement: ").append(r.placement()).append("   Prize: ").append(ManagerHost.money(r.prize())).append("   Wages that week: ").append(ManagerHost.money(r.wagesPaid())).append("   Cash: ").append(ManagerHost.money(r.cash())).append('\n');
        sb.append("Rating ").append(r.ratingBefore()).append(" → ").append(r.ratingAfter()).append("\nSeries played:\n");
        for(var m:r.matches())sb.append("  vs ").append(s.world().club(m.opponent()).name()).append("  ").append(m.mapsFor()).append(':').append(m.mapsAgainst()).append(m.won()?"  won":"  lost").append('\n');
        sb.append("Observed player totals (statistics only, no causal claims):\n");
        for(var p:r.players())sb.append("  ").append(s.world().player(p.player()).name()).append("  series ").append(p.series()).append(" rounds ").append(p.rounds()).append(" K ").append(p.kills()).append(" D ").append(p.deaths()).append(" A ").append(p.assists()).append('\n');
        if(!r.openLoans().isEmpty())sb.append("Open loans: ").append(r.openLoans().size()).append('\n');
        report.setText(sb.toString());
    }
    /** Re-renders from the controller. */
    void refresh() {
        var c=host.controller();var s=c.state();loading=true;
        var mine=s.controlledClub();var done=s.tournaments().stream().filter(t->t.isFinished()&&(!s.rules().largeWorld()||mine.filter(t.seeding()::contains).isPresent())).map(t->t.id()).toList();var keep=tournaments.getValue();
        tournaments.getItems().setAll(done);tournaments.setValue(done.contains(keep)?keep:done.isEmpty()?null:done.getLast());loading=false;render();
        next.setDisable(s.phase()!=SeasonPhase.TOURNAMENT_REPORT);
        var sum=SeasonSummary.of(s);var sb=new StringBuilder(sum.phase().name()).append('\n');sum.champions().forEach((t,w)->sb.append(t.value()).append(": ").append(s.world().club(w).name()).append('\n'));
        for(var l:sum.clubs())sb.append(s.world().club(l.club()).name()).append("  rating ").append(l.rating()).append("  cash ").append(ManagerHost.money(l.cash())).append(l.openDebt()>0?"  OPEN DEBT "+ManagerHost.money(l.openDebt()):"").append('\n');
        sum.gameOver().ifPresent(g->sb.append("GAME OVER: ").append(g).append('\n'));summary.setText(sb.toString());
    }
}
