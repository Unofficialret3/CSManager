package io.github.unofficialret3.cssim.tools.mapeditor;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Explicit desktop-only integration check; excluded from headless JUnit runs. */
public final class MapEditorSmokeCheck {
    private MapEditorSmokeCheck() {
    }

    /**
     * Opens the real editor and exercises the JavaFX wiring around
     * {@link MapDocument}'s paint/undo/redo API — the part unit tests on
     * {@code MapDocument} alone can't cover, since they never touch this class.
     *
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            System.exit(1);
        });
        Platform.startup(() -> {
            try {
                var app = new MapEditorApp();
                var stage = new Stage();
                app.start(stage);

                Canvas canvas = (Canvas) stage.getScene().lookup("#map-canvas");
                Button undo = (Button) stage.getScene().lookup("#undo-button");
                Button redo = (Button) stage.getScene().lookup("#redo-button");
                Label status = (Label) stage.getScene().lookup("#status-label");
                check(canvas != null && undo != null && redo != null && status != null, "controls are wired up");

                check(canvas.getWidth() == app.document().width() * 20, "initial canvas width matches default zoom");
                check(undo.isDisabled(), "undo starts disabled");
                check(redo.isDisabled(), "redo starts disabled");

                app.document().beginStroke();
                app.document().paintCell(0, 0, '#');
                app.afterGridChangeForTest();
                check(!undo.isDisabled(), "undo enables after a paint stroke");
                check(app.document().cellAt(0, 0) == '#', "paint actually changed the grid");

                app.document().undo();
                app.afterGridChangeForTest();
                check(undo.isDisabled(), "undo disables again once the stack is empty");
                check(!redo.isDisabled(), "redo enables after an undo");
                check(app.document().cellAt(0, 0) == '.', "undo reverted the paint");

                app.document().redo();
                app.afterGridChangeForTest();
                check(app.document().cellAt(0, 0) == '#', "redo reapplied the paint");

                // Symmetry: a control map (J6) needs T_SPAWN/CT_SPAWN and A_SITE/B_SITE
                // to occupy exactly mirrored cells, so exercise all three mirror modes.
                int width = app.document().width();
                int height = app.document().height();

                app.setSymmetryForTest(MapEditorApp.Symmetry.POINT_180);
                app.document().beginStroke();
                app.paintCurrentForTest(2, 3);
                check(app.document().cellAt(width - 1 - 2, height - 1 - 3) == app.currentCellSymbolForTest(),
                        "point symmetry mirrors a freehand cell paint");

                app.setSymmetryForTest(MapEditorApp.Symmetry.LEFT_RIGHT);
                app.document().beginStroke();
                app.paintCurrentForTest(1, 4);
                check(app.document().cellAt(width - 1 - 1, 4) == app.currentCellSymbolForTest(),
                        "left-right symmetry mirrors only across x");

                app.setSymmetryForTest(MapEditorApp.Symmetry.TOP_BOTTOM);
                app.document().beginStroke();
                app.paintCurrentForTest(1, 4);
                check(app.document().cellAt(1, height - 1 - 4) == app.currentCellSymbolForTest(),
                        "top-bottom symmetry mirrors only across y");

                app.setSymmetryForTest(MapEditorApp.Symmetry.POINT_180);
                app.fillRectWithMirrorForTest(0, 0, 2, 1);
                check(app.document().cellAt(width - 1, height - 1) == app.currentCellSymbolForTest(),
                        "mirrored rectangle fill reaches the opposite corner");
                app.document().undo();
                check(app.document().cellAt(width - 1, height - 1) == '.',
                        "a mirrored rectangle fill undoes in a single step (mirror half reverted too)");

                // Zone mirror pairing: T_SPAWN's mirror must paint CT_SPAWN, not T_SPAWN.
                // Both are pre-seeded into every new document now (so a map author never
                // types these names by hand) - no need to add them here.
                app.setZoneToolForTest();
                char tSpawn = ZoneType.T_SPAWN.symbol();
                char ctSpawn = ZoneType.CT_SPAWN.symbol();
                app.pairZonesForTest(tSpawn, ctSpawn);
                app.setSymmetryForTest(MapEditorApp.Symmetry.POINT_180);
                app.setCurrentZoneSymbolForTest(tSpawn);
                app.document().beginStroke();
                app.paintCurrentForTest(0, 0);
                check(app.document().zoneAt(0, 0) == tSpawn, "zone paint used T_SPAWN at the source cell");
                check(app.document().zoneAt(width - 1, height - 1) == ctSpawn,
                        "T_SPAWN's mirror painted CT_SPAWN, not another T_SPAWN");

                // Analysis view (roadmap gate 2, §6): just confirm the panel is wired up
                // and its toggles don't crash render() - not clicking "Recompute analysis"
                // here, since this blank document has no T_SPAWN/CT_SPAWN yet and a failed
                // recompute pops a modal Alert that would hang a headless run forever.
                Node analysisPanel = stage.getScene().lookup("#analysis-panel");
                CheckBox showAnalysisView = (CheckBox) stage.getScene().lookup("#show-analysis-view");
                Button recomputeAnalysis = (Button) stage.getScene().lookup("#recompute-analysis-button");
                Button saveAnalysis = (Button) stage.getScene().lookup("#save-analysis-button");
                TableView<?> eligibilityTable = (TableView<?>) stage.getScene().lookup("#eligibility-table");
                CheckBox lanesLayer = (CheckBox) stage.getScene().lookup("#layer-lanes");
                check(analysisPanel != null && showAnalysisView != null && recomputeAnalysis != null
                        && saveAnalysis != null && eligibilityTable != null && lanesLayer != null,
                        "Analysis view controls are wired up");
                check(saveAnalysis.isDisabled(), "Save analysis starts disabled (no saved map file yet)");

                check(!showAnalysisView.isSelected(), "analysis view starts hidden");
                showAnalysisView.fire();
                check(showAnalysisView.isSelected(), "show-analysis-view checkbox toggles on");
                app.afterGridChangeForTest(); // re-renders with the (empty) analysis overlay active

                check(!lanesLayer.isSelected(), "approach-lanes layer starts off");
                lanesLayer.fire();
                check(lanesLayer.isSelected(), "approach-lanes layer checkbox toggles on");

                // "Save analysis" gate: must be enabled only when cachedAnalysis is
                // provably derived from exactly what's on disk at currentPath right now.
                // Build a document with valid T_SPAWN/CT_SPAWN/A_SITE/B_SITE zones
                // (MapAnalyzer.analyze's actual hard requirement) so recompute can really
                // succeed here, instead of only exercising the "always fails" path above.
                app.setSymmetryForTest(MapEditorApp.Symmetry.NONE);
                app.setZoneToolForTest();
                app.setCurrentZoneSymbolForTest(ZoneType.T_SPAWN.symbol());
                app.document().beginStroke();
                app.paintCurrentForTest(10, 10);
                app.setCurrentZoneSymbolForTest(ZoneType.CT_SPAWN.symbol());
                app.document().beginStroke();
                app.paintCurrentForTest(12, 12);
                app.setCurrentZoneSymbolForTest(ZoneType.A_SITE.symbol());
                app.document().beginStroke();
                app.paintCurrentForTest(14, 14);
                app.setCurrentZoneSymbolForTest(ZoneType.B_SITE.symbol());
                app.document().beginStroke();
                app.paintCurrentForTest(16, 16);
                app.afterGridChangeForTest();

                java.nio.file.Path tempMap = java.nio.file.Files.createTempFile("mapeditor-smoke-check", ".json");
                tempMap.toFile().deleteOnExit();
                MapDocumentIo.save(app.document(), tempMap);
                app.setCurrentPathForTest(tempMap);
                check(saveAnalysis.isDisabled(),
                        "Save analysis stays disabled until a fresh recompute confirms a match, even with a "
                                + "saved map file now set");

                app.recomputeAnalysisForTest(true); // dirty is false here - this recompute is trustworthy
                check(!saveAnalysis.isDisabled(),
                        "Save analysis enables once a recompute succeeds against exactly what's on disk");

                app.document().beginStroke();
                app.paintCurrentForTest(20, 20);
                app.markDirtyForTest(); // real mouse presses set this alongside afterGridChange(); the *ForTest
                                         // paint hooks mutate the document directly and don't, so mirror it here
                app.afterGridChangeForTest();
                check(saveAnalysis.isDisabled(), "an edit after a clean recompute disables Save analysis again");

                app.recomputeAnalysisForTest(true); // still dirty=true; the map's zones are still valid, so this
                                                      // recompute succeeds, but against an unsaved document
                check(saveAnalysis.isDisabled(),
                        "recomputing while dirty must NOT enable Save analysis - the result reflects unsaved edits");

                // The genuinely unsafe interleaving a plain "disable while dirty" gate would
                // get wrong: a FURTHER edit after that stale recompute, then a save with no
                // recompute in between. Without this second edit, the document saveMapForTest()
                // is about to write would be byte-identical to what the recompute above just
                // analyzed - a naive `!dirty` gate would happen to be safe in that narrower
                // case too, so it wouldn't distinguish this field's behavior from a naive one.
                // With this edit, cachedAnalysis reflects neither this edit nor the previous
                // one, while the file about to be saved reflects both.
                app.document().beginStroke();
                app.paintCurrentForTest(22, 22);
                app.markDirtyForTest();
                app.afterGridChangeForTest();

                app.saveMapForTest(); // writes both edits to tempMap; dirty -> false
                check(saveAnalysis.isDisabled(),
                        "saving the map after a further edit beyond the last (already-stale) recompute must "
                                + "not silently re-enable Save analysis - dirty is false again here (just "
                                + "saved), but cachedAnalysis reflects an older document than what's now on "
                                + "disk, so a plain 'disable while dirty' gate would incorrectly enable this");

                app.recomputeAnalysisForTest(true); // dirty is false again (just saved) - trustworthy once more
                check(!saveAnalysis.isDisabled(), "a fresh recompute after saving re-enables Save analysis");

                // A short delay before exit, same as ViewerSmokeCheck: giving the FX
                // toolkit at least one real pulse avoids a benign but noisy teardown
                // race (NPE from QuantumToolkit) when exiting immediately after startup.
                later(() -> {
                    // Finish this animation pulse before disposing the toolkit.
                    Platform.runLater(Platform::exit);
                    System.out.println("Map editor smoke check passed.");
                });
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
    }

    private static void later(Runnable action) {
        var delay = new PauseTransition(Duration.millis(200));
        delay.setOnFinished(event -> action.run());
        delay.play();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
