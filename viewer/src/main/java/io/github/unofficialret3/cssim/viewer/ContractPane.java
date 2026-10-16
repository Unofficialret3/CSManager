package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.contracts.CoachCandidate;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Own contracts: wages, end weeks, two-week expiry warnings, the repair guide for missing starters and the coach. It owns no rules. */
final class ContractPane extends VBox {
    private final ManagerHost host;
    private final TextArea contracts=new TextArea(),warnings=new TextArea();
    private final Label reserve=new Label(),coach=new Label(),reject=new Label();
    private final ComboBox<String> candidate=new ComboBox<>();
    private final TextField wage=new TextField("750,00"),weeks=new TextField("8");

    /** Builds the pane.
     * @param host window services
     */
    ContractPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        contracts.setId("contracts-list");warnings.setId("contracts-warnings");reserve.setId("contracts-reserve");coach.setId("contracts-coach");reject.setId("contracts-reject");reject.setWrapText(true);reject.setStyle("-fx-text-fill: #f3ae82;");
        contracts.setEditable(false);warnings.setEditable(false);contracts.setPrefRowCount(11);warnings.setPrefRowCount(5);warnings.setWrapText(true);
        candidate.setId("contracts-candidate");candidate.getItems().setAll(CoachCandidate.catalog().stream().map(CoachCandidate::id).toList());candidate.setValue(candidate.getItems().getFirst());
        wage.setId("contracts-wage");weeks.setId("contracts-weeks");
        var hire=new Button("Hire coach");hire.setId("contracts-hire");
        hire.setOnAction(e->host.run(()->{try {host.controller().signCoach(candidate.getValue(),euros(wage.getText()),Integer.parseInt(weeks.getText().trim()));reject.setText("");host.changed();} catch(RuntimeException f) {reject.setText("Coach rejected: "+f.getMessage());throw f;}}));
        var release=new Button("Release coach (no refund)");release.setId("contracts-release");release.setOnAction(e->host.run(()->{host.controller().releaseCoach();reject.setText("");host.changed();}));
        getChildren().addAll(new Label("Roster actions needed"),warnings,new Label("Own contracts — soonest end first"),contracts,reserve,coach,
            new HBox(8,new Label("Coach"),candidate,new Label("Wage €/week"),wage,new Label("Weeks"),weeks,hire,release),reject,
            new Label("Coaches only help development while their paid contract is effective. Release ends future wages at once; the week already booked is not refunded and there is no severance in this version."));
        refresh();
    }
    /** Parses euros with up to two decimals into cents. */
    static long euros(String text) {
        var t=text.trim().replace(".","").replace(',','.');var parts=t.split("\\.");
        if(t.isEmpty()||parts.length>2||parts.length==2&&parts[1].length()>2||t.startsWith("-"))throw new IllegalArgumentException("Enter a non-negative euro amount: "+text);
        return Math.addExact(Math.multiplyExact(Long.parseLong(parts[0]),100L),parts.length==2?Long.parseLong((parts[1]+"0").substring(0,2)):0L);
    }
    /** Re-renders from the controller. */
    void refresh() {
        var c=host.controller();if(c.state().controlledClub().isEmpty())return;var v=c.contracts();var sb=new StringBuilder();
        for(var r:v.contracts())sb.append(r.name()).append(r.inLineup()?" [lineup]":" [bench]").append("  ").append(ManagerHost.money(r.weeklyCents())).append("/week  weeks ").append(r.startWeek()).append('–').append(r.endWeek()-1).append(r.entitled()?"  ("+r.weeksLeft()+" left)":"  (not effective now)").append('\n');
        contracts.setText(sb.length()==0?"No contracts.":sb.toString());
        var all=new java.util.ArrayList<>(v.rosterIssues());all.addAll(v.warnings());warnings.setText(all.isEmpty()?"Nothing to do.":String.join("\n",all));
        reserve.setText("Liquidity reserve through week "+v.reserveThroughWeek()+": "+ManagerHost.money(v.reserveCents())+" (the same figure every offer is accepted against; income is never counted)");
        coach.setText(v.sponsor().map(x->"Sponsor: "+ManagerHost.money(x.weeklyCents())+"/week, weeks "+x.startWeek()+"–"+(x.endWeek()-1)+" (income does not count in the reserve). ").orElse("No sponsor. ")+v.coach().map(x->"Coach "+x.coachId()+": "+ManagerHost.money(x.weeklyCents())+"/week, weeks "+x.startWeek()+"–"+(x.endWeek()-1)).orElse("No coach — development has no coaching bonus."));
    }
}
