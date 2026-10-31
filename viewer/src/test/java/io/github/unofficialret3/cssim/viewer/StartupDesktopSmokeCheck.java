package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.*;
import java.util.*;
import java.util.concurrent.*;

/** Opt-in real-window check of the very first screen: the new-career dialog opens on a primary stage that has no scene yet (as at application start), lists the clubs and returns the chosen one. */
public final class StartupDesktopSmokeCheck {
    /** Static process entry point only. */
    private StartupDesktopSmokeCheck() { }
    /** Runs the check and exits non-zero on failure.
     * @param args unused
     * @throws Exception if the platform cannot start
     */
    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        CompletableFuture.delayedExecutor(120,TimeUnit.SECONDS).execute(()->{System.err.println("Startup check timed out");System.exit(1);});
        var started=new CountDownLatch(1);Platform.startup(started::countDown);started.await();Platform.setImplicitExit(false);
        var result=new CompletableFuture<Optional<NewCareerDialog.Choice>>();var picked=new String[1];
        Platform.runLater(()-> {
            // closes the modal dialog from inside its own event loop once it is showing
            var poll=new java.util.Timer(true);
            poll.schedule(new java.util.TimerTask() { @Override public void run() { Platform.runLater(()-> {
                for(var w:List.copyOf(Window.getWindows())) if(w.isShowing()&&w.getScene()!=null&&w.getScene().getRoot().lookup("#new-club")!=null) {
                    var table=(TableView<?>)w.getScene().getRoot().lookup("#new-club");
                    if(table.getItems().size()!=50) { System.err.println("expected 50 clubs, found "+table.getItems().size());System.exit(1); }
                    table.getSelectionModel().select(3);picked[0]=String.valueOf(table.getItems().get(3));
                    for(var n:w.getScene().getRoot().lookupAll(".button"))if(n instanceof Button b&&b.getText().equals("Start career")&&!b.isDisabled()) { b.fire();poll.cancel();return; }
                } }); } },300,300);
            try { var primary=new Stage();result.complete(NewCareerDialog.show(primary,PrototypeRulesJson.bundledWorld())); } catch(Throwable t) { result.completeExceptionally(t); }
        });
        var choice=result.get(100,TimeUnit.SECONDS);
        if(choice.isEmpty())throw new AssertionError("The dialog returned no choice");
        if(!picked[0].contains(choice.get().club().value()))throw new AssertionError("The dialog returned another club than the one picked: "+picked[0]+" vs "+choice.get().club().value());
        System.out.println("Startup: new-career dialog opened on a scene-less primary stage and returned seed "+choice.get().seed()+" club "+choice.get().club().value());
        System.exit(0);
    }
}
