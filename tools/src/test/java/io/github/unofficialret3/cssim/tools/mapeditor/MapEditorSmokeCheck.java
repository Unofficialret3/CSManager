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
