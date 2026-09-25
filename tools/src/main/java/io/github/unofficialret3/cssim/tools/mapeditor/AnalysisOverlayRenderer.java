package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.ApproachLane;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Paints an {@link AnalysisOverlayLayout} onto an existing map canvas (roadmap gate
 * 2, §6) — pure JavaFX painting, no computation; {@link AnalysisOverlayLayout#from}
 * already did that. Verified through {@code MapEditorSmokeCheck}/manual review, not
 * a headless unit test, matching how {@code MapEditorApp}'s other paint code is
 * already verified.
 */
public final class AnalysisOverlayRenderer {

    /**
     * One toggleable overlay layer. {@link #LANES} is the odd one out: unlike every
     * other layer, its data isn't part of {@link AnalysisOverlayLayout} (it depends
     * on which cell the user last clicked), so it's painted separately through
     * {@link #paintLanes} rather than through {@link #paint}.
     */
    public enum Layer { T_HEATMAP, CT_HEATMAP, ENTRIES, CONTROL_POINT, ROTATION_PATH, CONTACT_POINTS, ELIGIBILITY, LANES }

    private AnalysisOverlayRenderer() {
    }

    /**
     * Paints every layer in {@code visibleLayers}.
     *
     * @param gc            the canvas to paint onto
     * @param layout        the drawable primitives to paint
     * @param cellSize      pixel size of one grid cell at the canvas's current zoom
     * @param visibleLayers which layers to paint this call
     * @throws NullPointerException if any argument is null
     */
    public static void paint(GraphicsContext gc, AnalysisOverlayLayout layout, double cellSize, Set<Layer> visibleLayers) {
        Objects.requireNonNull(gc, "gc");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(visibleLayers, "visibleLayers");
        if (visibleLayers.contains(Layer.T_HEATMAP)) paintHeat(gc, layout.tHeatCells(), cellSize, Color.CYAN);
        if (visibleLayers.contains(Layer.CT_HEATMAP)) paintHeat(gc, layout.ctHeatCells(), cellSize, Color.ORANGE);
        if (visibleLayers.contains(Layer.ENTRIES)) paintEntries(gc, layout.entryOutlines(), cellSize);
        if (visibleLayers.contains(Layer.CONTROL_POINT)) paintControlPoint(gc, layout.controlPoint());
        if (visibleLayers.contains(Layer.ROTATION_PATH)) paintPath(gc, layout.rotationPathCells(), cellSize);
        if (visibleLayers.contains(Layer.CONTACT_POINTS)) paintContacts(gc, layout.contactLines(), cellSize);
        // Layer.ELIGIBILITY has no canvas representation - it drives a side-panel
        // TableView instead (see MapEditorApp), so there's nothing to paint here.
    }

    private static void paintHeat(GraphicsContext gc, java.util.List<AnalysisOverlayLayout.HeatCell> cells,
            double cellSize, Color base) {
        for (var cell : cells) {
            gc.setFill(base.deriveColor(0, 1, 1, 0.15 + 0.55 * (1 - cell.intensity())));
            gc.fillRect(cell.position().x() * cellSize, cell.position().y() * cellSize, cellSize, cellSize);
        }
    }

    private static final Color[] ENTRY_COLORS = {Color.RED, Color.BLUE, Color.GREEN, Color.MAGENTA, Color.YELLOW};

    private static void paintEntries(GraphicsContext gc, java.util.List<AnalysisOverlayLayout.EntryOutline> entries,
            double cellSize) {
        for (var entry : entries) {
            gc.setStroke(ENTRY_COLORS[entry.colorIndex() % ENTRY_COLORS.length]);
            gc.setLineWidth(2);
            for (var cell : entry.cells()) {
                gc.strokeRect(cell.x() * cellSize, cell.y() * cellSize, cellSize, cellSize);
            }
            gc.setFill(ENTRY_COLORS[entry.colorIndex() % ENTRY_COLORS.length]);
            gc.fillOval(entry.stagingPoint().x() * cellSize + cellSize * 0.25,
                    entry.stagingPoint().y() * cellSize + cellSize * 0.25, cellSize * 0.5, cellSize * 0.5);
            // Hold position (the doorway, further back than the staging point): a
            // small square, distinct from the staging point's circular dot, so both
            // are visible at once when they differ.
            gc.fillRect(entry.holdPosition().x() * cellSize + cellSize * 0.35,
                    entry.holdPosition().y() * cellSize + cellSize * 0.35, cellSize * 0.3, cellSize * 0.3);
        }
    }

    /**
     * Paints a small label naming the map's control point (or that it has none). The
     * layout only carries the control point's {@link ZoneId}, not a cell position -
     * there's no single "point" to circle on the grid - so this draws a fixed-position
     * badge in the canvas's top-left corner rather than something anchored to a cell.
     */
    private static void paintControlPoint(GraphicsContext gc, java.util.Optional<ZoneId> controlPoint) {
        gc.save();
        String text = "Control point: " + controlPoint.map(ZoneId::value).orElse("none");
        gc.setFont(Font.font(13));
        double textWidth = text.length() * 7.0 + 10;
        gc.setFill(Color.color(0, 0, 0, 0.55));
        gc.fillRect(4, 4, textWidth, 20);
        gc.setFill(controlPoint.isPresent() ? Color.LIME : Color.GRAY);
        gc.fillText(text, 9, 19);
        gc.restore();
    }

    private static void paintPath(GraphicsContext gc, java.util.List<io.github.unofficialret3.cssim.engine.map.GridPosition> cells,
            double cellSize) {
        gc.setStroke(Color.PURPLE);
        gc.setLineWidth(3);
        for (var cell : cells) {
            gc.strokeOval(cell.x() * cellSize + cellSize * 0.35, cell.y() * cellSize + cellSize * 0.35,
                    cellSize * 0.3, cellSize * 0.3);
        }
    }

    private static void paintContacts(GraphicsContext gc, java.util.List<AnalysisOverlayLayout.ContactLine> lines,
            double cellSize) {
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(1);
        gc.setFont(Font.font(10));
        for (var line : lines) {
            double x1 = line.tCell().x() * cellSize + cellSize / 2, y1 = line.tCell().y() * cellSize + cellSize / 2;
            double x2 = line.ctCell().x() * cellSize + cellSize / 2, y2 = line.ctCell().y() * cellSize + cellSize / 2;
            gc.strokeLine(x1, y1, x2, y2);
            gc.fillText(line.tick() + "t", (x1 + x2) / 2, (y1 + y2) / 2);
        }
    }

    /**
     * Paints {@link Layer#LANES}: one line per lane, from its {@link
     * ApproachLane#opening()} cell toward {@code towardPosition} (a small marker
     * dot), computed live by {@code MapEditorApp} for whichever cell was last
     * clicked - see {@code ApproachLaneComputer#compute}. A lane's opacity and
     * thickness scale with how early a T could arrive through it: the lowest {@link
     * ApproachLane#earliestTArrivalTicks()} among {@code lanes} is drawn most
     * prominently, in the same "lower is more important" spirit as {@link
     * #paintHeat}'s intensity coloring.
     *
     * @param gc             the canvas to paint onto
     * @param towardPosition the position every lane leads toward
     * @param lanes          the lanes to paint, as returned by {@code
     *                       ApproachLaneComputer#compute}; painting nothing for an
     *                       empty list is not an error (no click yet, or a click
     *                       with no visible openings)
     * @param cellSize       pixel size of one grid cell at the canvas's current zoom
     * @throws NullPointerException if {@code gc}, {@code towardPosition}, or
     *                               {@code lanes} is null
     */
    public static void paintLanes(GraphicsContext gc, GridPosition towardPosition, List<ApproachLane> lanes, double cellSize) {
        Objects.requireNonNull(gc, "gc");
        Objects.requireNonNull(towardPosition, "towardPosition");
        Objects.requireNonNull(lanes, "lanes");
        double targetX = towardPosition.x() * cellSize + cellSize / 2;
        double targetY = towardPosition.y() * cellSize + cellSize / 2;
        gc.setFill(Color.AQUA);
        gc.fillOval(targetX - cellSize * 0.2, targetY - cellSize * 0.2, cellSize * 0.4, cellSize * 0.4);
        if (lanes.isEmpty()) {
            return;
        }
        double maxArrival = 0;
        for (ApproachLane lane : lanes) {
            maxArrival = Math.max(maxArrival, lane.earliestTArrivalTicks());
        }
        for (ApproachLane lane : lanes) {
            double prominence = maxArrival == 0 ? 1.0 : 1.0 - (lane.earliestTArrivalTicks() / maxArrival);
            double openingX = lane.opening().x() * cellSize + cellSize / 2;
            double openingY = lane.opening().y() * cellSize + cellSize / 2;
            gc.setStroke(Color.AQUA.deriveColor(0, 1, 1, 0.25 + 0.65 * prominence));
            gc.setLineWidth(1 + 3 * prominence);
            gc.strokeLine(openingX, openingY, targetX, targetY);
        }
    }
}
