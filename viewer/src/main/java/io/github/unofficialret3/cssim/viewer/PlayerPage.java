package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.view.PlayerProfileView;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** One player in full: who he is, skills, how far he can grow, contract, every series he played with the statistics, titles and career history. Reached by double-clicking a player anywhere. */
final class PlayerPage extends VBox implements Page {
    private static final String[] SKILLS={"Aim","Rifling","AWPing","Reaction","Game sense","Consistency","Communication","Discipline","Leadership","Composure"};
    private final ManagerHost host;
    private CareerPlayerId shown;
    private final Label hint=Ui.para("Double-click any player — in the squad, the market, contracts or a match report — to see his profile here.","muted");
    private final VBox content=new VBox(14);
    private final TableView<PlayerProfileView.MatchLine> matches=Ui.table("This player has not played a series yet");
    private final TextArea history=new TextArea();

    /** Builds the page.
     * @param host window services
     */
    PlayerPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));history.setEditable(false);history.setId("player-history");history.setPrefRowCount(16);
        Ui.col(matches,"Week",70,m->"S"+m.season()+" W"+m.week());Ui.col(matches,"Tournament",190,PlayerProfileView.MatchLine::tournament);Ui.col(matches,"Opponent",160,PlayerProfileView.MatchLine::opponent);
        Ui.col(matches,"Result",100,m->(m.won()?"W ":"L ")+m.mapsFor()+":"+m.mapsAgainst());Ui.col(matches,"K",44,m->Integer.toString(m.kills()));Ui.col(matches,"D",44,m->Integer.toString(m.deaths()));Ui.col(matches,"A",44,m->Integer.toString(m.assists()));
        Ui.col(matches,"ADR",64,m->Double.isNaN(m.adr())?"–":String.format(Locale.ROOT,"%.1f",m.adr()));Ui.col(matches,"Rating",70,m->Double.isNaN(m.rating())?"–":String.format(Locale.ROOT,"%.2f",m.rating()));
        matches.setId("player-matches");matches.setRowFactory(t->{ var row=new TableRow<PlayerProfileView.MatchLine>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&!row.isEmpty())host.openSeries(new FixtureId(row.getItem().fixture()));});return row; });
        getChildren().addAll(Ui.title("Player"),hint,content);
    }
    @Override public String key() { return "player"; }
    @Override public String title() { return "Player"; }
    @Override public Node node() { return this; }
    /** Shows a player.
     * @param player any career of the world
     */
    void show(CareerPlayerId player) { shown=player;refresh(); }
    @Override public void refresh() {
        content.getChildren().clear();hint.setVisible(shown==null);hint.setManaged(shown==null);if(shown==null)return;
        PlayerProfileView p;try { p=host.controller().profile(shown); } catch(RuntimeException unknown) { shown=null;hint.setVisible(true);hint.setManaged(true);return; }
        var head=Ui.row(Ui.label(p.name(),"big"),p.caller()?Ui.badge("CALLER","accent"):Ui.label("",""),p.own()?Ui.badge("YOUR PLAYER","good"):Ui.badge(p.clubName(),""),Ui.grow());
        var sub=Ui.label(p.fullName()+" · age "+p.age()+" · "+p.clubName()+p.contract().map(c->" · "+ManagerHost.money(c.weeklyCents())+" / week, "+c.weeksLeft()+" weeks left").orElse(""),"muted");
        var overall=p.own()?Math.round((p.overallLow()+p.overallHigh())/2)+"":Math.round(p.overallLow())+" – "+Math.round(p.overallHigh());
        var kpis=new HBox(12,tile("OVERALL",overall),tile("POTENTIAL",Math.round(p.potentialLow())+" – "+Math.round(p.potentialHigh())),tile("SERIES",Integer.toString(p.totals().series())),tile("WIN RATE",p.totals().series()==0?"–":Math.round(100.0*p.totals().wins()/p.totals().series())+" %"),
            tile("K / D",p.totals().deaths()==0?"–":String.format(Locale.ROOT,"%.2f",(double)p.totals().kills()/p.totals().deaths())),tile("RATING",Double.isNaN(p.totals().averageRating())?"–":String.format(Locale.ROOT,"%.2f",p.totals().averageRating())));
        var grid=new GridPane();grid.setHgap(10);grid.setVgap(5);
        for(int i=0;i<10;i++) {
            var iv=p.estimate().get(i);double mid=(iv.low()+iv.high())/2;grid.add(Ui.label(SKILLS[i],"muted"),0,i);grid.add(Ui.bar(mid/100,mid>=75?"good":mid>=55?"":mid>=40?"warn":"bad",150),1,i);
            grid.add(Ui.label(p.own()?Long.toString(Math.round(p.exact().get(i))):Math.round(iv.low())+"–"+Math.round(iv.high()),"strong"),2,i);
        }
        var growth=Ui.para(p.own()?"Potential is the overall he can grow towards; it is an estimate, not a promise. Training, a coach and the headquarters help him get there.":"Skills and potential of other clubs' players are scouting estimates; scouting narrows them.","muted");
        matches.getItems().setAll(p.matches());history.setText(historyText(p));
        var tabs=new TabPane(new Tab("Matches ("+p.matches().size()+")",new VBox(8,Ui.label("Double-click a series for its scoreboard and veto.","muted"),matches)),new Tab("Career history",history),new Tab("Titles ("+p.titles().size()+")",titleBox(p)));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);tabs.setPrefHeight(360);
        content.getChildren().addAll(head,sub,kpis,new HBox(14,Ui.card("Skills",grid,growth),new VBox(tabs)));
        ((VBox)((HBox)content.getChildren().getLast()).getChildren().getLast()).setPrefWidth(620);
        HBox.setHgrow(((HBox)content.getChildren().getLast()).getChildren().getLast(),Priority.ALWAYS);
    }
    private static VBox titleBox(PlayerProfileView p) { var box=new VBox(6);if(p.titles().isEmpty())box.getChildren().add(Ui.label("No titles yet.","muted"));else for(var t:p.titles())box.getChildren().add(Ui.label("🏆 "+t,""));return box; }
    private String historyText(PlayerProfileView p) { try { return host.controller().playerHistory(p.id()); } catch(RuntimeException failure) { return "The history database cannot be read: "+failure.getMessage(); } }
    private static Node tile(String caption,String value) { var k=Ui.kpi(caption);k.set(value,"");var c=Ui.card("",k);HBox.setHgrow(c,Priority.ALWAYS);return c; }
}
