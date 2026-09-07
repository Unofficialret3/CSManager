package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.Side;
import javafx.application.Application;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/** Desktop D1–D4 workbench sharing the CLI runner, with no simulation on the FX thread. */
public final class BatchApp extends Application {
    private final TextField teamA = new TextField(), teamB = new TextField(), map = new TextField("arena_01"), weapons = new TextField();
    private final TextField weapon = new TextField("ak_47"), seed = new TextField("42");
    private final Spinner<Integer> count = new Spinner<>(1, BatchRunner.MAX_ROUNDS, 10);
    private final ComboBox<Side> side = new ComboBox<>();
    private final CheckBox parallel = new CheckBox("Parallel rounds"), sweep = new CheckBox("Attribute sweep (team A)");
    private final ComboBox<Skill> skill = new ComboBox<>();
    private final Spinner<Double> from = new Spinner<>(0.0,100.0,0.01,0.01), to = new Spinner<>(0.0,100.0,99.9,0.01), step = new Spinner<>(0.000001,100.0,10.0,0.01);
    private final Button run = new Button("Run"), cancel = new Button("Cancel"), export = new Button("Export CSV…");
    private final ProgressBar progress = new ProgressBar(0);
    private final Label status = new Label("Ready · no simulations run automatically");
    private final TextArea summary = new TextArea();
    private final LineChart<Number,Number> curve = new LineChart<>(new NumberAxis(), new NumberAxis(0,100,10));
    private final BarChart<String,Number> durations = new BarChart<>(new CategoryAxis(), new NumberAxis());
    private final TableView<PlayerSummary> players = new TableView<>();
    private final ComboBox<String> pointSelector = new ComboBox<>();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private List<SweepPoint> lastPoints = List.of();
    private Scenario lastScenario;
    private boolean lastWasSweep;

    /** Creates controls; JavaFX constructs the application on its application thread. */
    public BatchApp() { }

