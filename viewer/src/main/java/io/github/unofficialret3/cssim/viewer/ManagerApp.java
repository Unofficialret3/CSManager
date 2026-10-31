package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.persistence.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.util.*;

/** Preliminary playable month: Office → preparation → match → ranking/report → next week.
 * All rules live in the manager module; this class only wires panes, the match window and background progress. */
public final class ManagerApp extends Application implements ManagerHost {
    private Stage stage;
    private ManagerController controller;
    private OfficePane office;
    private TrainingPane training;
    private ContractPane contractPane;
    private TransferPane transferPane;
    private TournamentReportPane report;
    private ScoutingPane scouting;
    private InboxPane inbox;
    private ClubInfoPane clubInfo;
    private HqPane hq;
    private HistoryPane history;
    private Shell shell;
    private DashboardPage dashboard;
    private SquadPage squad;
    private CompetitionPage competition;
    private Ui.Kpi cashKpi,rankKpi,weekKpi;
    private final Label clubName=new Label();
    private final Label status=new Label(),error=new Label();
    private final Button next=new Button("Continue");
    private MatchPane matchPane;
    private Stage matchStage;
    private boolean working;
    private Database savegameDb;
    private SqliteCareerStore savegameStore;
    private final Label saveStatus=new Label(),progress=new Label();
    private final Button cancel=new Button("Stop");
    private final java.util.concurrent.atomic.AtomicBoolean cancelRequested=new java.util.concurrent.atomic.AtomicBoolean();

