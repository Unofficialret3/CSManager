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
    private final ListView<CareerPlayerId> slots=new ListView<>();
    private final TextArea details=new TextArea(),opponent=new TextArea();
    private final ComboBox<ClubId> club=new ComboBox<>();
    private CareerPlayerId igl;
    private boolean loading;

    /** Builds the pane.
     * @param host window services
     */
    RosterPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        slots.setId("roster-slots");details.setId("roster-details");opponent.setId("roster-opponent");club.setId("roster-club");
        details.setEditable(false);opponent.setEditable(false);details.setPrefRowCount(12);opponent.setPrefRowCount(6);slots.setPrefHeight(150);
        var up=new Button("Move up");up.setOnAction(e->move(-1));var down=new Button("Move down");down.setOnAction(e->move(1));
        var caller=new Button("Make selected the caller (IGL)");caller.setId("roster-igl");caller.setOnAction(e->{var sel=slots.getSelectionModel().getSelectedItem();if(sel!=null){igl=sel;render();}});
        var apply=new Button("Apply lineup");apply.setId("roster-apply");
        apply.setOnAction(e->host.run(()->{host.controller().setLineup(List.copyOf(slots.getItems()),igl);host.changed();}));
        club.setOnAction(e->{if(!loading)showOpponent();});
        getChildren().addAll(new Label("Own players — slot order and caller are frozen into the next series snapshot"),slots,new HBox(8,up,down,caller,apply),details,new Label("Other clubs (public names only)"),club,opponent);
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
            sb.append(slot++).append(id.equals(igl)?" [IGL] ":"       ").append(p.name()).append(" (").append(p.age()).append(")  aim ").append(a.aim()).append(" rifle ").append(a.rifling()).append(" awp ").append(a.awping()).append(" react ").append(a.reaction())
              .append(" sense ").append(a.gameSense()).append(" cons ").append(a.consistency()).append(" comm ").append(a.communication()).append(" disc ").append(a.discipline()).append(" lead ").append(a.leadership()).append(" comp ").append(a.composure())
              .append(" | aggr ").append(d.aggression()).append(" indep ").append(d.independence()).append(" util ").append(d.utilityFocus()).append('\n');
        }
        details.setText(sb.toString());
    }
    /** Shows only names of the chosen club. */
    private void showOpponent() {
        var s=host.controller().state();if(club.getValue()==null)return;var v=io.github.unofficialret3.cssim.manager.view.RosterView.publicView(s,club.getValue());
        opponent.setText(v.name()+"\n"+String.join("\n",v.players().stream().map(RosterView.Line::name).toList()));
    }
    /** Re-renders from the controller, keeping unsaved edits out of the way once state changed. */
    void refresh() {
        var s=host.controller().state();if(s.controlledClub().isEmpty())return;
        var own=host.controller().roster();slots.getItems().setAll(own.players().stream().map(RosterView.Line::id).toList());
        igl=own.players().stream().filter(RosterView.Line::igl).findFirst().orElseThrow().id();
        slots.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(CareerPlayerId id,boolean empty) { super.updateItem(id,empty);setText(empty||id==null?null:s.world().player(id).name()); } });
        loading=true;club.getItems().setAll(s.world().clubs().stream().map(Club::id).filter(c->!c.equals(s.controlledClub().get())).toList());
        club.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(ClubId c) { return c==null?"":s.world().club(c).name(); } @Override public ClubId fromString(String x) { throw new UnsupportedOperationException(); } });
        if(!club.getItems().isEmpty()&&club.getValue()==null)club.setValue(club.getItems().get(0));loading=false;render();showOpponent();
    }
}
