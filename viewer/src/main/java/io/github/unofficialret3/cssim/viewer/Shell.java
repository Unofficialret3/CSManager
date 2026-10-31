package io.github.unofficialret3.cssim.viewer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** The window frame of the manager: a top bar, a navigation column on the left, the current page in the middle and an error line at the bottom. */
final class Shell extends BorderPane {
    private final List<Page> pages;
    private final Map<String,ToggleButton> buttons=new LinkedHashMap<>();
    private final Map<String,Label> badges=new LinkedHashMap<>();
    private final ScrollPane scroller=new ScrollPane();
    private final ToggleGroup group=new ToggleGroup();
    private Page current;

    /** Builds the frame.
     * @param pages pages in navigation order
     * @param top top bar content
     * @param footer footer content
     */
    Shell(List<Page> pages,Node top,Node footer) {
        this.pages=List.copyOf(pages);getStyleClass().add("shell");
        var nav=new VBox(4);nav.getStyleClass().add("shell-nav");nav.setPrefWidth(190);nav.setMinWidth(190);
        for(var p:this.pages) {
            var b=new ToggleButton(p.title());b.getStyleClass().add("nav-button");b.setToggleGroup(group);b.setMaxWidth(Double.MAX_VALUE);b.setId("nav-"+p.key());
            var badge=Ui.label("","nav-badge");badge.setVisible(false);badge.setManaged(false);
            var row=new HBox(6,b,badge);row.setAlignment(Pos.CENTER_LEFT);HBox.setHgrow(b,Priority.ALWAYS);
            b.setOnAction(e->{ if(!b.isSelected())b.setSelected(true);show(p); });
            buttons.put(p.key(),b);badges.put(p.key(),badge);nav.getChildren().add(row);
        }
        scroller.setFitToWidth(true);scroller.setFitToHeight(true);scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        var topBox=new HBox(top);topBox.getStyleClass().add("shell-top");HBox.setHgrow(top instanceof Region?top:topBox,Priority.ALWAYS);
        var footBox=new HBox(footer);footBox.getStyleClass().add("shell-footer");
        setTop(topBox);setLeft(nav);setCenter(scroller);setBottom(footBox);
        select(this.pages.getFirst().key());
    }
    /** Shows a page by key.
     * @param key page key
     * @throws IllegalArgumentException if there is no such page
     */
    void select(String key) {
        var page=pages.stream().filter(p->p.key().equals(key)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown page: "+key));
        buttons.get(key).setSelected(true);show(page);
    }
    private void show(Page page) { current=page;scroller.setContent(page.node());page.refresh();scroller.setVvalue(0); }
    /** The key of the page on screen.
     * @return key
     */
    String selected() { return current.key(); }
    /** Re-renders every page and the attention badges. */
    void refresh() {
        for(var p:pages) {
            p.refresh();int n=p.attention();var badge=badges.get(p.key());badge.setText(Integer.toString(n));badge.setVisible(n>0);badge.setManaged(n>0);
        }
    }
}
