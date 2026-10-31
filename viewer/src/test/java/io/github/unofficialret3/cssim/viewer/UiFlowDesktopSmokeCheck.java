package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.*;
import java.util.*;
import java.util.concurrent.*;

/** Opt-in real-window check of the things a player does first: read why training is locked in a break week, make a free-agent offer and a club offer and see the answer, play an Instant series and land back on the dashboard with the result. */
public final class UiFlowDesktopSmokeCheck {
    /** Static process entry point only. */
    private UiFlowDesktopSmokeCheck() { }
    /** Runs the scenario and exits non-zero on the first failed expectation.
     * @param args unused
     * @throws Exception if the platform cannot start
     */
    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        CompletableFuture.delayedExecutor(600,TimeUnit.SECONDS).execute(()->{System.err.println("UI flow check timed out");System.exit(1);});
        var started=new CountDownLatch(1);Platform.startup(started::countDown);started.await();Platform.setImplicitExit(false);
        new Thread(()-> { try { run();System.out.println("UI flow: training reason, free-agent and club offer feedback, Instant series back to the dashboard passed");System.exit(0); } catch(Throwable t) { t.printStackTrace();System.exit(1); } },"ui-flow").start();
    }
    private static <T> T fx(Callable<T> call) throws Exception { var f=new FutureTask<>(call);Platform.runLater(f);return f.get(120,TimeUnit.SECONDS); }
    private static void fx(Runnable action) throws Exception { fx(()->{action.run();return null;}); }
    private static void until(String what,int seconds,Callable<Boolean> condition) throws Exception {
        long end=System.nanoTime()+seconds*1_000_000_000L;
        while(!fx(condition)) { if(System.nanoTime()>end)throw new AssertionError("Timed out waiting for: "+what);Thread.sleep(50); }
    }
    @SuppressWarnings("unchecked") private static <T> T node(Stage stage,String id) { return (T)stage.getScene().lookup(id); }
    private static void page(Stage stage,String key) throws Exception { fx(()->((ToggleButton)node(stage,"#nav-"+key)).fire());Thread.sleep(80); }
    private static void run() throws Exception {
        var holder=new ManagerApp[1];var stageRef=new Stage[1];
        fx(()-> { try {
            var rules=PrototypeRulesJson.bundledWorld();var stage=new Stage();var app=new ManagerApp();
            var club=io.github.unofficialret3.cssim.manager.season.SeasonState.initial(7,rules,Optional.empty()).ranking().ordered().get(24).club();
            app.begin(stage,rules,7,club,false,ManagerControllerTest.content());holder[0]=app;stageRef[0]=stage; } catch(Exception e) { throw new RuntimeException(e); } });
        var app=holder[0];var stage=stageRef[0];
        // 1. the training page says why nothing can be edited in a break week
        page(stage,"training");
        until("training reason",10,()->((Label)node(stage,"#training-reason")).getText().contains("Transfer break"));
        // 2. a free-agent offer gets an answer on the spot
        page(stage,"transfers");
        until("free agents",10,()->!((TableView<?>)node(stage,"#transfer-candidates")).getItems().isEmpty());
        fx(()->((TableView<?>)node(stage,"#transfer-candidates")).getSelectionModel().select(0));
        fx(()->((TextField)node(stage,"#transfer-wage")).setText("1,00"));
        fx(()->((Button)node(stage,"#transfer-send")).fire());
        until("free-agent feedback",10,()->((Label)node(stage,"#transfer-feedback")).isVisible()&&((Label)node(stage,"#transfer-feedback")).getText().contains("Not sent"));
        // 3. an offer to a club shows who still has to agree
        fx(()->((TabPane)node(stage,"#transfer-tabs")).getSelectionModel().select(1));
        until("club players",10,()->!((TableView<?>)node(stage,"#transfer-club-players")).getItems().isEmpty());
        fx(()->((TableView<?>)node(stage,"#transfer-club-players")).getSelectionModel().select(0));
        if(fx(()->((TextField)node(stage,"#transfer-fee")).getText()).equals("0,00"))throw new AssertionError("The fee is not prefilled with the club's asking fee");
        fx(()->((Button)node(stage,"#transfer-buy")).fire());
        until("club offer feedback",10,()->{var t=((Label)node(stage,"#transfer-feedback")).getText();return t.contains("sent")||t.contains("accepted")||t.contains("rejected")||t.contains("Not sent");});
        var fb=fx(()->((Label)node(stage,"#transfer-feedback")).getText());
        if(!fb.contains("Club: agreed")||!fb.contains("player: agreed"))throw new AssertionError("A club offer at the asking fee must be answered at once: "+fb);
        System.out.println("Club offer feedback: "+fb);
        fx(()->((TabPane)node(stage,"#transfer-tabs")).getSelectionModel().select(2));
        fx(()->((TableView<?>)node(stage,"#transfer-mail")).getSelectionModel().select(0));
        until("complete enabled",10,()->!((Button)node(stage,"#transfer-complete")).isDisabled());
        fx(()->((Button)node(stage,"#transfer-complete")).fire());
        until("transfer done",10,()->app.controller().state().world().club(app.controller().state().controlledClub().orElseThrow()).registeredRoster().size()==6);
        // the selling AI club must be playable again once the next week has opened
        page(stage,"reports");fx(()->((Button)node(stage,"#report-next")).fire());
        for(var club:fx(()->app.controller().state().world().clubs()))
            if(!fx(()->io.github.unofficialret3.cssim.manager.world.RosterService.ineligibleActive(app.controller().state().world(),club.id()).isEmpty())){ var cc=app.controller().state().world().club(club.id());throw new AssertionError("Club "+club.id().value()+" still has an unregistered player in its lineup after the week opened: active "+cc.activeRoster()+" registered "+cc.registeredRoster()+" week "+app.controller().state().week()+" phase "+app.controller().state().phase()+" ready "+app.controller().career().rosterReady(club.id())); }
        System.out.println("Bought a lineup player from an AI club; every club has a valid lineup again after the next week opened");
        for(int w=0;w<2;w++) { page(stage,"reports");fx(()->((Button)node(stage,"#report-next")).fire()); }
        // 4. an Instant series closes its window and reports on the dashboard
        page(stage,"dashboard");
        while(!fx(()->app.controller().humanPlaysNext())) {
            if(fx(()->app.controller().state().phase())==SeasonPhase.TOURNAMENT_REPORT) { page(stage,"reports");fx(()->((Button)node(stage,"#report-next")).fire());page(stage,"dashboard");continue; }
            fx(()->((Button)node(stage,"#manager-next")).fire());until("background series",300,()->!((Button)node(stage,"#manager-next")).isDisabled());
        }
        page(stage,"dashboard");
        int before=fx(()->app.controller().state().results().size());
        fx(()->((Button)node(stage,"#dash-instant")).fire());
        until("series recorded",300,()->app.controller().state().results().size()==before+1&&app.controller().active().isEmpty());
        until("notice",10,()->((Label)node(stage,"#manager-notice")).getText().startsWith("Series finished"));
        until("match window closed",10,()->Window.getWindows().stream().noneMatch(w->w!=stage&&w.isShowing()&&w instanceof Stage s&&"Match".equals(s.getTitle())));
        System.out.println("Instant notice: "+fx(()->((Label)node(stage,"#manager-notice")).getText()));
        fx(()-> { for(var w:List.copyOf(Window.getWindows()))w.hide(); });
    }
}
