package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import javafx.application.Application;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import javafx.util.converter.DoubleStringConverter;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JavaFX map editor for the B1 map JSON format (roadmap J6): paints the {@code cells}
 * and {@code zones} grids of a {@link MapDocument} onto a canvas, optionally over a
 * reference image (a radar screenshot) so a real map's geometry can be traced instead
 * of guessed. Deliberately delegable tooling — B1's format is a fixed specification,
 * and this editor only ever produces JSON validated through the real
 * {@code engine.map.GridMapLoader} (see {@link MapDocumentIo}); the actual Mirage grid
 * data traced with it is the roadmap's "S" half of J6, not this class's job.
 */
public final class MapEditorApp extends Application {

    private enum Tool { CELL, ZONE }

    private enum Brush { FREEHAND, RECTANGLE }

    /**
     * Live paint-mirroring mode for symmetric maps (e.g. J6's control map, where
     * T_SPAWN/CT_SPAWN and A_SITE/B_SITE must occupy exactly mirrored cells so a
     * measured winrate gap can only come from code, never from geometry). Every paint
     * also paints the mirrored cell — see {@link #mirrorOf(int, int)}. Package-private,
     * not private: {@code MapEditorSmokeCheck} drives it directly via
     * {@link #setSymmetryForTest(Symmetry)}.
     */
    enum Symmetry { NONE, LEFT_RIGHT, TOP_BOTTOM, POINT_180 }

    private static final double MIN_ZOOM = 6;
    private static final double MAX_ZOOM = 64;

    private Stage stage;
    private MapDocument document;
    private Path currentPath;
    private boolean dirty;

    private final Canvas canvas = new Canvas();
    private final Label status = new Label();
    private final ListView<CellType> cellList = new ListView<>();
    private final ListView<ZoneType> zoneList = new ListView<>();
    private final Slider zoom = new Slider(MIN_ZOOM, MAX_ZOOM, 20);
    private final Slider backgroundOpacity = new Slider(0, 1, 0.6);
    private final CheckBox showBackground = new CheckBox("Show background");
    private final Spinner<Double> backgroundScale = new Spinner<>(0.05, 20.0, 1.0, 0.05);
    private final Spinner<Double> backgroundOffsetX = new Spinner<>(-5000.0, 5000.0, 0.0, 1.0);
    private final Spinner<Double> backgroundOffsetY = new Spinner<>(-5000.0, 5000.0, 0.0, 1.0);
    private final Button undoButton = new Button("Undo");
    private final Button redoButton = new Button("Redo");

    private Tool tool = Tool.CELL;
    private Brush brush = Brush.FREEHAND;
    private Symmetry symmetry = Symmetry.NONE;
    /**
     * Which zone symbol a mirrored paint uses for each source zone symbol — e.g.
     * T_SPAWN's mirror partner is CT_SPAWN, not T_SPAWN again. Defaults to "mirrors to
     * itself" for any zone without an explicit entry (right for zones like MID that
     * straddle the symmetry axis under one name). Editing-session state only, never
     * written to the B1 map file — {@link MapDocumentIo} knows nothing about it.
     */
    private final Map<Character, Character> zoneMirrorPartner = new LinkedHashMap<>();
    private char currentCellSymbol = CellType.DEFAULT_WALL.symbol();
    private char currentZoneSymbol = ZoneType.NONE.symbol();
    private Image backgroundImage;

    private Integer strokeStartX;
    private Integer strokeStartY;
    private int lastPaintedX = Integer.MIN_VALUE;
    private int lastPaintedY = Integer.MIN_VALUE;
    private Integer rectPreviewX;
    private Integer rectPreviewY;

    /** Creates the application instance used by the JavaFX launcher. */
    public MapEditorApp() {
    }

    /**
     * Launches the editor with a blank untitled map.
     *
     * @param args JavaFX launch arguments
     */
    public static void main(String[] args) {
        launch(args);
    }

    /**
     * Builds the editor window.
     *
     * @param stage the application window
     */
    @Override
    public void start(Stage stage) {
        this.stage = stage;
        canvas.setId("map-canvas");
        undoButton.setId("undo-button");
        redoButton.setId("redo-button");
        status.setId("status-label");
        setDocument(new MapDocument("untitled", 64, 32, 32));
        currentPath = null;
        dirty = false;

        backgroundOffsetX.setEditable(true);
        backgroundOffsetY.setEditable(true);
        backgroundScale.setEditable(true);
        for (Spinner<Double> spinner : List.of(backgroundScale, backgroundOffsetX, backgroundOffsetY)) {
            spinner.getValueFactory().setConverter(new DoubleStringConverter());
            spinner.valueProperty().addListener((obs, old, value) -> render());
        }
        showBackground.setSelected(true);
        showBackground.setOnAction(event -> render());
        backgroundOpacity.valueProperty().addListener((obs, old, value) -> render());
        zoom.valueProperty().addListener((obs, old, value) -> render());

        canvas.setOnMousePressed(this::handlePress);
        canvas.setOnMouseDragged(this::handleDrag);
        canvas.setOnMouseReleased(this::handleRelease);
        canvas.setOnMouseMoved(this::updateStatus);

        undoButton.setOnAction(event -> {
            if (document.undo()) {
                dirty = true;
                afterGridChange();
            }
        });
        redoButton.setOnAction(event -> {
            if (document.redo()) {
                dirty = true;
                afterGridChange();
            }
        });

        var scrollingCanvas = new ScrollPane(canvas);
        scrollingCanvas.setPannable(false);
        var root = new BorderPane();
        root.setTop(new VBox(menuBar(), toolbar(), symmetryBar()));
        root.setLeft(palette());
        root.setCenter(scrollingCanvas);
        root.setBottom(statusBar());

        var scene = new Scene(root, 1180, 800);
        stage.setScene(scene);
        updateTitle();
        render();
        stage.show();
    }