    /**
     * Builds the workbench with adjustable batch size and explicit Run/Export actions.
     * @param stage application window
     */
    @Override public void start(Stage stage) {
        side.getItems().setAll(Side.values()); side.setValue(Side.T);
        skill.getItems().setAll(Skill.values()); skill.setValue(Skill.AIM);
        parallel.setSelected(true);
        for (Spinner<?> spinner : List.of(count, from, to, step)) { spinner.setEditable(true); spinner.setPrefWidth(100); }
        count.setId("batch-count"); run.setId("batch-run"); status.setId("batch-status");
        for (Spinner<Double> spinner : List.of(from, to, step)) spinner.getValueFactory().setConverter(new javafx.util.converter.DoubleStringConverter());
        sweep.setId("batch-sweep"); from.setId("sweep-from"); to.setId("sweep-to"); step.setId("sweep-step");
        teamA.setPromptText("Bundled average Team A"); teamB.setPromptText("Bundled average Team B"); weapons.setPromptText("Bundled weapons.json");
        var form = new GridPane(); form.setHgap(10); form.setVgap(8);
        fileRow(form,0,"Team A roster",teamA,stage); fileRow(form,1,"Team B roster",teamB,stage);
        fileRow(form,2,"Map ID or JSON",map,stage); fileRow(form,3,"Weapon catalog",weapons,stage);
        form.add(new HBox(10,new Label("Shared weapon"),weapon,new Label("A side"),side,new Label("Seed"),seed),0,4,3,1);
        form.add(new HBox(10,new Label("Rounds / point"),count,parallel,sweep),0,5,3,1);
        var sweepControls = new HBox(10,skill,new Label("From"),from,new Label("To"),to,new Label("Step"),step);
        sweepControls.disableProperty().bind(sweep.selectedProperty().not());
        form.add(sweepControls,0,6,3,1);
        cancel.setDisable(true); export.setDisable(true);
        progress.setPrefWidth(200); status.setWrapText(true);
        summary.setEditable(false); summary.setPrefRowCount(5); summary.setWrapText(true);
        ((NumberAxis)curve.getXAxis()).setForceZeroInRange(false);
        curve.setAnimated(false); curve.setCreateSymbols(true); curve.getYAxis().setLabel("Team A round win rate (%)");
        curve.getXAxis().setLabel("Attribute value (batch shown as one point)");
        durations.setAnimated(false); durations.setLegendVisible(false); durations.getXAxis().setLabel("Round duration (10s buckets)");
        durations.getYAxis().setLabel("Rounds");
        column("Team",p -> p.team()); column("Player",PlayerSummary::name);
        column("K / round",p -> number(p.killsPerRound())); column("D / round",p -> number(p.deathsPerRound()));
        column("A / round",p -> number(p.assistsPerRound())); column("ADR",p -> number(p.adr()));
        column("KAST %",p -> number(p.kast()*100)); column("Opening attempts %",p -> number(p.openingAttemptRate()*100));
        column("Opening wins %",p -> number(p.openingWinRate()*100));
        var tabs = new TabPane(tab("Win rate + 95% interval",curve),tab("Duration",durations),tab("Players",players));
        pointSelector.setOnAction(event -> {
            int index = pointSelector.getSelectionModel().getSelectedIndex();
            if (index >= 0 && index < lastPoints.size()) showReport(lastPoints.get(index).report());
        });
        run.setOnAction(event -> {
            try {
                Scenario scenario = new Scenario(Inputs.roster(teamA.getText(),true),Inputs.roster(teamB.getText(),false),Inputs.map(map.getText()),
                        Inputs.weapons(weapons.getText()),weapon.getText(),side.getValue());
                int n = value(count);
                double lo = decimal(from), hi = decimal(to), increment = decimal(step);
                if (n < 1 || n > BatchRunner.MAX_ROUNDS) throw new IllegalArgumentException("Invalid round count");
                boolean sweeping = sweep.isSelected(), concurrent = parallel.isSelected();
                int points = sweeping ? BatchRunner.sweepValues(lo, hi, increment).size() : 1;
                long firstSeed = Long.parseLong(seed.getText());
                Skill selectedSkill = skill.getValue();
                int total = points*n;
                cancelled.set(false); run.setDisable(true); form.setDisable(true); cancel.setDisable(false); export.setDisable(true);
                status.setText("Running " + total + " independent rounds…");
                AtomicInteger latest = new AtomicInteger();
                Task<List<SweepPoint>> task = new Task<>() {
                    @Override protected List<SweepPoint> call() {
                        java.util.function.IntConsumer notify = done -> updateProgress(latest.accumulateAndGet(done,Math::max),total);
                        if (sweeping) return BatchRunner.sweep(scenario,selectedSkill,lo,hi,increment,n,firstSeed,concurrent,notify,cancelled::get);
                        return List.of(new SweepPoint(null,-1,BatchRunner.run(scenario,n,firstSeed,concurrent,notify,cancelled::get)));
                    }
                };
                progress.progressProperty().bind(task.progressProperty());
                task.setOnSucceeded(done -> {
                    finish(form);
                    lastScenario = scenario; lastWasSweep = sweeping; lastPoints = task.getValue();
                    renderResults(); export.setDisable(false);
                    status.setText("Complete · " + total + " rounds · " + (concurrent ? "parallel" : "serial") + " · ready to export");
                });
                task.setOnFailed(done -> { finish(form); status.setText(cancelled.get() ? "Cancelled; no partial report exported" : "Error: " + task.getException().getMessage()); });
                Thread worker = new Thread(task,"batch-workbench"); worker.setDaemon(true); worker.start();
            } catch (RuntimeException error) { status.setText("Input error: " + error.getMessage()); }
        });
        cancel.setOnAction(event -> { cancelled.set(true); cancel.setDisable(true); status.setText("Stopping after rounds already in progress…"); });
        export.setOnAction(event -> {
            FileChooser chooser = new FileChooser(); chooser.setInitialFileName(lastWasSweep ? "sweep.csv" : "batch.csv");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV","*.csv"));
            var file = chooser.showSaveDialog(stage);
            if (file != null) try {
                List<Path> files = lastWasSweep ? CsvReports.writeSweep(file.toPath(),lastScenario,lastPoints) : CsvReports.write(file.toPath(),lastScenario,lastPoints.getFirst().report());
                status.setText("Exported raw rounds, summary and players: " + files.getFirst().getParent());
            } catch (Exception error) { status.setText("Export error: " + error.getMessage()); }
        });
        var notes = new Label("Independent rounds · C5 placeholder commands · shared weapon / no armor · small batches show wide uncertainty.\n"
                + "Placeholder commands now stay fixed by side when A/B labels change. ADR includes trade wounds. Sweep changes all five A players; B stays fixed.");
        notes.setWrapText(true);
        var top = new VBox(10,form,new HBox(10,run,cancel,export,progress),status,notes,pointSelector,summary);
        var root = new BorderPane(tabs,top,null,null,null); root.setPadding(new Insets(16));
        stage.setScene(new Scene(root,1120,880)); stage.setTitle("CS Match Engine · Batch workbench · D1–D4"); stage.show();
    }

