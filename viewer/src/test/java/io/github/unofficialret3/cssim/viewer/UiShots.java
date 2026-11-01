package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import java.util.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;

/** Opt-in tool: opens the real manager window, advances a few weeks and writes a PNG of every tab so the layout can be reviewed without a person at the screen. Output folder is the first argument. */
public final class UiShots {
    /** Static process entry point only. */
    private UiShots() { }
    /** Runs the tour.
     * @param args output folder, optional number of weeks to advance
     * @throws Exception if the platform cannot start
     */
    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{e.printStackTrace();System.exit(1);});
        CompletableFuture.delayedExecutor(600,TimeUnit.SECONDS).execute(()->{System.err.println("UiShots timed out");System.exit(1);});
        var dir=Path.of(args.length>0?args[0]:"build/ui-shots");Files.createDirectories(dir);int weeks=args.length>1?Integer.parseInt(args[1]):3;int play=args.length>2?Integer.parseInt(args[2]):0;boolean match=args.length>3&&args[3].equals("match");boolean profile=args.length>3&&args[3].equals("profile");
        var started=new CountDownLatch(1);Platform.startup(started::countDown);started.await();Platform.setImplicitExit(false);
        new Thread(()-> { try { run(dir,weeks,play,match,profile);System.out.println("UiShots written to "+dir.toAbsolutePath());System.exit(0); } catch(Throwable t) { t.printStackTrace();System.exit(1); } },"ui-shots").start();
    }
    private static <T> T fx(Callable<T> call) throws Exception { var f=new FutureTask<>(call);Platform.runLater(f);return f.get(120,TimeUnit.SECONDS); }
    private static void fx(Runnable action) throws Exception { fx(()->{action.run();return null;}); }
    private static void save(Stage stage,Path file) throws Exception {
        var image=fx(()->stage.getScene().snapshot((WritableImage)null));int w=(int)image.getWidth(),h=(int)image.getHeight();var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        var reader=image.getPixelReader();for(int y=0;y<h;y++)for(int x=0;x<w;x++)out.setRGB(x,y,reader.getArgb(x,y));
        javax.imageio.ImageIO.write(out,"png",file.toFile());
    }
    private static void run(Path dir,int weeks,int play,boolean match,boolean profile) throws Exception {
        var holder=new ManagerApp[1];var stageRef=new Stage[1];
        fx(()-> { try {
            var rules=PrototypeRulesJson.bundledWorld();var stage=new Stage();var app=new ManagerApp();
            var initial=io.github.unofficialret3.cssim.manager.season.SeasonState.initial(7,rules,java.util.Optional.empty());
            var club=initial.ranking().ordered().get(24).club();
            app.begin(stage,rules,7,club,false,ManagerControllerTest.content());holder[0]=app;stageRef[0]=stage; } catch(Exception e) { throw new RuntimeException(e); } });
        var app=holder[0];var stage=stageRef[0];
        for(int i=0;i<weeks;i++) { fx(()->app.controller().nextWeek());fx(()->app.changed()); }
        var keys=fx(()->stage.getScene().getRoot().lookupAll(".nav-button").stream().map(n->n.getId().substring(4)).toList());int i=0;
        for(var key:keys) {
            fx(()->((ToggleButton)stage.getScene().lookup("#nav-"+key)).fire());Thread.sleep(250);
            save(stage,dir.resolve(String.format("%02d-%s.png",i++,key)));
            var inner=fx(()->stage.getScene().getRoot().lookupAll(".tab-pane").stream().map(n->(TabPane)n).findFirst().orElse(null));
            if(inner!=null) { int count=fx(()->inner.getTabs().size());for(int t=1;t<count;t++) { final int index=t;fx(()->inner.getSelectionModel().select(index));Thread.sleep(250);save(stage,dir.resolve(String.format("%02d-%s-%s.png",i++,key,fx(()->inner.getTabs().get(index).getText()).replaceAll("[^A-Za-z0-9]+","-")))); } }
        }
        if(play>0)playthrough(app,stage,dir,play);
        if(match)matchTour(app,stage,dir);
        if(profile)profileTour(app,stage,dir);
        fx(()-> { for(var w:java.util.List.copyOf(javafx.stage.Window.getWindows()))w.hide(); });
    }
    private static void shot(Stage stage,Path dir,String name,String page) throws Exception {
        fx(()->((ToggleButton)stage.getScene().lookup("#nav-"+page)).fire());Thread.sleep(300);save(stage,dir.resolve(name+".png"));
    }
    /** Plays real series (instant mode) and weeks, with a screenshot of the dashboard and reports after every step. */
    private static void playthrough(ManagerApp app,Stage stage,Path dir,int steps) throws Exception {
        for(int i=0;i<steps;i++) {
            var s=fx(()->app.controller().state());var phase=s.phase();String tag=String.format("play-%02d-",i);
            System.out.println("step "+i+": week "+s.week()+" "+phase+" humanNext="+fx(()->app.controller().humanPlaysNext()));
            if(phase==io.github.unofficialret3.cssim.manager.season.SeasonPhase.MATCH_PENDING) {
                shot(stage,dir,tag+"dashboard","dashboard");
                if(fx(()->app.controller().humanPlaysNext())) { fx(()->app.playNext(MatchMode.INSTANT));waitFor(app,()->app.controller().state().phase()!=io.github.unofficialret3.cssim.manager.season.SeasonPhase.MATCH_RUNNING); }
                else { fx(()->app.advance());waitFor(app,()->app.controller().state().dueFixtures().isEmpty()||app.controller().humanPlaysNext()); }
                fx(()->app.changed());shot(stage,dir,tag+"after","dashboard");
            } else if(phase==io.github.unofficialret3.cssim.manager.season.SeasonPhase.TOURNAMENT_REPORT) {
                shot(stage,dir,tag+"reports","reports");fx(()->app.run(()->app.controller().nextWeek()));
            } else break;
            var err=fx(()->((Label)stage.getScene().lookup("#manager-error")).getText());if(!err.isBlank())System.out.println("  error line: "+err);
        }
    }
    private static void waitFor(ManagerApp app,Callable<Boolean> done) throws Exception {
        long end=System.nanoTime()+500_000_000_000L;while(!fx(done)){ if(System.nanoTime()>end)throw new AssertionError("timeout");Thread.sleep(200); }
    }
    /** Opens the human club's next series in Control mode, shoots the match window before and during the first decision, then lets it run to the end and shoots the result. */
    private static void matchTour(ManagerApp app,Stage stage,Path dir) throws Exception {
        while(!fx(()->app.controller().humanPlaysNext())) {
            if(fx(()->app.controller().state().phase())==io.github.unofficialret3.cssim.manager.season.SeasonPhase.TOURNAMENT_REPORT)fx(()->app.run(()->app.controller().nextWeek()));
            else { fx(()->app.advance());waitFor(app,()->app.controller().state().dueFixtures().isEmpty()||app.controller().humanPlaysNext()); }
        }
        fx(()->app.playNext(MatchMode.CONTROL));
        var window=fx(()->javafx.stage.Window.getWindows().stream().filter(w->w instanceof Stage s&&"Match".equals(s.getTitle())&&w.isShowing()).map(w->(Stage)w).findFirst().orElseThrow());
        Thread.sleep(600);save(window,dir.resolve("match-1-start.png"));
        fx(()->((Button)window.getScene().lookup("#match-decide")).fire());Thread.sleep(600);
        var dialog=fx(()->javafx.stage.Window.getWindows().stream().filter(w->w!=window&&w!=stage&&w.isShowing()&&w.getScene()!=null&&w.getScene().getRoot().lookup("#match-veto-dialog")!=null).map(w->(Stage)w).findFirst().orElse(null));
        if(dialog!=null) { save(dialog,dir.resolve("match-2-decision.png"));fx(()->((Button)dialog.getScene().getRoot().lookup("#match-confirm")).fire());Thread.sleep(300); }
        fx(()->((CheckBox)window.getScene().lookup("#match-auto")).setSelected(true));
        fx(()->((ComboBox<String>)window.getScene().lookup("#match-speed")).setValue("Fast"));
        fx(()->((Button)window.getScene().lookup("#match-play")).fire());Thread.sleep(4000);save(window,dir.resolve("match-3-playing.png"));
        fx(()->((ComboBox<String>)window.getScene().lookup("#match-speed")).setValue("Instant"));
        waitFor(app,()->app.controller().active().isEmpty());Thread.sleep(500);save(window,dir.resolve("match-4-finished.png"));
    }
    /** Plays the human club's next series, then shoots the squad, a player profile and the match report. */
    private static void profileTour(ManagerApp app,Stage stage,Path dir) throws Exception {
        while(!fx(()->app.controller().humanPlaysNext())) {
            if(fx(()->app.controller().state().phase())==io.github.unofficialret3.cssim.manager.season.SeasonPhase.TOURNAMENT_REPORT)fx(()->app.run(()->app.controller().nextWeek()));
            else { fx(()->app.advance());waitFor(app,()->app.controller().state().dueFixtures().isEmpty()||app.controller().humanPlaysNext()); }
        }
        var pool=fx(()->app.controller().mapPool());fx(()->app.run(()->app.controller().setVetoPreferences(List.of(pool.get(2)),List.of(pool.get(4)))));
        fx(()->app.playNext(MatchMode.INSTANT));waitFor(app,()->app.controller().state().phase()!=io.github.unofficialret3.cssim.manager.season.SeasonPhase.MATCH_RUNNING);Thread.sleep(500);
        fx(()->app.changed());
        System.out.println("VETO wanted ban "+pool.get(2)+" pick "+pool.get(4)+": "+fx(()->app.controller().seriesReport(app.controller().state().results().getLast().fixtureId()).veto()));
        shot(stage,dir,"profile-1-squad","squad");
        var player=fx(()->app.controller().roster().players().getFirst().id());
        fx(()->app.openPlayer(player));Thread.sleep(500);save(stage,dir.resolve("profile-2-player.png"));
        var fixture=fx(()->app.controller().state().results().getLast().fixtureId());
        fx(()->app.openSeries(fixture));Thread.sleep(800);
        var dialog=fx(()->javafx.stage.Window.getWindows().stream().filter(w->w!=stage&&w.isShowing()&&w.getScene()!=null&&w.getScene().getRoot().lookup("#series-dialog")!=null).map(w->(Stage)w).findFirst().orElse(null));
        if(dialog!=null)save(dialog,dir.resolve("profile-3-series.png"));
        shot(stage,dir,"profile-4-dashboard","dashboard");
    }
}
