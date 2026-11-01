package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.view.SeriesReportView;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.util.*;

/** The match report of one finished series: result, both scoreboards and the veto. */
final class SeriesDialog {
    /** Statics only. */
    private SeriesDialog() { }
    /** Shows the report.
     * @param owner owner window, may be null
     * @param report the report
     * @param openPlayer called when a player row is double-clicked
     */
    static void show(Window owner,SeriesReportView report,java.util.function.Consumer<io.github.unofficialret3.cssim.manager.world.CareerPlayerId> openPlayer) {
        var dialog=new Dialog<ButtonType>();dialog.setTitle("Match report");if(owner!=null&&owner.getScene()!=null)dialog.initOwner(owner);dialog.getDialogPane().setId("series-dialog");dialog.getDialogPane().getStylesheets().add(Ui.css());
        var score=Ui.row(Ui.label(report.nameA(),"big"),Ui.label(report.mapsA()+" : "+report.mapsB(),"big"),Ui.label(report.nameB(),"big"));
        var winner=report.winner().equals(report.clubA())?report.nameA():report.nameB();
        var box=new VBox(12,score,Ui.label(report.tournament()+(report.week()>0?" · season "+report.season()+", week "+report.week():"")+" · winner: "+winner,"muted"),board(report.nameA(),report.teamA(),openPlayer),board(report.nameB(),report.teamB(),openPlayer));
        var veto=new VBox(4);
        if(report.veto().isEmpty())veto.getChildren().add(Ui.label(report.vetoNote().isEmpty()?"No veto recorded.":report.vetoNote(),"muted"));else for(var v:report.veto())veto.getChildren().add(Ui.label("• "+v,""));
        box.getChildren().add(Ui.card("Map veto and sides",veto));box.setPadding(new Insets(12));box.setPrefWidth(700);
        var scroll=new ScrollPane(box);scroll.setFitToWidth(true);scroll.setPrefViewportHeight(640);dialog.getDialogPane().setContent(scroll);dialog.getDialogPane().getButtonTypes().add(new ButtonType("Close",ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.show();
    }
    private static VBox board(String team,List<SeriesReportView.Row> rows,java.util.function.Consumer<io.github.unofficialret3.cssim.manager.world.CareerPlayerId> openPlayer) {
        var t=Ui.<SeriesReportView.Row>table("No statistics");
        Ui.col(t,"Player",170,SeriesReportView.Row::name);Ui.col(t,"K",50,r->Integer.toString(r.kills()));Ui.col(t,"D",50,r->Integer.toString(r.deaths()));Ui.col(t,"A",50,r->Integer.toString(r.assists()));
        Ui.col(t,"ADR",70,r->Double.isNaN(r.adr())?"–":String.format(Locale.ROOT,"%.1f",r.adr()));Ui.col(t,"Clutch",70,r->r.clutches()+"/"+r.clutchTries());Ui.col(t,"Rating",70,r->Double.isNaN(r.rating())?"–":String.format(Locale.ROOT,"%.2f",r.rating()));
        t.getItems().setAll(rows);t.setPrefHeight(30*rows.size()+36);t.setMinHeight(30*rows.size()+36);t.setMaxHeight(30*rows.size()+36);
        t.setRowFactory(x->{ var row=new TableRow<SeriesReportView.Row>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&!row.isEmpty())openPlayer.accept(row.getItem().player());});return row; });
        return new VBox(6,Ui.label(team.toUpperCase(),"card-title"),t);
    }
}
