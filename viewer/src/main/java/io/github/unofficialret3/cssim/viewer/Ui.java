package io.github.unofficialret3.cssim.viewer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.function.Function;

/** Small building blocks of the manager UI so every page looks the same: cards, key figures, badges, bars and tables. */
final class Ui {
    /** Statics only. */
    private Ui() { }
    /** Location of the stylesheet.
     * @return external form of {@code ui.css}
     */
    static String css() { return Ui.class.getResource("ui.css").toExternalForm(); }
    /** A text label with style classes.
     * @param text content
     * @param styles style classes
     * @return label
     */
    static Label label(String text,String... styles) { var l=new Label(text);l.getStyleClass().addAll(styles);return l; }
    /** A paragraph that wraps and never clips its last line.
     * @param text content
     * @param styles style classes
     * @return wrapping label
     */
    static Label para(String text,String... styles) { var l=label(text,styles);l.setWrapText(true);l.setMinHeight(Region.USE_PREF_SIZE);return l; }
    /** A page title.
     * @param text title
     * @return label
     */
    static Label title(String text) { return label(text,"page-title"); }
    /** A card with an upper-case small title and content below it.
     * @param title card title, empty for none
     * @param body content nodes
     * @return the card
     */
    static VBox card(String title,Node... body) {
        var box=new VBox(8);box.getStyleClass().add("card");
        if(!title.isEmpty())box.getChildren().add(label(title.toUpperCase(),"card-title"));
        box.getChildren().addAll(body);return box;
    }
    /** A coloured badge.
     * @param text content
     * @param tone {@code good}, {@code warn}, {@code bad}, {@code accent} or empty
     * @return label styled as a badge
     */
    static Label badge(String text,String tone) { var l=label(text,"badge");if(!tone.isEmpty())l.getStyleClass().add("badge-"+tone);return l; }
    /** Maps a status word to a badge tone.
     * @param status status such as MET, AT_RISK or FAILED
     * @return tone for {@link #badge}
     */
    static String toneOf(String status) {
        return switch(status) { case "MET","ON_TRACK","good" -> "good";case "AT_RISK","warn" -> "warn";case "FAILED","bad" -> "bad";default -> "accent"; };
    }
    /** A horizontal bar showing a fraction.
     * @param fraction value from 0 to 1
     * @param tone {@code good}, {@code warn}, {@code bad} or empty
     * @param width pixel width
     * @return bar node
     */
    static Node bar(double fraction,String tone,double width) {
        var bg=new StackPane();bg.getStyleClass().add("bar-bg");bg.setPrefSize(width,8);bg.setMinSize(width,8);bg.setMaxSize(width,8);
        var fg=new Region();fg.getStyleClass().add("bar-fg");if(!tone.isEmpty())fg.getStyleClass().add(tone);
        double f=Math.max(0,Math.min(1,fraction));fg.setPrefSize(Math.max(1,width*f),8);fg.setMaxSize(Math.max(1,width*f),8);
        StackPane.setAlignment(fg,Pos.CENTER_LEFT);bg.getChildren().add(fg);return bg;
    }
    /** A key figure tile: small caption above a large value.
     * @param caption caption
     * @return tile whose value is set with {@link Kpi#set}
     */
    static Kpi kpi(String caption) { return new Kpi(caption); }
    /** A key figure tile. */
    static final class Kpi extends VBox {
        private final Label value=label("–","kpi-value");
        /** Creates the tile.
         * @param caption caption
         */
        Kpi(String caption) { super(1);getChildren().addAll(label(caption,"kpi-label"),value); }
        /** Sets the value.
         * @param text value text
         * @param tone {@code good}, {@code warn}, {@code bad} or empty
         */
        void set(String text,String tone) { value.setText(text);value.getStyleClass().removeAll("tone-good","tone-warn","tone-bad");if(!tone.isEmpty())value.getStyleClass().add("tone-"+tone); }
    }
    /** A primary (call to action) button.
     * @param text label
     * @return button
     */
    static Button primary(String text) { var b=new Button(text);b.getStyleClass().add("primary");return b; }
    /** A button with extra style classes.
     * @param text label
     * @param styles style classes such as {@code danger}
     * @return button
     */
    static Button button(String text,String... styles) { var b=new Button(text);b.getStyleClass().addAll(styles);return b; }
    /** A spacer that takes all free horizontal space.
     * @return region
     */
    static Region grow() { var r=new Region();HBox.setHgrow(r,Priority.ALWAYS);return r; }
    /** A horizontal row with spacing.
     * @param nodes children
     * @return row, children vertically centred
     */
    static HBox row(Node... nodes) { for(var n:nodes)if(n instanceof Label l&&!l.isWrapText())l.setMinWidth(Region.USE_PREF_SIZE);var r=new HBox(10,nodes);r.setAlignment(Pos.CENTER_LEFT);return r; }
    /** An empty table that shows a message when there are no rows.
     * @param empty message for no rows
     * @param <T> row type
     * @return table with the constrained resize policy
     */
    static <T> TableView<T> table(String empty) {
        var t=new TableView<T>();t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);t.setPlaceholder(label(empty,"muted"));return t;
    }
    /** Adds a text column.
     * @param table table
     * @param title header
     * @param width preferred width
     * @param value cell text of a row
     * @param <T> row type
     * @return the column
     */
    static <T> TableColumn<T,String> col(TableView<T> table,String title,double width,Function<T,String> value) {
        var c=new TableColumn<T,String>(title);c.setPrefWidth(width);if(width<=100)c.setMaxWidth(width*1.5);c.setCellValueFactory(d->new javafx.beans.property.SimpleStringProperty(value.apply(d.getValue())));table.getColumns().add(c);return c;
    }
    /** Highlights the rows for which the predicate holds with the {@code you} style.
     * @param table table
     * @param mine predicate on a row
     * @param <T> row type
     */
    static <T> void highlight(TableView<T> table,java.util.function.Predicate<T> mine) {
        table.setRowFactory(t->new TableRow<>() { @Override protected void updateItem(T item,boolean empty) { super.updateItem(item,empty);getStyleClass().remove("you");if(!empty&&item!=null&&mine.test(item))getStyleClass().add("you"); } });
    }
    /** Parses euros in the German format into cents: dots only as thousands separators (groups of exactly three digits), a comma for up to two decimals, e.g. {@code 6.500,50}, {@code 6500} or {@code 0,75}.
     * Anything else, such as {@code 6.5} or {@code ,5}, is refused instead of being read as a different amount.
     * @param text user input
     * @return cents
     * @throws IllegalArgumentException if the text is not a non-negative amount in that format
     */
    static long euros(String text) {
        var t=text.trim();
        if(!t.matches("(\\d+|\\d{1,3}(\\.\\d{3})+)(,\\d{1,2})?"))throw new IllegalArgumentException("Enter the amount in euros like 6.500,00 or 6500 (not \""+text.trim()+"\")");
        var parts=t.replace(".","").split(",");
        return Math.addExact(Math.multiplyExact(Long.parseLong(parts[0]),100L),parts.length==2?Long.parseLong((parts[1]+"0").substring(0,2)):0L);
    }
    /** Parses a whole number such as a number of weeks.
     * @param text user input
     * @param what name used in the message
     * @return the number
     * @throws IllegalArgumentException if the text is not a whole number from 0 to 9999
     */
    static int whole(String text,String what) {
        var t=text.trim();if(!t.matches("\\d{1,4}"))throw new IllegalArgumentException("Enter the "+what+" as a whole number, e.g. 8");return Integer.parseInt(t);
    }
    /** Asks the player to confirm a step that cannot be undone, with the action named on the button instead of a language-dependent Yes/No.
     * @param message what is about to happen
     * @param confirmLabel text of the confirming button, e.g. "Decline loan"
     * @return true if the player confirmed
     */
    static boolean confirm(String message,String confirmLabel) {
        var yes=new ButtonType(confirmLabel,javafx.scene.control.ButtonBar.ButtonData.OK_DONE);var no=new ButtonType("Cancel",javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert=new Alert(Alert.AlertType.CONFIRMATION,message,yes,no);alert.setTitle("Please confirm");alert.setHeaderText(null);alert.getDialogPane().getStylesheets().add(css());
        return alert.showAndWait().filter(b->b==yes).isPresent();
    }
    /** Runs an action for the selected row when a row is double-clicked.
     * @param table table
     * @param action what to do with the double-clicked row
     * @param <T> row type
     */
    static <T> void onDoubleClick(TableView<T> table,java.util.function.Consumer<T> action) {
        table.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED,e-> {
            if(e.getClickCount()!=2||e.getButton()!=javafx.scene.input.MouseButton.PRIMARY)return;
            var node=e.getTarget() instanceof Node n?n:null;boolean inRow=false;while(node!=null&&node!=table) { if(node instanceof TableRow<?>) { inRow=true;break; }node=node.getParent(); }
            var item=table.getSelectionModel().getSelectedItem();if(inRow&&item!=null)action.accept(item);
        });
    }
}
