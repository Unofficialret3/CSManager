package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.view.BracketView;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** A tournament drawn as columns of series: the group table on the left, then play-in, quarterfinals, semifinals and the final. The human club's rows are highlighted and a winner is bold. */
final class BracketPane extends HBox {
    /** Builds the picture.
     * @param view the tournament
     * @param openSeries called with the fixture when a finished series box is clicked
     */
    BracketPane(BracketView view,java.util.function.Consumer<io.github.unofficialret3.cssim.manager.tournament.FixtureId> openSeries) {
        super(18);setAlignment(Pos.CENTER_LEFT);setPadding(new Insets(4));
        if(!view.group().isEmpty()) {
            var box=new VBox(3);box.getChildren().add(Ui.label(view.groupName().toUpperCase(),"card-title"));
            for(var l:view.group()) {
                var row=new HBox(8,Ui.label(l.club(),l.you()?"strong":""),Ui.grow(),Ui.label(l.wins()+"–"+l.losses(),"muted"));row.setPadding(new Insets(2,8,2,8));row.setMinWidth(190);row.setMaxWidth(190);
                if(l.you())row.setStyle("-fx-background-color: rgba(74,163,255,0.22); -fx-background-radius: 5;");box.getChildren().add(row);
            }
            getChildren().add(box);
        }
        int index=0;
        for(var round:view.rounds()) {
            var column=new VBox(10*(1<<Math.min(index,3)));column.setAlignment(Pos.CENTER);column.getChildren().add(Ui.label(round.name().toUpperCase(),"card-title"));
            for(var slot:round.slots())column.getChildren().add(slotBox(slot,openSeries));
            getChildren().add(column);index++;
        }
        if(view.rounds().isEmpty()&&view.group().isEmpty())getChildren().add(Ui.label("The bracket appears when the first series are drawn.","muted"));
        view.champion().ifPresent(c->getChildren().add(new VBox(4,Ui.label("CHAMPION","card-title"),Ui.label("🏆 "+c,"strong"))));
    }
    private static Node slotBox(BracketView.Slot s,java.util.function.Consumer<io.github.unofficialret3.cssim.manager.tournament.FixtureId> open) {
        var box=new VBox(1,team(s.a(),s.aYou(),s.winner().filter(s.a()::equals).isPresent(),s),team(s.b(),s.bYou(),s.winner().filter(s.b()::equals).isPresent(),s));
        box.setMinWidth(168);box.setMaxWidth(168);box.setStyle("-fx-background-color: #18222f; -fx-border-color: #2e3f54; -fx-border-radius: 6; -fx-background-radius: 6;");
        if(s.winner().isPresent()) { box.setCursor(javafx.scene.Cursor.HAND);box.setOnMouseClicked(e->open.accept(s.fixture())); }
        return box;
    }
    private static Node team(String name,boolean you,boolean won,BracketView.Slot s) {
        var label=Ui.label(name,won?"strong":(name.equals("tbd")?"muted":""));var row=new HBox(6,label,Ui.grow(),Ui.label(won&&!s.score().isEmpty()?s.score():"","muted"));row.setPadding(new Insets(3,8,3,8));
        if(you)row.setStyle("-fx-background-color: rgba(74,163,255,0.22); -fx-background-radius: 5;");return row;
    }
}
