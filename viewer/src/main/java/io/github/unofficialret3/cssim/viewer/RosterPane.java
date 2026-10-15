package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.view.RosterView;
import io.github.unofficialret3.cssim.manager.world.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Own roster with exact values and a lineup editor; opponents are shown by name only. */
final class RosterPane extends VBox {
    private final ManagerHost host;
    private final ListView<CareerPlayerId> slots=new ListView<>(),bench=new ListView<>();
    private final TextArea details=new TextArea(),opponent=new TextArea(),development=new TextArea();
    private final ComboBox<ClubId> club=new ComboBox<>();
    private CareerPlayerId igl;
    private boolean loading;

    /** Builds the pane.
     * @param host window services
     */
    RosterPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        slots.setId("roster-slots");bench.setId("roster-bench");bench.setPrefHeight(90);details.setId("roster-details");opponent.setId("roster-opponent");club.setId("roster-club");
        development.setId("roster-development");development.setEditable(false);development.setPrefRowCount(10);
        details.setEditable(false);opponent.setEditable(false);details.setPrefRowCount(12);opponent.setPrefRowCount(6);slots.setPrefHeight(150);
        var up=new Button("Move up");up.setOnAction(e->move(-1));var down=new Button("Move down");down.setOnAction(e->move(1));
        var caller=new Button("Make selected the caller (IGL)");caller.setId("roster-igl");caller.setOnAction(e->{var sel=slots.getSelectionModel().getSelectedItem();if(sel!=null){igl=sel;render();}});
        var swap=new Button("Swap selected bench player into selected slot");swap.setId("roster-swap");
        swap.setOnAction(e->{int i=slots.getSelectionModel().getSelectedIndex();var b=bench.getSelectionModel().getSelectedItem();if(i<0||b==null)return;
            var old=slots.getItems().get(i);if(old.equals(igl))igl=b;slots.getItems().set(i,b);bench.getItems().set(bench.getSelectionModel().getSelectedIndex(),old);render();});
        var apply=new Button("Apply lineup");apply.setId("roster-apply");
        apply.setOnAction(e->host.run(()->{var now=host.controller().state().world().club(host.controller().state().controlledClub().orElseThrow()).activeRoster();
            if(new HashSet<>(now).equals(new HashSet<>(slots.getItems())))host.controller().setLineup(List.copyOf(slots.getItems()),igl);else host.controller().setActiveRoster(List.copyOf(slots.getItems()),igl);host.changed();}));
        club.setOnAction(e->{if(!loading)showOpponent();});
        getChildren().addAll(new Label("Own players — slot order and caller are frozen into the next series snapshot"),slots,new HBox(8,up,down,caller,swap,apply),new Label("Bench (registered, not in the lineup) — a new signing starts here"),bench,details,new Label("Own development — weekly reasons and season change"),development,new Label("Other clubs (public names only)"),club,opponent);
        refresh();
    }
    /** Swaps the selected slot with its neighbour in the editable order. */
    private void move(int delta) {
        int i=slots.getSelectionModel().getSelectedIndex(),j=i+delta;if(i<0||j<0||j>=slots.getItems().size())return;
        Collections.swap(slots.getItems(),i,j);slots.getSelectionModel().select(j);render();
    }
    /** Renders exact own values in the current editable order. */
    private void render() {
        var s=host.controller().state();if(s.controlledClub().isEmpty())return;var sb=new StringBuilder();int slot=0;
        for(var id:slots.getItems()) {
            var p=s.world().player(id);var a=p.attributes();var d=p.disposition();
            sb.append(slot++).append(id.equals(igl)?" [IGL] ":"       ").append(p.name()).append(" (").append(p.age()).append(")  aim ").append(TrainingPane.number(a.aim())).append(" rifle ").append(TrainingPane.number(a.rifling())).append(" awp ").append(TrainingPane.number(a.awping())).append(" react ").append(TrainingPane.number(a.reaction()))
              .append(" sense ").append(TrainingPane.number(a.gameSense())).append(" cons ").append(TrainingPane.number(a.consistency())).append(" comm ").append(TrainingPane.number(a.communication())).append(" disc ").append(TrainingPane.number(a.discipline())).append(" lead ").append(TrainingPane.number(a.leadership())).append(" comp ").append(TrainingPane.number(a.composure()))
              .append(" | aggr ").append(TrainingPane.number(d.aggression())).append(" indep ").append(TrainingPane.number(d.independence())).append(" util ").append(TrainingPane.number(d.utilityFocus())).append('\n');
        }
        details.setText(sb.toString());
        var view=host.controller().roster().development().orElseThrow();var ds=new StringBuilder("Map knowledge affects inference and utility target selection. Enemy arrival-time estimation is not implemented. Load and morale affect training only.\n");
        for(var p:view.players()) {
            ds.append(p.name()).append(" season attributes: ");var b=p.seasonBefore().attributes();var a=p.current().attributes();
            double[] before={b.aim(),b.rifling(),b.awping(),b.reaction(),b.gameSense(),b.consistency(),b.communication(),b.discipline(),b.leadership(),b.composure()};
            double[] after={a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure()};
            for(var key:io.github.unofficialret3.cssim.manager.training.TrainingTarget.AttributeKey.values())ds.append(key).append(' ').append(TrainingPane.number(before[key.ordinal()])).append(" → ").append(TrainingPane.number(after[key.ordinal()])).append("; ");
            ds.append("\nSeason preferences: ").append(TrainingPane.preferences(p.seasonBefore())).append(" → ").append(TrainingPane.preferences(p.current())).append("\nCurrent load ").append(TrainingPane.number(p.current().load())).append("; morale ").append(TrainingPane.number(p.current().morale())).append('\n');
            ds.append("Current map knowledge: ");
            for(int i=0;i<view.mapIds().size();i++)ds.append(view.mapIds().get(i)).append(' ').append(TrainingPane.number(p.current().mapKnowledge().get(i))).append("; ");
            ds.append('\n');
        }
        development.setText(ds.append(TrainingPane.history(view)).toString());
    }
    /** Shows only names of the chosen club. */
    private void showOpponent() {
        var s=host.controller().state();if(club.getValue()==null)return;var v=io.github.unofficialret3.cssim.manager.view.RosterView.publicView(s,club.getValue());
        opponent.setText(v.name()+"\n"+String.join("\n",v.players().stream().map(RosterView.Line::name).toList()));
    }
    /** Re-renders from the controller, keeping unsaved edits out of the way once state changed. */
    void refresh() {
        var s=host.controller().state();if(s.controlledClub().isEmpty())return;
        var own=host.controller().roster();slots.getItems().setAll(own.players().stream().map(RosterView.Line::id).toList());bench.getItems().setAll(own.bench().stream().map(RosterView.Line::id).toList());
        igl=own.players().stream().filter(RosterView.Line::igl).findFirst().orElseThrow().id();
        javafx.util.Callback<ListView<CareerPlayerId>,ListCell<CareerPlayerId>> cells=l->new ListCell<>() { @Override protected void updateItem(CareerPlayerId id,boolean empty) { super.updateItem(id,empty);setText(empty||id==null?null:s.world().player(id).name()+(own.players().stream().anyMatch(x->x.id().equals(id)&&!x.entitled())||own.bench().stream().anyMatch(x->x.id().equals(id)&&!x.entitled())?"  [no valid contract — may not play]":"")); } };
        slots.setCellFactory(cells);bench.setCellFactory(cells);
        loading=true;club.getItems().setAll(s.world().clubs().stream().map(Club::id).filter(c->!c.equals(s.controlledClub().get())).toList());
        club.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(ClubId c) { return c==null?"":s.world().club(c).name(); } @Override public ClubId fromString(String x) { throw new UnsupportedOperationException(); } });
        if(!club.getItems().isEmpty()&&club.getValue()==null)club.setValue(club.getItems().get(0));loading=false;render();showOpponent();
    }
}
