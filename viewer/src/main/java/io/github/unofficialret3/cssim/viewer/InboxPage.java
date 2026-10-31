package io.github.unofficialret3.cssim.viewer;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.*;
import java.util.Map;

/** The messages of the week, each with a button that opens the page where it can be handled. */
final class InboxPage extends VBox implements Page {
    private static final Map<String,String> TARGET=Map.of("RESULT","competition","INVITATION","competition","CONTRACT","club","MONEY","finances","MARKET","transfers","SCOUTING","club","OPPONENT","dashboard","BOARD","dashboard","RANKING","competition");
    private static final Map<String,String> TONE=Map.of("MONEY","warn","CONTRACT","warn","BOARD","warn","RESULT","accent","INVITATION","accent","OPPONENT","accent","MARKET","","SCOUTING","good","RANKING","");
    private final ManagerHost host;
    private final VBox list=new VBox(8);
    private final javafx.scene.control.Label header=Ui.label("","muted");

    /** Builds the page.
     * @param host window services
     */
    InboxPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));list.setId("inbox-items");header.setId("inbox-header");
        getChildren().addAll(Ui.title("Inbox"),header,list);
    }
    @Override public String key() { return "inbox"; }
    @Override public String title() { return "Inbox"; }
    @Override public Node node() { return this; }
    @Override public void refresh() {
        list.getChildren().clear();
        if(host.controller().state().controlledClub().isEmpty()) { header.setText("No club is controlled.");return; }
        var v=host.controller().inbox();header.setText("Week "+v.week()+" — "+v.items().size()+" messages. Everything here is derived from the current state; nothing needs to be deleted.");
        for(var item:v.items()) {
            var text=Ui.para(item.text(),"");HBox.setHgrow(text,Priority.ALWAYS);var go=Ui.button("Open");String page=TARGET.getOrDefault(item.category(),"dashboard");go.setOnAction(e->host.goTo(page));
            var badge=Ui.badge(item.category(),TONE.getOrDefault(item.category(),""));badge.setMinWidth(92);badge.setAlignment(javafx.geometry.Pos.CENTER);
            var row=new HBox(12,badge,text,go);row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);row.getStyleClass().add("card");list.getChildren().add(row);
        }
    }
}
