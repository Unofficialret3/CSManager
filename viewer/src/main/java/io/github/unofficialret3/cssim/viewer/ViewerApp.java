package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.utility.GrenadeFlight;
import io.github.unofficialret3.cssim.engine.utility.MolotovFire;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;
import io.github.unofficialret3.cssim.batch.Inputs;
import io.github.unofficialret3.cssim.batch.Scenario;
import io.github.unofficialret3.cssim.batch.Roster;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.shape.ArcType;
import javafx.stage.Stage;
import javafx.util.Duration;

import io.github.unofficialret3.cssim.engine.igl.CandidateScore;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.ReasonCode;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import javafx.scene.text.Text;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Live round debugger with ground-truth rosters, geometry and ordered events. */
public final class ViewerApp extends Application {
    private static final double CELL = 28;
    private LiveRound demo;
    private Optional<SiteCommitmentTendency> sessionTendency = Optional.empty();
    private Scenario scenario;
    private long seed = 42;
    private final Button play = new Button("Play");
    private final Label status = new Label();
    private final Label inspector = new Label();
    private final Label combatInspector = new Label();
    private final ComboBox<String> mode = new ComboBox<>();
    private String activeMode = "Standard round";
    private final CheckBox showCombat = new CheckBox("Combat (ground truth)");
    private final java.util.List<ShotTrace> shots = new java.util.ArrayList<>();
    /**
     * Frozen firing endpoints make a past hit independent of later movement.
     * @param tick firing interval used to expire the trace
     * @param actor zero-based viewer roster index
     * @param x1 shooter x coordinate in map units at firing
     * @param y1 shooter y coordinate in map units at firing
     * @param x2 target x coordinate in map units at firing
     * @param y2 target y coordinate in map units at firing
     */
    private record ShotTrace(int tick, int actor, double x1, double y1, double x2, double y2) { }

    /**
     * One thrown grenade's render lifecycle (roadmap Block H). Purely a viewer concern,
     * not decision logic: derived from already-emitted {@link UtilityThrown}/{@link
     * UtilityActive} events plus each grenade type's own public timing/radius constants.
     * {@code activeUntilTick} starts unresolved ({@code -1}) and is filled in once the
     * matching {@link UtilityActive} arrives (never used for {@link UtilityKind#FLASH},
     * which has no standing area and pops once at {@code landTick} instead).
     */
    private static final class NadeVisual {
        private final UtilityKind kind;
        private final double originX, originY;
        private final GridPosition target;
        private final int thrownTick;
        private final int landTick;
        private int activeUntilTick = -1;

        NadeVisual(UtilityKind kind, double originX, double originY, GridPosition target, int thrownTick, int landTick) {
            this.kind = kind;
            this.originX = originX;
            this.originY = originY;
            this.target = target;
            this.thrownTick = thrownTick;
            this.landTick = landTick;
        }
    }

    /** Placeholder visual-only duration for a flash's detonation flare, in ticks - the
     * engine has no notion of a "pop animation," this is purely cosmetic. */
    private static final int FLASH_POP_TICKS = 5;
    private final java.util.List<NadeVisual> nades = new java.util.ArrayList<>();

    private final TextArea log = new TextArea();
    private final VBox ctRows = new VBox(8);
    private final VBox tRows = new VBox(8);
    private final Label[] rosterLabels = new Label[10];
    private int eventCursor;
    private int lastFireTick = -1;
    private double lastFireTimeMs;
    private final Canvas canvas = new Canvas();
    private final Label tick = new Label();
    private final Label sight = new Label();
    private final ComboBox<String> observer = new ComboBox<>();
    private final ComboBox<String> perspective = new ComboBox<>();
    private final Label beliefNote = new Label();
    private final CheckBox showLos = new CheckBox("Visible targets");
    private final CheckBox showCones = new CheckBox("Sight cones");
    private final CheckBox showUtility = new CheckBox("Utility (nades)");
    private final Map<String, Color> zoneColors = new LinkedHashMap<>();
    private Timeline playback;

    /** Creates the application instance used by the JavaFX launcher. */
    public ViewerApp() { this(true); }

    /** Historical rendering fixtures deliberately run without tactics; normal launch enables them. */
    ViewerApp(boolean tacticsEnabled) { this.tacticsEnabled = tacticsEnabled; }

    private final boolean tacticsEnabled;
    private final CheckBox acceptRecommendations = new CheckBox("Auto-accept IGL suggestions");

    /**
     * Launches the viewer, paused at tick zero.
     * @param args JavaFX launch arguments
     */
    public static void main(String[] args) { launch(args); }

