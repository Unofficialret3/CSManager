package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.view.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** The season calendar of the large world: every tournament with its status, the details of the selected one (field, Swiss tables, series) and the invitations the human club may decline. */
final class CalendarPane extends VBox {
    private final ManagerHost host;
    private final Label header=new Label();
    private final ListView<CalendarView.Row> calendar=new ListView<>();
    private final ListView<CalendarView.Invitation> invitations=new ListView<>();
    private final TextArea details=new TextArea();
    private final Button decline=new Button("Decline selected invitation");
    private boolean loading;

    /** Builds the pane.
     * @param host window services
     */
    CalendarPane(ManagerHost host) {
        super(8);this.host=host;setPadding(new Insets(12));
        header.setId("calendar-header");calendar.setId("calendar-list");invitations.setId("calendar-invitations");details.setId("calendar-details");decline.setId("calendar-decline");
        details.setEditable(false);calendar.setPrefHeight(230);invitations.setPrefHeight(90);VBox.setVgrow(details,Priority.ALWAYS);
        calendar.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(CalendarView.Row r,boolean empty) { super.updateItem(r,empty);setText(empty||r==null?null:"Week "+r.week()+(r.block()==0?" (weekend)":" (midweek)")+"  "+r.title()+"  ["+r.status()+"]"+(r.takesPart()?"  ★ you play":"")+r.champion().map(c->"  — "+c).orElse("")); } });
        invitations.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(CalendarView.Invitation i,boolean empty) { super.updateItem(i,empty);setText(empty||i==null?null:"Week "+i.week()+"  "+i.title()+"  — you are seed "+i.seed()); } });
        calendar.getSelectionModel().selectedItemProperty().addListener((o,a,row)->{if(!loading)render(row==null?null:row.id());});
        decline.setOnAction(e->{var inv=invitations.getSelectionModel().getSelectedItem();if(inv!=null)host.run(()->{host.controller().declineInvitation(inv.tournament());host.changed();});});
        getChildren().addAll(header,new Label("Calendar (★ = your club is in the field)"),calendar,new Label("Open invitations for next week — a declined place goes to the next club of your tier"),invitations,decline,new Label("Selected tournament"),details);refresh();
    }
    /** Shows the field, tables and series of one tournament. */
    private void render(TournamentId id) {
        if(id==null||!host.controller().state().rules().largeWorld()) { details.setText("");return; }
        var v=TournamentView.of(host.controller().state(),id);var sb=new StringBuilder(v.title()).append("  [").append(v.status()).append("]\nField (seed order): ").append(String.join(", ",v.field())).append('\n');
        v.tables().forEach((prefix,lines)->{ sb.append("\nTable ").append(prefix).append('\n');lines.forEach(l->sb.append("  ").append(l).append('\n')); });
        v.stages().forEach((stage,lines)->{ sb.append("\n").append(stage).append('\n');lines.forEach(l->sb.append("  ").append(l).append('\n')); });
        v.champion().ifPresent(c->sb.append("\nChampion: ").append(c).append('\n'));details.setText(sb.toString());
    }
    /** Re-renders from the controller. */
    void refresh() {
        var c=host.controller();var s=c.state();
        if(!s.rules().largeWorld()||s.controlledClub().isEmpty()) { header.setText("The calendar of the large world is not part of this season.");calendar.getItems().clear();invitations.getItems().clear();details.setText("");decline.setDisable(true);return; }
        var v=c.calendar();loading=true;var keep=calendar.getSelectionModel().getSelectedItem();
        header.setText("Your club: rank "+v.rank()+" · "+io.github.unofficialret3.cssim.manager.calendar.Tiers.name(v.tier())+" · week "+s.week()+" of "+s.rules().weeks()+(s.isBreakWeek()?" · transfer break":""));
        calendar.getItems().setAll(v.rows());invitations.getItems().setAll(v.invitations());
        if(keep!=null)v.rows().stream().filter(r->r.id().equals(keep.id())).findFirst().ifPresent(r->calendar.getSelectionModel().select(r));
        loading=false;decline.setDisable(v.invitations().isEmpty()||s.phase()==io.github.unofficialret3.cssim.manager.season.SeasonPhase.MATCH_RUNNING);
        render(calendar.getSelectionModel().getSelectedItem()==null?null:calendar.getSelectionModel().getSelectedItem().id());
    }
}
