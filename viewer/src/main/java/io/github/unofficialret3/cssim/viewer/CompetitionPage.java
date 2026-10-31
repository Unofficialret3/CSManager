package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import java.util.*;

/** Standings of all clubs with a tier filter, and the season calendar with tournament details and invitations. */
final class CompetitionPage extends VBox implements Page {
    private final ManagerHost host;
    private final TableView<Standing> standings=Ui.table("No ranking");
    private final ComboBox<String> tierFilter=new ComboBox<>();
    private final Label header=Ui.label("","muted");
    private final TableView<CalendarView.Row> calendar=Ui.table("No tournaments planned yet");
    private final VBox details=new VBox(8);
    private final ListView<CalendarView.Invitation> invitations=new ListView<>();
    private final Button decline=Ui.button("Decline selected invitation");
    private final Label calendarHint=Ui.label("","muted");
    private boolean loading;

    /** One standings row.
     * @param position rank
     * @param club club
     * @param name name
     * @param tier tier name
     * @param points points
     * @param change points since the season began
     * @param you whether the human club
     */
    private record Standing(int position,ClubId club,String name,String tier,int points,int change,boolean you) { }

    /** Builds the page.
     * @param host window services
     */
    CompetitionPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));
        Ui.col(standings,"#",50,s->Integer.toString(s.position()));Ui.col(standings,"Club",260,Standing::name);Ui.col(standings,"Tier",110,Standing::tier);Ui.col(standings,"Points",90,s->Integer.toString(s.points()));
        Ui.col(standings,"Since start",110,s->(s.change()>0?"+":"")+s.change());Ui.highlight(standings,Standing::you);standings.setId("season-ranking");
        tierFilter.setId("standings-tier");tierFilter.valueProperty().addListener((o,a,b)->{if(!loading)refresh();});
        VBox.setVgrow(standings,Priority.ALWAYS);
        var standingsTab=new Tab("Standings",new VBox(10,Ui.row(Ui.label("Show","muted"),tierFilter),standings));
        Ui.col(calendar,"Week",60,r->Integer.toString(r.week()));Ui.col(calendar,"Slot",80,r->r.block()==0?"weekend":"midweek");Ui.col(calendar,"Tournament",220,CalendarView.Row::title);Ui.col(calendar,"Status",100,CalendarView.Row::status);
        Ui.col(calendar,"You",50,r->r.takesPart()?"★":"");Ui.col(calendar,"Champion",150,r->r.champion().orElse(""));calendar.setId("calendar-list");calendar.setPrefHeight(300);
        Ui.highlight(calendar,CalendarView.Row::takesPart);
        calendar.getSelectionModel().selectedItemProperty().addListener((o,a,row)->{if(!loading)render(row==null?null:row.id());});
        details.setId("calendar-details");invitations.setId("calendar-invitations");invitations.setPrefHeight(90);decline.setId("calendar-decline");header.setId("calendar-header");
        invitations.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(CalendarView.Invitation i,boolean empty) { super.updateItem(i,empty);setText(empty||i==null?null:"Week "+i.week()+"  "+i.title()+"  — you are seed "+i.seed()); } });
        decline.setOnAction(e->{var inv=invitations.getSelectionModel().getSelectedItem();if(inv!=null)host.run(()->{host.controller().declineInvitation(inv.tournament());host.changed();});});
        var detailScroll=new ScrollPane(details);detailScroll.setFitToWidth(true);detailScroll.setPrefHeight(300);
        var split=new HBox(14,new VBox(8,calendar),Ui.card("Tournament details",detailScroll));HBox.setHgrow(split.getChildren().get(0),Priority.ALWAYS);HBox.setHgrow(split.getChildren().get(1),Priority.ALWAYS);
        var inviteCard=Ui.card("Open invitations",calendarHint,invitations,decline);
        var calendarTab=new Tab("Calendar",new VBox(12,header,split,inviteCard));
        var tabs=new TabPane(standingsTab,calendarTab);tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);tabs.setId("competition-tabs");VBox.setVgrow(tabs,Priority.ALWAYS);
        getChildren().addAll(Ui.title("Competition"),tabs);
    }
    @Override public String key() { return "competition"; }
    @Override public String title() { return "Competition"; }
    @Override public Node node() { return this; }
    /** Renders field, tables and series of one tournament as readable blocks. */
    private void render(TournamentId id) {
        details.getChildren().clear();
        if(id==null||!host.controller().state().rules().largeWorld()) { details.getChildren().add(Ui.label("Select a tournament.","muted"));return; }
        var v=TournamentView.of(host.controller().state(),id);
        details.getChildren().add(Ui.row(Ui.label(v.title(),"strong"),Ui.badge(v.status(),"accent")));
        v.champion().ifPresent(c->details.getChildren().add(Ui.row(Ui.label("Champion","muted"),Ui.label(c,"strong tone-good"))));
        details.getChildren().addAll(Ui.label("FIELD (SEED ORDER)","card-title"),mono(String.join("\n",numbered(v.field()))));
        v.tables().forEach((prefix,lines)->details.getChildren().addAll(Ui.label(("TABLE "+prefix).toUpperCase(),"card-title"),mono(String.join("\n",lines))));
        v.stages().forEach((stage,lines)->details.getChildren().addAll(Ui.label(stage.toUpperCase(),"card-title"),mono(String.join("\n",lines))));
    }
    private static List<String> numbered(List<String> names) { var out=new ArrayList<String>();for(int i=0;i<names.size();i++)out.add(String.format("%2d. %s",i+1,names.get(i)));return out; }
    private static Label mono(String text) { var l=new Label(text);l.setFont(Font.font("Monospaced",12));return l; }
    @Override public void refresh() {
        var c=host.controller();var s=c.state();var club=s.controlledClub();
        loading=true;
        boolean large=s.rules().largeWorld();
        var tiers=new ArrayList<String>();tiers.add("All clubs");if(large)for(int t=0;t<5;t++)tiers.add(Tiers.name(t));
        var keepTier=tierFilter.getValue();tierFilter.getItems().setAll(tiers);tierFilter.setValue(keepTier!=null&&tiers.contains(keepTier)?keepTier:"All clubs");
        var ordered=s.ranking().ordered();var start=new HashMap<ClubId,Integer>();s.ranking().start().forEach(e->start.put(e.club(),e.rating()));var rows=new ArrayList<Standing>();
        for(int i=0;i<ordered.size();i++) {
            var e=ordered.get(i);var tier=large?Tiers.name(i/s.rules().world().orElseThrow().tierSize()):"";
            if(!tierFilter.getValue().equals("All clubs")&&!tier.equals(tierFilter.getValue()))continue;
            rows.add(new Standing(i+1,e.club(),s.world().club(e.club()).name(),tier,e.rating(),e.rating()-start.getOrDefault(e.club(),e.rating()),club.equals(Optional.of(e.club()))));
        }
        standings.getItems().setAll(rows);
        if(!large||club.isEmpty()) { header.setText("The calendar belongs to the large world.");calendar.getItems().clear();invitations.getItems().clear();decline.setDisable(true);render(null);loading=false;return; }
        var v=c.calendar();var keep=calendar.getSelectionModel().getSelectedItem();
        header.setText("Your club: rank "+v.rank()+" · "+Tiers.name(v.tier())+" · week "+s.week()+" of "+s.rules().weeks()+(s.isBreakWeek()?" · transfer break":"")+"   (★ = your club is in the field)");
        calendar.getItems().setAll(v.rows());invitations.getItems().setAll(v.invitations());
        calendarHint.setText(v.invitations().isEmpty()?"No invitation is open. Invitations arrive one week before a tournament.":"A declined place goes to the next club of your tier.");
        if(keep!=null)v.rows().stream().filter(r->r.id().equals(keep.id())).findFirst().ifPresent(r->calendar.getSelectionModel().select(r));
        else v.rows().stream().filter(CalendarView.Row::takesPart).findFirst().ifPresent(r->calendar.getSelectionModel().select(r));
        loading=false;decline.setDisable(v.invitations().isEmpty()||s.phase()==SeasonPhase.MATCH_RUNNING);
        var sel=calendar.getSelectionModel().getSelectedItem();render(sel==null?null:sel.id());
    }
}