    /**
     * Builds the map and playback controls.
     * @param stage the application window
     * @throws java.io.UncheckedIOException if bundled map, roster or weapon inputs cannot be read
     * @throws IllegalArgumentException if bundled inputs are invalid
     * @throws IllegalStateException if scenario initialization fails
     */
    @Override
    public void start(Stage stage) {
        // JavaFX dialog ownership reads the owner's scene, even before its first show.
        stage.setScene(new Scene(new VBox(new Label("Preparing round…"))));
        acceptRecommendations.setId("auto-accept-igl");
        var initialMap = Inputs.map("arena_01");
        scenario = new Scenario(tacticsEnabled ? viewerRoster(true) : Inputs.roster("",true),
                tacticsEnabled ? viewerRoster(false) : Inputs.roster("",false),
                initialMap, Inputs.weapons(""), "ak_47", Side.T, Inputs.aiWeights(""), List.of(), loadCandidatePlans(initialMap));
        demo = new LiveRound(scenario, seed, activeMode);
        resolveRoundStartIfNeeded(stage);
        var step = new Button("Step");
        var reset = new Button("Reset");
        var speed = new Slider(.25, 8, 1);
        speed.setId("playback-speed");
        speed.setPrefWidth(180);
        var speedLabel = new Label("1.00×");
        playback = new Timeline(new KeyFrame(Duration.millis(Engine.TICK_MS), event -> {
            advance();
        }));
        playback.setCycleCount(Timeline.INDEFINITE);
        // Playback rate changes wall-clock cadence only.
        speed.valueProperty().addListener((obs, old, value) -> {
            playback.setRate(value.doubleValue());
            speedLabel.setText(String.format(Locale.ROOT, "%.2f×", value.doubleValue()));
        });
        play.setOnAction(event -> {
            if (playback.getStatus() == Timeline.Status.RUNNING) {
                playback.stop();
                play.setText("Play");
            } else {
                if (demo.round().isOver()) return;
                playback.play();
                play.setText("Pause");
            }
        });
        step.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            advance();
        });
        reset.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            demo = new LiveRound(scenario, seed, activeMode);
            resolveRoundStartIfNeeded(stage);
            eventCursor = 0;
            shots.clear();
            nades.clear();
            log.clear();
            render();
        });
        observer.setId("observer-combo");
        observer.getItems().add("All observers");
        for (int id = 0; id < 10; id++) observer.getItems().add(demo.name(id));
        observer.getSelectionModel().select(0);
        observer.setOnAction(event -> render());
        showLos.setSelected(true);
        showLos.setOnAction(event -> render());
        showCones.setSelected(true);
        showCones.setOnAction(event -> render());
        showUtility.setSelected(true);
        showUtility.setOnAction(event -> render());
        var seedInput = new TextField(Long.toString(seed));
        seedInput.setId("seed-input");
        seedInput.setPrefWidth(100);
        var mapInput = new ComboBox<ViewerInputs.MapChoice>();
        mapInput.setId("map-selection");
        mapInput.getItems().setAll(ViewerInputs.maps());
        mapInput.getSelectionModel().select(mapInput.getItems().stream().filter(m -> m.name().equals("arena_01")).findFirst().orElseThrow());
        mapInput.setPrefWidth(160);
        var weaponInput = new ComboBox<ViewerInputs.WeaponChoice>();
        weaponInput.setId("weapon-selection");
        weaponInput.getItems().setAll(scenario.weapons().weapons().stream()
                .map(w -> new ViewerInputs.WeaponChoice(w.id(), w.name())).toList());
        weaponInput.getSelectionModel().select(weaponInput.getItems().stream().filter(w -> w.id().equals("ak_47")).findFirst().orElseThrow());
        weaponInput.setPrefWidth(160);
        var standardMap = new javafx.beans.property.SimpleObjectProperty<>(mapInput.getValue());
        var standardWeapon = new javafx.beans.property.SimpleObjectProperty<>(weaponInput.getValue());
        var importMap = new Button("Open map…");
        importMap.setOnAction(event -> {
            var chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Open map JSON");
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Map JSON", "*.json"));
            var file = chooser.showOpenDialog(stage);
            if (file != null) {
                var choice = ViewerInputs.external(file.toPath());
                if (!mapInput.getItems().contains(choice)) mapInput.getItems().add(choice);
                mapInput.getSelectionModel().select(choice);
            }
        });
        mode.setId("combat-mode");
        mode.getItems().addAll("Standard round", "Peek & retreat", "Support swing");
        mode.getSelectionModel().selectFirst();
        mode.setOnAction(event -> {
            boolean lab = !mode.getValue().equals("Standard round");
            if (lab && !mapInput.isDisabled()) {
                standardMap.set(mapInput.getValue());
                standardWeapon.set(weaponInput.getValue());
                mapInput.getSelectionModel().select(mapInput.getItems().stream().filter(m -> m.name().equals("combat_lab") && m.bundled()).findFirst().orElseThrow());
                weaponInput.getSelectionModel().select(weaponInput.getItems().stream().filter(w -> w.id().equals("glock_18")).findFirst().orElseThrow());
            } else if (!lab && mapInput.isDisabled()) {
                mapInput.getSelectionModel().select(standardMap.get());
                weaponInput.getSelectionModel().select(standardWeapon.get());
            }
            mapInput.setDisable(lab);
            importMap.setDisable(lab);
        });
        var load = new Button("Load round");
        load.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            try {
                long nextSeed = Long.parseLong(seedInput.getText().trim());
                String nextMode = mode.getValue();
                var nextMap = mapInput.getValue().load();
                var next = new Scenario(scenario.a(), scenario.b(), nextMap,
                        scenario.weapons(), weaponInput.getValue().id(), scenario.aSide(),
                        scenario.aiWeights(), List.of(), loadCandidatePlans(nextMap));
                sessionTendency = Optional.empty();
                var session = new LiveRound(next, nextSeed, nextMode);
                activeMode = nextMode;
                scenario = next;
                seed = nextSeed;
                demo = session;
                resolveRoundStartIfNeeded(stage);
                eventCursor = 0;
                shots.clear();
                nades.clear();
                log.clear();
                configureMap();
                render();
            } catch (RuntimeException error) {
                new Alert(Alert.AlertType.ERROR, error.getMessage(), ButtonType.OK).showAndWait();
            }
        });
        var nextRound = new Button("Next round");
        nextRound.setId("next-round");
        nextRound.setOnAction(event -> {
            if (demo.round() == null || !demo.round().isOver()) return;
            playback.stop();
            play.setText("Play");
            sessionTendency = demo.nextSessionTendency();
            seed = seed + 1;
            seedInput.setText(Long.toString(seed));
            demo = new LiveRound(scenario, seed, activeMode, sessionTendency);
            resolveRoundStartIfNeeded(stage);
            eventCursor = 0;
            shots.clear();
            nades.clear();
            log.clear();
            render();
        });
        var controls = new FlowPane(12, 8, play, step, reset, nextRound, new Label("Speed"), speed, speedLabel, tick, acceptRecommendations);
        var setup = new FlowPane(12, 8, mode, new Label("Map"), mapInput, importMap, new Label("Weapon"), weaponInput, new Label("Seed"), seedInput, load);
        showCombat.setSelected(true);
        showCombat.setOnAction(event -> render());
        showLos.setSelected(false);
        showCones.setSelected(false);
        var visibility = new FlowPane(12, 8, showCombat, showLos, showCones, showUtility, observer, sight);
        perspective.setId("perspective-combo");
        perspective.getItems().addAll("Ground Truth", "Belief");
        perspective.getSelectionModel().selectFirst();
        perspective.setOnAction(event -> render());
        beliefNote.setWrapText(true);
        inspector.setId("inspector-label");
        inspector.setWrapText(true);
        combatInspector.setId("combat-inspector");
        combatInspector.setWrapText(true);
        var details = new VBox(12, new Label("PLAYER INSPECTOR"), perspective, combatInspector, inspector, beliefNote);
        details.setPadding(new Insets(12));
        details.setPrefWidth(260);
        var mapScroll = new ScrollPane(canvas);
        mapScroll.setPannable(true);
        var zoom = new Slider(4, 40, CELL);
        zoom.setId("zoom-slider");
        zoom.setPrefWidth(130);
        zoom.valueProperty().addListener((obs, old, value) -> {
            cellSize = value.doubleValue();
            configureMap();
            render();
        });
        var mapArea = new BorderPane(mapScroll);
        mapArea.setBottom(new HBox(10, new Label("Map zoom"), zoom,
                new Label("Gold: reacting · Violet: aiming · Red: firing cadence · Bright line: recent hit")));
        for (int id = 0; id < 10; id++) {
            final int index = id;
            var row = new Label();
            row.setId("player-" + demo.player(id).id().value());
            row.setPadding(new Insets(10));
            row.setMaxWidth(Double.MAX_VALUE);
            row.setOnMouseClicked(event -> { observer.getSelectionModel().select(index + 1); render(); });
            rosterLabels[id] = row;
            (demo.player(id).side() == Side.CT ? ctRows : tRows).getChildren().add(row);
        }
        var ctTeam = new VBox(10, new Label("COUNTER-TERRORISTS"), ctRows);
        var tTeam = new VBox(10, new Label("TERRORISTS"), tRows);
        ctTeam.setPrefWidth(180);
        tTeam.setPrefWidth(180);
        var teams = new HBox(8, ctTeam, tTeam);
        teams.setPadding(new Insets(10));
        teams.setPrefWidth(390);
        var teamScroll = new ScrollPane(teams);
        teamScroll.setFitToWidth(true);
        teamScroll.setPrefWidth(395);
        var middle = new BorderPane(mapArea, null, details, null, teamScroll);
        log.setEditable(false);
        log.setId("round-log");
        log.setPrefRowCount(6);
        var events = new TitledPane("Round events", log);
        var fullMatch = new Button("Open full match");
        fullMatch.setId("open-full-match");
        fullMatch.setOnAction(event -> {
            playback.stop(); play.setText("Play");
            try { new MatchApp().start(new Stage()); }
            catch (Exception failure) { new Alert(Alert.AlertType.ERROR, failure.getMessage()).showAndWait(); }
        });
        var top = new VBox(10, setup, controls, fullMatch, status, visibility);
        top.setPadding(new Insets(12));
        var root = new BorderPane(middle, top, null, events, null);
        root.setStyle("-fx-base: #202b38; -fx-background: #141c26; -fx-control-inner-background: #18222e;"
                + " -fx-text-fill: #e7edf5; -fx-font-size: 12px;");
        stage.setScene(new Scene(root, 1400, 900));
        stage.setTitle("CS Match Engine · Live round debugger");
        configureMap();
        render();
        stage.show();
    }

    /** Viewer defaults carry a caller who can adapt to observed site commitments. */
    private static Roster viewerRoster(boolean teamA) {
        var roster=Inputs.roster("",teamA);
        var members=new java.util.ArrayList<>(roster.players());
        var first=members.getFirst();
        members.set(0,new Roster.Member(first.name(),first.attributes(),first.disposition(),first.role(),first.zone(),
                new io.github.unofficialret3.cssim.engine.igl.IglProfile(List.of(),0,0.5)));
        return new Roster(roster.name(),members,first.name());
    }

    /** Invalid authored content is reported rather than silently disabling tactics. */
    private List<io.github.unofficialret3.cssim.engine.tactics.GameplanPlan> loadCandidatePlans(GridMap map) {
        if (!tacticsEnabled) return List.of();
        Path directory=Path.of(System.getProperty("cssim.dataDir", "data"), "tactics");
        return io.github.unofficialret3.cssim.engine.tactics.TacticsJson.load(directory,map,Inputs.roles());
    }

    /** Internal RoundStart pause (roadmap I, P8d/§10): shows one decision dialog per
     *  side that has a real recommendation pending, then resumes construction. A no-op
     *  for a lab session or a non-lab session where no side has a pending decision
     *  (LiveRound auto-resumes itself with bare Acknowledge in that case). */
    private void resolveRoundStartIfNeeded(Stage owner) {
        var prepared = demo.preparedRoundStart();
        if (prepared.isEmpty()) return;
        Map<Side, Decision> decisions = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            Recommendation recommendation = prepared.get().recommendations().get(side);
            decisions.put(side, recommendation == null || acceptRecommendations.isSelected() ? new Acknowledge() : showDecisionDialog(owner, side, recommendation));
        }
        demo.resume(decisions);
    }

    /** Internal blocking gameplan choice: a pre-selected recommendation the human can
     *  override with any other compatible candidate before the round starts. */
    private GameplanChoice showDecisionDialog(Stage owner, Side side, Recommendation recommendation) {
        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(owner);
        dialog.setTitle(side + " round start");
        dialog.setHeaderText("Choose a gameplan for " + side);
        dialog.getDialogPane().setId("round-start-dialog-" + side.name().toLowerCase(Locale.ROOT));

        var group = new ToggleGroup();
        var cards = new VBox(8);
        for (CandidateScore candidate : recommendation.candidateScores()) {
            var plan = candidate.plan();
            var button = new RadioButton(plan.displayName() + " ("
                    + plan.tags().stream().map(Enum::name).sorted().collect(Collectors.joining(", ")) + ")");
            button.setId("round-start-candidate-" + plan.id());
            button.setToggleGroup(group);
            button.setUserData(plan);
            if (plan.equals(recommendation.selected())) button.setSelected(true);
            cards.getChildren().add(button);
        }
        var reasoning = new Text(describeReasons(recommendation.reasons()));
        reasoning.setWrappingWidth(360);
        dialog.getDialogPane().setContent(new VBox(12, cards, reasoning));

        var continueButton = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().add(continueButton);
        dialog.getDialogPane().lookupButton(continueButton).setId("round-start-continue-" + side.name().toLowerCase(Locale.ROOT));

        dialog.showAndWait();
        var selectedToggle = group.getSelectedToggle();
        var chosenPlan = selectedToggle == null ? recommendation.selected() : (GameplanDefinition) selectedToggle.getUserData();
        return GameplanChoice.select(chosenPlan.id());
    }

    /** Internal reason-code prose (roadmap I, §10's "restricted situation information")
     *  - a caller renders text from Recommendation.reasons(), never inventing knowledge
     *  the evaluator didn't have. */
    private static String describeReasons(List<ReasonCode> reasons) {
        if (reasons.isEmpty()) return "No additional context for this recommendation.";
        Map<ReasonCode, String> prose = Map.of(
                ReasonCode.PREFERRED_STYLE, "Matches the IGL's preferred playstyle.",
                ReasonCode.RISK_ALIGNED, "Aligns with the IGL's risk tolerance.",
                ReasonCode.NOISE_INFLUENCED_SELECTION, "Leadership-driven uncertainty affected this pick.",
                ReasonCode.LOW_LEADERSHIP, "Low Leadership widens this IGL's margin for error.");
        return reasons.stream().map(prose::get).collect(Collectors.joining(" "));
    }

    private double cellSize = CELL;

    /** Internal map projection setup rebuilds canvas dimensions and deterministic zone colors. */
    private void configureMap() {
        canvas.setWidth(demo.map().width() * cellSize);
        canvas.setHeight(demo.map().height() * cellSize);
        zoneColors.clear();
        for (int y = 0; y < demo.map().height(); y++) for (int x = 0; x < demo.map().width(); x++) {
            var zone = demo.map().cellAt(x, y).zoneId();
            if (zone != null && !zoneColors.containsKey(zone.value()))
                zoneColors.put(zone.value(), Color.hsb(zoneColors.size() * 47, .35, .38));
        }
    }

    /** Internal playback action advances one real tick and stops automatically at round end. */
    private void advance() {
        demo.step();
        if (demo.round().isOver()) {
            playback.stop();
            play.setText("Play");
        }
        render();
    }

    /** Internal JavaFX projection reads the current session without changing simulation state. */
    private void render() {
        var g = canvas.getGraphicsContext2D();
        g.setLineWidth(1);
        for (int y = 0; y < demo.map().height(); y++) {
            for (int x = 0; x < demo.map().width(); x++) {
                var cell = demo.map().cellAt(x, y);
                Color color = cell.zoneId() == null ? Color.web("#30363d") : zoneColors.get(cell.zoneId().value());
                g.setFill(cell.walkable() ? color : Color.web("#111820"));
                g.fillRect(x * cellSize, y * cellSize, cellSize, cellSize);
                g.setStroke(Color.web("#ffffff", .08));
                g.strokeRect(x * cellSize, y * cellSize, cellSize, cellSize);
                if (cell.walkable() && cell.blocksSight()) {
                    g.setStroke(Color.web("#b9bec5"));
                    for (int d = 4; d < cellSize; d += 7) {
                        g.strokeLine(x * cellSize + d, y * cellSize + 3, x * cellSize + 3, y * cellSize + d);
                    }
                }
            }
        }
        collectEvents();
        int selected = observer.getSelectionModel().getSelectedIndex() - 1;
        var targets = new StringBuilder();
        if (showCones.isSelected()) {
            for (int id = 0; id < 10; id++) {
                if (!demo.player(id).alive() || (selected >= 0 && id != selected)) continue;
                var p = demo.position(id);
                var cone = demo.cone(id);
                double x = p.x() / demo.map().cellSize() * cellSize;
                double y = p.y() / demo.map().cellSize() * cellSize;
                double radius = cellSize * 3;
                g.setFill(id < 5 ? Color.web("#ffb454", .18) : Color.web("#65baff", .18));
                // JavaFX arcs use counterclockwise angles; map y grows downward.
                g.fillArc(x - radius, y - radius, radius * 2, radius * 2,
                        -cone.facingDegrees() - cone.fieldOfViewDegrees() / 2,
                        cone.fieldOfViewDegrees(), ArcType.ROUND);
            }
        }
        for (int a = 0; a < 10; a++) {
            if (selected >= 0 && a != selected) continue;
            for (int b = 0; b < 10; b++) {
                if (!demo.visible(a, b)) continue;
                if (selected >= 0) {
                    if (!targets.isEmpty()) targets.append(", ");
                    targets.append(demo.name(b));
                }
                if (showLos.isSelected()) {
                    g.setStroke(selected >= 0 ? Color.web("#b9fbc0", .9) : Color.web("#b9fbc0", .22));
                    g.setLineWidth(selected >= 0 ? 2 : 1);
                    var from = demo.position(a);
                    var to = demo.position(b);
                    g.strokeLine(from.x() / demo.map().cellSize() * cellSize, from.y() / demo.map().cellSize() * cellSize,
                            to.x() / demo.map().cellSize() * cellSize, to.y() / demo.map().cellSize() * cellSize);
                }
            }
        }
        if (showUtility.isSelected()) renderNades(g);
        if (showCombat.isSelected()) renderCombat(g, selected);
        g.setFont(Font.font(12));
        boolean beliefMode = selected >= 0 && "Belief".equals(perspective.getValue());
        for (int id = 0; id < 10; id++) {
            var p = demo.position(id);
            double x = p.x() / demo.map().cellSize() * cellSize;
            double y = p.y() / demo.map().cellSize() * cellSize;
            // In belief mode, an enemy's *true* position is drawn faint and unlabeled -
            // still visible for comparison, but not the prominent, labeled marker that
            // would make it look like the observer actually knows it.
            boolean fadeToTruth = beliefMode && id != selected && demo.player(id).side() != demo.player(selected).side();
            g.setFill(!demo.player(id).alive() ? Color.GRAY : demo.player(id).side() == Side.T ? Color.web("#ffb454") : Color.web("#65baff"));
            if (!demo.player(id).alive()) {
                g.setStroke(Color.web("#a5adb8"));
                g.setLineWidth(3);
                g.strokeLine(x - 7, y - 7, x + 7, y + 7);
                g.strokeLine(x - 7, y + 7, x + 7, y - 7);
                g.setFill(Color.web("#a5adb8"));
                if (!fadeToTruth) g.fillText("p" + demo.player(id).id().value() + " DEAD", x + 10, y - 8);
                if (id == selected) {
                    g.setStroke(Color.WHITE);
                    g.strokeOval(x - 11, y - 11, 22, 22);
                }
                continue;
            }
            if (fadeToTruth) {
                g.setGlobalAlpha(.25);
                g.fillOval(x - 5, y - 5, 10, 10);
                g.setGlobalAlpha(1);
                continue;
            }
            g.fillOval(x - 7, y - 7, 14, 14);
            double facing = StrictMath.toRadians(demo.cone(id).facingDegrees());
            g.setStroke(Color.WHITE);
            g.setLineWidth(2);
            g.strokeLine(x, y, x + 17 * StrictMath.cos(facing), y + 17 * StrictMath.sin(facing));
            if (id == selected) {
                g.setStroke(Color.WHITE);
                g.setLineWidth(2);
                g.strokeOval(x - 10, y - 10, 20, 20);
            }
            g.setFill(Color.WHITE);
            g.fillText("p" + demo.player(id).id().value(), x + 9, y - 8);
            if (demo.player(id).isFullyBlind(demo.tick())) {
                g.setStroke(Color.WHITE);
                g.setLineWidth(2);
                g.strokeOval(x - 13, y - 13, 26, 26);
                g.setFill(Color.WHITE);
                g.fillText("BLIND", x + 9, y + 16);
            } else if (demo.player(id).flashPenalty(demo.tick()) > 0) {
                g.setStroke(Color.web("#ffffff", .5));
                g.setLineWidth(1.5);
                g.strokeOval(x - 13, y - 13, 26, 26);
            }
        }
        if (beliefMode) renderBeliefs(g, selected);
        tick.setText(String.format(Locale.ROOT, "Tick %d · %.1f s", demo.tick(), demo.tick() * Engine.TICK_MS / 1000.0));
        sight.setText(selected < 0 ? "All cone-filtered sightlines" : demo.name(selected) + " sightlines: "
                + (targets.isEmpty() ? "nobody" : targets));
        status.setText(demo.map().mapId().value() + " · Seed " + seed + " · CT "
                + demo.round().livingPlayers(Side.CT).size() + " alive / T " + demo.round().livingPlayers(Side.T).size()
                + " alive · " + (demo.round().isOver() ? demo.round().outcome().toString() : "Round in progress")
                + " · Bomb: " + bombStatus()
                + sessionTendency.map(t -> String.format(Locale.ROOT, " · CT read: A_SITE %.0f%% (%d observed)",
                        t.aSiteEstimate() * 100, t.opportunities())).orElse(""));
        for (int id = 0; id < 10; id++) {
            var player = demo.player(id);
            rosterLabels[id].setText(String.format(Locale.ROOT, "p%d · %s%s%nIn hand: %s%nHP: %.1f / 100%n%s",
                    player.id().value(), demo.name(id), player.alive() ? "" : " · DEAD", demo.weapon(id), player.health(), combatText(id)));
            rosterLabels[id].setStyle("-fx-background-color: " + (id == selected ? "#3a5068" : "#202e3d")
                    + "; -fx-text-fill: " + (!player.alive() ? "#8895a5" : player.side() == Side.CT ? "#65baff" : "#ffb454") + ";");
        }
        combatInspector.setText((selected < 0 ? "Select a player to inspect combat." : "COMBAT · GROUND TRUTH\n" + combatText(selected))
                + "\n\n" + switch (activeMode) {
                    case "Peek & retreat" -> "Scripted lab: A1 backs into cover after taking damage. Health persists; the fight can end without a kill.";
                    case "Support swing" -> "Scripted lab: A2 swings 300 ms after A1 engages B1. Both attackers share the same ongoing fight.";
                    default -> "Each player has one target and one weapon cooldown. Movement continues during combat.";
                });
        if (selected < 0) {
            inspector.setText("Select a player in either roster or the observer menu.\n\nViewing actual positions and health.");
            beliefNote.setText("Belief".equals(perspective.getValue())
                    ? "Select an observer above to see their beliefs." : "");
        } else if (beliefMode) {
            inspector.setText(beliefSummary(selected));
            beliefNote.setText("Faint dots are true positions. Glowing markers are what "
                    + demo.name(selected) + " currently believes about each enemy.");
        } else {
            var p = demo.player(selected);
            var cell = demo.map().gridPositionOf(p.mover().position());
            inspector.setText(demo.name(selected) + " · " + p.side() + "\nZone: "
                    + demo.map().cellAt(cell.x(), cell.y()).zoneId() + "\nIn hand: " + demo.weapon(selected)
                    + "\nHP: " + String.format(Locale.ROOT, "%.1f", p.health())
                    + "\n\nEquipment currently uses one shared scenario weapon; inventory and switching are not modeled.");
            beliefNote.setText("");
        }
    }

    /** Internal roster/inspector formatting of phase, target and next-boundary countdown. */
    private String combatText(int index) {
        var state = demo.combat(index);
        return state.phase() + (state.target() == null ? "" : " → p" + state.target().value()
                + String.format(Locale.ROOT, " · %.0f ms", state.remainingMs()));
    }

    /** Internal event cursor freezes recent hit endpoints and preserves ordered log timestamps. */
    private void collectEvents() {
        if (eventCursor == 0) lastFireTick = -1;
        var newEvents = new StringBuilder();
        var stream = demo.events().events();
        while (eventCursor < stream.size()) {
            var event = stream.get(eventCursor++);
            if (event instanceof CombatActivity a && a.kind() == CombatActivity.Kind.FIRED) {
                lastFireTick = a.tickIndex();
                lastFireTimeMs = a.tickIndex() * (double) Engine.TICK_MS + a.offsetMs();
                int actor = a.player().value() - 1;
                var from = demo.position(actor);
                var to = demo.position(a.target().value() - 1);
                shots.add(new ShotTrace(a.tickIndex(), actor, from.x(), from.y(), to.x(), to.y()));
            }
            if (event instanceof UtilityThrown u) {
                var origin = demo.position(u.thrower().value() - 1);
                var originCell = demo.map().gridPositionOf(origin);
                int landTick = u.tickIndex() + GrenadeFlight.ticksBetween(originCell, u.target());
                nades.add(new NadeVisual(u.kind(), origin.x(), origin.y(), u.target(), u.tickIndex(), landTick));
            }
            if (event instanceof UtilityActive u) {
                // FIFO by kind: RoundSimulator ticks blockers/fires in throw order, so
                // its UtilityActive events arrive in the same order their UtilityThrown
                // did - the oldest still-unresolved entry of this kind is always the one.
                nades.stream().filter(n -> n.kind == u.kind() && n.activeUntilTick < 0).findFirst()
                        .ifPresent(n -> n.activeUntilTick = u.tickIndex() + u.ticksLeft());
            }
            if (!(event instanceof Tick)) newEvents.append(describe(event)).append('\n');
        }
        shots.removeIf(shot -> demo.tick() - shot.tick() > 2);
        nades.removeIf(n -> switch (n.kind) {
            case FLASH -> demo.tick() >= n.landTick + FLASH_POP_TICKS;
            case SMOKE, MOLOTOV -> n.activeUntilTick >= 0 && demo.tick() >= n.activeUntilTick;
        });
        if (!newEvents.isEmpty()) log.appendText(newEvents.toString());
    }

    /** Internal ground-truth overlay distinguishes active targeting from historical hit traces. */
    private void renderCombat(GraphicsContext g, int selected) {
        double scale = cellSize / demo.map().cellSize();
        for (int id = 0; id < 10; id++) {
            if (selected >= 0 && selected != id) continue;
            var state = demo.combat(id);
            if (state.target() == null) continue;
            var from = demo.position(id);
            var to = demo.position(state.target().value() - 1);
            Color color = switch (state.phase()) {
                case REACTING -> Color.web("#ffd166");
                case AIMING -> Color.web("#c792ea");
                default -> Color.web("#ff626d");
            };
            g.setStroke(color);
            g.setLineWidth(2);
            g.setLineDashes(5, 5);
            g.strokeLine(from.x() * scale, from.y() * scale, to.x() * scale, to.y() * scale);
            g.setLineDashes();
            g.strokeOval(to.x() * scale - 12, to.y() * scale - 12, 24, 24);
            g.setFill(color);
            g.setFont(Font.font(11));
            g.fillText(state.phase() + " → p" + state.target().value(), from.x() * scale + 10, from.y() * scale + 20);
        }
        // Historical flashes are short-lived; a corpse never gets an active combat line.
        for (ShotTrace shot : shots) {
            if (selected >= 0 && shot.actor() != selected) continue;
            g.setStroke(Color.web("#fff3bd", .8));
            g.setLineWidth(3);
            g.strokeLine(shot.x1() * scale, shot.y1() * scale, shot.x2() * scale, shot.y2() * scale);
        }
        g.setLineWidth(1);
    }

    /**
     * Draws every tracked grenade (roadmap Block H) in its current lifecycle stage: a
     * small traveling dot while in flight, a faint marker once landed but not yet
     * bloomed/ignited, a translucent countdown circle while active (smoke/molotov), or
     * a brief white flare at detonation (flash) — see {@link NadeVisual}.
     */
    private void renderNades(GraphicsContext g) {
        double scale = cellSize / demo.map().cellSize();
        g.setFont(Font.font(11));
        for (NadeVisual n : nades) {
            Color color = switch (n.kind) {
                case SMOKE -> Color.web("#c9d3dc");
                case FLASH -> Color.web("#fff6c8");
                case MOLOTOV -> Color.web("#ff7a3d");
            };
            if (demo.tick() < n.landTick) {
                double progress = n.landTick == n.thrownTick ? 1.0
                        : (double) (demo.tick() - n.thrownTick) / (n.landTick - n.thrownTick);
                var landing = demo.map().cellCenter(n.target);
                double x = (n.originX + (landing.x() - n.originX) * progress) * scale;
                double y = (n.originY + (landing.y() - n.originY) * progress) * scale;
                g.setFill(color);
                g.fillOval(x - 3, y - 3, 6, 6);
                continue;
            }
            var center = demo.map().cellCenter(n.target);
            double x = center.x() * scale, y = center.y() * scale;
            if (n.kind == UtilityKind.FLASH) {
                double fade = Math.max(0, 1.0 - (double) (demo.tick() - n.landTick) / FLASH_POP_TICKS);
                g.setGlobalAlpha(fade);
                g.setFill(Color.WHITE);
                g.fillOval(x - 20, y - 20, 40, 40);
                g.setGlobalAlpha(1);
                continue;
            }
            if (n.activeUntilTick < 0) {
                g.setFill(Color.web(n.kind == UtilityKind.SMOKE ? "#c9d3dc" : "#ff7a3d", .35));
                g.fillOval(x - 4, y - 4, 8, 8);
                continue;
            }
            double radiusCells = n.kind == UtilityKind.SMOKE ? SmokeCloud.RADIUS_CELLS : MolotovFire.RADIUS_CELLS;
            double radius = radiusCells * cellSize;
            g.setFill(Color.web(n.kind == UtilityKind.SMOKE ? "#c9d3dc" : "#ff7a3d", n.kind == UtilityKind.SMOKE ? .55 : .4));
            g.fillOval(x - radius, y - radius, radius * 2, radius * 2);
            g.setStroke(color);
            g.setLineWidth(1.5);
            g.strokeOval(x - radius, y - radius, radius * 2, radius * 2);
            g.setFill(Color.web("#0d131a"));
            double secondsLeft = (n.activeUntilTick - demo.tick()) * Engine.TICK_MS / 1000.0;
            g.fillText(String.format(Locale.ROOT, "%.1fs", secondsLeft), x - 12, y + 4);
        }
    }

    /**
     * Draws one glowing marker per enemy {@code observer} has a belief about, at the
     * believed zone's center rather than the enemy's true position (roadmap E5) — the
     * whole point being that these two can disagree. Confidence (after decay) controls
     * opacity, so a barely-trusted, aging read visibly fades compared to a fresh one.
     */
    private void renderBeliefs(GraphicsContext g, int observer) {
        g.setFont(Font.font(12));
        for (int id = 0; id < 10; id++) {
            if (id == observer || demo.player(id).side() == demo.player(observer).side()) continue;
            var belief = demo.beliefAbout(observer, id);
            if (belief.isEmpty()) continue;
            var b = belief.get();
            double confidence = demo.decayedConfidence(observer, b);
            var center = demo.zoneCenter(b.lastKnownZone());
            double x = center.x() / demo.map().cellSize() * cellSize;
            double y = center.y() / demo.map().cellSize() * cellSize;
            g.setGlobalAlpha(.35 + .65 * confidence);
            g.setFill(Color.web("#ffe45e"));
            g.fillOval(x - 9, y - 9, 18, 18);
            g.setStroke(Color.web("#ffe45e"));
            g.setLineWidth(2);
            g.strokeOval(x - 9, y - 9, 18, 18);
            g.setGlobalAlpha(1);
            g.setFill(Color.web("#ffe45e"));
            double ageSeconds = (demo.tick() - b.lastUpdatedTick()) * Engine.TICK_MS / 1000.0;
            g.fillText(String.format(Locale.ROOT, "p%d? %s %.1fs", demo.player(id).id().value(), b.source(), ageSeconds),
                    x + 11, y - 9);
        }
    }

    /**
     * The text version of what {@link #renderBeliefs} draws — one line per enemy,
     * naming the actual zone alongside a wrong belief so a mismatch is immediately
     * readable, not just visually inferable from the map (roadmap E5's DoD: "see that
     * p3 suspects an enemy on A who has long been on B, and trace why").
     */
    private String beliefSummary(int observer) {
        var text = new StringBuilder(demo.name(observer) + "'s beliefs about the enemy team\n");
        for (int id = 0; id < 10; id++) {
            if (id == observer || demo.player(id).side() == demo.player(observer).side()) continue;
            text.append('\n').append(demo.name(id)).append(" (p").append(demo.player(id).id().value()).append("): ");
            var belief = demo.beliefAbout(observer, id);
            if (belief.isEmpty()) {
                text.append("no information");
                continue;
            }
            var b = belief.get();
            double confidence = demo.decayedConfidence(observer, b);
            double ageSeconds = (demo.tick() - b.lastUpdatedTick()) * Engine.TICK_MS / 1000.0;
            var trueCell = demo.map().gridPositionOf(demo.position(id));
            var trueZone = demo.map().cellAt(trueCell.x(), trueCell.y()).zoneId();
            text.append(String.format(Locale.ROOT, "believes %s (%s, %.1fs ago, %.0f%% confidence)",
                    b.lastKnownZone().value(), b.source(), ageSeconds, confidence * 100));
            if (!b.lastKnownZone().equals(trueZone)) {
                text.append(" — actually ").append(trueZone == null ? "an unnamed zone" : trueZone.value());
            }
        }
        return text.toString();
    }

    /** Internal HUD summary of the current bomb state and remaining timers. */
    private String bombStatus() {
        var bomb = demo.round().bomb().state();
        if (bomb instanceof Planted p) return String.format(Locale.ROOT, "%s · %.1fs fuse", p.site().value(), p.fuseTicksRemaining() * .1);
        if (bomb instanceof Defusing d) return String.format(Locale.ROOT, "%s · %.1fs fuse / %.1fs defuse",
                d.site().value(), d.fuseTicksRemaining() * .1, d.defuseTicksRemaining() * .1);
        return bomb.getClass().getSimpleName();
    }

    /** Internal name lookup keeps roster labels separate from stable engine player IDs. */
    private String identity(PlayerId id) {
        for (int i = 0; i < 10; i++) if (demo.player(i).id().equals(id)) return demo.name(i) + " (p" + id.value() + ")";
        return "p" + id.value();
    }

    /** Internal live-log formatting uses firing offsets for their subsequent damage and kill. */
    private String describe(Event event) {
        if (event instanceof CombatActivity a) return String.format(Locale.ROOT, "[%6.3fs] %s %s %s",
                (a.tickIndex() * Engine.TICK_MS + a.offsetMs()) / 1000, identity(a.player()),
                switch (a.kind()) {
                    case ACQUIRED -> "acquires";
                    case DISENGAGED -> "loses sight of";
                    case FIRED -> "fires at";
                    case TARGET_DOWN -> "stops: target down";
                    case DIED -> "dies; cancels fire at";
                    case ROUND_OVER -> "stops at round end:";
                }, identity(a.target()));
        String prefix = String.format(Locale.ROOT, "[%6.1fs] ", (switch (event) {
            case Kill k -> k.tickIndex();
            case Damage d -> d.tickIndex();
            case BombPlanted b -> b.tickIndex();
            case RoundEnded r -> r.tickIndex();
            case UtilityThrown u -> u.tickIndex();
            case UtilityActive u -> u.tickIndex();
            case PlayerBlinded p -> p.tickIndex();
            case FireDamage f -> f.tickIndex();
            case FireKill f -> f.tickIndex();
            case io.github.unofficialret3.cssim.engine.core.TacticEvent t -> t.tickIndex();
            default -> demo.tick();
        }) * .1);
        // Damage/Kill immediately follow their firing activity in the ordered stream.
        // Use that known offset in the live log; their raw export remains tick-granular.
        int damageTick = event instanceof Damage d ? d.tickIndex() : event instanceof Kill k ? k.tickIndex() : -1;
        if (damageTick >= 0 && damageTick == lastFireTick)
            prefix = String.format(Locale.ROOT, "[%6.3fs] ", lastFireTimeMs / 1000);
        if (event instanceof Kill k) return prefix + identity(k.killer()) + " killed " + identity(k.victim())
                + " · " + k.weapon().name() + (k.wasTrade() ? " · trade" : "");
        if (event instanceof Damage d) return prefix + identity(d.attacker()) + " → " + identity(d.victim())
                + String.format(Locale.ROOT, " · %.1f damage · %s", d.amount(), d.weapon().name());
        if (event instanceof BombPlanted b) return prefix + identity(b.player()) + " planted at " + b.site().value();
        if (event instanceof RoundEnded r) return prefix + r.outcome().winner() + " win · " + r.outcome().reason();
        if (event instanceof UtilityThrown u) return prefix + identity(u.thrower()) + " throws " + u.kind()
                + " at " + u.target();
        if (event instanceof UtilityActive u) return prefix + u.kind() + " active"
                + (u.zone() == null ? "" : " in " + u.zone().value())
                + String.format(Locale.ROOT, " · %.1fs left", u.ticksLeft() * Engine.TICK_MS / 1000.0);
        if (event instanceof PlayerBlinded p) return prefix + identity(p.thrower()) + " blinds " + identity(p.victim())
                + String.format(Locale.ROOT, " · %.1fs blind / %.1fs fade",
                        p.fullBlindTicks() * Engine.TICK_MS / 1000.0, p.fadeTicks() * Engine.TICK_MS / 1000.0);
        if (event instanceof FireDamage f) return prefix + "fire (" + identity(f.thrower()) + ") → "
                + identity(f.victim()) + String.format(Locale.ROOT, " · %.1f damage", f.amount());
        if (event instanceof FireKill f) return prefix + "fire (" + identity(f.thrower()) + ") killed "
                + identity(f.victim());
        return prefix + event;
    }

    /** Stops playback when JavaFX shuts down. */
    @Override
    public void stop() {
        if (playback != null) playback.stop();
    }
}
