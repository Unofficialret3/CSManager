package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.view.DevelopmentView;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Existing weekly planning screen with effective targets and read-only development history. */
final class TrainingPane extends VBox {
    private final ManagerHost host;
    private final Map<TrainingAllocation.Category,Spinner<Integer>> spinners=new LinkedHashMap<>();
    private final List<PlayerControls> players=new ArrayList<>();
    private final Label week=new Label(),slots=new Label(),reject=new Label();
    private final Label note=new Label("Map knowledge affects inference and utility target selection. Enemy arrival-time estimation is not implemented. Load and morale affect training only. TACTICS has no development effect and cannot be booked. Recovery removes load; each unused slot also regenerates load.");
    private final GridPane targets=new GridPane();
    private final TextArea history=new TextArea();
    private final Button save=new Button("Fix plan for this week");
    private final Label reason=new Label();
    private String lastKey="";
    private boolean loading;

    /** Internal per-player controls keep UI drafts separate from official state. */
    private static final class PlayerControls {
        private final CareerPlayerId player;
        private final ComboBox<AttributeKey> attribute=new ComboBox<>();
        private final ComboBox<DispositionAxis> axis=new ComboBox<>();
        private final TextField preference=new TextField("0");
        private final ComboBox<String> map=new ComboBox<>();
        /** Internal row initialization uses only this player's defaults and loaded maps. */
        private PlayerControls(CareerPlayerId player,List<String> maps) {
            this.player=player;attribute.getItems().setAll(AttributeKey.values());attribute.setValue(AttributeKey.AIM);
            axis.getItems().setAll(DispositionAxis.values());axis.setValue(DispositionAxis.AGGRESSION);map.getItems().setAll(maps);map.setValue(maps.getFirst());
            attribute.setId("training-attribute-"+player.value());axis.setId("training-axis-"+player.value());preference.setId("training-target-"+player.value());map.setId("training-map-"+player.value());
            preference.setPrefColumnCount(5);
        }
    }
    /** Builds the existing training pane with explicit target editors.
     * @param host window services
     */
    TrainingPane(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));note.setWrapText(true);note.setId("training-note");reject.setId("training-reject");reject.setWrapText(true);
        week.setId("training-week");slots.setId("training-slots");targets.setId("training-targets");targets.setHgap(8);targets.setVgap(6);history.setId("training-history");history.setEditable(false);history.setPrefRowCount(14);
        var row=new FlowPane(8,8);
        for(var c:TrainingAllocation.Category.values()) {var sp=new Spinner<Integer>(0,TrainingPlan.MAX_SLOTS,0);sp.setId("training-"+c.name());sp.setPrefWidth(70);spinners.put(c,sp);row.getChildren().addAll(new Label(c.name()),sp);sp.valueProperty().addListener((o,a,b)->{if(!loading)updateAvailability();});}
        save.setId("training-save");save.setOnAction(e->host.run(()->{
            try {var list=new ArrayList<TrainingAllocation>();for(var en:spinners.entrySet())if(en.getValue().getValue()>0)list.add(new TrainingAllocation(en.getKey(),en.getValue().getValue()));
                var s=host.controller().state();var plan=new TrainingPlan(s.week(),list);var chosen=new ArrayList<TrainingTarget>();
                for(var p:players) {
                    if(plan.slotsFor(TrainingAllocation.Category.ATTRIBUTE)>0)chosen.add(new AttributeTarget(p.player,p.attribute.getValue()));
                    if(plan.slotsFor(TrainingAllocation.Category.DISPOSITION)>0)chosen.add(new DispositionTarget(p.player,p.axis.getValue(),Double.parseDouble(p.preference.getText().trim().replace(',','.'))));
                    if(plan.slotsFor(TrainingAllocation.Category.MAP_KNOWLEDGE)>0)chosen.add(new MapTarget(p.player,p.map.getValue()));
                }
                host.controller().setTrainingOrder(new WeeklyTrainingOrder(s.controlledClub().orElseThrow(),s.absoluteWeek(),plan,chosen));reject.setText("");host.changed();
            } catch(RuntimeException failure) {reject.setText("Training rejected: "+failure.getMessage());throw failure;}
        }));
        var targetScroll=new ScrollPane(targets);targetScroll.setFitToWidth(true);targetScroll.setPrefViewportHeight(260);targetScroll.setMinViewportHeight(260);
        var instructions=new Label("Five club-wide slots; one target per player in each booked category. Preference targets: -1 to +1. Freeze: first series of the week.");instructions.setWrapText(true);
        targetScroll.setPrefViewportHeight(260);note.setMinHeight(Region.USE_PREF_SIZE);history.setPrefRowCount(16);note.getStyleClass().add("muted");week.getStyleClass().add("strong");slots.getStyleClass().add("muted");reject.getStyleClass().add("tone-bad");instructions.getStyleClass().add("muted");
        reason.setId("training-reason");reason.setWrapText(true);reason.setMinHeight(Region.USE_PREF_SIZE);
        getChildren().addAll(Ui.title("Training"),Ui.card("Weekly plan",reason,week,instructions,row,slots),Ui.card("Targets per player",targetScroll,Ui.row(save),reject),Ui.card("Plans and development history",history),note);
        refresh();
    }
    /** Internal draft availability follows the controller freeze and booked categories. */
    private void updateAvailability() {
        boolean editable=host.controller().trainingEditable();
        var st=host.controller().state();
        if(editable) { reason.setText("You can plan this week's training now. It is fixed when your first series of the week begins.");reason.getStyleClass().removeAll("tone-warn","tone-bad");reason.getStyleClass().add("tone-good"); }
        else {
            reason.setText(st.controlledClub().isEmpty()?"No club is controlled."
                :st.trainingFrozen()?"This week's training is fixed: the first series of the week has begun. You can plan again next week."
                :st.isBreakWeek()?"Transfer break: there are no series this week, so nothing is trained and nothing can be planned. Training starts in the first week with series."
                :st.phase()==io.github.unofficialret3.cssim.manager.season.SeasonPhase.TOURNAMENT_REPORT?"This week is over. Open the next week to plan its training."
                :"Training can only be planned while a week's series are still pending.");
            reason.getStyleClass().removeAll("tone-good","tone-bad");reason.getStyleClass().add("tone-warn");
        }int total=spinners.values().stream().mapToInt(Spinner::getValue).sum();
        slots.setText("Booked: "+total+" / 5; recovery: "+spinners.get(TrainingAllocation.Category.RECOVERY).getValue()+"; unused: "+Math.max(0,5-total)+(total>5?" — reduce allocation before saving":""));
        for(var entry:spinners.entrySet())entry.getValue().setDisable(!editable||entry.getKey()==TrainingAllocation.Category.TACTICS);
        save.setDisable(!editable);
        for(var p:players) {p.attribute.setDisable(!editable||spinners.get(TrainingAllocation.Category.ATTRIBUTE).getValue()==0);boolean disposition=!editable||spinners.get(TrainingAllocation.Category.DISPOSITION).getValue()==0;p.axis.setDisable(disposition);p.preference.setDisable(disposition);p.map.setDisable(!editable||spinners.get(TrainingAllocation.Category.MAP_KNOWLEDGE).getValue()==0);}
    }
    /** Re-renders accepted planning and history; frozen targets remain visible. */
    void refresh() {
        var s=host.controller().state();
        var key=s.absoluteWeek()+"|"+s.trainingFrozen()+"|"+s.development().reports().size()+"|"+s.trainingPlans().size()+"|"+s.controlledClub()+"|"+s.trainingOrders().stream().filter(o->o.absoluteWeek()==s.absoluteWeek()).map(o->o.club().value()+o.allocation().total()+o.targets().size()).toList()+"|"+s.world().club(s.controlledClub().orElse(s.world().clubs().getFirst().id())).registeredRoster();
        if(key.equals(lastKey)&&!players.isEmpty()) { updateAvailability();return; }
        lastKey=key;
        week.setText("Season "+s.seasonIndex()+" · week "+s.week()+" (career week "+s.absoluteWeek()+")"+(s.trainingFrozen()?" — training frozen":""));loading=true;
        var order=s.trainingOrders().stream().filter(o->o.absoluteWeek()==s.absoluteWeek()&&s.controlledClub().equals(Optional.of(o.club()))).findFirst();
        var plan=order.map(WeeklyTrainingOrder::allocation).orElseGet(()->s.trainingPlan(s.week()).orElse(TrainingPlan.empty(s.week())));
        for(var c:spinners.keySet())spinners.get(c).getValueFactory().setValue(c==TrainingAllocation.Category.TACTICS?0:plan.slotsFor(c));
        players.clear();targets.getChildren().clear();String[] headings={"Own player","Attribute","Preference axis","Target","Map knowledge"};for(int i=0;i<headings.length;i++)targets.add(new Label(headings[i]),i,0);
        if(s.controlledClub().isPresent()) {int row=1;for(var id:s.world().club(s.controlledClub().orElseThrow()).registeredRoster().stream().sorted().toList()) {
            var p=new PlayerControls(id,s.mapIds());players.add(p);
            for(var t:order.map(WeeklyTrainingOrder::targets).orElse(List.of()))if(t.player().equals(id))switch(t) {case AttributeTarget a->p.attribute.setValue(a.attribute());case DispositionTarget d->{p.axis.setValue(d.axis());p.preference.setText(Double.toString(d.target()));}case MapTarget m->p.map.setValue(m.mapId());}
            targets.add(new Label(s.world().player(id).name()),0,row);targets.add(p.attribute,1,row);targets.add(p.axis,2,row);targets.add(p.preference,3,row);targets.add(p.map,4,row++);
        }}
        var sb=new StringBuilder();for(var p:s.trainingPlans())sb.append("Legacy/accepted plan week ").append(p.week()).append(": ").append(p.allocations()).append('\n');
        if(s.controlledClub().isPresent())sb.append(history(host.controller().development()));else sb.append("No controlled club: exact development is unavailable.");
        history.setText(sb.toString());loading=false;updateAvailability();
    }
    /** Internal renderer is shared by roster and training so reasons remain visible in both screens. */
    static String history(DevelopmentView v) {
        var sb=new StringBuilder();if(v.weeks().isEmpty())sb.append("No week settled yet.\n");
        for(var w:v.weeks()) {
            sb.append("Season ").append(w.seasonIndex()).append(" · week ").append(w.weekInSeason()).append(" (career week ").append(w.absoluteWeek()).append(")\n");
            for(var p:w.players()) {
                sb.append(p.name()).append(" — ").append(p.allocation().allocations()).append("; unused ").append(5-p.allocation().total()).append("; ").append(p.seriesPlayed()).append(" official series; ").append(p.wins()).append(" wins / ").append(p.losses()).append(" losses\n");
                for(var t:p.targets())sb.append("  Target: ").append(switch(t){case AttributeTarget a->a.attribute().name();case DispositionTarget d->d.axis()+" → "+number(d.target());case MapTarget m->"map "+m.mapId();}).append('\n');
                for(var a:p.attributes())sb.append("  ").append(a.attribute()).append(": ").append(number(a.before())).append(" → ").append(number(a.after())).append(" | training +").append(number(a.training())).append("; practice +").append(number(a.practice())).append("; age decline -").append(number(a.decline())).append(a.training()==0&&a.practice()==0?"; zero progress: 0":"").append('\n');
                sb.append("  Preferences: ").append(preferences(p.before())).append(" → ").append(preferences(p.after())).append(p.dispositionZeroProgress()?"; coaching zero progress: 0":"").append('\n');
                sb.append("  Load ").append(number(p.before().load())).append(" → ").append(number(p.after().load())).append("; morale ").append(number(p.before().morale())).append(" → ").append(number(p.after().morale())).append('\n');
                for(int i=0;i<v.mapIds().size();i++)sb.append("  ").append(v.mapIds().get(i)).append(" knowledge ").append(number(p.before().mapKnowledge().get(i))).append(" → ").append(number(p.after().mapKnowledge().get(i))).append('\n');
            }
        }
        return sb.toString();
    }
    /** Internal presentation rounding never changes domain values. */
    static String number(double value) {return String.format(Locale.ROOT,"%.4f",value);}
    /** Internal visible preference formatting serves both projections. */
    static String preferences(DevelopmentView.Values v) {var d=v.disposition();return "aggression "+number(d.aggression())+", independence "+number(d.independence())+", utility "+number(d.utilityFocus());}
}
