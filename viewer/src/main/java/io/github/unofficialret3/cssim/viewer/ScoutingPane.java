package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.view.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** The scouting department: level, running orders and what is known about scouted players. Orders are given in the Transfers tab's player ids via the field below. */
final class ScoutingPane extends VBox {
    private final ManagerHost host;
    private final Label header=new Label();
    private final Button upgrade=new Button("Upgrade department");
    private final TextField playerId=new TextField();
    private final Button order=new Button("Order scouting");
    private final Button cancel=new Button("Cancel selected order");
    private final ListView<ScoutingView.OrderRow> orders=new ListView<>();
    private final ListView<ScoutingView.ReportRow> reports=new ListView<>();

    /** Builds the pane.
     * @param host window services
     */
    ScoutingPane(ManagerHost host) {
        super(8);this.host=host;setPadding(new Insets(12));
        header.setId("scouting-header");upgrade.setId("scouting-upgrade");playerId.setId("scouting-player");playerId.setPromptText("player id (career id)");order.setId("scouting-order");cancel.setId("scouting-cancel");orders.setId("scouting-orders");reports.setId("scouting-reports");
        orders.setPrefHeight(120);VBox.setVgrow(reports,Priority.ALWAYS);
        orders.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(ScoutingView.OrderRow r,boolean empty) { super.updateItem(r,empty);setText(empty||r==null?null:r.name()+" ["+r.player().value()+"]  week "+r.weeksDone()+"  ±"+r.margin()+" → ±"+r.nextMargin()+r.club().map(c->"  @ "+c.value()).orElse("  (free agent)")); } });
        reports.setCellFactory(l->new ListCell<>() { @Override protected void updateItem(ScoutingView.ReportRow r,boolean empty) { super.updateItem(r,empty);setText(empty||r==null?null:r.name()+"  ±"+r.margin()+(r.complete()?"  (finished)":"")+"  — week "+r.week()); } });
        upgrade.setOnAction(e->host.run(()->{host.controller().upgradeScouting();host.changed();}));
        order.setOnAction(e->host.run(()->{host.controller().orderScouting(new io.github.unofficialret3.cssim.manager.world.CareerPlayerId(playerId.getText().trim()));host.changed();}));
        cancel.setOnAction(e->{var o=orders.getSelectionModel().getSelectedItem();if(o!=null)host.run(()->{host.controller().cancelScouting(o.player());host.changed();});});
        getChildren().addAll(header,upgrade,new HBox(8,playerId,order),new Label("Running orders"),orders,cancel,new Label("Known players"),reports);refresh();
    }
    /** Re-renders from the controller. */
    void refresh() {
        var v=host.controller().scouting();
        if(!v.available()) { header.setText("Scouting belongs to the large world.");upgrade.setDisable(true);order.setDisable(true);cancel.setDisable(true);orders.getItems().clear();reports.getItems().clear();return; }
        header.setText("Level "+v.level()+" of "+v.maxLevel()+" · "+v.orders().size()+" of "+v.capacity()+" orders · an order costs "+v.orderCostCents()/100+" € · cash "+v.cashCents()/100+" €"+v.nextLevelCostCents().map(c->" · next level "+c/100+" €").orElse(" · highest level"));
        upgrade.setDisable(v.nextLevelCostCents().isEmpty());order.setDisable(false);cancel.setDisable(false);
        orders.getItems().setAll(v.orders());reports.getItems().setAll(v.reports());
    }
}