    /** Creates the JavaFX manager application. */
    public ManagerApp() { }
    /** Shows the new-season dialog (seed, club, developer-mode switch) and then the manager window.
     * @param primaryStage application window
     * @throws Exception if rules or engine content cannot be loaded
     */
    @Override public void start(Stage primaryStage) throws Exception {
        stage=primaryStage;var rules=Boolean.getBoolean("cssim.legacy")?PrototypeRulesJson.bundled():PrototypeRulesJson.bundledWorld();
        var content=MatchInputs.load(System.getProperty("cssim.matchPool",""),rules.bestOf());
        openSavegame();
        if(savegameStore!=null&&continueSaved(primaryStage,content))return;
        var seed=new TextField("42");seed.setId("new-seed");var clubs=new ComboBox<ClubId>();clubs.setId("new-club");var dev=new CheckBox("DEVELOPER MODE: allow marked cheat money");dev.setId("new-dev");
        Runnable reload=()-> { try { var initial=SeasonState.initial(Long.parseLong(seed.getText().trim()),rules,Optional.empty());var world=initial.world();var order=initial.ranking().ordered().stream().map(e->e.club()).toList();
            clubs.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(ClubId c) { if(c==null)return "";int rank=order.indexOf(c)+1;
                return rules.largeWorld()?"#"+rank+"  "+world.club(c).name()+"  —  "+io.github.unofficialret3.cssim.manager.calendar.Tiers.name((rank-1)/rules.world().orElseThrow().tierSize()):world.club(c).name(); } @Override public ClubId fromString(String s) { throw new UnsupportedOperationException(); } });
            clubs.getItems().setAll(rules.largeWorld()?order:world.clubs().stream().map(Club::id).toList());clubs.setValue(clubs.getItems().get(0)); } catch(RuntimeException ignored) { clubs.getItems().clear(); } };
        seed.setOnAction(e->reload.run());seed.focusedProperty().addListener((o,a,focused)->{if(!focused)reload.run();});reload.run();
        var dialog=new Dialog<ButtonType>();dialog.setTitle("New season");dialog.getDialogPane().setId("new-season-dialog");
        dialog.getDialogPane().setContent(new VBox(10,new Label("World seed and rules are fixed once the season begins."),new HBox(8,new Label("Seed"),seed),new HBox(8,new Label("Club"),clubs),dev));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK,ButtonType.CANCEL);
        var answer=dialog.showAndWait();if(answer.isEmpty()||answer.get()!=ButtonType.OK||clubs.getValue()==null){Platform.exit();return;}reload.run();
        begin(primaryStage,rules,Long.parseLong(seed.getText().trim()),clubs.getValue(),dev.isSelected(),content);
    }
    /** Opens the manager window on a fresh season; package-local so the desktop check can skip the dialog.
     * @param primaryStage window
     * @param seed world seed
     * @param club human club
     * @param dev whether developer money is allowed
     * @param content engine content
     * @throws Exception if the rules cannot be loaded
     */
    void begin(Stage primaryStage,long seed,ClubId club,boolean dev,MatchInputs content) throws Exception { begin(primaryStage,PrototypeRulesJson.bundled(),seed,club,dev,content); }
    /** Opens the manager window on a fresh season with explicit rules, for acceptance checks of special start cards.
     * @param primaryStage window
     * @param rules frozen rule card
     * @param seed world seed
     * @param club human club
     * @param dev whether developer money is allowed
     * @param content engine content
     * @throws IllegalStateException if bundled development rules cannot be read
     */
    void begin(Stage primaryStage,PrototypeRules rules,long seed,ClubId club,boolean dev,MatchInputs content) {
        stage=primaryStage;
        try {
            var devRules=io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
            controller=rules.largeWorld()?new ManagerController(io.github.unofficialret3.cssim.manager.career.CareerState.initial(seed,rules,Optional.of(club),dev,devRules,maps),content)
                :new ManagerController(SeasonState.initial(seed,rules,Optional.of(club),dev,devRules,maps),content);
        } catch(java.io.IOException failure) {throw new IllegalStateException("Cannot read bundled development rules",failure);}
        if(savegameStore!=null)controller.attachSavegame(savegameStore,savegameStore.create(seed,ContentFingerprint.of(content)));
        showWindow(primaryStage,dev);
    }
    /** Opens the manager window on a stored career.
     * @param primaryStage window
     * @param loaded controller at the stored state with its savegame attached
     */
    void beginLoaded(Stage primaryStage,ManagerController loaded) {
        stage=primaryStage;controller=loaded;showWindow(primaryStage,loaded.state().finance().devMode());
    }
    /** Builds and shows the window for the current controller. */
    private void showWindow(Stage primaryStage,boolean dev) {
        stage.setTitle("CS Manager — "+(controller.state().rules().largeWorld()?"Career":"Season")+(dev?" [DEVELOPER MODE]":""));
        office=new OfficePane(this);training=new TrainingPane(this);report=new TournamentReportPane(this);contractPane=new ContractPane(this);transferPane=new TransferPane(this);history=new HistoryPane(this);scouting=new ScoutingPane(this);inbox=new InboxPane(this);clubInfo=new ClubInfoPane(this);hq=new HqPane(this);
        var pages=new ArrayList<Page>();
        dashboard=new DashboardPage(this);pages.add(dashboard);
        squad=new SquadPage(this);pages.add(squad);
        pages.add(Page.of("training","Training",training,training::refresh));
        pages.add(Page.of("transfers","Transfers",transferPane,transferPane::refresh));
        pages.add(Page.of("club","Club",group(tab("Contracts",contractPane),tab("Scouting",scouting),tab("Headquarters",hq)),()->{contractPane.refresh();scouting.refresh();hq.refresh();}));
        pages.add(Page.of("finances","Finances",office,office::refresh));
        competition=new CompetitionPage(this);pages.add(competition);
        pages.add(Page.of("inbox","Inbox",inbox,inbox::refresh));
        pages.add(Page.of("reports","Reports",group(tab("Tournament report",report),tab("History",history)),()->{report.refresh();history.refresh();}));
        status.setId("manager-status");error.setId("manager-error");error.getStyleClass().add("error-line");next.setId("manager-next");next.getStyleClass().addAll("primary","big-button");next.setOnAction(e->run(this::advance));
        var save=Ui.button("Save now");save.setId("manager-save");save.setOnAction(e->run(()->{if(!controller.saveNow())throw new IllegalStateException(controller.saveError().orElse("Nothing to save right now (a series is running or no savegame is attached)"));}));
        saveStatus.setId("manager-save-status");saveStatus.getStyleClass().add("muted");status.getStyleClass().add("muted");
        progress.setId("manager-progress");cancel.setId("manager-cancel");cancel.setVisible(false);cancel.setManaged(false);cancel.setOnAction(e->cancelRequested.set(true));
        clubName.getStyleClass().add("big");cashKpi=Ui.kpi("CASH");rankKpi=Ui.kpi("RANK");weekKpi=Ui.kpi("SEASON");
        var identity=new VBox(0,clubName,status);
        var top=new HBox(22,identity,rankKpi,cashKpi,weekKpi,Ui.grow(),progress,cancel,saveStatus,save,next);top.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        shell=new Shell(pages,top,error);
        var scene=new Scene(shell,1280,820);scene.getStylesheets().add(Ui.css());
        stage.setScene(scene);stage.setOnCloseRequest(e->{if(matchPane!=null)matchPane.halt();});changed();stage.show();
    }
    /** Groups several panes of one page into inner tabs. */
    private static TabPane group(Tab... tabs) { var t=new TabPane(tabs);t.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);return t; }
    /** Wraps a pane in a non-closable tab. */
    private static Tab tab(String title,javafx.scene.Node content) { var t=new Tab(title,content);t.setClosable(false);return t; }
    /** Stops any live playback when the application exits. */
    @Override public void stop() { cancelRequested.set(true);if(matchPane!=null)matchPane.halt();if(controller!=null)controller.close();if(savegameDb!=null)savegameDb.close(); }
    /** Opens the savegame file, creating its folder; a failure disables saving and is shown once. */
    private void openSavegame() {
        try {
            var path=java.nio.file.Path.of(System.getProperty("cssim.savegame",System.getProperty("user.home")+"/.cssim/careers.db"));
            java.nio.file.Files.createDirectories(path.toAbsolutePath().getParent());savegameDb=Database.open(path);savegameStore=new SqliteCareerStore(savegameDb);
        } catch(java.io.IOException | RuntimeException failure) {
            savegameDb=null;savegameStore=null;
            var alert=new Alert(Alert.AlertType.WARNING,"Saving is disabled: "+failure.getMessage(),ButtonType.OK);alert.showAndWait();
        }
    }
    /** Offers stored careers; returns true if one was opened.
     * Loading is refused for a career played with other engine content, with the reason shown. */
    private boolean continueSaved(Stage primaryStage,MatchInputs content) {
        while(true) {
            var saved=savegameStore.list();if(saved.isEmpty())return false;
            var choices=new ComboBox<SqliteCareerStore.CareerSummary>();choices.setId("saved-careers");choices.getItems().setAll(saved);choices.setValue(saved.getLast());
            choices.setConverter(new javafx.util.StringConverter<>() { @Override public String toString(SqliteCareerStore.CareerSummary c) { return c==null?"":"Seed "+c.seed()+" · revision "+c.revision()+" · created "+c.createdUtc(); } @Override public SqliteCareerStore.CareerSummary fromString(String x) { throw new UnsupportedOperationException(); } });
            var dialog=new Dialog<ButtonType>();dialog.setTitle("Saved careers");dialog.getDialogPane().setId("saved-dialog");
            var open=new ButtonType("Continue",ButtonBar.ButtonData.OK_DONE);var fresh=new ButtonType("New career",ButtonBar.ButtonData.OTHER);var delete=new ButtonType("Delete selected",ButtonBar.ButtonData.LEFT);
            dialog.getDialogPane().getButtonTypes().addAll(open,fresh,delete);
            dialog.getDialogPane().setContent(new VBox(10,new Label("Continue a saved career or start a new one."),choices));
            var answer=dialog.showAndWait();
            if(answer.isEmpty()){Platform.exit();return true;}
            if(answer.get()==fresh)return false;
            if(answer.get()==delete) { var confirm=new Alert(Alert.AlertType.CONFIRMATION,"Delete this career and all its history for good?",ButtonType.YES,ButtonType.NO).showAndWait();if(confirm.isPresent()&&confirm.get()==ButtonType.YES)savegameStore.delete(choices.getValue().id());continue; }
            try { beginLoaded(primaryStage,ManagerController.fromSavegame(savegameStore,choices.getValue().id(),content));return true; }
            catch(RuntimeException failure) { new Alert(Alert.AlertType.ERROR,"Cannot load this career: "+failure.getMessage(),ButtonType.OK).showAndWait(); }
        }
    }
    /** Launches the manager directly.
     * @param args JavaFX application arguments
     */
    public static void main(String[] args) { launch(args); }

    /** Returns the owner of official state.
     * @return controller
     */
    @Override public ManagerController controller() { return controller; }
    /** Re-renders all panes and the continue button. */
    @Override public void changed() {
        shell.refresh();refreshTop();
        saveStatus.setText(controller.saveError().map(e->"SAVE FAILED: "+e).orElse(controller.savegameAttached()?"Autosave on (revision "+controller.career().revision()+")":"No savegame"));
        var s=controller.state();status.setText("Season "+s.seasonIndex()+" · week "+s.week()+"/"+s.rules().weeks()+" — "+s.phase()+(controller.career().phase()==io.github.unofficialret3.cssim.manager.career.CareerPhase.ROSTER_DECISION?" — ROSTER DECISION: fix the lineup in Contracts/Roster":""));
        next.setText(switch(s.phase()) {
            case MATCH_PENDING -> controller.career().phase()==io.github.unofficialret3.cssim.manager.career.CareerPhase.ROSTER_DECISION?"Fix roster (Contracts)":controller.humanPlaysNext()?"Prepare next match":"Play other matches";
            case MATCH_RUNNING -> "Resume match";
            case TOURNAMENT_REPORT -> "Open report";
            case DEBT_DECISION -> "Decide on loan (Office)";
            case GAME_OVER -> "Game over";
            case SEASON_FINISHED -> "Start next season";
        });
        next.setDisable(working||switch(s.phase()) { case DEBT_DECISION,GAME_OVER -> true;default -> false; });
    }
    /** Updates the club name and key figures in the top bar. */
    private void refreshTop() {
        var st=controller.state();var club=st.controlledClub();
        if(club.isEmpty()) { clubName.setText("No club");return; }
        var id=club.get();clubName.setText(st.world().club(id).name());int rank=st.ranking().position(id)+1;
        rankKpi.set("#"+rank+(st.rules().largeWorld()?" · "+io.github.unofficialret3.cssim.manager.calendar.Tiers.name(io.github.unofficialret3.cssim.manager.calendar.Tiers.tierOf(st.ranking(),st.rules().world().orElseThrow(),id)):""),"");
        long cash=st.finance().ledger(id).cash();cashKpi.set(ManagerHost.money(cash),cash<0?"bad":"");
        weekKpi.set("Season "+st.seasonIndex()+" · week "+st.week()+"/"+st.rules().weeks(),"");
    }
    /** Runs an action, showing a failure instead of leaving anything half applied.
     * @param action action to run
     */
    @Override public void run(Action action) {
        if(working){error.setText("Please wait until the background simulation has finished.");return;}
        try { action.run();error.setText(""); } catch(Exception failure) { error.setText(String.valueOf(failure.getMessage())); }
        if(controller!=null)changed();
    }
    /** The single "Continue": always moves to the next visible decision point and never skips one. */
    @Override public void advance() {
        var s=controller.state();
        switch(s.phase()) {
            case MATCH_PENDING -> {
                if(controller.career().phase()==io.github.unofficialret3.cssim.manager.career.CareerPhase.ROSTER_DECISION)shell.select("club");
                else if(controller.humanPlaysNext())chooseMode();
                else { working=true;cancelRequested.set(false);cancel.setVisible(true);cancel.setManaged(true);progress.setText("Playing other matches…");changed();
                    int due=controller.state().dueFixtures().size();
                    new Thread(()-> {
                        Throwable failure=null;int played=0;
                        try { played=controller.playBackground(n->Platform.runLater(()->progress.setText("Other matches: "+n+" played ("+due+" were ready at the start)")),cancelRequested::get); } catch(Throwable t) { failure=t; }
                        var failed=failure;final int done=played;
                        Platform.runLater(()->{working=false;cancel.setVisible(false);cancel.setManaged(false);progress.setText(cancelRequested.get()?"Stopped after "+done+" matches — continue to play the rest":"");error.setText(failed==null?"":String.valueOf(failed.getMessage()));changed();});
                    },"background-series").start(); }
            }
            case MATCH_RUNNING -> openMatch(controller.active().orElseThrow(()->new IllegalStateException("The live series was lost")));
            case TOURNAMENT_REPORT -> shell.select("reports");
            case SEASON_FINISHED -> controller.startNextSeason();
            default -> { }
        }
    }
    /** Starts the human club's next series in a mode chosen on the dashboard.
     * @param mode series mode
     */
    @Override public void playNext(MatchMode mode) { run(()->openMatch(controller.startFixture(controller.state().nextFixture().orElseThrow().id(),mode))); }
    /** Switches page.
     * @param key page key
     */
    @Override public void goTo(String key) { shell.select(key); }
    /** Lets the player pick how the next series of their club is consumed. */
    private void chooseMode() {
        var dialog=new Dialog<MatchMode>();dialog.setTitle("Next match");dialog.initOwner(stage);dialog.getDialogPane().setId("mode-dialog");
        dialog.getDialogPane().setContent(new Label("Control: you decide veto, side, buy and tactics.\nWatch: recommendations are accepted, paced view.\nInstant: recommendations are accepted, fast background run."));
        var types=new LinkedHashMap<ButtonType,MatchMode>();
        for(var m:MatchMode.values()) { var t=new ButtonType(m.name().charAt(0)+m.name().substring(1).toLowerCase(Locale.ROOT),ButtonBar.ButtonData.OK_DONE);types.put(t,m);dialog.getDialogPane().getButtonTypes().add(t); }
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        for(var en:types.entrySet())((Button)dialog.getDialogPane().lookupButton(en.getKey())).setId("mode-"+en.getValue().name().toLowerCase(Locale.ROOT));
        dialog.setResultConverter(t->types.get(t));
        dialog.showAndWait().ifPresent(mode->run(()->openMatch(controller.startFixture(controller.state().nextFixture().orElseThrow().id(),mode))));
    }
    /** Opens (or reopens) the match window for the live series; closing it keeps the series. */
    private void openMatch(ManagerController.ActiveSeries series) {
        if(matchPane!=null&&matchPane.busy())throw new IllegalStateException("The previous background run is still stopping");
        var pane=new MatchPane(series.session(),series.mode(),finished->run(()->{controller.complete();error.setText("Series finished — official result recorded once.");}));
        var restart=new Button("Restart series (same seed and snapshot)");restart.setId("match-restart");
        restart.setOnAction(e->run(()->{if(pane.busy())throw new IllegalStateException("Wait for the background run to stop");var fresh=controller.restartActive();pane.replaceSession(fresh.session());}));
        var window=new Stage();window.setTitle("Match");var layout=new BorderPane(pane);layout.setTop(new HBox(8,restart));window.setScene(new Scene(layout,1160,880));
        window.setOnCloseRequest(e->pane.halt());if(matchStage!=null)matchStage.close();matchStage=window;matchPane=pane;window.show();
        if(series.mode()!=MatchMode.CONTROL)pane.autoStart();
    }
    /** Read-only seams for the real desktop check, not player UI.
     * @return live match pane, if any
     */
    MatchPane matchPaneForCheck() { return matchPane; }
}
