package io.github.unofficialret3.cssim.viewer;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Explicit desktop-only integration check; excluded from headless JUnit runs. */
public final class ViewerSmokeCheck {
    private ViewerSmokeCheck() { }

    /**
     * Opens the real viewer and exercises its playback controls.
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            System.exit(1);
        });
        Platform.startup(() -> {
            try {
                var app = new ViewerApp();
                var stage = new Stage();
                app.start(stage);
                check(tick(stage) == 0, "initial tick");
                check(((Label) stage.getScene().lookup("#player-1")).getText().contains("AK-47"), "equipped weapon");
                check(((Label) stage.getScene().lookup("#player-10")).getText().contains("100.0"), "full roster health");
                button(stage, "Step").fire();
                check(tick(stage) == 1, "single step");
                ((Slider) stage.getScene().lookup("#playback-speed")).setValue(.5);
                button(stage, "Play").fire();
                later(() -> {
                    button(stage, "Pause").fire();
                    int paused = tick(stage);
                    check(paused > 1, "play advances ticks");
                    later(() -> {
                        check(tick(stage) == paused, "pause holds tick");
                        button(stage, "Step").fire();
                        check(tick(stage) == paused + 1, "step after pause");
                        button(stage, "Reset").fire();
                        check(tick(stage) == 0, "reset returns to zero");
                        app.stop();
                        stage.close();
                        Platform.exit();
                        System.out.println("Desktop playback smoke check passed.");
                    });
                });
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
    }

    private static Button button(Stage stage, String text) {
        return stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> button.getText().equals(text)).findFirst().orElseThrow();
    }

    private static int tick(Stage stage) {
        String text = stage.getScene().getRoot().lookupAll(".label").stream().map(Label.class::cast)
                .map(Label::getText).filter(value -> value.startsWith("Tick ")).findFirst().orElseThrow();
        return Integer.parseInt(text.split(" ")[1]);
    }

    private static void later(Runnable action) {
        var delay = new PauseTransition(Duration.millis(400));
        delay.setOnFinished(event -> action.run());
        delay.play();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
