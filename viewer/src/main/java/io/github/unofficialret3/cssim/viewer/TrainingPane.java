package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.training.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Weekly training planning and history. The plan is stored but has no development effect before Step 3. */
final class TrainingPane extends VBox {
    private final ManagerHost host;
    private final Map<TrainingAllocation.Category,Spinner<Integer>> spinners=new LinkedHashMap<>();
    private final Label note=new Label("Development effect follows in Step 3: today training is only planned and recorded; it does not change any player."),week=new Label();
    private final TextArea history=new TextArea();

    /** Builds the pane.
     * @param host window services
     */
    TrainingPane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));note.setWrapText(true);note.setId("training-note");history.setId("training-history");history.setEditable(false);
        var row=new HBox(8);
        for(var c:TrainingAllocation.Category.values()) { var sp=new Spinner<Integer>(0,TrainingPlan.MAX_SLOTS,0);sp.setId("training-"+c.name());sp.setPrefWidth(70);spinners.put(c,sp);row.getChildren().addAll(new Label(c.name()),sp); }
        var save=new Button("Fix plan for this week");save.setId("training-save");
        save.setOnAction(e->host.run(()->{
            var list=new ArrayList<TrainingAllocation>();for(var en:spinners.entrySet())if(en.getValue().getValue()>0)list.add(new TrainingAllocation(en.getKey(),en.getValue().getValue()));
            host.controller().setTraining(new TrainingPlan(host.controller().state().week(),list));host.changed();
        }));
        getChildren().addAll(week,new Label("Up to "+TrainingPlan.MAX_SLOTS+" slots per week. The plan can be changed until the first series of the week starts."),row,save,note,new Label("History"),history);
        refresh();
    }
    /** Re-renders from the controller. */
    void refresh() {
        var s=host.controller().state();week.setText("Week "+s.week());
        if(s.trainingPlan(s.week()).isPresent())for(var c:spinners.keySet())spinners.get(c).getValueFactory().setValue(s.trainingPlan(s.week()).get().slotsFor(c));
        var sb=new StringBuilder();for(var p:s.trainingPlans())sb.append("Week ").append(p.week()).append(": ").append(p.allocations().isEmpty()?"no training":p.allocations().stream().map(a->a.category()+" ×"+a.slots()).reduce((a,b)->a+", "+b).orElse("")).append('\n');
        history.setText(sb.toString());
    }
}
