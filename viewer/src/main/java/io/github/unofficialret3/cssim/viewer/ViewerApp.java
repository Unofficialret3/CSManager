package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.batch.Inputs;
import io.github.unofficialret3.cssim.batch.Scenario;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.shape.ArcType;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Live round debugger with ground-truth rosters, geometry and ordered events. */
public final class ViewerApp extends Application {
    private static final double CELL = 28;
    private LiveRound demo;
    private Scenario scenario;
    private long seed = 42;
    private final Button play = new Button("Play");
    private final Label status = new Label();
    private final Label inspector = new Label();
    private final TextArea log = new TextArea();
    private final VBox ctRows = new VBox(8);
    private final VBox tRows = new VBox(8);
    private final Label[] rosterLabels = new Label[10];
    private int eventCursor;
    private final Canvas canvas = new Canvas();
    private final Label tick = new Label();
    private final Label sight = new Label();
    private final ComboBox<String> observer = new ComboBox<>();
    private final CheckBox showLos = new CheckBox("Visible targets");
    private final CheckBox showCones = new CheckBox("Sight cones");
    private final Map<String, Color> zoneColors = new LinkedHashMap<>();
    private Timeline playback;

    /** Creates the application instance used by the JavaFX launcher. */
    public ViewerApp() { }

    /**
     * Launches the viewer, paused at tick zero.
     * @param args JavaFX launch arguments
     */
    public static void main(String[] args) { launch(args); }

