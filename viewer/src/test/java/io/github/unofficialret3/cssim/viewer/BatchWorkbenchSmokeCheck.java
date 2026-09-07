package io.github.unofficialret3.cssim.viewer;

import javafx.application.Platform;
import javafx.animation.PauseTransition;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Optional real-desktop workbench smoke check; batches contain at most two rounds. */
public final class BatchWorkbenchSmokeCheck {
    private BatchWorkbenchSmokeCheck() { }
    /**
     * Exercises validation, batch completion, a small sweep and cancellation.
     * @param args optional PNG snapshot path for inspecting the workbench
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread,error) -> { error.printStackTrace(); System.exit(1); });
        Platform.startup(() -> {
            // The harness explicitly exits after its assertions; closing the stage must not also exit.
            Platform.setImplicitExit(false);
            var app = new BatchApp(); var stage = new Stage(); app.start(stage);
            Spinner<?> count = (Spinner<?>)stage.getScene().lookup("#batch-count");
            check(count.getEditor().getText().equals("10"),"default batch size is ten");
            count.getEditor().setText("invalid"); button(stage).fire();
            check(status(stage).startsWith("Input error"),"invalid input reported");
            count.getEditor().setText("2"); button(stage).fire();
            awaitComplete(stage,200,() -> {
                check(stage.getScene().getRoot().lookupAll(".table-view").stream().map(TableView.class::cast).anyMatch(table -> table.getItems().size()==10),"ten player summaries");
                ((CheckBox)stage.getScene().lookup("#batch-sweep")).fire();
                count.getEditor().setText("1");
                ((Spinner<?>)stage.getScene().lookup("#sweep-from")).getEditor().setText("0.01");
                ((Spinner<?>)stage.getScene().lookup("#sweep-to")).getEditor().setText("0.03");
                ((Spinner<?>)stage.getScene().lookup("#sweep-step")).getEditor().setText("0.01");
                button(stage).fire();
                awaitComplete(stage,200,() -> {
                    check(status(stage).contains("3 rounds"),"three-point sweep completed");
                    if (args.length > 0) snapshot(stage,args[0]);
                    ((CheckBox)stage.getScene().lookup("#batch-sweep")).fire();
                    count.getEditor().setText("2"); button(stage).fire();
                    stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                            .filter(button -> button.getText().equals("Cancel")).findFirst().orElseThrow().fire();
                    later(() -> {
                        check(status(stage).startsWith("Cancelled") || status(stage).startsWith("Stopping"),"cancellation acknowledged");
                        app.stop(); stage.close(); Platform.exit();
                        System.out.println("Batch workbench smoke check passed (2-round batch, 3 × 1-round sweep, cancellation).");
                    });
                });
            });
        });
    }
    private static void awaitComplete(Stage stage,int attempts,Runnable next) {
        if (status(stage).startsWith("Complete")) { next.run(); return; }
        if (attempts == 0 || status(stage).startsWith("Error") || status(stage).startsWith("Input error")) throw new AssertionError("Workbench did not complete: "+status(stage));
        later(() -> awaitComplete(stage,attempts-1,next));
    }
    private static void snapshot(Stage stage,String path) {
        try {
            var image = stage.getScene().snapshot(null);
            var buffered = new java.awt.image.BufferedImage((int)image.getWidth(),(int)image.getHeight(),java.awt.image.BufferedImage.TYPE_INT_ARGB);
            var pixels = image.getPixelReader();
            for (int y=0;y<buffered.getHeight();y++) for (int x=0;x<buffered.getWidth();x++) buffered.setRGB(x,y,pixels.getArgb(x,y));
            javax.imageio.ImageIO.write(buffered,"png",new java.io.File(path));
        } catch (java.io.IOException error) { throw new RuntimeException(error); }
    }
    private static Button button(Stage stage) { return (Button)stage.getScene().lookup("#batch-run"); }
    private static String status(Stage stage) { return ((Label)stage.getScene().lookup("#batch-status")).getText(); }
    private static void later(Runnable action) { var wait = new PauseTransition(Duration.millis(100)); wait.setOnFinished(event->action.run()); wait.play(); }
    private static void check(boolean condition,String message) { if (!condition) throw new AssertionError(message); }
}
