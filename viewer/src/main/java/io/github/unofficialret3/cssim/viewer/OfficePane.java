package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.finance.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Office: cash, the three planning pots, upcoming payments, loans and the debt decision. It owns no money rules. */
final class OfficePane extends VBox {
    private final ManagerHost host;
    private final Label cash=new Label(),warnings=new Label(),debt=new Label();
    private final TextField transfers=new TextField(),salaries=new TextField(),operations=new TextField();
    private final TextArea upcoming=new TextArea(),loans=new TextArea();
    private final Button apply=new Button("Apply allocation"),accept=new Button("Accept loan"),decline=new Button("Decline loan (game over)"),dev=new Button("Dev: +1.000,00 €");

    /** Builds the pane.
     * @param host window services
     */
    OfficePane(ManagerHost host) {
        super(10);this.host=host;setPadding(new Insets(12));
        cash.setId("office-cash");warnings.setId("office-warnings");warnings.setWrapText(true);debt.setId("office-debt");debt.setWrapText(true);
        transfers.setId("office-transfers");salaries.setId("office-salaries");operations.setId("office-operations");
        upcoming.setId("office-upcoming");loans.setId("office-loans");upcoming.setEditable(false);loans.setEditable(false);upcoming.setPrefRowCount(6);loans.setPrefRowCount(3);
        apply.setId("office-apply");accept.setId("office-accept");decline.setId("office-decline");dev.setId("office-dev");
        apply.setOnAction(e->host.run(()->{
            host.controller().reallocate(new BudgetAllocation(cents(transfers),cents(salaries),cents(operations)));host.changed();
        }));
        accept.setOnAction(e->host.run(()->{host.controller().acceptLoan();host.changed();}));
        decline.setOnAction(e->host.run(()->{host.controller().declineLoan();host.changed();}));
        dev.setOnAction(e->host.run(()->{host.controller().devGrant(100_000);host.changed();}));
        getChildren().addAll(cash,new Label("Planning pots in euros (must add up to the cash; moving money is not spending it)"),new HBox(8,new Label("Transfers"),transfers,new Label("Salaries"),salaries,new Label("Operations"),operations,apply),
            warnings,new Label("Payments due when the next week opens"),upcoming,new Label("Open loans"),loans,debt,new HBox(8,accept,decline),dev);
        refresh();
    }
    /** Parses a euro amount with up to two decimals into exact cents. */
    private static long cents(TextField field) {
        var text=field.getText().trim().replace(".","").replace(',','.');var parts=text.split("\\.");
        if(text.isEmpty()||parts.length>2||parts.length==2&&parts[1].length()>2||text.startsWith("-"))throw new IllegalArgumentException("Enter a non-negative euro amount: "+field.getText());
        return Math.addExact(Math.multiplyExact(Long.parseLong(parts[0]),100L),parts.length==2?Long.parseLong((parts[1]+"0").substring(0,2)):0L);
    }
    /** Explains the open debt decision, including the exact offer terms. */
    private static String debtText(DebtDecision x) {
        var offer=x.offer().map(o->"Bank offer "+o.id()+": receive "+ManagerHost.money(o.payout())+", repay "+ManagerHost.money(o.repayment())+" in week "+o.dueWeek()+". The world is paused until you decide.").orElse("");
        return "DEBT: cash is "+ManagerHost.money(x.shortfall()).replace(" €","")+" € below zero. "+offer;
    }
    /** Re-renders from the controller. */
    void refresh() {
        var c=host.controller();var state=c.state();
        if(state.controlledClub().isEmpty()) { cash.setText("No club selected");return; }
        var view=c.office();cash.setText("Cash: "+ManagerHost.money(view.cash())+"   (after next week's payments: "+ManagerHost.money(view.projectedCash())+")");
        if(!transfers.isFocused()&&!salaries.isFocused()&&!operations.isFocused()) {
            transfers.setText(ManagerHost.money(view.allocation().transfers()).replace(" €",""));salaries.setText(ManagerHost.money(view.allocation().salaries()).replace(" €",""));operations.setText(ManagerHost.money(view.allocation().operations()).replace(" €",""));
        }
        warnings.setText(String.join("\n",view.warnings())+"\nLiquidity reserve through week "+view.reserveThroughWeek()+": "+ManagerHost.money(view.reserveCents())+" — the same figure offers and hires are accepted against.");
        upcoming.setText(view.upcoming().isEmpty()?"Nothing due.":view.upcoming().stream().map(e->e.memo()+"  "+ManagerHost.money(e.amount())).reduce((a,b)->a+"\n"+b).orElse(""));
        loans.setText(view.openLoans().isEmpty()?"None.":view.openLoans().stream().map(l->l.id()+": owe "+ManagerHost.money(l.repayment())+" in week "+l.dueWeek()+" (received "+ManagerHost.money(l.payout())+")").reduce((a,b)->a+"\n"+b).orElse(""));
        var d=view.debt();
        debt.setText(d.map(OfficePane::debtText).orElse(state.finance().gameOver().map(g->"GAME OVER: "+g).orElse("")));
        boolean open=d.isPresent();accept.setDisable(!open);decline.setDisable(!open);accept.setVisible(open);decline.setVisible(open);
        apply.setDisable(view.cash()<0||state.phase()==io.github.unofficialret3.cssim.manager.season.SeasonPhase.MATCH_RUNNING);
        dev.setVisible(state.finance().devMode());dev.setManaged(state.finance().devMode());
    }
}