    // ---- Menu / toolbar / palette construction ----------------------------------

    private MenuBar menuBar() {
        var file = new Menu("File");
        file.getItems().addAll(
                menuItem("New…", "Ctrl+N", event -> newMap()),
                menuItem("Open Map…", "Ctrl+O", event -> openMap()),
                menuItem("Save Map", "Ctrl+S", event -> saveMap()),
                menuItem("Save Map As…", "Ctrl+Shift+S", event -> saveMapAs()),
                new MenuItem("Import Background Image…"),
                new MenuItem("Exit"));
        file.getItems().get(4).setOnAction(event -> importBackgroundImage());
        file.getItems().get(5).setOnAction(event -> {
            if (confirmDiscard()) {
                stage.close();
            }
        });
        var edit = new Menu("Edit");
        edit.getItems().addAll(
                menuItem("Undo", "Ctrl+Z", event -> undoButton.fire()),
                menuItem("Redo", "Ctrl+Y", event -> redoButton.fire()),
                menuItem("Resize Canvas…", "Ctrl+R", event -> resizeCanvas()));
        var toolsMenu = new Menu("Tools");
        var validate = new MenuItem("Validate…");
        validate.setOnAction(event -> validateNow());
        var symmetryPairs = new MenuItem("Symmetry Pairs…");
        symmetryPairs.setOnAction(event -> configureSymmetryPairs());
        toolsMenu.getItems().addAll(validate, symmetryPairs);
        return new MenuBar(file, edit, toolsMenu);
    }

    private static MenuItem menuItem(String text, String accelerator, javafx.event.EventHandler<ActionEvent> action) {
        var item = new MenuItem(text);
        item.setAccelerator(KeyCombination.valueOf(accelerator));
        item.setOnAction(action);
        return item;
    }

    private HBox toolbar() {
        var cellTool = new RadioButton("Paint cells");
        var zoneTool = new RadioButton("Paint zones");
        var toolGroup = new ToggleGroup();
        cellTool.setToggleGroup(toolGroup);
        zoneTool.setToggleGroup(toolGroup);
        cellTool.setSelected(true);
        cellTool.setOnAction(event -> {
            tool = Tool.CELL;
            render();
        });
        zoneTool.setOnAction(event -> {
            tool = Tool.ZONE;
            render();
        });

        var freehand = new ToggleButton("Freehand");
        var rectangle = new ToggleButton("Rectangle");
        var brushGroup = new ToggleGroup();
        freehand.setToggleGroup(brushGroup);
        rectangle.setToggleGroup(brushGroup);
        freehand.setSelected(true);
        freehand.setOnAction(event -> brush = Brush.FREEHAND);
        rectangle.setOnAction(event -> brush = Brush.RECTANGLE);

        undoButton.setDisable(true);
        redoButton.setDisable(true);
        zoom.setPrefWidth(140);

        var importImage = new Button("Import Background Image…");
        importImage.setOnAction(event -> importBackgroundImage());

        var bar = new HBox(14,
                cellTool, zoneTool, new javafx.scene.control.Separator(),
                freehand, rectangle, new javafx.scene.control.Separator(),
                undoButton, redoButton, new javafx.scene.control.Separator(),
                new Label("Zoom"), zoom, new javafx.scene.control.Separator(),
                importImage);
        bar.setPadding(new Insets(8, 12, 8, 12));
        return bar;
    }

    /**
     * Second toolbar row: live paint-mirroring for symmetric maps. A stroke painted
     * with one of these active also paints its mirror image every time — see
     * {@link #mirrorOf(int, int)} and {@link #paintCurrent(int, int)}.
     *
     * @return the symmetry control row
     */
    private HBox symmetryBar() {
        var none = new RadioButton("No symmetry");
        var leftRight = new RadioButton("Mirror ↔");
        var topBottom = new RadioButton("Mirror ↕");
        var point = new RadioButton("Point ↻ (180°)");
        var group = new ToggleGroup();
        for (RadioButton button : List.of(none, leftRight, topBottom, point)) {
            button.setToggleGroup(group);
        }
        none.setSelected(true);
        none.setOnAction(event -> { symmetry = Symmetry.NONE; render(); });
        leftRight.setOnAction(event -> { symmetry = Symmetry.LEFT_RIGHT; render(); });
        topBottom.setOnAction(event -> { symmetry = Symmetry.TOP_BOTTOM; render(); });
        point.setOnAction(event -> { symmetry = Symmetry.POINT_180; render(); });

        var pairs = new Button("Symmetry Pairs…");
        pairs.setOnAction(event -> configureSymmetryPairs());

        var bar = new HBox(14, none, leftRight, topBottom, point,
                new javafx.scene.control.Separator(), pairs);
        bar.setPadding(new Insets(0, 12, 8, 12));
        return bar;
    }

