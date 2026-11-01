package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.career.CareerPhase;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** The home page: what happens next (with the match buttons), the club's results, board goals, messages, money and the standing around the club. */
final class DashboardPage extends VBox implements Page {
    private final ManagerHost host;
    private final VBox nextCard=Ui.card("");
    private final VBox bracketBox=new VBox(8);private final VBox bracketCard=Ui.card("Your tournament",bracketBox);
    private final VBox resultsBox=new VBox(4),goalsBox=new VBox(6),inboxBox=new VBox(6),moneyBox=new VBox(4);
    private final TableView<Line> table=Ui.table("No ranking yet");
    private int attention;

    /** One row of the mini ranking.
     * @param position rank
     * @param club club
     * @param name club name
     * @param tier tier name or empty
     * @param points rating
     * @param you whether it is the human club
     */
    private record Line(int position,ClubId club,String name,String tier,int points,boolean you) { }

    /** Builds the page.
     * @param host window services
     */
    DashboardPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));
        Ui.col(table,"#",44,l->Integer.toString(l.position()));Ui.col(table,"Club",190,Line::name);Ui.col(table,"Tier",90,Line::tier);Ui.col(table,"Points",80,l->Integer.toString(l.points()));
        Ui.highlight(table,Line::you);table.setPrefHeight(256);table.setMinHeight(256);table.setMaxHeight(256);table.setId("dashboard-ranking");
        var left=new VBox(14,nextCard,bracketCard,Ui.card("Your latest series — click for the match report",resultsBox),Ui.card("Standing around your club",table));
        var right=new VBox(14,Ui.card("Board goals",goalsBox),Ui.card("Messages",inboxBox),Ui.card("Money",moneyBox));
        left.setPrefWidth(620);right.setPrefWidth(420);HBox.setHgrow(left,Priority.ALWAYS);HBox.setHgrow(right,Priority.ALWAYS);
        nextCard.setId("dashboard-next");
        getChildren().addAll(Ui.title("Dashboard"),new HBox(14,left,right));
    }
    @Override public String key() { return "dashboard"; }
    @Override public String title() { return "Dashboard"; }
    @Override public Node node() { return this; }
    @Override public int attention() { return attention; }
    /** Re-renders from the controller. */
    @Override public void refresh() {
        var c=host.controller();var s=c.state();
        if(s.controlledClub().isEmpty()) { nextCard.getChildren().setAll(Ui.label("No club is controlled.","muted"));return; }
        var club=s.controlledClub().get();attention=0;
        renderNext(c,s,club);renderBracket(c,s,club);renderResults(s,club);renderGoals(c);renderMessages(c);renderMoney(c);renderRanking(s,club);
    }
    private void renderNext(ManagerController c,io.github.unofficialret3.cssim.manager.season.SeasonState s,ClubId club) {
        var kids=nextCard.getChildren();kids.setAll(Ui.label("What happens next","card-title"));
        var phase=s.phase();
        if(c.career().phase()==CareerPhase.ROSTER_DECISION) {
            kids.addAll(Ui.label("Your roster needs a decision","big"),Ui.label("A contract ended or a place is empty. Fix the roster in the Club page before the next series.","muted"),action("Open contracts",()->host.goTo("club")));attention++;return;
        }
        switch(phase) {
            case MATCH_PENDING -> {
                if(c.humanPlaysNext()) {
                    var report=c.opponentReport();
                    String opp=report.map(OpponentReportView::name).orElse("your opponent");
                    kids.add(Ui.label("Next series: "+opp,"big"));
                    report.ifPresent(r->{
                        kids.add(Ui.row(Ui.badge("Rank "+r.rank(),"accent"),r.tier().map(t->Ui.badge(t,"")).orElse(Ui.badge("","")),Ui.label(r.points()+" points","muted"),Ui.label("Head-to-head "+r.wins()+" : "+r.losses(),"muted")));
                        if(!r.form().isEmpty()) { var form=new HBox(4);form.getChildren().add(Ui.label("Their form","muted"));for(var p:r.form())form.getChildren().add(Ui.badge((p.won()?"W ":"L ")+p.own()+":"+p.other(),p.won()?"good":"bad"));kids.add(form); }
                        kids.add(Ui.label("Caller: "+r.caller(),"muted"));
                    });
                    kids.add(Ui.label("Choose how to play it:","muted"));
                    var control=Ui.primary("Control");control.setId("dash-control");control.setOnAction(e->host.playNext(MatchMode.CONTROL));
                    var watch=Ui.button("Watch");watch.setId("dash-watch");watch.setOnAction(e->host.playNext(MatchMode.WATCH));
                    var instant=Ui.button("Instant");instant.setId("dash-instant");instant.setOnAction(e->host.playNext(MatchMode.INSTANT));
                    kids.addAll(Ui.row(control,watch,instant),Ui.para("Control: you decide veto, side, buy and tactics · Watch: recommendations accepted, paced view · Instant: fast run in the background.","muted"));
                    attention++;
                } else {
                    int due=s.dueFixtures().size();
                    var breakTitle=Ui.label(s.isBreakWeek()?"Transfer break":"Your club has no series now","big");breakTitle.setId("dashboard-next-title");
                    kids.addAll(breakTitle,Ui.label(due>0?due+" other series are ready to be played.":"Nothing is due.","muted"),action(due>0?"Play other matches":"Continue",host::advance));
                }
            }
            case MATCH_RUNNING -> kids.addAll(Ui.label("A series is in progress","big"),action("Resume match",host::advance));
            case TOURNAMENT_REPORT -> {
                var weekTitle=Ui.label(s.isBreakWeek()?"Transfer break — week "+s.week():"Week "+s.week()+" is over","big");weekTitle.setId("dashboard-next-title");
                kids.addAll(weekTitle,Ui.label(s.isBreakWeek()?"No series this week. Use the market and your roster, then open the next week.":"Read the report, then open the next week.","muted"),Ui.row(action("Open report",host::advance),Ui.button("Skip to next week")));
                ((Button)((HBox)kids.getLast()).getChildren().get(1)).setOnAction(e->host.run(c::nextWeek));
            }
            case SEASON_FINISHED -> {
                long bonus=s.finance().ledger(club).entries().stream().filter(e->e.kind()==io.github.unofficialret3.cssim.manager.finance.LedgerEntry.Kind.BOARD_BONUS&&e.id().startsWith("board-s"+s.seasonIndex()+"-")).mapToLong(e->e.amount()).sum();
                kids.addAll(Ui.label("Season "+s.seasonIndex()+" is finished","big"),Ui.para(bonus>0?"The board paid "+ManagerHost.money(bonus)+" for the goals you met.":"The board paid no bonus this season.",bonus>0?"tone-good":"muted"),
                    Ui.para("The transfer window is open: renew contracts, sign players and fix your roster. When you are ready, start the next season.","muted"),Ui.row(action("Start next season",host::advance),Ui.button("Open transfers")));
                ((Button)((HBox)kids.getLast()).getChildren().get(1)).setOnAction(e->host.goTo("transfers"));
            }
            case DEBT_DECISION -> { kids.addAll(Ui.label("Your club is in debt","big"),Ui.label("Accept a loan or decline it (which ends the career).","muted"),action("Open finances",()->host.goTo("finances")));attention++; }
            case GAME_OVER -> kids.addAll(Ui.label("Game over","big"),Ui.label(SeasonSummary.of(s).gameOver().orElse("The career has ended."),"muted"));
        }
    }
    /** Draws the tournament the human club is playing in this week, if any. */
    private void renderBracket(ManagerController c,io.github.unofficialret3.cssim.manager.season.SeasonState s,ClubId club) {
        var running=s.rules().largeWorld()?BracketView.runningOf(s,club):java.util.Optional.<io.github.unofficialret3.cssim.manager.tournament.TournamentId>empty();
        bracketCard.setVisible(running.isPresent());bracketCard.setManaged(running.isPresent());bracketBox.getChildren().clear();
        if(running.isEmpty())return;
        var view=BracketView.of(s,running.get(),club);
        int tall=Math.max(view.group().size()*26+34,view.rounds().stream().mapToInt(r->r.slots().size()).max().orElse(0)*64+40)+24;tall=Math.min(Math.max(tall,120),400);
        var scroll=new ScrollPane(new BracketPane(view,host::openSeries));scroll.setFitToHeight(true);scroll.setPrefHeight(tall);scroll.setMinHeight(tall);scroll.setMaxHeight(tall);scroll.setId("dash-bracket");
        bracketBox.getChildren().addAll(Ui.label(view.title(),"strong"),scroll);
    }
    private Button action(String text,Runnable r) { var b=Ui.primary(text);b.setOnAction(e->host.run(r::run));return b; }
    private void renderResults(io.github.unofficialret3.cssim.manager.season.SeasonState s,ClubId club) {
        resultsBox.getChildren().clear();int shown=0;var results=s.results();
        for(int i=results.size()-1;i>=0&&shown<6;i--) {
            var r=results.get(i);var p=s.preparedFor(r.fixtureId());if(p.isEmpty())continue;var m=p.get();
            if(!m.clubA().equals(club)&&!m.clubB().equals(club))continue;
            boolean a=m.clubA().equals(club);var other=a?m.clubB():m.clubA();boolean won=r.winner().equals(club);
            var title=s.tournamentOf(r.fixtureId()).map(t->TournamentView.of(s,t.id()).title()).orElse("");
            var line=Ui.row(Ui.badge(won?"WIN":"LOSS",won?"good":"bad"),Ui.label((a?r.scoreA():r.scoreB())+" : "+(a?r.scoreB():r.scoreA()),"strong"),Ui.label("vs "+s.world().club(other).name(),""),Ui.grow(),Ui.label(title,"muted"),Ui.label("Details ›","tone-accent"));
            line.setCursor(javafx.scene.Cursor.HAND);final var fixture=r.fixtureId();line.setOnMouseClicked(e->host.openSeries(fixture));line.setId("dash-series-"+shown);resultsBox.getChildren().add(line);shown++;
        }
        if(shown==0)resultsBox.getChildren().add(Ui.label("No series played yet this season.","muted"));
    }
    private void renderGoals(ManagerController c) {
        goalsBox.getChildren().clear();var g=c.boardGoals();
        for(var goal:g.goals()) {
            var head=Ui.row(Ui.badge(goal.status().name().replace('_',' '),Ui.toneOf(goal.status().name())),Ui.label(goal.current(),"muted"));
            var text=Ui.label(goal.text(),"");text.setWrapText(true);goalsBox.getChildren().addAll(head,text);
            if(goal.status()==BoardGoalsView.Status.AT_RISK||goal.status()==BoardGoalsView.Status.FAILED)attention++;
        }
    }
    private void renderMessages(ManagerController c) {
        inboxBox.getChildren().clear();int n=0;
        for(var item:c.inbox().items()) {
            if(item.category().equals("RANKING")||item.category().equals("BOARD")||n>=6)continue;
            var tone=switch(item.category()) { case "MONEY","CONTRACT" -> "warn";case "RESULT" -> "accent";default -> ""; };
            var text=Ui.label(item.text(),"");text.setWrapText(true);inboxBox.getChildren().add(Ui.row(Ui.badge(item.category(),tone)));inboxBox.getChildren().add(text);n++;
            if(item.category().equals("MONEY")||item.category().equals("CONTRACT"))attention++;
        }
        if(n==0)inboxBox.getChildren().add(Ui.label("Nothing new.","muted"));
    }
    private void renderMoney(ManagerController c) {
        moneyBox.getChildren().clear();var o=c.office();
        moneyBox.getChildren().addAll(Ui.row(Ui.label("Cash","muted"),Ui.grow(),Ui.label(ManagerHost.money(o.cash()),o.cash()<0?"strong tone-bad":"strong")),
            Ui.row(Ui.label("Due next week","muted"),Ui.grow(),Ui.label(ManagerHost.money(o.upcomingTotal()),"")),
            Ui.row(Ui.label("After next week","muted"),Ui.grow(),Ui.label(ManagerHost.money(o.projectedCash()),o.projectedCash()<0?"tone-bad":"")),
            Ui.row(Ui.label("Liquidity reserve","muted"),Ui.grow(),Ui.label(ManagerHost.money(o.reserveCents()),"")));
        for(var w:o.warnings()) { var l=Ui.label(w,"tone-warn");l.setWrapText(true);moneyBox.getChildren().add(l); }
    }
    private void renderRanking(io.github.unofficialret3.cssim.manager.season.SeasonState s,ClubId club) {
        var ordered=s.ranking().ordered();int me=0;for(int i=0;i<ordered.size();i++)if(ordered.get(i).club().equals(club))me=i;
        int from=Math.max(0,Math.min(me-3,ordered.size()-7)),to=Math.min(ordered.size(),from+7);var rows=new ArrayList<Line>();
        for(int i=from;i<to;i++) { var e=ordered.get(i);var tier=s.rules().largeWorld()?Tiers.name(i/s.rules().world().orElseThrow().tierSize()):"";rows.add(new Line(i+1,e.club(),s.world().club(e.club()).name(),tier,e.rating(),e.club().equals(club))); }
        table.getItems().setAll(rows);
    }
}