    private void finish(GridPane form) { progress.progressProperty().unbind(); run.setDisable(false); form.setDisable(false); cancel.setDisable(true); }
    private void renderResults() {
        pointSelector.getItems().clear(); curve.getData().clear();
        var middle = new XYChart.Series<Number,Number>(); middle.setName("Win rate");
        var low = new XYChart.Series<Number,Number>(); low.setName("95% lower");
        var high = new XYChart.Series<Number,Number>(); high.setName("95% upper");
        for (SweepPoint point : lastPoints) {
            double x = lastWasSweep ? point.value() : 0;
            var interval = point.report().teams().getFirst().winRate();
            middle.getData().add(new XYChart.Data<>(x,interval.estimate()*100));
            low.getData().add(new XYChart.Data<>(x,interval.low()*100)); high.getData().add(new XYChart.Data<>(x,interval.high()*100));
            pointSelector.getItems().add(lastWasSweep ? point.skill()+" = "+point.value() : "Batch results");
        }
        curve.getData().add(middle); curve.getData().add(low); curve.getData().add(high);
        pointSelector.getSelectionModel().selectFirst();
    }
    private void showReport(BatchReport report) {
        summary.setText("A: " + lastScenario.a().name() + " (" + lastScenario.aSide() + ") · B: " + lastScenario.b().name() + "\n" + Main.describe(report)); players.getItems().setAll(report.players());
        TreeMap<Integer,Integer> bins = new TreeMap<>();
        for (RoundSample round : report.rounds()) bins.merge(round.ticks()/100,1,Integer::sum);
        var series = new XYChart.Series<String,Number>();
        bins.forEach((bin,n) -> series.getData().add(new XYChart.Data<>(bin*10+"–"+(bin+1)*10+"s",n)));
        durations.getData().clear(); durations.getData().add(series);
    }
    private void column(String title, Function<PlayerSummary,String> display) {
        var col = new TableColumn<PlayerSummary,String>(title); col.setCellValueFactory(cell -> new ReadOnlyStringWrapper(display.apply(cell.getValue())));
        col.setPrefWidth(110); players.getColumns().add(col);
    }
    private static Tab tab(String name, javafx.scene.Node content) { var tab = new Tab(name,content); tab.setClosable(false); return tab; }
    private static double decimal(Spinner<Double> spinner) { return Double.parseDouble(spinner.getEditor().getText()); }

    private static int value(Spinner<Integer> spinner) { return Integer.parseInt(spinner.getEditor().getText()); }
    private static String number(double value) { return Double.isFinite(value) ? String.format(Locale.ROOT,"%.2f",value) : "N/A"; }
    private static void fileRow(GridPane grid,int row,String name,TextField field,Stage stage) {
        Button browse = new Button("Choose…"); browse.setOnAction(event -> {
            FileChooser chooser = new FileChooser(); chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON","*.json"));
            var file = chooser.showOpenDialog(stage); if (file != null) field.setText(file.getAbsolutePath());
        });
        field.setPrefColumnCount(42); grid.addRow(row,new Label(name),field,browse);
    }
    /** Requests cooperative cancellation when the workbench closes. */
    @Override public void stop() { cancelled.set(true); }
}
