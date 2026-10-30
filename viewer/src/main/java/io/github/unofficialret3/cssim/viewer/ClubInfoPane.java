package io.github.unofficialret3.cssim.viewer;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** The next opponent's report and the board's goals for the running season. */
final class ClubInfoPane extends VBox {
    private final ManagerHost host;
    private final TextArea opponent=new TextArea();
    private final ListView<String> goals=new ListView<>();

    /** Builds the pane.
     * @param host window services
     */
    ClubInfoPane(ManagerHost host) {
        super(8);this.host=host;setPadding(new Insets(12));opponent.setId("opponent-report");goals.setId("board-goals");opponent.setEditable(false);VBox.setVgrow(opponent,Priority.ALWAYS);goals.setPrefHeight(130);
        getChildren().addAll(new Label("Board goals (informational)"),goals,new Label("Next opponent"),opponent);refresh();
    }
    /** Re-renders from the controller. */
    void refresh() {
        if(host.controller().state().controlledClub().isEmpty()) { goals.getItems().clear();opponent.setText("No club is controlled.");return; }
        var g=host.controller().boardGoals();goals.getItems().setAll(g.goals().stream().map(x->"["+x.status()+"] "+x.text()+" — "+x.current()).toList());
        var r=host.controller().opponentReport();
        if(r.isEmpty()) { opponent.setText("No series is due at the moment.");return; }
        var v=r.get();var sb=new StringBuilder(v.name()).append("  rank ").append(v.rank()).append(" · ").append(v.points()).append(" points").append(v.tier().map(t->" · "+t).orElse("")).append("\nCaller: ").append(v.caller()).append("\nHead-to-head (you): ").append(v.wins()).append(" won, ").append(v.losses()).append(" lost\n\nForm (newest first)\n");
        v.form().forEach(f->sb.append("  ").append(f.won()?"W ":"L ").append(f.own()).append(':').append(f.other()).append(" vs ").append(f.against().value()).append('\n'));
        sb.append("\nRoster (scouting estimates)\n");
        v.roster().forEach(p->{ sb.append("  ").append(p.name()).append(", ").append(p.age()).append(" years");var a=p.attributes().getFirst();sb.append("  ").append(a.attribute()).append(' ').append(Math.round(a.low())).append('–').append(Math.round(a.high())).append('\n'); });
        opponent.setText(sb.toString());
    }
}