    private VBox palette() {
        cellList.setCellFactory(list -> swatchCell(this::colorForCellType, CellType::name, CellType::symbol));
        cellList.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected != null) {
                currentCellSymbol = selected.symbol();
            }
        });
        var addCell = new Button("Add…");
        addCell.setOnAction(event -> addCellType());
        var removeCell = new Button("Remove");
        removeCell.setOnAction(event -> removeCellType());

        zoneList.setCellFactory(list -> swatchCell(this::colorForZoneType, this::zoneLabel, ZoneType::symbol));
        zoneList.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected != null) {
                currentZoneSymbol = selected.symbol();
            }
        });
        var addZone = new Button("Add…");
        addZone.setOnAction(event -> addZoneType());
        var removeZone = new Button("Remove");
        removeZone.setOnAction(event -> removeZoneType());

        showBackground.setPadding(new Insets(6, 0, 0, 0));
        var backgroundControls = new GridPane();
        backgroundControls.setHgap(8);
        backgroundControls.setVgap(6);
        backgroundControls.addRow(0, new Label("Opacity"), backgroundOpacity);
        backgroundControls.addRow(1, new Label("Scale"), backgroundScale);
        backgroundControls.addRow(2, new Label("Offset X"), backgroundOffsetX);
        backgroundControls.addRow(3, new Label("Offset Y"), backgroundOffsetY);

        var box = new VBox(8,
                new Label("Cell types (left-click to paint, right-click to pick)"), cellList, new HBox(6, addCell, removeCell),
                new Label("Zone types"), zoneList, new HBox(6, addZone, removeZone),
                showBackground, backgroundControls);
        box.setPadding(new Insets(10));
        box.setPrefWidth(300);
        cellList.setPrefHeight(160);
        zoneList.setPrefHeight(160);
        return box;
    }

    private <T> javafx.scene.control.ListCell<T> swatchCell(
            java.util.function.Function<T, Color> color, java.util.function.Function<T, String> label,
            java.util.function.Function<T, Character> symbol) {
        return new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                var swatch = new javafx.scene.shape.Rectangle(14, 14, color.apply(item));
                swatch.setStroke(Color.web("#00000055"));
                setGraphic(swatch);
                setText(label.apply(item) + "  ('" + symbol.apply(item) + "')");
            }
        };
    }

    private HBox statusBar() {
        status.setPadding(new Insets(6, 12, 6, 12));
        return new HBox(status);
    }

    // ---- Document lifecycle -------------------------------------------------------

    private void setDocument(MapDocument newDocument) {
        document = newDocument;
        currentCellSymbol = document.cellTypes().get(0).symbol();
        currentZoneSymbol = document.zoneTypes().get(0).symbol();
        zoneMirrorPartner.clear(); // symbols are per-map; a new/loaded map starts unpaired
        refreshPalette();
        afterGridChange();
    }

    /**
     * Rebuilds the palette lists from the document. Only paint-relevant changes go
     * through {@link #afterGridChange()} instead — refreshing the list on every stroke
     * would reset its selection highlight for no reason, since painting never adds or
     * removes a palette entry.
     */
    private void refreshPalette() {
        cellList.getItems().setAll(document.cellTypes());
        zoneList.getItems().setAll(document.zoneTypes());
        selectCellSymbol(currentCellSymbol);
        selectZoneSymbol(currentZoneSymbol);
    }

    /** Refreshes everything a grid edit (paint, undo/redo, resize) can affect. */
    private void afterGridChange() {
        undoButton.setDisable(!document.canUndo());
        redoButton.setDisable(!document.canRedo());
        updateTitle();
        render();
    }

    private void newMap() {
        if (!confirmDiscard()) {
            return;
        }
        var mapId = new TextField("untitled");
        var width = new Spinner<Integer>(1, 500, 32);
        var height = new Spinner<Integer>(1, 500, 32);
        var cellSize = new Spinner<Integer>(1, 256, 32);
        for (Spinner<Integer> spinner : List.of(width, height, cellSize)) {
            spinner.setEditable(true);
        }
        var grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, new Label("Map ID"), mapId);
        grid.addRow(1, new Label("Width (cells)"), width);
        grid.addRow(2, new Label("Height (cells)"), height);
        grid.addRow(3, new Label("Cell size (game units)"), cellSize);

        var dialog = new Dialog<ButtonType>();
        dialog.setTitle("New map");
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        var okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.addEventFilter(ActionEvent.ACTION, event -> {
            if (mapId.getText().isBlank()) {
                new Alert(AlertType.ERROR, "Map ID must not be blank.").showAndWait();
                event.consume();
            }
        });
        dialog.showAndWait().ifPresent(button -> {
            if (button == ButtonType.OK) {
                setDocument(new MapDocument(mapId.getText(), spinnerValue(cellSize), spinnerValue(width), spinnerValue(height)));
                currentPath = null;
                dirty = false;
                updateTitle();
            }
        });
    }

    /**
     * Grows or shrinks the current document's grid in place ({@link MapDocument#resize}
     * already existed as a model operation — this is the first UI hook for it). Existing
     * content is anchored at the top-left and clipped/extended from there; newly exposed
     * cells are filled with whatever the two combo boxes pick. One undo step.
     */
    private void resizeCanvas() {
        var width = new Spinner<Integer>(1, 500, document.width());
        var height = new Spinner<Integer>(1, 500, document.height());
        width.setEditable(true);
        height.setEditable(true);

        var fillCell = new ComboBox<CellType>();
        fillCell.getItems().addAll(document.cellTypes());
        fillCell.setConverter(new StringConverter<>() {
            @Override
            public String toString(CellType type) {
                return type == null ? "" : type.name();
            }

            @Override
            public CellType fromString(String string) {
                throw new UnsupportedOperationException("not editable");
            }
        });
        fillCell.getSelectionModel().select(
                document.cellTypes().contains(CellType.DEFAULT_OPEN) ? CellType.DEFAULT_OPEN : document.cellTypes().get(0));

        var fillZone = new ComboBox<ZoneType>();
        fillZone.getItems().addAll(document.zoneTypes());
        fillZone.setConverter(new StringConverter<>() {
            @Override
            public String toString(ZoneType type) {
                return type == null ? "" : zoneLabel(type);
            }

            @Override
            public ZoneType fromString(String string) {
                throw new UnsupportedOperationException("not editable");
            }
        });
        fillZone.getSelectionModel().select(
                document.zoneTypes().contains(ZoneType.NONE) ? ZoneType.NONE : document.zoneTypes().get(0));

        var grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, new Label("Width (cells)"), width);
        grid.addRow(1, new Label("Height (cells)"), height);
        grid.addRow(2, new Label("Fill new cells with"), fillCell);
        grid.addRow(3, new Label("Fill new zones with"), fillZone);

        var dialog = new Dialog<ButtonType>();
        dialog.setTitle("Resize canvas");
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.showAndWait().ifPresent(button -> {
            if (button == ButtonType.OK) {
                document.resize(spinnerValue(width), spinnerValue(height), fillCell.getValue().symbol(), fillZone.getValue().symbol());
                dirty = true;
                afterGridChange();
            }
        });
    }

    private void openMap() {
        if (!confirmDiscard()) {
            return;
        }
        var chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Map JSON", "*.json"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        try {
            setDocument(MapDocumentIo.load(file.toPath()));
            currentPath = file.toPath();
            dirty = false;
            updateTitle();
        } catch (RuntimeException error) {
            new Alert(AlertType.ERROR, "Could not open " + file.getName() + ":\n" + error.getMessage()).showAndWait();
        }
    }

    private void saveMap() {
        if (currentPath == null) {
            saveMapAs();
            return;
        }
        try {
            MapDocumentIo.save(document, currentPath);
            dirty = false;
            updateTitle();
            status.setText("Saved " + currentPath.getFileName());
        } catch (RuntimeException error) {
            new Alert(AlertType.ERROR, "Could not save:\n" + error.getMessage()).showAndWait();
        }
    }

    private void saveMapAs() {
        var chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Map JSON", "*.json"));
        chooser.setInitialFileName(document.mapId() + ".json");
        File file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        currentPath = file.toPath();
        saveMap();
    }

    /**
     * Validates the current document two ways: does it load through the real
     * {@link GridMapLoader} at all, and — if so — does it have the spawn/site geometry
     * {@code batch.Scenario} requires by exact zone name (T_SPAWN/CT_SPAWN need 5+
     * walkable cells, A_SITE/B_SITE need at least one; the same numbers Scenario's own
     * constructor checks, duplicated here rather than depending on all of {@code batch}
     * from a map-drawing tool for two integers). A map can pass the first check and fail
     * the second — e.g. it loads fine, but nobody's painted A_SITE onto anything yet.
     */
    private void validateNow() {
        try {
            GridMap map = MapDocumentIo.toGridMap(document);
            List<String> problems = new ArrayList<>();
            checkRequiredZone(map, ZoneType.T_SPAWN, 5, problems);
            checkRequiredZone(map, ZoneType.CT_SPAWN, 5, problems);
            checkRequiredZone(map, ZoneType.A_SITE, 1, problems);
            checkRequiredZone(map, ZoneType.B_SITE, 1, problems);
            if (problems.isEmpty()) {
                new Alert(AlertType.INFORMATION,
                        "Valid — loads cleanly through GridMapLoader, with a usable T_SPAWN, CT_SPAWN, A_SITE and B_SITE.")
                        .showAndWait();
            } else {
                new Alert(AlertType.WARNING,
                        "Loads cleanly through GridMapLoader, but a batch Scenario would reject it:\n" + String.join("\n", problems))
                        .showAndWait();
            }
        } catch (RuntimeException error) {
            new Alert(AlertType.ERROR, "Invalid:\n" + error.getMessage()).showAndWait();
        }
    }

    private void checkRequiredZone(GridMap map, ZoneType zoneType, int minimumWalkableCells, List<String> problems) {
        int actual = map.walkableCellsInZone(new ZoneId(zoneType.zoneName())).size();
        if (actual < minimumWalkableCells) {
            problems.add("- " + zoneType.zoneName() + ": needs " + minimumWalkableCells + "+ walkable cell(s), has " + actual);
        }
    }

    private void importBackgroundImage() {
        var chooser = new FileChooser();
        chooser.setTitle("Import background image (e.g. a radar screenshot)");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        // The single-String-URL constructor loads synchronously, so isError() is
        // reliable immediately - no need to poll getProgress().
        Image image = new Image(file.toURI().toString());
        if (image.isError()) {
            new Alert(AlertType.ERROR, "Could not load " + file.getName() + ":\n" + image.getException()
                    + "\n\nJavaFX has no built-in WebP decoder - convert to PNG or JPEG first if that's the format.")
                    .showAndWait();
            return;
        }
        backgroundImage = image;
        backgroundScale.getValueFactory().setValue(1.0);
        backgroundOffsetX.getValueFactory().setValue(0.0);
        backgroundOffsetY.getValueFactory().setValue(0.0);
        showBackground.setSelected(true);
        render();
    }

    private boolean confirmDiscard() {
        if (!dirty) {
            return true;
        }
        var confirm = new Alert(AlertType.CONFIRMATION, "Discard unsaved changes?", ButtonType.OK, ButtonType.CANCEL);
        return confirm.showAndWait().filter(button -> button == ButtonType.OK).isPresent();
    }

    private void updateTitle() {
        String name = currentPath != null ? currentPath.getFileName().toString() : "untitled";
        stage.setTitle("CS Match Engine · Map Editor · " + name + (dirty ? " *" : ""));
    }

    // ---- Palette editing ------------------------------------------------------------

    private void addCellType() {
        var name = new TextField("New type");
        var walkable = new CheckBox("Walkable");
        walkable.setSelected(true);
        var blocksSight = new CheckBox("Blocks sight");
        var cover = new CheckBox("Cover");
        var grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, new Label("Name"), name);
        grid.add(walkable, 0, 1, 2, 1);
        grid.add(blocksSight, 0, 2, 2, 1);
        grid.add(cover, 0, 3, 2, 1);

        var dialog = new Dialog<ButtonType>();
        dialog.setTitle("New cell type");
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.showAndWait().ifPresent(button -> {
            if (button == ButtonType.OK) {
                currentCellSymbol = document.addCellType(
                        name.getText(), walkable.isSelected(), blocksSight.isSelected(), cover.isSelected());
                dirty = true;
                refreshPalette();
                afterGridChange();
            }
        });
    }

    private void removeCellType() {
        CellType selected = cellList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            document.removeCellType(selected.symbol());
            dirty = true;
            if (currentCellSymbol == selected.symbol()) {
                currentCellSymbol = document.cellTypes().get(0).symbol();
            }
            refreshPalette();
            afterGridChange();
        } catch (IllegalStateException error) {
            new Alert(AlertType.ERROR, error.getMessage()).showAndWait();
        }
    }

    private void addZoneType() {
        var dialog = new TextInputDialog();
        dialog.setTitle("New zone type");
        dialog.setHeaderText(null);
        dialog.setContentText("Zone name (e.g. A_SITE):");
        dialog.showAndWait().ifPresent(name -> {
            if (name.isBlank()) {
                return;
            }
            currentZoneSymbol = document.addZoneType(name);
            dirty = true;
            refreshPalette();
            afterGridChange();
        });
    }

    private void removeZoneType() {
        ZoneType selected = zoneList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            document.removeZoneType(selected.symbol());
            dirty = true;
            if (currentZoneSymbol == selected.symbol()) {
                currentZoneSymbol = document.zoneTypes().get(0).symbol();
            }
            // Drop any mirror pairing that named this now-freed symbol - a later "Add…"
            // can reassign the character to an unrelated zone, and a stale pairing would
            // silently mirror onto it.
            zoneMirrorPartner.values().remove(selected.symbol());
            zoneMirrorPartner.remove(selected.symbol());
            refreshPalette();
            afterGridChange();
        } catch (IllegalStateException error) {
            new Alert(AlertType.ERROR, error.getMessage()).showAndWait();
        }
    }

    private void selectCellSymbol(char symbol) {
        for (CellType type : cellList.getItems()) {
            if (type.symbol() == symbol) {
                cellList.getSelectionModel().select(type);
                return;
            }
        }
    }

    private void selectZoneSymbol(char symbol) {
        for (ZoneType type : zoneList.getItems()) {
            if (type.symbol() == symbol) {
                zoneList.getSelectionModel().select(type);
                return;
            }
        }
    }

    // ---- Painting -------------------------------------------------------------------

    private void handlePress(MouseEvent event) {
        int[] cell = cellAt(event);
        if (cell == null) {
            return;
        }
        if (event.getButton() == MouseButton.SECONDARY) {
            pick(cell[0], cell[1]);
            return;
        }
        strokeStartX = cell[0];
        strokeStartY = cell[1];
        if (brush == Brush.FREEHAND) {
            document.beginStroke();
            paintCurrent(cell[0], cell[1]);
            lastPaintedX = cell[0];
            lastPaintedY = cell[1];
            dirty = true;
            afterGridChange();
        } else {
            rectPreviewX = cell[0];
            rectPreviewY = cell[1];
            render();
        }
    }

    private void handleDrag(MouseEvent event) {
        int[] cell = clampedCellAt(event);
        if (brush == Brush.FREEHAND && strokeStartX != null) {
            if (cell[0] != lastPaintedX || cell[1] != lastPaintedY) {
                paintCurrent(cell[0], cell[1]);
                lastPaintedX = cell[0];
                lastPaintedY = cell[1];
                dirty = true;
                render();
            }
        } else if (brush == Brush.RECTANGLE && strokeStartX != null) {
            rectPreviewX = cell[0];
            rectPreviewY = cell[1];
            render();
        }
        updateStatus(event);
    }

    private void handleRelease(MouseEvent event) {
        if (brush == Brush.RECTANGLE && strokeStartX != null && rectPreviewX != null) {
            fillRectWithMirror(strokeStartX, strokeStartY, rectPreviewX, rectPreviewY);
            dirty = true;
        }
        strokeStartX = null;
        strokeStartY = null;
        rectPreviewX = null;
        rectPreviewY = null;
        lastPaintedX = Integer.MIN_VALUE;
        lastPaintedY = Integer.MIN_VALUE;
        afterGridChange();
    }

    private void paintCurrent(int x, int y) {
        char symbol = tool == Tool.CELL ? currentCellSymbol : currentZoneSymbol;
        paintOne(x, y, symbol);
        if (symmetry != Symmetry.NONE) {
            int[] mirror = mirrorOf(x, y);
            if (mirror[0] != x || mirror[1] != y) { // skip a cell sitting on the axis itself
                paintOne(mirror[0], mirror[1], tool == Tool.ZONE ? mirroredZoneSymbol(symbol) : symbol);
            }
        }
    }

    /**
     * Fills a rectangle and, if {@link #symmetry} is active, its mirror image — both in
     * one undo step. Reimplements the rectangle-clamping {@link MapDocument#fillCellRect}
     * and {@link MapDocument#fillZoneRect} already do, rather than calling them twice,
     * so a symmetric rectangle undoes in a single press instead of two.
     *
     * @param x0 one corner's column
     * @param y0 one corner's row
     * @param x1 the opposite corner's column
     * @param y1 the opposite corner's row
     */
    private void fillRectWithMirror(int x0, int y0, int x1, int y1) {
        char symbol = tool == Tool.CELL ? currentCellSymbol : currentZoneSymbol;
        document.beginStroke();
        paintRect(x0, y0, x1, y1, symbol);
        if (symmetry != Symmetry.NONE) {
            int[] m0 = mirrorOf(x0, y0);
            int[] m1 = mirrorOf(x1, y1);
            paintRect(m0[0], m0[1], m1[0], m1[1], tool == Tool.ZONE ? mirroredZoneSymbol(symbol) : symbol);
        }
    }

    private void paintRect(int x0, int y0, int x1, int y1, char symbol) {
        int fromX = Math.max(0, Math.min(x0, x1));
        int toX = Math.min(document.width() - 1, Math.max(x0, x1));
        int fromY = Math.max(0, Math.min(y0, y1));
        int toY = Math.min(document.height() - 1, Math.max(y0, y1));
        for (int y = fromY; y <= toY; y++) {
            for (int x = fromX; x <= toX; x++) {
                paintOne(x, y, symbol);
            }
        }
    }

    private void paintOne(int x, int y, char symbol) {
        if (tool == Tool.CELL) {
            document.paintCell(x, y, symbol);
        } else {
            document.paintZone(x, y, symbol);
        }
    }

    /**
     * Maps a grid cell to the cell {@link #symmetry} mirrors it onto.
     *
     * @param x the column to mirror
     * @param y the row to mirror
     * @return {@code {mirroredX, mirroredY}} — equal to {@code {x, y}} when
     *         {@link #symmetry} is {@link Symmetry#NONE}, or when the cell sits exactly
     *         on the mirror axis
     */
    private int[] mirrorOf(int x, int y) {
        int mirroredX = symmetry == Symmetry.LEFT_RIGHT || symmetry == Symmetry.POINT_180
                ? document.width() - 1 - x : x;
        int mirroredY = symmetry == Symmetry.TOP_BOTTOM || symmetry == Symmetry.POINT_180
                ? document.height() - 1 - y : y;
        return new int[] {mirroredX, mirroredY};
    }

    /**
     * Looks up which zone symbol a mirrored zone-paint should use, per
     * {@link #zoneMirrorPartner}, e.g. {@code T_SPAWN}'s mirror is {@code CT_SPAWN}.
     * Defaults to {@code symbol} itself when no explicit pairing was configured.
     *
     * @param symbol the zone symbol being painted at the source cell
     * @return the zone symbol to paint at the mirrored cell
     */
    private char mirroredZoneSymbol(char symbol) {
        return zoneMirrorPartner.getOrDefault(symbol, symbol);
    }

    private void pick(int x, int y) {
        if (tool == Tool.CELL) {
            selectCellSymbol(document.cellAt(x, y));
        } else {
            selectZoneSymbol(document.zoneAt(x, y));
        }
    }

    private int[] cellAt(MouseEvent event) {
        double cellSize = zoom.getValue();
        int x = (int) (event.getX() / cellSize);
        int y = (int) (event.getY() / cellSize);
        if (x < 0 || x >= document.width() || y < 0 || y >= document.height()) {
            return null;
        }
        return new int[] {x, y};
    }

    private int[] clampedCellAt(MouseEvent event) {
        double cellSize = zoom.getValue();
        int x = clamp((int) (event.getX() / cellSize), 0, document.width() - 1);
        int y = clamp((int) (event.getY() / cellSize), 0, document.height() - 1);
        return new int[] {x, y};
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ---- Rendering --------------------------------------------------------------------

    private void render() {
        double cell = zoom.getValue();
        canvas.setWidth(document.width() * cell);
        canvas.setHeight(document.height() * cell);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());

        if (showBackground.isSelected() && backgroundImage != null) {
            g.save();
            g.setGlobalAlpha(backgroundOpacity.getValue());
            double scale = backgroundScale.getValue();
            g.drawImage(backgroundImage, backgroundOffsetX.getValue(), backgroundOffsetY.getValue(),
                    backgroundImage.getWidth() * scale, backgroundImage.getHeight() * scale);
            g.restore();
        }

        boolean zoneMode = tool == Tool.ZONE;
        Map<Character, Color> cellColors = paletteColors(document.cellTypes(), CellType::symbol, this::colorForCellType);
        Map<Character, Color> zoneColors = paletteColors(document.zoneTypes(), ZoneType::symbol, this::colorForZoneType);
        for (int y = 0; y < document.height(); y++) {
            for (int x = 0; x < document.width(); x++) {
                // Cells are always the base layer, even in zone mode: without it,
                // switching to "paint zones" on a map you've already walled in shows a
                // blank canvas with no reference for where those walls were. Zone mode
                // then blends the (semi-transparent) zone color on top, so walls stay
                // visible as a silhouette under the zone tint instead of disappearing.
                g.setFill(cellColors.get(document.cellAt(x, y)));
                g.fillRect(x * cell, y * cell, cell, cell);
                if (zoneMode) {
                    g.setFill(zoneColors.get(document.zoneAt(x, y)));
                    g.fillRect(x * cell, y * cell, cell, cell);
                }
                g.setStroke(Color.web("#ffffff", 0.10));
                g.strokeRect(x * cell, y * cell, cell, cell);
            }
        }

        if (brush == Brush.RECTANGLE && strokeStartX != null && rectPreviewX != null) {
            int x0 = Math.min(strokeStartX, rectPreviewX);
            int x1 = Math.max(strokeStartX, rectPreviewX);
            int y0 = Math.min(strokeStartY, rectPreviewY);
            int y1 = Math.max(strokeStartY, rectPreviewY);
            g.setStroke(Color.WHITE);
            g.setLineWidth(2);
            g.strokeRect(x0 * cell, y0 * cell, (x1 - x0 + 1) * cell, (y1 - y0 + 1) * cell);
        }

        drawSymmetryAxes(g, cell);
    }

    /** Draws a dashed guide line along whichever axis {@link #symmetry} mirrors across. */
    private void drawSymmetryAxes(GraphicsContext g, double cell) {
        if (symmetry == Symmetry.NONE) {
            return;
        }
        g.save();
        g.setStroke(Color.web("#ffcc00cc"));
        g.setLineWidth(1.5);
        g.setLineDashes(8, 6);
        if (symmetry == Symmetry.LEFT_RIGHT || symmetry == Symmetry.POINT_180) {
            double x = document.width() / 2.0 * cell;
            g.strokeLine(x, 0, x, canvas.getHeight());
        }
        if (symmetry == Symmetry.TOP_BOTTOM || symmetry == Symmetry.POINT_180) {
            double y = document.height() / 2.0 * cell;
            g.strokeLine(0, y, canvas.getWidth(), y);
        }
        g.restore();
    }

    private <T> Map<Character, Color> paletteColors(
            List<T> items, java.util.function.Function<T, Character> symbol, java.util.function.Function<T, Color> color) {
        Map<Character, Color> colors = new LinkedHashMap<>();
        for (T item : items) {
            colors.put(symbol.apply(item), color.apply(item));
        }
        return colors;
    }

    private Color colorForCellType(CellType type) {
        if (type.walkable() && !type.blocksSight() && !type.cover()) {
            return Color.color(0, 0, 0, 0.03); // fully open floor - stay nearly transparent
        }
        int index = document.cellTypes().indexOf(type);
        return type.walkable()
                ? Color.hsb((index * 67) % 360, 0.55, 0.55, 0.55)
                : Color.hsb((index * 67) % 360, 0.15, 0.20, 0.85);
    }

    private Color colorForZoneType(ZoneType type) {
        if (type.zoneName() == null) {
            return Color.color(0, 0, 0, 0.03);
        }
        int index = document.zoneTypes().indexOf(type);
        return Color.hsb((index * 53) % 360, 0.5, 0.55, 0.5);
    }

    private String zoneLabel(ZoneType type) {
        return type.zoneName() == null ? "(no zone)" : type.zoneName();
    }

    private void updateStatus(MouseEvent event) {
        int[] cell = cellAt(event);
        updateStatus(cell);
    }

    private void updateStatus() {
        updateStatus((int[]) null);
    }

    private void updateStatus(int[] cell) {
        String position = cell == null ? "outside grid" : "(" + cell[0] + ", " + cell[1] + ")";
        String brushInfo = tool == Tool.CELL
                ? "Cell brush: '" + currentCellSymbol + "' (" + document.cellType(currentCellSymbol).name() + ")"
                : "Zone brush: '" + currentZoneSymbol + "' (" + zoneLabel(document.zoneType(currentZoneSymbol)) + ")";
        status.setText(String.format(
                "%s · %dx%d cells, cellSize=%d · %s%s · right-click to pick",
                position, document.width(), document.height(), document.cellSize(), brushInfo, symmetrySuffix()));
    }

    private String symmetrySuffix() {
        return switch (symmetry) {
            case NONE -> "";
            case LEFT_RIGHT -> " · symmetry: mirror ↔";
            case TOP_BOTTOM -> " · symmetry: mirror ↕";
            case POINT_180 -> " · symmetry: point (180°)";
        };
    }

    /**
     * Opens a dialog to configure, per zone type, which zone symbol a mirrored paint
     * uses ({@link #zoneMirrorPartner}) — e.g. pairing {@code T_SPAWN} with
     * {@code CT_SPAWN} so painting one spawn under symmetry lays down the other, not a
     * second copy of itself. Any zone left on "(itself)" mirrors to its own symbol,
     * right for zones like MID that straddle the axis under one name. Saving a pairing
     * sets it in both directions, so configuring either side of a pair is enough.
     */
    private void configureSymmetryPairs() {
        List<ZoneType> zones = document.zoneTypes();
        Map<Character, ComboBox<ZoneType>> combos = new LinkedHashMap<>();
        var grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        int row = 0;
        for (ZoneType zone : zones) {
            var combo = new ComboBox<ZoneType>();
            combo.getItems().addAll(zones);
            combo.setConverter(new StringConverter<>() {
                @Override
                public String toString(ZoneType type) {
                    return type == null ? "" : zoneLabel(type);
                }

                @Override
                public ZoneType fromString(String string) {
                    throw new UnsupportedOperationException("not editable");
                }
            });
            combo.getSelectionModel().select(document.zoneType(mirroredZoneSymbol(zone.symbol())));
            combos.put(zone.symbol(), combo);
            grid.addRow(row++, new Label(zoneLabel(zone) + " mirrors to"), combo);
        }

        var dialog = new Dialog<ButtonType>();
        dialog.setTitle("Symmetry pairs");
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.showAndWait().ifPresent(button -> {
            if (button != ButtonType.OK) {
                return;
            }
            for (Map.Entry<Character, ComboBox<ZoneType>> entry : combos.entrySet()) {
                char self = entry.getKey();
                char partner = entry.getValue().getValue().symbol();
                zoneMirrorPartner.put(self, partner);
                zoneMirrorPartner.put(partner, self);
            }
        });
    }

    private static int spinnerValue(Spinner<Integer> spinner) {
        try {
            return Integer.parseInt(spinner.getEditor().getText());
        } catch (NumberFormatException error) {
            return spinner.getValue();
        }
    }

    // ---- Test-only hooks --------------------------------------------------------------
    // Package-private: only MapEditorSmokeCheck uses these, to mutate/inspect state
    // without simulating raw mouse events through the JavaFX event pipeline.

    /** @return the document currently open in the editor */
    MapDocument document() {
        return document;
    }

    /** Re-runs the same refresh a real paint/undo/redo action triggers. */
    void afterGridChangeForTest() {
        afterGridChange();
    }

    /** Sets the active symmetry mode without going through the toolbar's radio buttons. */
    void setSymmetryForTest(Symmetry symmetry) {
        this.symmetry = symmetry;
    }

    /** Sets which tool (cell/zone) painting affects, without clicking the toolbar. */
    void setZoneToolForTest() {
        this.tool = Tool.ZONE;
    }

    /** Registers a mirror pairing directly, without opening the "Symmetry Pairs…" dialog. */
    void pairZonesForTest(char a, char b) {
        zoneMirrorPartner.put(a, b);
        zoneMirrorPartner.put(b, a);
    }

    /** @return the cell symbol {@link #paintCurrent} would paint right now */
    char currentCellSymbolForTest() {
        return currentCellSymbol;
    }

    /** Sets which zone symbol {@link #paintCurrent} paints, without clicking the palette. */
    void setCurrentZoneSymbolForTest(char symbol) {
        this.currentZoneSymbol = symbol;
    }

    /** Exercises one freehand paint (with mirroring, if active) without a real mouse event. */
    void paintCurrentForTest(int x, int y) {
        paintCurrent(x, y);
    }

    /** Exercises one rectangle fill (with mirroring, if active) without a real mouse event. */
    void fillRectWithMirrorForTest(int x0, int y0, int x1, int y1) {
        fillRectWithMirror(x0, y0, x1, y1);
    }
}
