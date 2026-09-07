package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.Engine;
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

/** JavaFX debug viewer for the B6 arena movement and grid-visibility fixture. */
public final class ViewerApp extends Application {
    private static final double CELL = 28;
    private ArenaDemo demo;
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
     * @throws IllegalStateException if a demo route is unreachable
     */
    @Override
    public void start(Stage stage) throws IOException {
        demo = new ArenaDemo(ArenaDemo.loadMap());
        canvas.setWidth(demo.map().width() * CELL);
        canvas.setHeight(demo.map().height() * CELL);
        for (int y = 0; y < demo.map().height(); y++) {
            for (int x = 0; x < demo.map().width(); x++) {
                var zone = demo.map().cellAt(x, y).zoneId();
                if (zone != null && !zoneColors.containsKey(zone.value())) {
                    zoneColors.put(zone.value(), Color.hsb(zoneColors.size() * 47, .35, .38));
                }
            }
        }
        var play = new Button("Play");
        var step = new Button("Step");
        var reset = new Button("Reset");
        var fieldOfView = new Slider(30, 180, 90);
        fieldOfView.setId("field-of-view");
        fieldOfView.setPrefWidth(160);
        var fieldOfViewLabel = new Label("90°");
        fieldOfView.valueProperty().addListener((obs, old, value) -> {
            demo.setFieldOfView(value.doubleValue());
            fieldOfViewLabel.setText(String.format(Locale.ROOT, "%.0f°", value.doubleValue()));
            render();
        });
        var speed = new Slider(.25, 8, 1);
        speed.setId("playback-speed");
        speed.setPrefWidth(180);
        var speedLabel = new Label("1.00×");
        playback = new Timeline(new KeyFrame(Duration.millis(Engine.TICK_MS), event -> {
            demo.step();
            render();
        }));
        playback.setCycleCount(Timeline.INDEFINITE);
        // playFromStart normalizes the rate, so it must remain writable by JavaFX.
        speed.valueProperty().addListener((obs, old, value) -> {
            playback.setRate(value.doubleValue());
            speedLabel.setText(String.format(Locale.ROOT, "%.2f×", value.doubleValue()));
        });
        play.setOnAction(event -> {
            if (playback.getStatus() == Timeline.Status.RUNNING) {
                playback.stop();
                play.setText("Play");
            } else {
                playback.playFromStart();
                play.setText("Pause");
            }
        });
        step.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            demo.step();
            render();
        });
        reset.setOnAction(event -> {
            playback.stop();
            play.setText("Play");
            demo = new ArenaDemo(demo.map());
            demo.setFieldOfView(fieldOfView.getValue());
            render();
        });
        observer.getItems().add("All observers");
        for (int id = 0; id < 10; id++) observer.getItems().add("p" + id);
        observer.getSelectionModel().select(0);
        observer.setOnAction(event -> render());
        showLos.setSelected(true);
        showLos.setOnAction(event -> render());
        showCones.setSelected(true);
        showCones.setOnAction(event -> render());
        var controls = new HBox(12, play, step, reset, new Label("Speed"), speed, speedLabel, tick);
        var visibility = new HBox(12, showLos, showCones, observer, sight);
        var visionControls = new HBox(12, new Label("Field of view"), fieldOfView, fieldOfViewLabel);
        var legend = new FlowPane(12, 8);
        zoneColors.forEach((name, color) -> {
            var label = new Label(name);
            label.setTextFill(Color.WHITE);
            label.setBackground(new Background(new BackgroundFill(color, new CornerRadii(3), Insets.EMPTY)));
            label.setPadding(new Insets(5));
            legend.getChildren().add(label);
        });
        var content = new VBox(12, controls, visibility, visionControls, canvas, legend,
                new Label("Orange: p0–p4 · Blue: p5–p9 · Dark: wall · Hatched: sight-blocking cover\n"
                        + "Vision = cone + grid LOS. Cone wedges show angle only (shortened for display), not range or wall clipping.\n"
                        + "Gaze turns every 40 ticks independently of movement. Awareness and surprise come later."));
        content.setPadding(new Insets(16));
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        stage.setScene(new Scene(scroll));
        stage.setTitle("CS Match Engine · arena_01 · B7");
        render();
        stage.show();
    }

    private void render() {
        var g = canvas.getGraphicsContext2D();
        g.setLineWidth(1);
        for (int y = 0; y < demo.map().height(); y++) {
            for (int x = 0; x < demo.map().width(); x++) {
                var cell = demo.map().cellAt(x, y);
                Color color = cell.zoneId() == null ? Color.web("#30363d") : zoneColors.get(cell.zoneId().value());
                g.setFill(cell.walkable() ? color : Color.web("#111820"));
                g.fillRect(x * CELL, y * CELL, CELL, CELL);
                g.setStroke(Color.web("#ffffff", .08));
                g.strokeRect(x * CELL, y * CELL, CELL, CELL);
                if (cell.walkable() && cell.blocksSight()) {
                    g.setStroke(Color.web("#b9bec5"));
                    for (int d = 4; d < CELL; d += 7) {
                        g.strokeLine(x * CELL + d, y * CELL + 3, x * CELL + 3, y * CELL + d);
                    }
                }
            }
        }
        int selected = observer.getSelectionModel().getSelectedIndex() - 1;
        var targets = new StringBuilder();
        if (showCones.isSelected()) {
            for (int id = 0; id < 10; id++) {
                if (selected >= 0 && id != selected) continue;
                var p = demo.position(id);
                var cone = demo.cone(id);
                double x = p.x() / demo.map().cellSize() * CELL;
                double y = p.y() / demo.map().cellSize() * CELL;
                double radius = CELL * 3;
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
                    targets.append("p").append(b);
                }
                if (showLos.isSelected()) {
                    g.setStroke(selected >= 0 ? Color.web("#b9fbc0", .9) : Color.web("#b9fbc0", .22));
                    g.setLineWidth(selected >= 0 ? 2 : 1);
                    var from = demo.position(a);
                    var to = demo.position(b);
                    g.strokeLine(from.x() / demo.map().cellSize() * CELL, from.y() / demo.map().cellSize() * CELL,
                            to.x() / demo.map().cellSize() * CELL, to.y() / demo.map().cellSize() * CELL);
                }
            }
        }
        g.setFont(Font.font(12));
        for (int id = 0; id < 10; id++) {
            var p = demo.position(id);
            double x = p.x() / demo.map().cellSize() * CELL;
            double y = p.y() / demo.map().cellSize() * CELL;
            g.setFill(id < 5 ? Color.web("#ffb454") : Color.web("#65baff"));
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
            g.fillText("p" + id, x + 9, y - 8);
        }
        tick.setText(String.format(Locale.ROOT, "Tick %d · %.1f s", demo.tick(), demo.tick() * Engine.TICK_MS / 1000.0));
        sight.setText(selected < 0 ? "All cone-filtered sightlines" : "p" + selected + " sees: "
                + (targets.isEmpty() ? "nobody" : targets));
    }

    /** Stops playback when JavaFX shuts down. */
    @Override
    public void stop() {
        if (playback != null) playback.stop();
    }
}
