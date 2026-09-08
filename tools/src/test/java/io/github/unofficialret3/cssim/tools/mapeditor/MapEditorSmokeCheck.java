package io.github.unofficialret3.cssim.tools.mapeditor;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Explicit desktop-only integration check; excluded from headless JUnit runs. */
public final class MapEditorSmokeCheck {
    private MapEditorSmokeCheck() {
    }

    /**
     * Opens the real editor and exercises the JavaFX wiring around
     * {@link MapDocument}'s paint/undo/redo API — the part unit tests on
     * {@code MapDocument} alone can't cover, since they never touch this class.
     *
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            System.exit(1);
        });
        Platform.startup(() -> {
            try {
                var app = new MapEditorApp();
                var stage = new Stage();
                app.start(stage);

                Canvas canvas = (Canvas) stage.getScene().lookup("#map-canvas");
                Button undo = (Button) stage.getScene().lookup("#undo-button");
                Button redo = (Button) stage.getScene().lookup("#redo-button");
                Label status = (Label) stage.getScene().lookup("#status-label");
                check(canvas != null && undo != null && redo != null && status != null, "controls are wired up");

                check(canvas.getWidth() == app.document().width() * 20, "initial canvas width matches default zoom");
                check(undo.isDisabled(), "undo starts disabled");
                check(redo.isDisabled(), "redo starts disabled");

                app.document().beginStroke();
                app.document().paintCell(0, 0, '#');
                app.afterGridChangeForTest();
                check(!undo.isDisabled(), "undo enables after a paint stroke");
                check(app.document().cellAt(0, 0) == '#', "paint actually changed the grid");

                app.document().undo();
                app.afterGridChangeForTest();
                check(undo.isDisabled(), "undo disables again once the stack is empty");
                check(!redo.isDisabled(), "redo enables after an undo");
                check(app.document().cellAt(0, 0) == '.', "undo reverted the paint");

                app.document().redo();
                app.afterGridChangeForTest();
                check(app.document().cellAt(0, 0) == '#', "redo reapplied the paint");

                // Symmetry: a control map (J6) needs T_SPAWN/CT_SPAWN and A_SITE/B_SITE
                // to occupy exactly mirrored cells, so exercise all three mirror modes.
                int width = app.document().width();
                int height = app.document().height();

                app.setSymmetryForTest(MapEditorApp.Symmetry.POINT_180);
                app.document().beginStroke();
                app.paintCurrentForTest(2, 3);
                check(app.document().cellAt(width - 1 - 2, height - 1 - 3) == app.currentCellSymbolForTest(),
                        "point symmetry mirrors a freehand cell paint");

                app.setSymmetryForTest(MapEditorApp.Symmetry.LEFT_RIGHT);
                app.document().beginStroke();
                app.paintCurrentForTest(1, 4);
                check(app.document().cellAt(width - 1 - 1, 4) == app.currentCellSymbolForTest(),
                        "left-right symmetry mirrors only across x");

                app.setSymmetryForTest(MapEditorApp.Symmetry.TOP_BOTTOM);
                app.document().beginStroke();
                app.paintCurrentForTest(1, 4);
                check(app.document().cellAt(1, height - 1 - 4) == app.currentCellSymbolForTest(),
                        "top-bottom symmetry mirrors only across y");

                app.setSymmetryForTest(MapEditorApp.Symmetry.POINT_180);
                app.fillRectWithMirrorForTest(0, 0, 2, 1);
                check(app.document().cellAt(width - 1, height - 1) == app.currentCellSymbolForTest(),
                        "mirrored rectangle fill reaches the opposite corner");
                app.document().undo();
                check(app.document().cellAt(width - 1, height - 1) == '.',
                        "a mirrored rectangle fill undoes in a single step (mirror half reverted too)");

                // Zone mirror pairing: T_SPAWN's mirror must paint CT_SPAWN, not T_SPAWN.
                // Both are pre-seeded into every new document now (so a map author never
                // types these names by hand) - no need to add them here.
                app.setZoneToolForTest();
                char tSpawn = ZoneType.T_SPAWN.symbol();
                char ctSpawn = ZoneType.CT_SPAWN.symbol();
                app.pairZonesForTest(tSpawn, ctSpawn);
                app.setSymmetryForTest(MapEditorApp.Symmetry.POINT_180);
                app.setCurrentZoneSymbolForTest(tSpawn);
                app.document().beginStroke();
                app.paintCurrentForTest(0, 0);
                check(app.document().zoneAt(0, 0) == tSpawn, "zone paint used T_SPAWN at the source cell");
                check(app.document().zoneAt(width - 1, height - 1) == ctSpawn,
                        "T_SPAWN's mirror painted CT_SPAWN, not another T_SPAWN");

                // A short delay before exit, same as ViewerSmokeCheck: giving the FX
                // toolkit at least one real pulse avoids a benign but noisy teardown
                // race (NPE from QuantumToolkit) when exiting immediately after startup.
                later(() -> {
                    Platform.exit();
                    System.out.println("Map editor smoke check passed.");
                });
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
    }

    private static void later(Runnable action) {
        var delay = new PauseTransition(Duration.millis(200));
        delay.setOnFinished(event -> action.run());
        delay.play();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
