package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.map.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.*;
import javafx.util.Duration;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** Presents exactly one supplied {@link MatchSession}; it never creates a demo roster, seed or format.
 * Team A is the controlled team. The session is mutated on the JavaFX thread (paced modes) or,
 * in {@link MatchMode#INSTANT}, only by one background worker while the UI shows progress.
 * The official-completion callback fires at most once per live session and never for a replay. */
public final class MatchPane extends BorderPane {
    private MatchSession session;
    private final MatchMode mode;
    private final Consumer<MatchSession> onFinished;
    private boolean completionReported;
    private volatile boolean workerRunning,stopRequested;
    private final AtomicLong workerTick=new AtomicLong();
    private Timeline timeline;
    private final Label status=new Label(),error=new Label(),poolLabel=new Label();
    private final Label ownTeam=Ui.label("Your team","strong"),otherTeam=Ui.label("Opponent","strong"),scoreLabel=Ui.label("0 – 0","match-score"),detail=Ui.label("","muted"),outcome=Ui.label("","strong");
    private final Label stateBadge=Ui.badge("","accent");
    private final HBox actions=new HBox(8);
    private Map<PlayerId,String> playerNames=Map.of();
    private final Pane mapHolder=new Pane();
    private final TextArea own=new TextArea(),results=new TextArea(),spatial=new TextArea();
    private final Canvas canvas=new Canvas(680,520);
    private final CheckBox automatic=new CheckBox("Accept my recommendations automatically"),debug=new CheckBox("Omniscient debug map (both teams)"),
            spatialToggle=new CheckBox("Spatial diagnostics (debug)");
    private final ComboBox<String> speed=new ComboBox<>();
    private final Button rewatch=new Button("Replay this series");
    private final Button play=new Button("Play"),decide=new Button("Make decision"),save=new Button("Save replay"),resume=new Button("Resume saved prefix");

    /** Creates the pane for one concrete series.
     * @param session series to present; its team A is the controlled team
     * @param mode consumption mode
     * @param onFinished called once on the JavaFX thread when this live session reaches a non-aborted end; may be null
     * @throws NullPointerException if session or mode is null
     */
    public MatchPane(MatchSession session,MatchMode mode,Consumer<MatchSession> onFinished) {
        this.session=Objects.requireNonNull(session);this.mode=Objects.requireNonNull(mode);this.onFinished=onFinished;
        automatic.setId("match-auto");debug.setId("match-debug");speed.setId("match-speed");spatialToggle.setId("match-spatial-toggle");
        speed.getItems().addAll("Live","10×","Fast","Instant");speed.setValue(mode==MatchMode.INSTANT?"Instant":"Live");
        play.setId("match-play");decide.setId("match-decide");save.setId("match-save");resume.setId("match-resume");
        own.setId("match-own");results.setId("match-results");status.setId("match-status");error.setId("match-error");spatial.setId("match-spatial");rewatch.setId("match-rewatch");
        own.setEditable(false);results.setEditable(false);spatial.setEditable(false);own.setPrefRowCount(11);results.setPrefRowCount(12);spatial.setPrefRowCount(9);
        own.setWrapText(true);results.setWrapText(true);spatial.setWrapText(true);
        spatialToggle.setOnAction(e->render());spatial.setVisible(false);spatial.setManaged(false);
        if(mode!=MatchMode.CONTROL) { automatic.setSelected(true);automatic.setDisable(true);decide.setDisable(true); }
        if(mode==MatchMode.INSTANT) { speed.setDisable(true); }
        rewatch.setOnAction(e->guard(()-> { requireIdle();pause();replaceSession(MatchSession.replay(session.inputs(),session.saveReplay())); }));
        save.setOnAction(e->guard(()-> { requireIdle();var file=chooser("Save replay",true);if(file!=null)Files.writeString(file,session.saveReplay()); }));
        resume.setOnAction(e->guard(()->{requireIdle();session.resumePrefix();render();}));
        var step=new Button("Step");step.setId("match-step");step.setDisable(mode!=MatchMode.CONTROL);step.setOnAction(e->guard(()->{requireIdle();pause();drive(1);}));
        play.setOnAction(e->guard(this::togglePlay));
        decide.setOnAction(e->guard(this::showDecision));debug.setOnAction(e->render());
        timeline=new Timeline(new KeyFrame(Duration.millis(100),e->guard(this::pulse)));timeline.setCycleCount(Animation.INDEFINITE);
        getStyleClass().addAll("root","match-pane");getStylesheets().add(Ui.css());
        play.getStyleClass().add("primary");decide.getStyleClass().add("primary");
        // scoreboard
        scoreLabel.setStyle("-fx-font-size: 34px; -fx-font-weight: bold; -fx-text-fill: #ffffff;");ownTeam.setStyle("-fx-font-size: 18px;");otherTeam.setStyle("-fx-font-size: 18px;");
        var teams=new HBox(24,ownTeam,scoreLabel,otherTeam);teams.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var board=new VBox(4,teams,detail,outcome);
        var header=new HBox(16,board,Ui.grow(),new VBox(6,stateBadge,poolLabel));header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var headerCard=Ui.card("",header);
        // controls
        var controls=new HBox(8,play,step,speed,decide,automatic,Ui.grow(),actions);controls.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var replayTools=new HBox(8,Ui.label("Replay","muted"),resume,save,rewatch);replayTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        error.getStyleClass().add("tone-warn");status.getStyleClass().add("muted");
        for(var l:java.util.List.of(error,status)) { l.setWrapText(true);l.managedProperty().bind(l.textProperty().isNotEmpty());l.visibleProperty().bind(l.textProperty().isNotEmpty()); }
        var controlCard=Ui.card("",controls,replayTools,status,error);
        var top=new VBox(10,headerCard,controlCard);top.setPadding(new Insets(0,0,10,0));
        // map
        mapHolder.getChildren().add(canvas);canvas.widthProperty().bind(mapHolder.widthProperty());canvas.heightProperty().bind(mapHolder.heightProperty());
        canvas.widthProperty().addListener((o,a,b)->draw());canvas.heightProperty().addListener((o,a,b)->draw());mapHolder.setMinSize(320,260);
        var legendOwn=Ui.label("● your players","muted");legendOwn.setStyle("-fx-text-fill: #87cefa;");var legendOther=Ui.label("● opponents (debug view only)","muted");legendOther.setStyle("-fx-text-fill: #fa8072;");var legendBomb=Ui.label("● bomb","muted");legendBomb.setStyle("-fx-text-fill: #ffd700;");
        var legend=new HBox(14,legendOwn,legendOther,legendBomb);
        var mapCard=Ui.card("Map — your team's view",mapHolder,legend);VBox.setVgrow(mapHolder,Priority.ALWAYS);
        // sidebar
        own.getStyleClass().add("match-text");results.getStyleClass().add("match-text");spatial.getStyleClass().add("match-text");
        var debugBox=new VBox(8,debug,spatialToggle,spatial);var debugPane=new TitledPane("Debug options",debugBox);debugPane.setExpanded(false);debugPane.setId("match-debug-pane");
        var sidebar=new VBox(10,Ui.card("Your team — money and equipment",own),Ui.card("Statistics",results),debugPane);
        sidebar.setPrefWidth(430);sidebar.setMinWidth(380);VBox.setVgrow(results,Priority.ALWAYS);
        setTop(top);setCenter(mapCard);setRight(sidebar);BorderPane.setMargin(sidebar,new Insets(0,0,0,10));setPadding(new Insets(12));
        session.advance(0,false);render();
    }
    /** Names the two teams on the scoreboard.
     * @param own name of the controlled team (team A)
     * @param other name of the opponent
     */
    public void setTeamNames(String own,String other) { ownTeam.setText(own);otherTeam.setText(other);render(); }
    /** Gives players their gamertags in the equipment list, the map and the statistics instead of numbers.
     * @param names display name per match-local player id
     */
    public void setPlayerNames(Map<PlayerId,String> names) { this.playerNames=Map.copyOf(names);render(); }
    /** Adds a button to the right of the playback controls, such as a restart.
     * @param button button to add
     */
    public void addAction(Button button) { actions.getChildren().add(button); }
    /** The name shown for a match-local player. */
    private String playerName(PlayerId id) { return playerNames.getOrDefault(id,"Player "+id.value()); }
    /** Returns the presented session (JavaFX thread only, and only while no worker runs).
     * @return current session
     */
    public MatchSession session() { return session; }
    /** Swaps in another session, for example a replay or a reset; completion reporting restarts for it.
     * @param next session to present
     * @throws IllegalStateException if a background worker still owns the current session
     */
    public void replaceSession(MatchSession next) { requireIdle();pause();session=Objects.requireNonNull(next);completionReported=false;session.advance(0,false);render(); }
    /** Starts playback of an {@link MatchMode#INSTANT} or {@link MatchMode#WATCH} series immediately. */
    public void autoStart() { if(mode!=MatchMode.CONTROL&&!session.engine().isFinished())guard(this::togglePlay); }
    /** Stops timers and asks a running worker to stop at its next safe point; the session stays intact for resumption. */
    public void halt() { stopRequested=true;pause(); }
    /** Reports whether a background worker currently owns the session.
     * @return true while the worker runs
     */
    public boolean busy() { return workerRunning; }
    /** All session-touching UI actions are refused while the worker owns the session. */
    private void requireIdle() { if(workerRunning)throw new IllegalStateException("The simulation is running in the background"); }
    /** Play/pause: Instant mode uses one worker, the other modes the paced timeline. */
    private void togglePlay() {
        if(mode==MatchMode.INSTANT) {
            if(workerRunning){stopRequested=true;play.setText("Stopping…");return;}
            if(session.engine().isFinished()||session.replaying()||session.atReplayPrefixEnd())return;
            stopRequested=false;workerRunning=true;play.setText("Pause");workerTick.set(session.engine().state().tickIndex());timeline.play();
            var captured=session;var thread=new Thread(()-> {
                Throwable failure=null;
                try { while(!stopRequested&&!captured.engine().isFinished()) { captured.advance(1000,true);workerTick.set(captured.engine().state().tickIndex()); } }
                catch(Throwable t) { failure=t; }
                var failed=failure;Platform.runLater(()-> {
                    workerRunning=false;timeline.stop();play.setText("Play");
                    if(failed!=null){error.setText(String.valueOf(failed.getMessage()));}
                    render();reportIfFinished();
                });
            },"match-worker");thread.setDaemon(true);thread.start();return;
        }
        if(timeline.getStatus()==Animation.Status.RUNNING)pause();else{play.setText("Pause");timeline.play();}
    }
    /** One timeline pulse: paced modes advance a bounded tick count; Instant mode only shows worker progress. */
    private void pulse() {
        if(mode==MatchMode.INSTANT) { status.setText("Instant run in progress — tick "+workerTick.get());return; }
        drive(switch(speed.getValue()) { case "Live" -> 1;case "10×" -> 10;case "Fast" -> 100;default -> 1000; });
    }
    /** Bounds work per animation pulse; every speed still stops at manual barriers. */
    private void drive(int ticks) {
        session.advance(ticks,automatic.isSelected());render();
        if(session.engine().isFinished()||session.atReplayPrefixEnd())pause();
        else if(session.pending().isPresent()&&!automatic.isSelected()&&!session.replaying()){pause();showDecision();}
        reportIfFinished();
    }
    /** Fires the official-completion callback exactly once for a live, non-aborted, finished session. */
    private void reportIfFinished() {
        var engine=session.engine();
        if(onFinished==null||completionReported||session.replaying()||!engine.isFinished()||engine.isAborted())return;
        completionReported=true;onFinished.accept(session);
    }
    /** Playback controls never affect engine time directly. */
    private void pause() { if(timeline!=null&&!workerRunning)timeline.stop();if(!workerRunning)play.setText("Play"); }
    /** One own-team decision is presented; cancel leaves the same barrier untouched. */
    private void showDecision() {
        pause();if(session.pending().isEmpty()||session.replaying())return;
        switch(session.pending().orElseThrow()) {
            case MapVetoStart p -> {
                var choice=new ComboBox<MapId>();choice.getItems().addAll(p.remainingPool());choice.setValue(session.suggestedVeto().orElse(p.remainingPool().get(0)));choice.setId("match-map-choice");labelCombo(choice,MapId::value);
                var dialog=dialog(p.action().name().contains("BAN")?"Ban a map":"Pick a map",new VBox(10,new Label("Choose from the remaining pool"),choice),"match-veto-dialog");
                commit(dialog,"Confirm","match-confirm",()->session.chooseMap(choice.getValue()));dialog.show();
            }
            case SideChoiceStart p -> {
                var choice=new ComboBox<Side>();choice.getItems().addAll(Side.CT,Side.T);choice.setValue(Side.CT);choice.setId("match-side-choice");
                var dialog=dialog("Starting side — "+p.map().value(),new VBox(10,new Label("Choose your starting side"),choice),"match-side-dialog");
                commit(dialog,"Confirm","match-confirm",()->session.chooseSide(choice.getValue()));dialog.show();
            }
            case BuyStart ignored -> buyDialog();
            case RoundStart ignored -> tacticDialog();
            default -> throw new IllegalStateException("Unexpected player decision");
        }
        session.advance(0,false);render();
    }
    /** Native controls author an explicit ordered allocation, validated atomically by Engine. */
    private void buyDialog() {
        var recommendation=session.ownBuyRecommendation();
        var explanation=new Label(recommendation.mode()+": "+recommendation.modeReason());explanation.setWrapText(true);
        var reasons=new TextArea(recommendation.items().stream().map(i->playerName(i.purchase().recipient())+": "+i.reason()).reduce("",(a,b)->a+b+"\n"));
        reasons.setEditable(false);reasons.setPrefRowCount(5);
        var purchases=new ListView<Purchase>();purchases.getItems().addAll(recommendation.purchases());purchases.setPrefHeight(160);purchases.setId("match-purchases");
        purchases.setCellFactory(ignored->new ListCell<>() {
            @Override protected void updateItem(Purchase p,boolean empty) {
                super.updateItem(p,empty);setText(empty||p==null?null:playerName(p.payer())+" → "+playerName(p.recipient())+": "+(p.kind()==Purchase.Kind.WEAPON?p.weaponId():p.kind().name().toLowerCase(Locale.ROOT)));
            }
        });
        var payer=new ComboBox<PlayerId>();var recipient=new ComboBox<PlayerId>();
        payer.getItems().addAll(session.inputs().setup().teamA().players());recipient.getItems().addAll(payer.getItems());
        payer.setValue(payer.getItems().get(0));recipient.setValue(recipient.getItems().get(0));
        payer.setId("match-payer");recipient.setId("match-recipient");
        labelCombo(payer,this::playerName);labelCombo(recipient,this::playerName);
        var kind=new ComboBox<String>();for(var k:Purchase.Kind.values())if(k!=Purchase.Kind.WEAPON)kind.getItems().add(k.name());
        for(var w:session.inputs().weapons().weapons())kind.getItems().add("WEAPON "+w.id());kind.setValue("KEVLAR");kind.setId("match-item");
        labelCombo(kind,k->k.startsWith("WEAPON ")?session.inputs().weapons().require(k.substring(7)).name():switch(k) {
            case "KEVLAR" -> "Armor";case "HELMET" -> "Armor + helmet";case "KIT" -> "Defuse kit";case "SMOKE" -> "Smoke grenade";default -> "Flashbang";
        });
        var add=new Button("Add");add.setId("match-add-item");add.setOnAction(e-> {
            String item=kind.getValue();purchases.getItems().add(new Purchase(payer.getValue(),recipient.getValue(),
                    item.startsWith("WEAPON ")?Purchase.Kind.WEAPON:Purchase.Kind.valueOf(item),item.startsWith("WEAPON ")?item.substring(7):""));
        });
        var remove=new Button("Remove selected");remove.setOnAction(e->{int i=purchases.getSelectionModel().getSelectedIndex();if(i>=0)purchases.getItems().remove(i);});
        var clear=new Button("Clear allocation / save");clear.setId("match-clear-buy");clear.setOnAction(e->purchases.getItems().clear());
        var panel=new VBox(10,explanation,reasons,purchases,new HBox(8,new Label("Payer"),payer,new Label("Recipient"),recipient,kind,add),new HBox(8,remove,clear));
        var dialog=dialog("Buy — own team only",panel,"match-buy-dialog");
        commit(dialog,"Use recommendation","match-buy-recommended",()->session.buy(new AcceptBuyRecommendation()));
        commit(dialog,"Commit allocation","match-confirm",()->session.buy(new ExplicitPurchases(List.copyOf(purchases.getItems()))));dialog.show();
    }
    /** Only own-side plans and the cached own-side explanation enter the tactic panel. */
    private void tacticDialog() {
        var recommendation=session.ownTacticRecommendation();var side=session.engine().roundContext().sides().sideOf(session.controlledTeam());
        var choice=new ComboBox<String>();
        for(var p:currentMap().tactics().plans())if(p.side()==side)choice.getItems().add(p.id());
        recommendation.ifPresent(r->choice.setValue(r.selected().id()));if(choice.getValue()==null&&!choice.getItems().isEmpty())choice.setValue(choice.getItems().get(0));
        choice.setId("match-plan-choice");
        var label=new Label(recommendation.map(r->"Recommended: "+r.selected().displayName()+"\n"+r.reasons().toString().toLowerCase(Locale.ROOT).replace('_',' ')).orElse("No authored plan; use autonomous play"));
        label.setWrapText(true);var dialog=dialog("Tactic — team A as "+side,new VBox(10,label,choice),"match-tactic-dialog");
        commit(dialog,"Use recommendation","match-tactic-recommended",()->session.tactic(new Acknowledge()));
        if(!choice.getItems().isEmpty())commit(dialog,"Use selected plan","match-confirm",()->session.tactic(GameplanChoice.select(choice.getValue())));
        dialog.show();
    }
    /** Adds a retryable commit action: validation errors keep the dialog and allocation intact. */
    private void commit(Dialog<Void> dialog,String title,String id,Action action) {
        var type=new ButtonType(title,ButtonBar.ButtonData.OK_DONE);dialog.getDialogPane().getButtonTypes().add(type);
        var button=(Button)dialog.getDialogPane().lookupButton(type);button.setId(id);
        button.addEventFilter(ActionEvent.ACTION,e->{e.consume();try{action.run();dialog.close();error.setText("");}catch(Exception failure){
            ((Label)dialog.getDialogPane().lookup("#match-dialog-error")).setText(failure.getMessage());}});
    }
    /** Modal lifecycle is independent of the paused engine. */
    private Dialog<Void> dialog(String title,VBox panel,String id) {
        var dialog=new Dialog<Void>();dialog.initOwner(getScene().getWindow());dialog.setTitle(title);dialog.getDialogPane().setId(id);
        var failure=new Label();failure.setId("match-dialog-error");failure.setWrapText(true);failure.getStyleClass().add("tone-bad");
        panel.getChildren().add(failure);panel.setPadding(new Insets(12));dialog.getDialogPane().setContent(panel);
        dialog.getDialogPane().getButtonTypes().add(new ButtonType("Cancel",ButtonBar.ButtonData.CANCEL_CLOSE));dialog.getDialogPane().getStylesheets().add(Ui.css());
        dialog.setOnHidden(e->guard(()->{session.advance(0,false);render();}));return dialog;
    }
    /** Displays only own financial state and public score before completion. */
    private void render() {
        if(workerRunning)return;
        var engine=session.engine();poolLabel.setText(session.inputs().name()+(session.inputs().diagnostic()?" — diagnostic geometry":""));
        var teamA=session.inputs().setup().teamA().id();var teamB=session.inputs().setup().teamB().id();
        int winsA=engine.seriesScore().wins(teamA),winsB=engine.seriesScore().wins(teamB);scoreLabel.setText(winsA+" – "+winsB);
        detail.setText(engine.isVetoResolved()?currentMap().map().mapId().value()+" · map "+engine.mapScore().wins(teamA)+" – "+engine.mapScore().wins(teamB)+" · round "+(engine.roundContext().roundIndex()+1)
                +" · you are "+engine.roundContext().sides().sideOf(session.controlledTeam())+(engine.isOvertime()?" · overtime":""):"Map veto and side choice come first");
        String state=engine.isFinished()?(engine.isAborted()?"Aborted":"Finished"):session.atReplayPrefixEnd()?"Saved prefix — resume to continue":session.pending().isPresent()?"Waiting for your decision":session.replaying()?"Replay":"Playing";
        stateBadge.setText(state);stateBadge.getStyleClass().removeAll("badge-good","badge-warn","badge-bad","badge-accent");
        stateBadge.getStyleClass().add(engine.isFinished()&&!engine.isAborted()?"badge-good":engine.isAborted()?"badge-bad":session.pending().isPresent()||session.atReplayPrefixEnd()?"badge-warn":"badge-accent");
        outcome.setText(engine.isFinished()&&!engine.isAborted()?(winsA>winsB?"Your team won the series.":"Your team lost the series."):"");
        status.setText(session.replaying()?"Showing a recorded series; nothing here changes the official result.":"");
        own.setText(session.ownAccounts().stream().map(a->playerName(a.player())+"  $"+a.money()+"\n"+equipment(a.loadout())).reduce("",(a,b)->a+b+"\n\n"));
        results.setText(engine.isFinished()?prettify(MatchExport.summary(session)):"Final player statistics appear when the series finishes.");
        decide.setDisable(mode!=MatchMode.CONTROL||session.pending().isEmpty()||session.replaying());resume.setDisable(!session.atReplayPrefixEnd());
        rewatch.setDisable(!engine.isFinished()||session.replaying());
        save.setDisable(session.replaying()||(!engine.isFinished()&&session.pending().isEmpty()));draw();renderSpatial();
    }
    /** Debug-only spatial-diagnostics overlay (roadmap 2.1 §A): read-only presentation of
     * {@link Engine#spatialSnapshots()} via {@link SpatialDiagnostics#text}, one line per
     * player at the current tick. Never invoked unless the toggle is checked, never calls
     * anything but the existing snapshot accessor, and never affects engine/session state —
     * same "diagnostics observe snapshots" contract as the batch text output. Renders an
     * honest placeholder when there is no active round, and empty candidate lists render as
     * {@code candidates=0} rather than being hidden or faked. */
    private void renderSpatial() {
        boolean show=spatialToggle.isSelected();spatial.setVisible(show);spatial.setManaged(show);
        if(show)spatial.setText(spatialOverlayText(session));
    }
    /** Package-local, JavaFX-free rendering of the spatial-diagnostics overlay's text, kept
     * separate from {@link #renderSpatial()} so a plain unit test can prove it renders
     * honestly (including the current empty-candidates state) and never touches anything
     * but {@link Engine#spatialSnapshots()} — no scoring, no session mutation, no RNG.
     * @param session the session to read from
     * @return one {@link SpatialDiagnostics#text} line per current-round player, oldest
     *         player first, or an honest placeholder when there is no active round to read
     */
    static String spatialOverlayText(MatchSession session) {
        if(!session.hasRound()||session.pending().isPresent())return "(no active round)";
        var lines=new StringBuilder();
        for(var snapshot:session.engine().spatialSnapshots())lines.append(SpatialDiagnostics.text(snapshot)).append('\n');
        return lines.toString();
    }
    /** Replaces the engine's team and player ids in the final statistics by team names and gamertags. */
    private String prettify(String text) {
        var m=java.util.regex.Pattern.compile("manager_([ab]) player (\\d+)").matcher(text);var out=new StringBuilder();
        while(m.find())m.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(playerName(new PlayerId(Integer.parseInt(m.group(2))))+" ("+(m.group(1).equals("a")?ownTeam.getText():otherTeam.getText())+")"));
        m.appendTail(out);return out.toString();
    }
    /** Own inventory labels avoid exposing ledger implementation details to players. */
    private String equipment(Loadout l) {
        return (l.primary().isBlank()?weaponName(l.secondary()):weaponName(l.primary())+" / "+weaponName(l.secondary()))+" | armor "+l.armor()
                +(l.helmet()?" + helmet":"")+(l.kit()?" | kit":"")+" | smoke "+l.smokes()+", flash "+l.flashes();
    }
    /** Catalog names keep stable IDs out of routine player-facing equipment labels. */
    private String weaponName(String id) { return id.isBlank()?"No weapon":session.inputs().weapons().require(id).name(); }
    /** Noneditable selectors render human labels while retaining typed identities. */
    private static <T> void labelCombo(ComboBox<T> combo,java.util.function.Function<T,String> label) {
        combo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(T value) { return value==null?"":label.apply(value); }
            @Override public T fromString(String ignored) { throw new UnsupportedOperationException("Selection only"); }
        });
    }

    /** Looks up geometry by the engine's selected pool index, never a fresh round owner. */
    private RoundSetup currentMap() { return session.inputs().setup().mapPool().get(session.engine().roundContext().mapIndex()); }
    /** Optional debug rendering is visually explicit; normal view shows only owned actors. */
    private void draw() {
        var g=canvas.getGraphicsContext2D();g.setFill(Color.web("#101820"));g.fillRect(0,0,canvas.getWidth(),canvas.getHeight());
        if(!session.engine().isVetoResolved()) { g.setFill(Color.web("#8fa3b8"));g.fillText("The map appears after the veto and the side choice.",16,28);return; }
        var map=currentMap().map();double scale=Math.min(canvas.getWidth()/map.width(),canvas.getHeight()/map.height());
        for(int y=0;y<map.height();y++)for(int x=0;x<map.width();x++) {
            var cell=map.cellAt(x,y);g.setFill(!cell.walkable()?Color.web("#26313c"):cell.zoneId()!=null&&cell.zoneId().value().endsWith("SITE")?Color.web("#465438"):Color.web("#182631"));
            g.fillRect(x*scale,y*scale,scale,scale);
        }
        if(session.hasRound()&&session.pending().isEmpty())for(var player:session.engine().round().players()) {
            boolean owned=session.inputs().setup().teamA().players().contains(player.id());if(!owned&&!debug.isSelected())continue;
            double x=player.mover().position().x()/map.cellSize()*scale,y=player.mover().position().y()/map.cellSize()*scale;
            g.setFill(!player.alive()?Color.GRAY:owned?Color.LIGHTSKYBLUE:Color.SALMON);g.fillOval(x-5,y-5,10,10);g.fillText(owned?playerName(player.id()):Integer.toString(player.id().value()),x+7,y+4);
        }
        if(session.hasRound()&&session.pending().isEmpty()) {
            var bomb=session.engine().round().bomb().state();
            GridPosition cell=bomb instanceof Planted p?p.position():bomb instanceof Defusing d?d.position():null;
            if(cell!=null){g.setFill(Color.GOLD);g.fillOval((cell.x()+.5)*scale-5,(cell.y()+.5)*scale-5,10,10);}
        }
        if(debug.isSelected()){g.setFill(Color.web("#f0b429"));g.fillText("OMNISCIENT DEBUG — not player information",12,20);}
    }
    /** File dialogs are explicit user actions; content validation stays in shared loaders. */
    private Path chooser(String title,boolean saving) {
        pause();var chooser=new FileChooser();chooser.setTitle(title);chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON files","*.json"));
        var file=saving?chooser.showSaveDialog(getScene().getWindow()):chooser.showOpenDialog(getScene().getWindow());return file==null?null:file.toPath();
    }
    /** UI failures stop playback and remain visible without destroying the current session. */
    private void guard(Action action) { try{action.run();error.setText("");}catch(Exception failure){pause();error.setText(failure.getMessage());} }
    /** Internal checked-action adapter for file and engine validation handlers. */
    @FunctionalInterface private interface Action { void run() throws Exception; }
}
