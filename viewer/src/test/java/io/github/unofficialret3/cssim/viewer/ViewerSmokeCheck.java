package io.github.unofficialret3.cssim.viewer;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Explicit desktop-only integration check; excluded from headless JUnit runs. */
public final class ViewerSmokeCheck {
    private ViewerSmokeCheck() { }

    /**
     * Opens the real viewer and exercises its playback controls.
     * @param args optional output PNG path for the support-swing view, and an optional
     *             second output PNG path for the nade-visuals check (seed 65)
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            System.exit(1);
        });
        Platform.startup(() -> {
            try {
                var app = new ViewerApp(false);
                var stage = new Stage();
                app.start(stage);
                check(tick(stage) == 0, "initial tick");
                check(((Label) stage.getScene().lookup("#player-1")).getText().contains("AK-47"), "equipped weapon");
                check(((Label) stage.getScene().lookup("#player-10")).getText().contains("100.0"), "full roster health");
                @SuppressWarnings("unchecked")
                var maps = (ComboBox<ViewerInputs.MapChoice>) stage.getScene().lookup("#map-selection");
                @SuppressWarnings("unchecked")
                var weapons = (ComboBox<ViewerInputs.WeaponChoice>) stage.getScene().lookup("#weapon-selection");
                check(maps.getItems().stream().anyMatch(m -> m.name().equals("Map1")), "user-created map is listed");
                check(weapons.getItems().size() == io.github.unofficialret3.cssim.batch.Inputs.weapons("").weapons().size(), "full weapon catalog");
                maps.getSelectionModel().select(maps.getItems().stream().filter(m -> m.name().equals("control_01")).findFirst().orElseThrow());
                weapons.getSelectionModel().select(weapons.getItems().stream().filter(w -> w.id().equals("awp")).findFirst().orElseThrow());
                button(stage, "Load round").fire();
                check(((Label) stage.getScene().lookup("#player-1")).getText().contains("AWP"), "selected weapon is equipped");
                button(stage, "Reset").fire();
                check(((Label) stage.getScene().lookup("#player-10")).getText().contains("AWP"), "reset retains weapon");
                maps.getSelectionModel().select(maps.getItems().stream().filter(m -> m.name().equals("arena_01")).findFirst().orElseThrow());
                weapons.getSelectionModel().select(weapons.getItems().stream().filter(w -> w.id().equals("ak_47")).findFirst().orElseThrow());
                button(stage, "Load round").fire();
                button(stage, "Step").fire();
                check(tick(stage) == 1, "single step");

                // Nade visuals (roadmap Block H follow-up): seed 65 on arena_01/ak_47
                // is a known, reproducible timeline - a flash is thrown at tick 5 and
                // blinds the same tick, a smoke is thrown at tick 16 and blooms around
                // tick 31 - exercising the traveling/landed/active render states and the
                // log text for UtilityThrown/UtilityActive/PlayerBlinded without
                // scripting a fixture. The seed was 374 until spatial AI §2.1-C
                // (e1761ea) moved that round's first flash out of the window; stepping
                // until the text appears (bounded) keeps the check from depending on the
                // exact tick again, while still failing if the events never happen.
                ((javafx.scene.control.TextField) stage.getScene().lookup("#seed-input")).setText("65");
                button(stage, "Load round").fire();
                String nadeLog = stepUntil(stage, 30, "throws FLASH", "blinds");
                check(nadeLog.contains("throws FLASH"), "flash throw reaches the log");
                check(nadeLog.contains("blinds"), "flash exposure reaches the log");
                nadeLog = stepUntil(stage, 60, "throws SMOKE", "SMOKE active");
                check(nadeLog.contains("throws SMOKE"), "smoke throw reaches the log");
                check(nadeLog.contains("SMOKE active"), "smoke bloom reaches the log");
                if (args.length > 1) {
                    ((Slider) stage.getScene().lookup("#zoom-slider")).setValue(10);
                    snapshot(stage, args[1]);
                    ((Slider) stage.getScene().lookup("#zoom-slider")).setValue(28);
                }
                ((javafx.scene.control.TextField) stage.getScene().lookup("#seed-input")).setText("42");
                button(stage, "Load round").fire();
                check(tick(stage) == 0, "restored default seed after nade check");

                // Roadmap E5: select an observer, switch to belief perspective, and
                // confirm the inspector actually renders belief text (not the
                // ground-truth panel, and not a stale placeholder) without throwing -
                // exercises the live GraphicsContext belief-marker path too.
                @SuppressWarnings("unchecked")
                var observerCombo = (ComboBox<String>) stage.getScene().lookup("#observer-combo");
                @SuppressWarnings("unchecked")
                var perspectiveCombo = (ComboBox<String>) stage.getScene().lookup("#perspective-combo");
                observerCombo.getSelectionModel().select(1);
                perspectiveCombo.getSelectionModel().select("Belief");
                String inspectorText = ((Label) stage.getScene().lookup("#inspector-label")).getText();
                check(inspectorText.contains("beliefs"), "belief perspective shows a belief summary");
                perspectiveCombo.getSelectionModel().select("Ground Truth");
                check(!((Label) stage.getScene().lookup("#inspector-label")).getText().contains("beliefs"),
                        "switching back to ground truth restores the normal inspector panel");
                perspectiveCombo.getSelectionModel().select("Belief");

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
                        @SuppressWarnings("unchecked")
                        var combatMode = (ComboBox<String>) stage.getScene().lookup("#combat-mode");
                        combatMode.getSelectionModel().select("Peek & retreat");
                        button(stage, "Load round").fire();
                        for (int i = 0; i < 30; i++) button(stage, "Step").fire();
                        String events = ((javafx.scene.control.TextArea) stage.getScene().lookup("#round-log")).getText();
                        check(events.contains("loses sight of"), "peek ends in disengagement");
                        check(!((Label) stage.getScene().lookup("#player-1")).getText().contains("DEAD"), "peeker survives");
                        button(stage, "Reset").fire();
                        check(tick(stage) == 0, "lab reset");
                        combatMode.getSelectionModel().select("Support swing");
                        button(stage, "Load round").fire();
                        perspectiveCombo.getSelectionModel().select("Ground Truth");
                        observerCombo.getSelectionModel().select(0);
                        for (int i = 0; i < 6; i++) button(stage, "Step").fire();
                        check(((javafx.scene.control.TextArea) stage.getScene().lookup("#round-log")).getText().contains("acquires"),
                                "engagement activity reaches the log");
                        check(((Label) stage.getScene().lookup("#player-2")).getText().contains("→ p6"), "support acquires defender");
                        if (args.length > 0) snapshot(stage, args[0]);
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

    /** Internal optional artifact writer captures this test's stage, never the desktop. */
    private static void snapshot(Stage stage, String path) {
        stage.getScene().getRoot().applyCss();
        stage.getScene().getRoot().layout();
        var frame = stage.getScene().getRoot().snapshot(null, null);
        var png = new java.awt.image.BufferedImage((int) frame.getWidth(), (int) frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++) for (int x = 0; x < png.getWidth(); x++)
            png.setRGB(x, y, frame.getPixelReader().getArgb(x, y));
        try { javax.imageio.ImageIO.write(png, "png", new java.io.File(path)); }
        catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }

    private static Button button(Stage stage, String text) {
        return stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> button.getText().equals(text)).findFirst().orElseThrow();
    }

    /** Internal: presses Step until every expected fragment is in the round log, or
     *  {@code maxSteps} presses have happened; returns the log either way so the
     *  caller's {@link #check} still reports exactly which fragment was missing. */
    private static String stepUntil(Stage stage, int maxSteps, String... expected) {
        var log = (javafx.scene.control.TextArea) stage.getScene().lookup("#round-log");
        for (int i = 0; i < maxSteps && !java.util.Arrays.stream(expected).allMatch(log.getText()::contains); i++)
            button(stage, "Step").fire();
        return log.getText();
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
