package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.view.HqView;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** The headquarters training facility: levels, prices, the effect on development and the upgrade button. */
final class HqPane extends VBox {
    private final ManagerHost host;
    private final Label header=new Label();
    private final Label effect=new Label();
    private final Button upgrade=new Button("Build next level");
    private final ListView<HqView.LevelRow> levels=new ListView<>();

    /** Builds the pane.
     * @param host window services
     */
    HqPane(ManagerHost host) {
        super(8);this.host=host;setPadding(new Insets(12));
        header.setId("hq-header");effect.setId("hq-effect");upgrade.setId("hq-upgrade");levels.setId("hq-levels");VBox.setVgrow(levels,Priority.ALWAYS);
        levels.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(HqView.LevelRow r,boolean empty) { super.updateItem(r,empty);setText(empty||r==null?null:(r.built()?"✔ ":"   ")+"Level "+r.level()+"  —  "+r.costCents()/100+" €  —  +"+r.qualityBonus()+" training quality (≈ +"+String.format("%.1f",r.xpBonusPercent())+" % development gain)"); } });
        upgrade.setOnAction(e->host.run(()->{host.controller().upgradeHq();host.changed();}));
        getChildren().addAll(header,effect,new Label("Levels"),levels,upgrade);refresh();
    }
    /** Re-renders from the controller. */
    void refresh() {
        var v=host.controller().hq();
        if(!v.available()) { header.setText("The headquarters belong to the large world.");effect.setText("");upgrade.setDisable(true);levels.getItems().clear();return; }
        header.setText("Level "+v.level()+" of "+v.maxLevel()+" · cash "+v.cashCents()/100+" €"+v.nextCostCents().map(c->" · next level "+c/100+" €").orElse(" · highest level"));
        effect.setText("Effect: your whole squad trains with +"+v.qualityBonus()+" coaching quality (≈ +"+String.format("%.1f",v.xpBonusPercent())+" % development gain), on top of a hired coach. No effect on matches themselves.");
        upgrade.setDisable(v.nextCostCents().isEmpty());levels.getItems().setAll(v.levels());
    }
}