    /**
     * Builds the map and playback controls.
     * @param stage the application window
     * @throws IOException if the bundled arena cannot be read
     * @throws IllegalArgumentException if the bundled map is invalid
     * @throws IllegalStateException if scenario initialization fails
     */
    @Override
    public void start(Stage stage) throws IOException {
        scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        demo = new LiveRound(scenario, seed);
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
            demo = new LiveRound(scenario, seed);
            eventCursor = 0;
            log.clear();
            render();
        });
        observer.getItems().add("All observers");
        for (int id = 0; id < 10; id++) observer.getItems().add(demo.name(id));
        observer.getSelectionModel().select(0);
        observer.setOnAction(event -> render());
        showLos.setSelected(true);
        showLos.setOnAction(event -> render());
        showCones.setSelected(true);
        showCones.setOnAction(event -> render());
        var seedInput = new TextField(Long.toString(seed));
        seedInput.setPrefWidth(100);
        var mapInput = new TextField("arena_01");
        mapInput.setPrefWidth(160);
        var load = new Button("Load round");
        load.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            try {
                long nextSeed = Long.parseLong(seedInput.getText().trim());
                var next = new Scenario(scenario.a(), scenario.b(), Inputs.map(mapInput.getText().trim()),
                        scenario.weapons(), scenario.weaponId(), scenario.aSide());
                var session = new LiveRound(next, nextSeed);
                scenario = next;
                seed = nextSeed;
                demo = session;
                eventCursor = 0;
                log.clear();
                configureMap();
                render();
            } catch (RuntimeException error) {
                new Alert(Alert.AlertType.ERROR, error.getMessage(), ButtonType.OK).showAndWait();
            }
        });
        var controls = new FlowPane(12, 8, play, step, reset, new Label("Speed"), speed, speedLabel, tick);
        var setup = new FlowPane(12, 8, new Label("Map ID / JSON path"), mapInput, new Label("Seed"), seedInput, load);
        var visibility = new FlowPane(12, 8, showLos, showCones, observer, sight);
        var perspective = new ComboBox<String>();
        perspective.getItems().add("Ground Truth");
        perspective.getSelectionModel().selectFirst();
        var beliefNote = new Label("E5: player beliefs will appear here once perception snapshots are exposed.");
        beliefNote.setWrapText(true);
        inspector.setWrapText(true);
        var details = new VBox(12, new Label("PLAYER INSPECTOR"), perspective, inspector, beliefNote);
        details.setPadding(new Insets(12));
        details.setPrefWidth(260);
        var mapScroll = new ScrollPane(canvas);
        mapScroll.setPannable(true);
        var zoom = new Slider(4, 40, CELL);
        zoom.setPrefWidth(130);
        zoom.valueProperty().addListener((obs, old, value) -> {
            cellSize = value.doubleValue();
            configureMap();
            render();
        });
        var mapArea = new BorderPane(mapScroll);
        mapArea.setBottom(new HBox(10, new Label("Map zoom"), zoom,
                new Label("Cones and lines show geometry, not player knowledge.")));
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
        var teams = new VBox(12, new Label("COUNTER-TERRORISTS"), ctRows,
                new Label("TERRORISTS"), tRows);
        teams.setPadding(new Insets(12));
        teams.setPrefWidth(235);
        var middle = new BorderPane(mapArea, null, details, null, new ScrollPane(teams));
        log.setEditable(false);
        log.setId("round-log");
        log.setPrefRowCount(6);
        var events = new TitledPane("Round events", log);
        var top = new VBox(10, setup, controls, status, visibility);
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

    private double cellSize = CELL;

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

    private void advance() {
        demo.step();
        if (demo.round().isOver()) {
            playback.stop();
            play.setText("Play");
        }
        render();
    }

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
        g.setFont(Font.font(12));
        for (int id = 0; id < 10; id++) {
            var p = demo.position(id);
            double x = p.x() / demo.map().cellSize() * cellSize;
            double y = p.y() / demo.map().cellSize() * cellSize;
            g.setFill(!demo.player(id).alive() ? Color.GRAY : demo.player(id).side() == Side.T ? Color.web("#ffb454") : Color.web("#65baff"));
            if (!demo.player(id).alive()) {
                g.setStroke(Color.web("#a5adb8"));
                g.setLineWidth(3);
                g.strokeLine(x - 7, y - 7, x + 7, y + 7);
                g.strokeLine(x - 7, y + 7, x + 7, y - 7);
                g.setFill(Color.web("#a5adb8"));
                g.fillText("p" + demo.player(id).id().value() + " DEAD", x + 10, y - 8);
                if (id == selected) {
                    g.setStroke(Color.WHITE);
                    g.strokeOval(x - 11, y - 11, 22, 22);
                }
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
        }
        tick.setText(String.format(Locale.ROOT, "Tick %d · %.1f s", demo.tick(), demo.tick() * Engine.TICK_MS / 1000.0));
        sight.setText(selected < 0 ? "All cone-filtered sightlines" : demo.name(selected) + " sightlines: "
                + (targets.isEmpty() ? "nobody" : targets));
        status.setText(demo.map().mapId() + " · Seed " + seed + " · CT "
                + demo.round().livingPlayers(Side.CT).size() + " alive / T " + demo.round().livingPlayers(Side.T).size()
                + " alive · " + (demo.round().isOver() ? demo.round().outcome().toString() : "Round in progress")
                + " · Bomb: " + bombStatus());
        for (int id = 0; id < 10; id++) {
            var player = demo.player(id);
            rosterLabels[id].setText(String.format(Locale.ROOT, "p%d · %s%s%nIn hand: %s%nHP: %.1f / 100",
                    player.id().value(), demo.name(id), player.alive() ? "" : " · DEAD", demo.weapon(id), player.health()));
            rosterLabels[id].setStyle("-fx-background-color: " + (id == selected ? "#3a5068" : "#202e3d")
                    + "; -fx-text-fill: " + (!player.alive() ? "#8895a5" : player.side() == Side.CT ? "#65baff" : "#ffb454") + ";");
        }
        if (selected < 0) inspector.setText("Select a player in either roster or the observer menu.\n\nViewing actual positions and health.");
        else {
            var p = demo.player(selected);
            var cell = demo.map().gridPositionOf(p.mover().position());
            inspector.setText(demo.name(selected) + " · " + p.side() + "\nZone: "
                    + demo.map().cellAt(cell.x(), cell.y()).zoneId() + "\nIn hand: " + demo.weapon(selected)
                    + "\nHP: " + String.format(Locale.ROOT, "%.1f", p.health())
                    + "\n\nEquipment currently uses one shared scenario weapon; inventory and switching are not modeled.");
        }
        var newEvents = new StringBuilder();
        var stream = demo.events().events();
        while (eventCursor < stream.size()) {
            var event = stream.get(eventCursor++);
            if (!(event instanceof Tick)) newEvents.append(describe(event)).append('\n');
        }
        if (!newEvents.isEmpty()) log.appendText(newEvents.toString());

    }

    private String bombStatus() {
        var bomb = demo.round().bomb().state();
        if (bomb instanceof Planted p) return String.format(Locale.ROOT, "%s · %.1fs fuse", p.site().value(), p.fuseTicksRemaining() * .1);
        if (bomb instanceof Defusing d) return String.format(Locale.ROOT, "%s · %.1fs fuse / %.1fs defuse",
                d.site().value(), d.fuseTicksRemaining() * .1, d.defuseTicksRemaining() * .1);
        return bomb.getClass().getSimpleName();
    }

    private String identity(PlayerId id) {
        for (int i = 0; i < 10; i++) if (demo.player(i).id().equals(id)) return demo.name(i) + " (p" + id.value() + ")";
        return "p" + id.value();
    }

    private String describe(Event event) {
        String prefix = String.format(Locale.ROOT, "[%6.1fs] ", (switch (event) {
            case Kill k -> k.tickIndex();
            case Damage d -> d.tickIndex();
            case BombPlanted b -> b.tickIndex();
            case RoundEnded r -> r.tickIndex();
            default -> demo.tick();
        }) * .1);
        if (event instanceof Kill k) return prefix + identity(k.killer()) + " killed " + identity(k.victim())
                + " · " + k.weapon().name() + (k.wasTrade() ? " · trade" : "");
        if (event instanceof Damage d) return prefix + identity(d.attacker()) + " → " + identity(d.victim())
                + String.format(Locale.ROOT, " · %.1f damage · %s", d.amount(), d.weapon().name());
        if (event instanceof BombPlanted b) return prefix + identity(b.player()) + " planted at " + b.site().value();
        if (event instanceof RoundEnded r) return prefix + r.outcome().winner() + " win · " + r.outcome().reason();
        return prefix + event;
    }

    /** Stops playback when JavaFX shuts down. */
    @Override
    public void stop() {
        if (playback != null) playback.stop();
    }
}
