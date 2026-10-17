package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.world.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** The played history of any player: statistics of every series, titles, contracts and transfers, read from the savegame. */
final class HistoryPane extends VBox {
    private final ManagerHost host;
    private final ComboBox<CareerPlayerId> players=new ComboBox<>();
    private final TextArea text=new TextArea();
    private boolean loading;

    /** Builds the pane.
     * @param host window services
     */
    HistoryPane(ManagerHost host) {
        super(8);this.host=host;setPadding(new Insets(12));
        players.setId("history-player");text.setId("history-text");text.setEditable(false);VBox.setVgrow(text,Priority.ALWAYS);players.setPrefWidth(420);
        players.setOnAction(e->{if(!loading)render();});
        getChildren().addAll(new Label("Player (every career of the world)"),players,text);refresh();
    }
    /** Shows the history of the selected player. */
    private void render() {
        var p=players.getValue();if(p==null) { text.setText("");return; }
        try { text.setText(host.controller().playerHistory(p)); } catch(RuntimeException failure) { text.setText("Cannot read the history: "+failure.getMessage()); }
    }
    /** Re-renders from the controller. */
    void refresh() {
        var s=host.controller().state();loading=true;var keep=players.getValue();
        var all=s.world().players().stream().sorted(Comparator.comparing(CareerPlayer::name)).map(CareerPlayer::id).toList();
        players.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(CareerPlayerId id) { return id==null?"":s.world().player(id).name()+s.world().ownerOf(id).map(c->" — "+s.world().club(c).name()).orElse(" — free agent"); } @Override public CareerPlayerId fromString(String x) { throw new UnsupportedOperationException(); } });
        if(!all.equals(players.getItems()))players.getItems().setAll(all);
        players.setValue(keep!=null&&all.contains(keep)?keep:null);loading=false;render();
    }
}
