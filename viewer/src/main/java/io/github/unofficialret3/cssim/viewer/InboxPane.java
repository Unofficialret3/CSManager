package io.github.unofficialret3.cssim.viewer;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** The weekly messages of the human club: results, invitations, contract and money warnings, offers and scouting news. */
final class InboxPane extends VBox {
    private final ManagerHost host;
    private final Label header=new Label();
    private final ListView<String> items=new ListView<>();

    /** Builds the pane.
     * @param host window services
     */
    InboxPane(ManagerHost host) {
        super(8);this.host=host;setPadding(new Insets(12));header.setId("inbox-header");items.setId("inbox-items");VBox.setVgrow(items,Priority.ALWAYS);
        getChildren().addAll(header,items);refresh();
    }
    /** Re-renders from the controller. */
    void refresh() {
        if(host.controller().state().controlledClub().isEmpty()) { header.setText("No club is controlled.");items.getItems().clear();return; }
        var v=host.controller().inbox();header.setText("Inbox — week "+v.week()+" ("+v.items().size()+" messages)");
        items.getItems().setAll(v.items().stream().map(i->"["+i.category()+"] "+i.text()).toList());
    }
}
