package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** The club's money: cash, the three planning pots with an allocation editor, payments due, loans and the debt decision. */
final class FinancesPage extends VBox implements Page {
    private final ManagerHost host;
    private final Ui.Kpi cash=Ui.kpi("CASH"),after=Ui.kpi("AFTER NEXT WEEK"),reserve=Ui.kpi("LIQUIDITY RESERVE"),due=Ui.kpi("DUE NEXT WEEK");
    private final TextField transfers=new TextField(),salaries=new TextField(),operations=new TextField();
    private final Label sumCheck=Ui.label("","muted"),warnings=Ui.label("","tone-warn"),debtText=Ui.label("","strong"),reserveText=Ui.label("","muted");
    private final HBox potBar=new HBox();
    private final TableView<LedgerEntry> upcoming=Ui.table("Nothing is due.");
    private final TableView<Loan> loans=Ui.table("No loans.");
    private final Button apply=Ui.primary("Apply allocation"),even=Ui.button("Split evenly"),accept=Ui.primary("Accept loan"),decline=Ui.button("Decline loan (ends the career)","danger"),dev=Ui.button("Dev: +1.000,00 €");
    private final VBox debtCard=Ui.card("Debt decision");
    private int attention;

    /** Builds the page.
     * @param host window services
     */
    FinancesPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));
        transfers.setId("office-transfers");salaries.setId("office-salaries");operations.setId("office-operations");apply.setId("office-apply");accept.setId("office-accept");decline.setId("office-decline");dev.setId("office-dev");
        upcoming.setId("office-upcoming");loans.setId("office-loans");warnings.setId("office-warnings");debtText.setId("office-debt");
        warnings.setWrapText(true);debtText.setWrapText(true);reserveText.setWrapText(true);
        for(var f:java.util.List.of(transfers,salaries,operations))f.textProperty().addListener((o,a,b)->check());
        apply.setOnAction(e->host.run(()->{host.controller().reallocate(new BudgetAllocation(Ui.euros(transfers.getText()),Ui.euros(salaries.getText()),Ui.euros(operations.getText())));host.changed();}));
        even.setOnAction(e->{long total=host.controller().office().cash();long a=total/3,b=total/3;transfers.setText(plain(a));salaries.setText(plain(b));operations.setText(plain(total-a-b));});
        accept.setOnAction(e->host.run(()->{host.controller().acceptLoan();host.changed();}));decline.setOnAction(e->{var sure=new Alert(Alert.AlertType.CONFIRMATION,"Declining the loan ends your career. Continue?",ButtonType.YES,ButtonType.NO);sure.getDialogPane().getStylesheets().add(Ui.css());
            if(sure.showAndWait().filter(b->b==ButtonType.YES).isPresent())host.run(()->{host.controller().declineLoan();host.changed();}); });dev.setOnAction(e->host.run(()->{host.controller().devGrant(100_000);host.changed();}));
        Ui.col(upcoming,"What",340,LedgerEntry::memo);Ui.col(upcoming,"Amount",140,e->ManagerHost.money(e.amount()));upcoming.setPrefHeight(210);
        Ui.col(loans,"Loan",150,Loan::id);Ui.col(loans,"Received",130,l->ManagerHost.money(l.payout()));Ui.col(loans,"To repay",130,l->ManagerHost.money(l.repayment()));Ui.col(loans,"Due week",90,l->Integer.toString(l.dueWeek()));loans.setPrefHeight(110);
        potBar.setSpacing(2);
        var kpis=new HBox(14,tile(cash),tile(after),tile(due),tile(reserve));
        var pots=Ui.card("Planning pots",Ui.para("Split your cash into pots for transfers, salaries and operations (scouting, headquarters). Moving money between pots is not spending it; the three must add up to the cash.","muted"),
            Ui.row(Ui.label("Transfers","muted"),transfers,Ui.label("Salaries","muted"),salaries,Ui.label("Operations","muted"),operations),potBar,Ui.row(sumCheck,Ui.grow(),even,apply),dev);
        debtCard.getChildren().addAll(debtText,Ui.row(accept,decline));
        var left=new VBox(14,pots,Ui.card("Payments due when the next week opens",upcoming));var right=new VBox(14,Ui.card("Warnings and reserve",warnings,reserveText),Ui.card("Open loans",loans));
        HBox.setHgrow(left,Priority.ALWAYS);right.setPrefWidth(420);right.setMinWidth(380);
        getChildren().addAll(Ui.title("Finances"),kpis,debtCard,new HBox(14,left,right));
    }
    @Override public String key() { return "finances"; }
    @Override public String title() { return "Finances"; }
    @Override public Node node() { return this; }
    @Override public int attention() { return attention; }
    private static Node tile(Ui.Kpi k) { var c=Ui.card("",k);c.setPrefWidth(230);HBox.setHgrow(c,Priority.ALWAYS);return c; }
    private static String plain(long cents) { return ManagerHost.money(cents).replace(" €",""); }
    /** Shows whether the three pots add up to the cash and draws their shares. */
    private void check() {
        try {
            long t=Ui.euros(transfers.getText()),s=Ui.euros(salaries.getText()),o=Ui.euros(operations.getText()),cash=host.controller().office().cash();long diff=cash-(t+s+o);
            sumCheck.setText(diff==0?"✔ The pots add up to your cash.":(diff>0?"Still to assign: ":"Too much by: ")+ManagerHost.money(Math.abs(diff)));
            sumCheck.getStyleClass().removeAll("tone-good","tone-bad");sumCheck.getStyleClass().add(diff==0?"tone-good":"tone-bad");apply.setDisable(diff!=0);
            potBar.getChildren().clear();double total=Math.max(1,t+s+o);double w=520;
            for(var part:new Object[][]{{t,"accent"},{s,"warn"},{o,"good"}}) { var b=new Region();b.getStyleClass().addAll("bar-fg",(String)part[1]);b.setPrefSize(Math.max(2,w*((long)part[0])/total),10);potBar.getChildren().add(b); }
        } catch(RuntimeException e) { sumCheck.setText("Enter amounts in euros, e.g. 500.000,00");apply.setDisable(true); }
    }
    @Override public void refresh() {
        var c=host.controller();var state=c.state();attention=0;
        if(state.controlledClub().isEmpty()) { return; }
        var v=c.office();cash.set(ManagerHost.money(v.cash()),v.cash()<0?"bad":"");after.set(ManagerHost.money(v.projectedCash()),v.projectedCash()<0?"bad":"");due.set(ManagerHost.money(v.upcomingTotal()),"");reserve.set(ManagerHost.money(v.reserveCents()),v.cash()<v.reserveCents()?"warn":"");
        if(!transfers.isFocused()&&!salaries.isFocused()&&!operations.isFocused()) { transfers.setText(plain(v.allocation().transfers()));salaries.setText(plain(v.allocation().salaries()));operations.setText(plain(v.allocation().operations())); }
        check();apply.setDisable(apply.isDisable()||state.phase()==SeasonPhase.MATCH_RUNNING);
        warnings.setText(v.warnings().isEmpty()?"No warnings.":String.join("\n",v.warnings()));if(!v.warnings().isEmpty())attention++;
        reserveText.setText("Liquidity reserve through week "+v.reserveThroughWeek()+": "+ManagerHost.money(v.reserveCents())+" — every offer and hire is checked against it; income is never counted.");
        upcoming.getItems().setAll(v.upcoming());loans.getItems().setAll(v.openLoans());
        var d=v.debt();boolean open=d.isPresent();debtCard.setVisible(open||state.finance().gameOver().isPresent());debtCard.setManaged(debtCard.isVisible());
        debtText.setText(d.map(x->"Your cash is "+ManagerHost.money(x.shortfall())+" below zero."+x.offer().map(o->" The bank offers "+ManagerHost.money(o.payout())+" now against "+ManagerHost.money(o.repayment())+" in week "+o.dueWeek()+". The world is paused until you decide.").orElse("")).orElse(state.finance().gameOver().map(g->"GAME OVER: "+g).orElse("")));
        accept.setVisible(open);accept.setManaged(open);decline.setVisible(open);decline.setManaged(open);if(open)attention++;
        dev.setVisible(state.finance().devMode());dev.setManaged(state.finance().devMode());
    }
}
