package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import java.util.concurrent.*;

/** Opt-in real-window check of the large world: the new-career data, the Calendar and History tabs, the break weeks and declining an invitation. It plays no series, so it needs no engine time. */
public final class LargeWorldDesktopSmokeCheck {
    /** Static process entry point only. */
    private LargeWorldDesktopSmokeCheck() { }
    /** Runs the scenario and exits non-zero on the first failed expectation.
     * @param args unused
     * @throws Exception if the platform cannot start
     */
    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        CompletableFuture.delayedExecutor(300,TimeUnit.SECONDS).execute(()->{System.err.println("Large-world desktop check timed out");System.exit(1);});
        var started=new CountDownLatch(1);Platform.startup(started::countDown);started.await();Platform.setImplicitExit(false);
        new Thread(()-> {
            try { run();System.out.println("Large-world desktop: fifty-club start, break weeks, invitation and decline, calendar and history tabs passed");System.exit(0); }
            catch(Throwable t) { t.printStackTrace();System.exit(1); }
        },"large-world-check").start();
    }
    private static <T> T fx(Callable<T> call) throws Exception { var f=new FutureTask<>(call);Platform.runLater(f);return f.get(60,TimeUnit.SECONDS); }
    private static void fx(Runnable action) throws Exception { fx(()->{action.run();return null;}); }
    private static void until(String what,int seconds,Callable<Boolean> condition) throws Exception {
        long end=System.nanoTime()+seconds*1_000_000_000L;
        while(!fx(condition)) { if(System.nanoTime()>end)throw new AssertionError("Timed out waiting for: "+what);Thread.sleep(40); }
    }
    @SuppressWarnings("unchecked") private static <T> T node(Stage stage,String id) { return (T)stage.getScene().lookup(id); }
    private static void run() throws Exception {
        var holder=new ManagerApp[1];var stageRef=new Stage[1];
        fx(()-> { try {
            var rules=PrototypeRulesJson.bundledWorld();var stage=new Stage();var app=new ManagerApp();
            var initial=io.github.unofficialret3.cssim.manager.season.SeasonState.initial(7,rules,java.util.Optional.empty());
            var club=initial.ranking().ordered().get(24).club();
            app.begin(stage,rules,7,club,false,ManagerControllerTest.content());holder[0]=app;stageRef[0]=stage; } catch(Exception e) { throw new RuntimeException(e); } });
        var app=holder[0];var stage=stageRef[0];
        until("start state",10,()->((TextArea)node(stage,"#season-ranking")).getText().contains("◄ you")&&((TextArea)node(stage,"#season-ranking")).getText().contains("[S]")&&((TextArea)node(stage,"#season-ranking")).getText().contains("[Tier 4]"));
        until("calendar header",10,()->((Label)node(stage,"#calendar-header")).getText().contains("Tier 2")&&((Label)node(stage,"#calendar-header")).getText().contains("transfer break"));
        if(!fx(()->app.controller().state().isBreakWeek()))throw new AssertionError("The career starts in the transfer break");
        fx(()->((Button)node(stage,"#report-next")).fire());until("week two",10,()->app.controller().state().week()==2);
        fx(()->((Button)node(stage,"#report-next")).fire());until("week three",10,()->app.controller().state().week()==3);
        fx(()->((TabPane)node(stage,"#manager-tabs")).getSelectionModel().select(7));
        until("invitation listed",10,()->!((ListView<?>)node(stage,"#calendar-invitations")).getItems().isEmpty());
        int before=fx(()->((ListView<?>)node(stage,"#calendar-invitations")).getItems().size());
        fx(()-> { ((ListView<?>)node(stage,"#calendar-invitations")).getSelectionModel().select(0);((Button)node(stage,"#calendar-decline")).fire(); });
        until("seat declined",10,()->((ListView<?>)node(stage,"#calendar-invitations")).getItems().size()==before-1);
        if(fx(()->app.controller().state().tournaments().stream().noneMatch(t->!t.declined().isEmpty())))throw new AssertionError("The decline was not recorded in the tournament");
        fx(()->((Button)node(stage,"#report-next")).fire());until("week four",10,()->app.controller().state().week()==4);
        until("calendar rows",10,()->((ListView<?>)node(stage,"#calendar-list")).getItems().size()>=3);
        fx(()->((ListView<?>)node(stage,"#calendar-list")).getSelectionModel().select(0));
        until("tournament details",10,()->((TextArea)node(stage,"#calendar-details")).getText().contains("Field (seed order)"));
        fx(()->((TabPane)node(stage,"#manager-tabs")).getSelectionModel().select(8));
        fx(()->((ComboBox<?>)node(stage,"#history-player")).getSelectionModel().select(0));
        until("history text",10,()->!((TextArea)node(stage,"#history-text")).getText().isBlank());
        fx(()-> { for(var w:java.util.List.copyOf(javafx.stage.Window.getWindows()))w.hide(); });
    }
}
