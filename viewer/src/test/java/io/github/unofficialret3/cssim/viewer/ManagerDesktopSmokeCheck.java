package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.finance.FinanceRules;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Opt-in real-window acceptance of the playable month: budget move with salary-pot warning, training, Control/Watch/Instant,
 * Major seeding, reports, a rescuing loan and a game over. Script logic runs on its own thread; every UI touch goes through the FX thread. */
public final class ManagerDesktopSmokeCheck {
    /** Static process entry point only. */
    private ManagerDesktopSmokeCheck() { }
    /** Runs the whole scenario and exits non-zero on the first failed expectation.
     * @param args optional screenshot destination for the manager window
     * @throws Exception if the platform cannot start
     */
    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        CompletableFuture.delayedExecutor(900,TimeUnit.SECONDS).execute(()->{System.err.println("Manager desktop check timed out");System.exit(1);});
        var started=new CountDownLatch(1);Platform.startup(started::countDown);started.await();Platform.setImplicitExit(false);
        var script=new Thread(()-> {
            try { month(args.length>0?args[0]:null);loanAndGameOver();fullLengthInstant();Platform.exit();System.out.println("Manager desktop: month, three modes, Major seeding, reports, loan and game over passed");System.exit(0); }
            catch(Throwable t) { t.printStackTrace();System.exit(1); }
        },"manager-check");script.start();
    }
    /** Runs an FX-thread call and waits for its result. */
    private static <T> T fx(Callable<T> call) throws Exception { var f=new FutureTask<>(call);Platform.runLater(f);return f.get(60,TimeUnit.SECONDS); }
    /** Runs an FX-thread action and waits for it. */
    private static void fx(Runnable action) throws Exception { fx(()->{action.run();return null;}); }
    /** Posts an FX-thread action without waiting; needed for actions that open a nested modal event loop. */
    private static void fxAsync(Runnable action) { Platform.runLater(action); }
    /** Polls an FX-thread condition until it holds. */
    private static void until(String what,int seconds,Callable<Boolean> condition) throws Exception {
        long end=System.nanoTime()+seconds*1_000_000_000L;
        while(!fx(condition)) { if(System.nanoTime()>end)throw new AssertionError("Timed out waiting for: "+what);Thread.sleep(40); }
    }
    /** Shows a page of the manager window; call it outside any {@code fx} block. */
    private static void page(Stage stage,String key) throws Exception { fx(()->((ToggleButton)node(stage,"#nav-"+key)).fire());Thread.sleep(80); }
    /** Looks up a node in the manager window. */
    private static <T> T node(Stage stage,String id) { return (T)stage.getScene().lookup(id); }
    /** Finds a scene lookup in any other open window, or null. */
    private static javafx.scene.Node otherWindowNode(Stage stage,String id) {
        for(var w:List.copyOf(Window.getWindows())) { if(w==stage||w.getScene()==null)continue;var n=w.getScene().lookup(id);if(n!=null)return n; }
        return null;
    }
    /** The rule card with a fixed cash start and wage, used for the debt cases. */
    private static PrototypeRules poorRules(long cash,long wage) throws Exception {
        var b=PrototypeRulesJson.bundled();var f=b.finance();
        return new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),
            new FinanceRules(cash,wage,f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),0,0,cash,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks()));
    }
    /** Answers whatever decision dialogs are currently open in a Control match. */
    private static void answerDecisions() throws Exception {
        fx(()-> {
            for(var w:List.copyOf(Window.getWindows())) {
                if(w.getScene()==null)continue;var s=w.getScene();
                if(s.lookup("#match-veto-dialog")!=null) { ((ComboBox<?>)s.lookup("#match-map-choice")).getSelectionModel().selectLast();((Button)s.lookup("#match-confirm")).fire(); }
                else if(s.lookup("#match-side-dialog")!=null) { ((ComboBox<Side>)s.lookup("#match-side-choice")).setValue(Side.T);((Button)s.lookup("#match-confirm")).fire(); }
                else if(s.lookup("#match-buy-dialog")!=null) { ((Button)s.lookup("#match-clear-buy")).fire();((Button)s.lookup("#match-confirm")).fire(); }
                else if(s.lookup("#match-tactic-dialog")!=null) { ((ComboBox<?>)s.lookup("#match-plan-choice")).getSelectionModel().selectLast();((Button)s.lookup("#match-confirm")).fire(); }
            }
        });
    }
    /** Plays the human series that is due: opens the mode dialog, runs the chosen mode to its end and checks the single official result. */
    private static void humanSeries(Stage stage,ManagerApp app,String mode) throws Exception {
        int before=fx(()->app.controller().state().results().size());
        fxAsync(()->((Button)node(stage,"#manager-next")).fire());
        until("mode dialog",20,()->otherWindowNode(stage,"#mode-dialog")!=null);
        fx(()->((Button)otherWindowNode(stage,"#mode-"+mode)).fire());
        until("match pane",20,()->app.matchPaneForCheck()!=null&&app.controller().active().isPresent());
        var pane=fx(app::matchPaneForCheck);long maxLatencyMillis=0;
        if(mode.equals("control")||mode.equals("watch")) {
            fx(()-> { var speed=(ComboBox<String>)pane.lookup("#match-speed");speed.setValue("Instant"); });
        }
        long end=System.nanoTime()+300_000_000_000L;
        if(mode.equals("instant")) {
            // The worker owns the session: the check only reads the pane's busy flag and measures UI round trips.
            while(fx(pane::busy)) {
                if(System.nanoTime()>end)throw new AssertionError("instant series did not finish");
                long t=System.nanoTime();fx(()->((Label)stage.getScene().lookup("#manager-status")).getText());maxLatencyMillis=Math.max(maxLatencyMillis,(System.nanoTime()-t)/1_000_000);Thread.sleep(60);
            }
        }
        while(!mode.equals("instant")&&!fx(()->pane.session().engine().isFinished())) {
            if(System.nanoTime()>end)throw new AssertionError(mode+" series did not finish");
            if(mode.equals("control")) { answerDecisions();fx(()-> { var play=(Button)pane.lookup("#match-play");if(play.getText().equals("Play")&&otherWindowNode(stage,"#match-confirm")==null&&!pane.session().engine().isFinished())play.fire(); }); }
            else fx(()-> { var play=(Button)pane.lookup("#match-play");if(play.getText().equals("Play")&&!pane.session().engine().isFinished())play.fire(); });
            Thread.sleep(60);
        }
        until("single official result ("+mode+")",30,()->app.controller().state().results().size()==before+1&&app.controller().active().isEmpty());
        Thread.sleep(1_000);
        if(fx(()->app.controller().state().results().size())!=before+1)throw new AssertionError("Result recorded more than once");
        if(fx(()->app.controller().complete().results().size())!=before+1)throw new AssertionError("Second completion changed the result list");
        System.out.println("Human series ("+mode+") completed exactly once; max UI round trip during run "+maxLatencyMillis+" ms");
        if(mode.equals("instant")&&maxLatencyMillis>1_500)throw new AssertionError("UI was not responsive during Instant: "+maxLatencyMillis+" ms");
    }
    /** One fresh month with a human club, driving only real controls. */
    private static void month(String snapshot) throws Exception {
        var holder=new ManagerApp[1];var stageRef=new Stage[1];var humanRef=new io.github.unofficialret3.cssim.manager.world.ClubId[1];
        fx(()-> { try {
            var rules=PrototypeRulesJson.bundled();var stage=new Stage();var app=new ManagerApp();var club=SeasonState.initial(42,rules,Optional.empty()).world().clubs().get(0).id();
            app.begin(stage,42,club,false,ManagerControllerTest.content());holder[0]=app;stageRef[0]=stage;humanRef[0]=club; } catch(Exception e) { throw new RuntimeException(e); } });
        var app=holder[0];var stage=stageRef[0];
        // Office: wages of week 1 are booked; move all money away from the salary pot and expect a visible warning.
        page(stage,"finances");
        until("office cash",10,()->app.controller().office().cash()==2_500_000);
        fx(()-> { ((TextField)node(stage,"#office-transfers")).setText("25.000,00");((TextField)node(stage,"#office-salaries")).setText("0,00");((TextField)node(stage,"#office-operations")).setText("0,00");((Button)node(stage,"#office-apply")).fire(); });
        until("salary pot warning",10,()->((Label)node(stage,"#office-warnings")).getText().contains("Salaries pot"));
        if(fx(()->app.controller().office().cash())!=2_500_000)throw new AssertionError("Moving budget changed cash");
        // An invalid allocation is rejected visibly and changes nothing.
        fx(()-> { ((TextField)node(stage,"#office-operations")).setText("1,00"); });
        until("unbalanced allocation cannot be applied",10,()->((Button)node(stage,"#office-apply")).isDisabled());
        if(fx(()->app.controller().office().allocation().operations())!=0)throw new AssertionError("An unbalanced allocation changed the pots");
        targetedTraining(stage,app,true);
        int humanSeries=0;String[] modes={"control","watch","instant"};
        while(fx(()->app.controller().state().phase()!=SeasonPhase.SEASON_FINISHED)) {
            var phase=fx(()->app.controller().state().phase());
            if(phase==SeasonPhase.MATCH_PENDING) {
                if(fx(()->app.controller().humanPlaysNext()))humanSeries=playOne(stage,app,modes,humanSeries);
                else { fx(()->((Button)node(stage,"#manager-next")).fire());until("background series",240,()->!((Button)node(stage,"#manager-next")).isDisabled()); }
                page(stage,"training");
                until("weekly training freeze",10,()->app.controller().state().trainingFrozen()&&((Button)node(stage,"#training-save")).isDisabled());
                if(!fx(()->((Spinner<?>)node(stage,"#training-ATTRIBUTE")).isDisabled()))throw new AssertionError("Training allocation remains editable after first series");
            } else if(phase==SeasonPhase.TOURNAMENT_REPORT) {
                var id=fx(()->app.controller().state().currentTournament().id());
                page(stage,"training");
                until("development reasons",10,()->((TextArea)node(stage,"#training-history")).getText().contains("age decline -")&&((TextArea)node(stage,"#training-history")).getText().contains("practice +"));
                page(stage,"reports");
                until("report shown",10,()->((ComboBox<?>)node(stage,"#report-tournament")).getValue()!=null&&!((Button)node(stage,"#report-next")).isDisabled());
                System.out.println("Report "+id.value()+": tournament "+fx(()->((ComboBox<?>)node(stage,"#report-tournament")).getValue()));
                int week=fx(()->app.controller().state().week());
                var frozen=fx(()->app.controller().state().ranking().ordered().stream().map(e->e.club()).toList());
                fx(()->((Button)node(stage,"#report-next")).fire());until("next week",10,()->app.controller().state().week()==week+1);
                targetedTraining(stage,app,false);
                if(week+1==4) {
                    if(!fx(()->app.controller().state().currentTournament().seeding()).equals(frozen))throw new AssertionError("Major is not seeded by the ranking after week 3");
                    System.out.println("Major seeded by the frozen week-3 ranking");
                }
            } else throw new AssertionError("Unexpected phase "+phase);
        }
        until("final summary",10,()->app.controller().state().phase()==SeasonPhase.SEASON_FINISHED);
        var state=fx(()->app.controller().state());
        if(state.results().size()!=28||state.ranking().history().size()!=28)throw new AssertionError("A month has 28 official series");
        if(!state.development().completedWeeks().equals(List.of(1,2,3,4)))throw new AssertionError("Week-four development missing");
        page(stage,"squad");
        until("squad detail",10,()->!((javafx.scene.layout.VBox)node(stage,"#squad-detail")).getChildren().isEmpty());
        page(stage,"training");
        until("week-four training history",10,()->((TextArea)node(stage,"#training-history")).getText().contains("career week 4"));
        System.out.println("Development desktop: five slots, five concrete player targets, visible rejection, frozen controls and weeks 1–4 history verified (automated, no human acceptance)");
        page(stage,"transfers");
        until("transfer window screen",10,()->((Label)node(stage,"#transfer-status")).getText().contains("transfer window: you can buy")&&!((TableView<?>)node(stage,"#transfer-candidates")).getItems().isEmpty());
        page(stage,"club");
        until("contracts screen",10,()->!((TableView<?>)node(stage,"#contracts-list")).getItems().isEmpty()&&((Label)node(stage,"#contracts-reserve")).getText().contains("Liquidity reserve"));
        if(!"Start next season".equals(fx(()->((Button)node(stage,"#manager-next")).getText())))throw new AssertionError("The finished season must offer the next season");
        System.out.println("Contracts and Transfers tabs rendered in the transfer window (automated, no human acceptance)");
        // Savegame round trip of the finished month through the real controller.
        var savegame=java.nio.file.Files.createTempFile("cssim-smoke",".db");java.nio.file.Files.delete(savegame);
        try(var db=io.github.unofficialret3.cssim.persistence.Database.open(savegame)) {
            var store=new io.github.unofficialret3.cssim.persistence.SqliteCareerStore(db);var content=ManagerControllerTest.content();
            var live=app.controller();var id=store.create(live.state().seed(),io.github.unofficialret3.cssim.persistence.ContentFingerprint.of(content));
            fx(()->live.attachSavegame(store,id));if(live.saveError().isPresent())throw new AssertionError("Save failed: "+live.saveError().get());
            var loaded=ManagerController.fromSavegame(store,id,content);
            if(loaded.career().revision()!=live.career().revision()||loaded.state().phase()!=live.state().phase()||!loaded.career().clock().equals(live.career().clock())||loaded.market().freeAgents().size()!=live.market().freeAgents().size())throw new AssertionError("Loaded career differs from the saved one");
            System.out.println("Savegame round trip: revision "+loaded.career().revision()+", phase "+loaded.state().phase()+" restored (automated)");
        } finally { java.nio.file.Files.deleteIfExists(savegame);java.nio.file.Files.deleteIfExists(java.nio.file.Path.of(savegame+"-wal"));java.nio.file.Files.deleteIfExists(java.nio.file.Path.of(savegame+"-shm")); }
        if(snapshot!=null)fx(()->snapshot(stage,snapshot));
        System.out.println("Month finished: 28 series, human series played "+humanSeries);
        fx(()-> { Platform.runLater(()->{ }); for(var w:List.copyOf(Window.getWindows()))w.hide(); });
    }
    /** Books five effective slots through real per-player controls; first week also exercises atomic rejection. */
    private static void targetedTraining(Stage stage,ManagerApp app,boolean rejectCases) throws Exception {
        page(stage,"training");
        until("editable training",10,()->!((Button)node(stage,"#training-save")).isDisabled());
        var roster=fx(()->app.controller().state().world().club(app.controller().state().controlledClub().orElseThrow()).activeRoster());
        trainingDraft(stage,roster);
        var before=fx(()->app.controller().state());
        if(rejectCases) {
            fx(()-> {((Spinner<Integer>)node(stage,"#training-ATTRIBUTE")).getValueFactory().setValue(3);((Button)node(stage,"#training-save")).fire();});
            until("overbooking rejected",10,()->!((Label)node(stage,"#training-reject")).getText().isBlank());
            if(fx(()->app.controller().state())!=before)throw new AssertionError("Rejected allocation mutated state");
            trainingDraft(stage,roster);
            fx(()-> {((TextField)node(stage,"#training-target-"+roster.getFirst().value())).setText("NaN");((Button)node(stage,"#training-save")).fire();});
            until("nonfinite target rejected",10,()->((Label)node(stage,"#training-reject")).getText().contains("finite"));
            if(fx(()->app.controller().state())!=before)throw new AssertionError("Rejected target mutated state");
            trainingDraft(stage,roster);
        }
        fx(()->((Button)node(stage,"#training-save")).fire());
        until("five-slot order accepted",10,()->app.controller().state().trainingOrders().stream().anyMatch(o->o.absoluteWeek()==app.controller().state().week()&&o.club().equals(app.controller().state().controlledClub().orElseThrow())&&o.allocation().total()==5&&o.targets().size()==15));
        if(!fx(()->((Label)node(stage,"#training-slots")).getText().contains("unused: 0")))throw new AssertionError("Slot summary is missing");
        var order=fx(()->app.controller().state().trainingOrders().stream().filter(o->o.absoluteWeek()==app.controller().state().week()&&o.club().equals(app.controller().state().controlledClub().orElseThrow())).findFirst().orElseThrow());
        for(int i=0;i<roster.size();i++) {
            var player=roster.get(i);
            if(!order.targets().contains(new AttributeTarget(player,AttributeKey.values()[i]))||!order.targets().contains(new DispositionTarget(player,DispositionAxis.values()[i%3],(i-2)*0.4)))throw new AssertionError("Concrete player target was not accepted");
        }
        System.out.println("Targeted training accepted for week "+order.absoluteWeek()+": five slots and 15 career-identified targets");
    }
    /** Re-enters the complete draft after rejection refresh restores accepted state. */
    private static void trainingDraft(Stage stage,List<io.github.unofficialret3.cssim.manager.world.CareerPlayerId> roster) throws Exception {
        fx(()-> {
            if(!((Spinner<?>)node(stage,"#training-TACTICS")).isDisabled())throw new AssertionError("TACTICS must be visibly disabled");
            for(var category:TrainingAllocation.Category.values())((Spinner<Integer>)node(stage,"#training-"+category.name())).getValueFactory().setValue(0);
            ((Spinner<Integer>)node(stage,"#training-ATTRIBUTE")).getValueFactory().setValue(2);
            for(String category:List.of("DISPOSITION","MAP_KNOWLEDGE","RECOVERY"))((Spinner<Integer>)node(stage,"#training-"+category)).getValueFactory().setValue(1);
            for(int i=0;i<roster.size();i++) {
                String id=roster.get(i).value();
                ((ComboBox<AttributeKey>)node(stage,"#training-attribute-"+id)).setValue(AttributeKey.values()[i]);
                ((ComboBox<DispositionAxis>)node(stage,"#training-axis-"+id)).setValue(DispositionAxis.values()[i%3]);
                ((TextField)node(stage,"#training-target-"+id)).setText(Double.toString((i-2)*0.4));
                ((ComboBox<String>)node(stage,"#training-map-"+id)).getSelectionModel().select(i);
            }
        });
    }
    /** Plays one human series in the next scheduled mode (all three are exercised over the first three series). */
    private static int playOne(Stage stage,ManagerApp app,String[] modes,int humanSeries) throws Exception {
        humanSeries(stage,app,modes[Math.min(humanSeries,modes.length-1)]);return humanSeries+1;
    }
    /** One production-length Instant series: the window must stay responsive while the worker runs the full best-of-three. */
    private static void fullLengthInstant() throws Exception {
        var holder=new ManagerApp[1];var stageRef=new Stage[1];
        fx(()-> { try {
            var rules=PrototypeRulesJson.bundled();var stage=new Stage();var app=new ManagerApp();var club=SeasonState.initial(42,rules,Optional.empty()).world().clubs().get(0).id();
            app.begin(stage,42,club,false,io.github.unofficialret3.cssim.batch.MatchInputs.load("diagnostic",3));holder[0]=app;stageRef[0]=stage; } catch(Exception e) { throw new RuntimeException(e); } });
        var app=holder[0];var stage=stageRef[0];
        while(!fx(()->app.controller().humanPlaysNext())) { fx(()->((Button)node(stage,"#manager-next")).fire());until("background series",600,()->!((Button)node(stage,"#manager-next")).isDisabled()); }
        long start=System.nanoTime();humanSeries(stage,app,"instant");
        System.out.println("Full-length Instant series took "+(System.nanoTime()-start)/1_000_000+" ms wall time (diagnostic pool)");
        fx(()-> { for(var w:List.copyOf(Window.getWindows()))w.hide(); });
    }
    /** Debt cases: accept a rescuing loan, then (separate window) decline and reach game over. */
    private static void loanAndGameOver() throws Exception {
        for(boolean accept:new boolean[]{true,false}) {
            var holder=new ManagerApp[1];var stageRef=new Stage[1];
            fx(()-> { try {
                var rules=poorRules(100_000,100_000);var stage=new Stage();var app=new ManagerApp();var club=SeasonState.initial(7,rules,Optional.empty()).world().clubs().get(0).id();
                app.begin(stage,rules,7,club,false,ManagerControllerTest.content());holder[0]=app;stageRef[0]=stage; } catch(Exception e) { throw new RuntimeException(e); } });
            var app=holder[0];var stage=stageRef[0];
            page(stage,"finances");
            until("debt shown",10,()->((Label)node(stage,"#office-debt")).getText().contains("below zero"));
            if(!fx(()->((Button)node(stage,"#manager-next")).isDisabled()))throw new AssertionError("Continue must be blocked during a debt decision");
            if(accept) {
                fx(()->((Button)node(stage,"#office-accept")).fire());
                until("loan accepted",10,()->app.controller().state().phase()==SeasonPhase.MATCH_PENDING&&app.controller().office().cash()==600_000);
                if(fx(()->((Button)node(stage,"#manager-next")).isDisabled()))throw new AssertionError("Continue should work after the loan");
                if(!fx(()->app.controller().office().openLoans().size()==1))throw new AssertionError("Loan must stay a visible liability");
                System.out.println("Loan accepted: cash 6.000,00 €, one open loan visible");
            } else {
                fxAsync(()->((Button)node(stage,"#office-decline")).fire());
                // declining ends the career, so the page asks first: answer the confirmation
                until("confirmation shown",20,()->Window.getWindows().stream().anyMatch(w->w!=stage&&w.isShowing()&&w.getScene()!=null&&w.getScene().getRoot().lookup(".dialog-pane")!=null));
                fx(()-> { for(var w:List.copyOf(Window.getWindows())) { if(w==stage||!w.isShowing()||w.getScene()==null)continue;
                    for(var n:w.getScene().getRoot().lookupAll(".button"))if(n instanceof Button b&&b.getText().equals("Decline loan")) { b.fire();return; } } });
                until("game over",10,()->app.controller().state().phase()==SeasonPhase.GAME_OVER&&((Label)node(stage,"#office-debt")).getText().startsWith("GAME OVER"));
                if(!fx(()->((Button)node(stage,"#manager-next")).isDisabled()))throw new AssertionError("Game over must be terminal");
                System.out.println("Game over reached after declining the loan");
            }
            fx(()->stage.close());
        }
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
