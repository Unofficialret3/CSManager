package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.*;
import javafx.util.Duration;
import java.nio.file.*;
import java.util.*;

/** Opt-in real-window check: native veto/side/buy/tactic controls, then auto, replay and reset. */
public final class MatchDesktopSmokeCheck {
    /** Static process entry point only. */
    private MatchDesktopSmokeCheck() { }
    /** Opens a window and interacts with actual dialog buttons and selections.
     * @param args optional screenshot destination
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        java.util.concurrent.CompletableFuture.delayedExecutor(150,java.util.concurrent.TimeUnit.SECONDS)
                .execute(()->{System.err.println("Full-match desktop check timed out");System.exit(1);});
        Platform.startup(()->Platform.runLater(()-> {
            try {
                var stage=new Stage();var app=new MatchApp();app.start(stage);
                // Read-only pulse timing during automatic simulation, excluding dialogs.
                var pulseMillis = new ArrayList<Double>();
                var pulseObserver = new AnimationTimer() {
                    private long previous;
                    @Override public void handle(long now) {
                        if (Window.getWindows().size() != 1 || app.sessionForCheck().engine().isFinished()) {
                            previous = 0;
                            return;
                        }
                        if (previous != 0) pulseMillis.add((now - previous) / 1_000_000.0);
                        previous = now;
                    }
                };
                pulseObserver.start();
                int[] counts={0,0,0,0};boolean[] invalidChecked={false};String[] originalHash={null};boolean[] replayStarted={false};
                var dialogs=new Timeline(new KeyFrame(Duration.millis(35),e-> {
                    for(var window:List.copyOf(Window.getWindows())) {
                        if(window==stage||window.getScene()==null)continue;
                        var root=window.getScene();
                        if(root.lookup("#match-veto-dialog")!=null) {
                            var choice=(ComboBox<?>)root.lookup("#match-map-choice");choice.getSelectionModel().selectLast();counts[0]++;
                            ((Button)root.lookup("#match-confirm")).fire();
                        } else if(root.lookup("#match-side-dialog")!=null) {
                            ((ComboBox<Side>)root.lookup("#match-side-choice")).setValue(Side.T);counts[1]++;
                            ((Button)root.lookup("#match-confirm")).fire();
                        } else if(root.lookup("#match-buy-dialog")!=null) {
                            var own=(TextArea)stage.getScene().lookup("#match-own");
                            if(own.getText().contains("Player 6")||own.getText().contains("bravo"))throw new AssertionError("Enemy economy leaked");
                            if(!invalidChecked[0]) {
                                var engine=app.sessionForCheck().engine();String hash=engine.state().eventStream().contentHash();
                                ((Button)root.lookup("#match-clear-buy")).fire();
                                ((ComboBox<String>)root.lookup("#match-item")).setValue("WEAPON awp");
                                ((Button)root.lookup("#match-add-item")).fire();((Button)root.lookup("#match-confirm")).fire();
                                if(((Label)root.lookup("#match-dialog-error")).getText().isBlank())throw new AssertionError("Invalid buy should remain visible");
                                if(!hash.equals(engine.state().eventStream().contentHash()))throw new AssertionError("Invalid buy mutated events");
                                invalidChecked[0]=true;
                            }
                            ((Button)root.lookup("#match-clear-buy")).fire();counts[2]++;((Button)root.lookup("#match-confirm")).fire();
                        } else if(root.lookup("#match-tactic-dialog")!=null) {
                            ((ComboBox<?>)root.lookup("#match-plan-choice")).getSelectionModel().selectLast();counts[3]++;
                            var button=(Button)root.lookup("#match-confirm");if(button==null)throw new AssertionError("Missing actual tactics");button.fire();
                        }
                    }
                }));dialogs.setCycleCount(Animation.INDEFINITE);dialogs.play();
                var driver=new Timeline();driver.getKeyFrames().add(new KeyFrame(Duration.millis(120),e-> {
                    String error=((Label)stage.getScene().lookup("#match-error")).getText();
                    if(!error.isBlank())throw new AssertionError("Desktop error: "+error);
                    var session=app.sessionForCheck();
                    if(counts[3]==0) {
                        if(Window.getWindows().size()==1)((Button)stage.getScene().lookup("#match-decide")).fire();
                        return;
                    }
                    if(!session.engine().isFinished()) {
                        ((CheckBox)stage.getScene().lookup("#match-auto")).setSelected(true);
                        ((ComboBox<String>)stage.getScene().lookup("#match-speed")).setValue("Instant");
                        var play=(Button)stage.getScene().lookup("#match-play");if(play.getText().equals("Play"))play.fire();return;
                    }
                    if(!replayStarted[0]) {
                        for(int count:counts)if(count==0)throw new AssertionError("A real decision dialog was not exercised");
                        if(!invalidChecked[0])throw new AssertionError("Invalid buy check absent");
                        if(((TextArea)stage.getScene().lookup("#match-results")).getText().isBlank())throw new AssertionError("No final stats");
                        originalHash[0]=session.engine().state().eventStream().contentHash();
                        if(args.length>0)snapshot(stage,args[0]);
                        ((Button)stage.getScene().lookup("#match-rewatch")).fire();replayStarted[0]=true;
                    } else {
                        if(!originalHash[0].equals(session.engine().state().eventStream().contentHash()))throw new AssertionError("Desktop replay diverged");
                        ((Button)stage.getScene().lookup("#match-reset")).fire();
                        if(app.sessionForCheck().engine().state().tickIndex()!=0)throw new AssertionError("Reset did not reconstruct seed");
                        pulseObserver.stop();
                        pulseMillis.sort(Double::compareTo);
                        if (pulseMillis.isEmpty()) throw new AssertionError("No real-window pulse samples");
                        System.out.println("Viewer pulse intervals ms: samples=" + pulseMillis.size()
                                + " p95=" + pulseMillis.get((int) Math.floor((pulseMillis.size() - 1) * .95))
                                + " max=" + pulseMillis.getLast());
                        driver.stop();dialogs.stop();app.stop();stage.close();Platform.exit();
                        System.out.println("Full-match desktop: veto/side/buy rejection/tactic/auto/replay/reset passed; event hash "+originalHash[0]);
                    }
                }));driver.setCycleCount(Animation.INDEFINITE);driver.play();
            } catch(Exception failure) { failure.printStackTrace();System.exit(1); }
        }));
    }
    /** Writes the actual JavaFX frame for visual inspection without another renderer. */
    private static void snapshot(Stage stage,String path) {
        try {
            var frame=stage.getScene().getRoot().snapshot(null,null);
            var buffered=new java.awt.image.BufferedImage((int)frame.getWidth(),(int)frame.getHeight(),java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<frame.getHeight();y++)for(int x=0;x<frame.getWidth();x++)buffered.setRGB(x,y,frame.getPixelReader().getArgb(x,y));
            javax.imageio.ImageIO.write(buffered,"png",Path.of(path).toFile());
        } catch(java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }
}
