package io.github.unofficialret3.cssim.viewer;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

/** Desktop integration check for real round-start choices and automatic continuation. */
public final class ViewerTacticsSmokeCheck {
    private ViewerTacticsSmokeCheck() { }
    /** Opens the normal viewer, accepts its two preselected plans, then exercises automatic reset.
     * @param args unused
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread,error) -> { error.printStackTrace();System.exit(1); });
        java.util.concurrent.CompletableFuture.delayedExecutor(30,java.util.concurrent.TimeUnit.SECONDS)
                .execute(() -> { System.err.println("Viewer tactic smoke check timed out");System.exit(1); });
        Platform.startup(() -> Platform.runLater(() -> {
            try {
            int[] accepted={0};
            var dialogDriver = new Timeline(new KeyFrame(Duration.millis(100),event -> {
                for(var window:java.util.List.copyOf(Window.getWindows())) {
                    if(window.getScene()==null) continue;
                    for(String side:java.util.List.of("t","ct")) {
                        var node=window.getScene().lookup("#round-start-continue-"+side);
                        if(node instanceof Button button) {
                            var pane=(DialogPane)window.getScene().lookup("#round-start-dialog-"+side);
                            if(pane.lookupAll(".radio-button").stream().noneMatch(n -> ((RadioButton)n).isSelected()))
                                throw new AssertionError("Recommendation must be preselected");
                            accepted[0]++;button.fire();
                        }
                    }
                }
            }));
            dialogDriver.setCycleCount(Timeline.INDEFINITE);dialogDriver.play();
            var stage=new Stage();new ViewerApp().start(stage);
            if(accepted[0]!=2) throw new AssertionError("Both configured sides must present a choice");
            ((CheckBox)stage.getScene().lookup("#auto-accept-igl")).setSelected(true);
            stage.getScene().getRoot().lookupAll(".button").stream().filter(n -> n instanceof Button b && b.getText().equals("Reset"))
                    .map(n -> (Button)n).findFirst().orElseThrow().fire();
            if(accepted[0]!=2) throw new AssertionError("Auto acceptance must avoid another modal choice");
            dialogDriver.stop();stage.close();Platform.exit();
            System.out.println("Viewer tactic selection and automatic reset passed");
            } catch(Throwable error) { error.printStackTrace();System.exit(1); }
        }));
    }
}
