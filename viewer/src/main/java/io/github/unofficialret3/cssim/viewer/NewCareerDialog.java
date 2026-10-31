package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.util.*;

/** The start of a career: world seed, the club to manage (with rank, tier and squad rating) and the developer-money switch. */
final class NewCareerDialog {
    /** What the player chose.
     * @param seed world seed
     * @param club managed club
     * @param dev whether marked developer money is allowed
     */
    record Choice(long seed,ClubId club,boolean dev) { }
    /** One club in the list.
     * @param rank starting rank
     * @param club club
     * @param name club name
     * @param tier tier name or empty
     * @param points start points
     * @param squad mean skill of the five starters
     */
    private record Line(int rank,ClubId club,String name,String tier,int points,long squad) { }
    /** Statics only. */
    private NewCareerDialog() { }
    /** Shows the dialog.
     * @param owner owner window or null
     * @param rules rule card of the world
     * @return the choice, empty if cancelled
     */
    static Optional<Choice> show(Window owner,PrototypeRules rules) {
        var seed=new TextField("42");seed.setId("new-seed");seed.setPrefColumnCount(10);
        var dev=new CheckBox("Developer mode: allow marked cheat money");dev.setId("new-dev");
        var table=Ui.<Line>table("Enter a numeric seed");table.setId("new-club");
        Ui.col(table,"Rank",60,l->Integer.toString(l.rank()));Ui.col(table,"Club",230,Line::name);Ui.col(table,"Tier",90,Line::tier);Ui.col(table,"Points",80,l->Integer.toString(l.points()));Ui.col(table,"Squad rating",110,l->Long.toString(l.squad()));
        table.setPrefHeight(420);
        var hint=Ui.label("Higher-ranked clubs are stronger and richer but face more pressure; lower tiers have more room to climb.","muted");
        var lastSeed=new String[1];
        Runnable reload=()-> {
            String text=seed.getText().trim();if(text.equals(lastSeed[0]))return;
            var keep=table.getSelectionModel().getSelectedItem();
            try {
                var initial=SeasonState.initial(Long.parseLong(seed.getText().trim()),rules,Optional.empty());var world=initial.world();var rows=new ArrayList<Line>();int i=0;
                for(var e:initial.ranking().ordered()) {
                    var club=world.club(e.club());double sum=0;for(var id:club.activeRoster()) { var a=world.player(id).attributes();sum+=(a.aim()+a.rifling()+a.awping()+a.reaction()+a.gameSense()+a.consistency()+a.communication()+a.discipline()+a.leadership()+a.composure())/10; }
                    rows.add(new Line(i+1,e.club(),club.name(),rules.largeWorld()?Tiers.name(i/rules.world().orElseThrow().tierSize()):"",e.rating(),Math.round(sum/Math.max(1,club.activeRoster().size())))); i++;
                }
                table.getItems().setAll(rows);lastSeed[0]=text;
                var again=keep==null?null:rows.stream().filter(l->l.club().equals(keep.club())).findFirst().orElse(null);
                table.getSelectionModel().select(again!=null?again:rows.get(rules.largeWorld()?Math.min(24,rows.size()-1):0));
            } catch(RuntimeException ignored) { table.getItems().clear();lastSeed[0]=null; }
        };
        seed.setOnAction(e->reload.run());seed.focusedProperty().addListener((o,a,focused)->{if(!focused)reload.run();});reload.run();
        var dialog=new Dialog<ButtonType>();dialog.setTitle("New career");if(owner!=null&&owner.getScene()!=null)dialog.initOwner(owner);dialog.getDialogPane().setId("new-season-dialog");
        var box=new VBox(12,Ui.title("New career"),Ui.label("The world seed fixes every player, club and random draw: the same seed always starts the same world.","muted"),Ui.row(Ui.label("World seed","muted"),seed),Ui.label("Choose your club","strong"),table,hint,dev);
        box.setPadding(new Insets(16));box.setPrefWidth(640);dialog.getDialogPane().setContent(box);dialog.getDialogPane().getStylesheets().add(Ui.css());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK,ButtonType.CANCEL);
        var ok=(Button)dialog.getDialogPane().lookupButton(ButtonType.OK);ok.setText("Start career");ok.getStyleClass().add("primary");
        ok.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        var answer=dialog.showAndWait();if(answer.isEmpty()||answer.get()!=ButtonType.OK)return Optional.empty();
        var sel=table.getSelectionModel().getSelectedItem();if(sel==null)return Optional.empty();
        return Optional.of(new Choice(Long.parseLong(seed.getText().trim()),sel.club(),dev.isSelected()));
    }
}
