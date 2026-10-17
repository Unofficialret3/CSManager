package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.tournament.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Calendar, official ranking, current bracket and the frozen Major seeding; read-only rendering. */
final class SeasonPane extends VBox {
    private final ManagerHost host;
    private final Label header=new Label();
    private final TextArea ranking=new TextArea(),bracket=new TextArea();

    /** Builds the pane.
     * @param host window services
     */
    SeasonPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        header.setId("season-header");ranking.setId("season-ranking");bracket.setId("season-bracket");ranking.setEditable(false);bracket.setEditable(false);ranking.setPrefRowCount(9);
        VBox.setVgrow(bracket,Priority.ALWAYS);
        getChildren().addAll(header,new Label("Official ranking (one rating event per finished BO series)"),ranking,new Label("Current tournament bracket"),bracket);refresh();
    }
    /** Names a fixture participant or a placeholder for a not yet decided slot. */
    private String name(Optional<io.github.unofficialret3.cssim.manager.world.ClubId> id) { return id.map(c->host.controller().state().world().club(c).name()).orElse("tbd"); }
    /** Re-renders from the controller. */
    void refresh() {
        var s=host.controller().state();var next=s.nextFixture();
        boolean large=s.rules().largeWorld();
        header.setText("Week "+s.week()+" of "+s.rules().weeks()+" — "+s.phase()+(!large&&s.currentTournament().major()?" — MAJOR (seeded by the ranking after week 3)":"")+next.map(f->" — next: "+name(f.clubA())+" vs "+name(f.clubB())).orElse(""));
        var sb=new StringBuilder();int i=1;for(var e:s.ranking().ordered()) {
            sb.append(i).append(". ").append(s.world().club(e.club()).name()).append("  ").append(e.rating());
            if(large)sb.append("  [").append(io.github.unofficialret3.cssim.manager.calendar.Tiers.name((i-1)/s.rules().world().orElseThrow().tierSize())).append(']');
            if(s.controlledClub().equals(Optional.of(e.club())))sb.append("   ◄ you");
            sb.append('\n');i++;
        }
        ranking.setText(sb.toString());
        if(large) {
            var week=new StringBuilder("Tournaments this week:\n");
            for(var t:s.weekTournaments()) { week.append("  ").append(io.github.unofficialret3.cssim.manager.view.TournamentView.of(s,t.id()).title()).append("  ").append(t.fixtures().stream().filter(f->f.winner().isPresent()).count()).append(" series played\n"); }
            if(s.weekTournaments().isEmpty())week.append("  none — ").append(s.isBreakWeek()?"transfer break":"no series due").append('\n');
            bracket.setText(week.toString());return;
        }
        var t=s.currentTournament();var bb=new StringBuilder("Seeding: ");for(var c:t.seeding())bb.append(s.world().club(c).name()).append(", ");bb.append('\n');
        for(Fixture f:t.fixtures())bb.append(f.id().value()).append(": ").append(name(f.clubA())).append(" vs ").append(name(f.clubB())).append(f.winner().map(w->"  → "+name(Optional.of(w))).orElse("")).append('\n');
        bracket.setText(bb.toString());
    }
}
