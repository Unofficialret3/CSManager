package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import java.nio.file.*;

/** Standalone full-series desktop around one {@link MatchPane}; it keeps the free "New match" tooling
 * (pool, best-of, seed, replay files) that the manager flow deliberately does not offer. */
public final class MatchApp extends Application {
    private Stage stage;
    private MatchPane pane;
    private String config=System.getProperty("cssim.matchPool", "");
    private final Label error=new Label(),poolLabel=new Label();
    private final ComboBox<Integer> bestOf=new ComboBox<>();
    private final TextField seed=new TextField("42");

    /** Creates the JavaFX full-match application. */
    public MatchApp() { }
    /** Opens the full-match window with the active pool (or an explicit launch override).
     * @param primaryStage application window
     * @throws Exception if default content cannot be loaded
     */
    @Override public void start(Stage primaryStage) throws Exception {
        stage=primaryStage;stage.setTitle("CS Manager — Full match");
        bestOf.getItems().addAll(1,3,5);bestOf.setValue(3);bestOf.setId("match-bestof");
        seed.setPrefColumnCount(7);seed.setId("match-seed");error.setId("match-app-error");error.setStyle("-fx-text-fill: #f3ae82;");
        var fresh=new Button("New match");fresh.setId("match-new");fresh.setOnAction(e->guard(this::newMatch));
        var reset=new Button("Reset");reset.setId("match-reset");reset.setOnAction(e->guard(()->{ var next=pane.session();next.reset();pane.replaceSession(next); }));
        var browse=new Button("Load pool…");browse.setOnAction(e->guard(()-> {
            var file=chooser("Match pool");if(file!=null){config=file.toString();newMatch();}
        }));
        var open=new Button("Load replay…");open.setId("match-open");open.setOnAction(e->guard(()-> {
            var file=chooser("Replay");if(file!=null)pane.replaceSession(MatchSession.replay(pane.session().inputs(),Files.readString(file)));
        }));
        var top=new VBox(9,new HBox(8,new Label("Best of"),bestOf,new Label("Seed"),seed,fresh,browse,reset,open),error);
        top.setPadding(new Insets(12,12,0,12));
        var root=new BorderPane();root.setTop(top);
        root.setStyle("-fx-base: #202b38; -fx-background: #141c26; -fx-control-inner-background: #18222e; -fx-text-fill: #e7edf5; -fx-font-size: 12px;");
        stage.setScene(new Scene(root,1160,880));stage.setOnCloseRequest(e->pane.halt());
        pane=new MatchPane(newSession(),MatchMode.CONTROL,null);root.setCenter(pane);stage.show();
    }
    /** Stops playback when the JavaFX application exits. */
    @Override public void stop() { if(pane!=null)pane.halt(); }
    /** Launches the full-match desktop directly.
     * @param args JavaFX application arguments
     */
    public static void main(String[] args) { launch(args); }

    /** Package-local read-only seam for the real desktop smoke check, not player UI. */
    MatchSession sessionForCheck() { return pane.session(); }
    /** Delegates to the pane's JavaFX-free spatial overlay text.
     * @param session session to read from
     * @return overlay text
     */
    static String spatialOverlayText(MatchSession session) { return MatchPane.spatialOverlayText(session); }

    /** Builds the free-form demo series from the toolbar fields. */
    private MatchSession newSession() throws Exception { return new MatchSession(MatchInputs.load(config,bestOf.getValue()),Long.parseLong(seed.getText().trim())); }
    /** All fresh entry points retain one shared owner per run. */
    private void newMatch() throws Exception { pane.replaceSession(newSession()); }
    /** File dialogs are explicit user actions; content validation stays in shared loaders. */
    private Path chooser(String title) {
        pane.halt();var chooser=new FileChooser();chooser.setTitle(title);chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON files","*.json"));
        var file=chooser.showOpenDialog(stage);return file==null?null:file.toPath();
    }
    /** UI failures stay visible without destroying the current session. */
    private void guard(Action action) { try{action.run();error.setText("");}catch(Exception failure){pane.halt();error.setText(failure.getMessage());} }
    /** Internal checked-action adapter for file and engine validation handlers. */
    @FunctionalInterface private interface Action { void run() throws Exception; }
}
