package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** The squad: the five starters in match order, the bench, skills, contracts and development of the selected player, and lineup editing. */
final class SquadPage extends VBox implements Page {
    private static final String[] NAMES={"Aim","Rifling","AWPing","Reaction","Game sense","Consistency","Communication","Discipline","Leadership","Composure"};
    private final ManagerHost host;
    private final TableView<Row> table=Ui.table("No squad");
    private final VBox detail=new VBox(8);
    private final Label dirtyHint=Ui.label("","tone-warn");
    private final Button up=Ui.button("Move up"),down=Ui.button("Move down"),caller=Ui.button("Make caller"),swap=Ui.button("Swap…"),sell=Ui.button("Sell…"),apply=Ui.primary("Apply lineup"),reset=Ui.button("Reset");
    private final List<CareerPlayerId> order=new ArrayList<>(),bench=new ArrayList<>();
    private CareerPlayerId igl;
    private boolean dirty,loading;

    /** One table row.
     * @param id player
     * @param slot 1..5 or 0 for the bench
     * @param line roster data
     * @param contract contract data, if any
     * @param caller whether the caller
     */
    private record Row(CareerPlayerId id,int slot,RosterView.Line line,Optional<ContractView.Row> contract,boolean caller) {
        double overall() { var a=line.attributes();return (a.aim()+a.rifling()+a.awping()+a.reaction()+a.gameSense()+a.consistency()+a.communication()+a.discipline()+a.leadership()+a.composure())/10; }
    }

    /** Builds the page.
     * @param host window services
     */
    SquadPage(ManagerHost host) {
        super(14);this.host=host;getStyleClass().add("page");setPadding(new Insets(16));
        table.setId("squad-table");
        Ui.col(table,"Slot",62,r->r.slot()==0?"Bench":Integer.toString(r.slot()));Ui.col(table,"Player",160,r->r.line().name()+(r.caller()?"  ★":""));Ui.col(table,"Age",50,r->Integer.toString(r.line().age()));
        for(int i=0;i<6;i++) { final int k=i;Ui.col(table,new String[]{"Aim","Rifle","AWP","React","Sense","Comm"}[i],58,r->Integer.toString(Math.round((float)attr(r.line().attributes(),new int[]{0,1,2,3,4,6}[k])))); }
        Ui.col(table,"OVR",58,r->Long.toString(Math.round(r.overall())));Ui.col(table,"Pot.",78,r->{var p=host.controller().profile(r.id());return Math.round(p.potentialLow())+"–"+Math.round(p.potentialHigh());});
        Ui.col(table,"Wage / week",120,r->r.contract().map(c->ManagerHost.money(c.weeklyCents())).orElse("—"));Ui.col(table,"Contract",95,r->r.contract().map(c->c.weeksLeft()+" wks").orElse("—"));
        Ui.col(table,"Status",110,r->r.line().entitled()?"":"no contract");
        table.getSelectionModel().selectedItemProperty().addListener((o,a,b)->{if(!loading){showDetail(b);buttons();}});
        Ui.onDoubleClick(table,r->host.openPlayer(r.id()));
        up.setOnAction(e->move(-1));down.setOnAction(e->move(1));caller.setOnAction(e->{var r=table.getSelectionModel().getSelectedItem();if(r!=null&&r.slot()>0){igl=r.id();markDirty();rebuild(r.id());}});
        swap.setOnAction(e->swapDialog());
        sell.setId("squad-sell");sell.setOnAction(e->sellDialog());
        apply.setId("squad-apply");apply.setOnAction(e->host.run(()->{var club=host.controller().state().world().club(host.controller().state().controlledClub().orElseThrow());
            if(new HashSet<>(club.activeRoster()).equals(new HashSet<>(order)))host.controller().setLineup(List.copyOf(order),igl);else host.controller().setActiveRoster(List.copyOf(order),igl);dirty=false;}));
        reset.setOnAction(e->{dirty=false;refresh();});
        var actions=Ui.row(up,down,caller,swap,sell,Ui.grow(),dirtyHint,reset,apply);
        detail.setId("squad-detail");var detailScroll=new ScrollPane(detail);detailScroll.setFitToWidth(true);
        var detailCard=Ui.card("Selected player",detailScroll);detailCard.setPrefWidth(340);detailCard.setMinWidth(340);VBox.setVgrow(detailScroll,Priority.ALWAYS);
        var left=new VBox(10,table,actions,Ui.label("Slot order and the caller are frozen into the next series. Skills are your exact values; scouting only matters for other clubs.","muted"));
        var body=new HBox(14,left,detailCard);HBox.setHgrow(left,Priority.ALWAYS);VBox.setVgrow(body,Priority.ALWAYS);
        getChildren().addAll(Ui.title("Squad"),body);
    }
    @Override public String key() { return "squad"; }
    @Override public String title() { return "Squad"; }
    @Override public Node node() { return this; }
    private static double attr(Attributes a,int i) { return switch(i) { case 0 -> a.aim();case 1 -> a.rifling();case 2 -> a.awping();case 3 -> a.reaction();case 4 -> a.gameSense();case 5 -> a.consistency();case 6 -> a.communication();case 7 -> a.discipline();case 8 -> a.leadership();default -> a.composure(); }; }
    private void markDirty() { dirty=true;buttons(); }
    private void move(int delta) {
        var r=table.getSelectionModel().getSelectedItem();if(r==null||r.slot()==0)return;int i=order.indexOf(r.id()),j=i+delta;if(j<0||j>=order.size())return;
        Collections.swap(order,i,j);markDirty();rebuild(r.id());
    }
    private void swapDialog() {
        var r=table.getSelectionModel().getSelectedItem();if(r==null)return;var s=host.controller().state();
        var pool=r.slot()>0?bench:order;if(pool.isEmpty())return;
        var dialog=new ChoiceDialog<CareerPlayerId>(pool.get(0),pool);dialog.setTitle("Swap");dialog.setHeaderText(r.slot()>0?"Replace "+r.line().name()+" in the lineup with:":"Put "+r.line().name()+" into the lineup instead of:");
        dialog.getDialogPane().getStylesheets().add(Ui.css());
        var combo=(ComboBox<CareerPlayerId>)dialog.getDialogPane().lookup(".combo-box");
        if(combo!=null) { javafx.util.StringConverter<CareerPlayerId> conv=new javafx.util.StringConverter<>() { @Override public String toString(CareerPlayerId id) { return id==null?"":s.world().player(id).name(); } @Override public CareerPlayerId fromString(String x) { throw new UnsupportedOperationException(); } };combo.setConverter(conv); }
        dialog.showAndWait().ifPresent(other->{
            var starter=r.slot()>0?r.id():other;var benched=r.slot()>0?other:r.id();
            int i=order.indexOf(starter),b=bench.indexOf(benched);order.set(i,benched);bench.set(b,starter);if(starter.equals(igl))igl=benched;markDirty();rebuild(benched);
        });
    }
    /** Lists the clubs that would buy the selected player and sells him to the one the player picks. */
    private void sellDialog() {
        var r=table.getSelectionModel().getSelectedItem();if(r==null)return;var ctl=host.controller();var world=ctl.state().world();
        if(r.slot()>0) { new Alert(Alert.AlertType.INFORMATION,r.line().name()+" is in your lineup. Put him on the bench first (select him, then Swap… with a bench player and Apply lineup), then sell him.",ButtonType.OK).showAndWait();return; }
        var bids=ctl.saleBids(r.id());
        if(bids.isEmpty()) { new Alert(Alert.AlertType.INFORMATION,"No club can buy "+r.line().name()+" right now. Players can only be sold in the transfer window (between seasons and in the break weeks at the start of a season), and a buyer needs a free roster place, money and a transfers budget for the fee.",ButtonType.OK).showAndWait();return; }
        var table=Ui.<io.github.unofficialret3.cssim.manager.transfer.SaleService.Bid>table("No bids");
        Ui.col(table,"Club",230,b->world.club(b.buyer()).name()+"  (#"+(ctl.state().ranking().position(b.buyer())+1)+")");Ui.col(table,"Pays",130,b->ManagerHost.money(b.feeCents()));Ui.col(table,"Offers him / week",150,b->ManagerHost.money(b.weeklyCents()));Ui.col(table,"Weeks",70,b->Integer.toString(b.weeks()));
        table.getItems().setAll(bids);table.getSelectionModel().select(0);table.setPrefHeight(300);table.setId("sale-bids");
        var go=new ButtonType("Sell",ButtonBar.ButtonData.OK_DONE);var dialog=new Dialog<ButtonType>();dialog.setTitle("Sell "+r.line().name());dialog.getDialogPane().getStylesheets().add(Ui.css());
        var box=new VBox(10,Ui.title("Sell "+r.line().name()),Ui.para("These clubs would buy him now at the fee his value asks for. The money goes to your cash and he leaves at once.","muted"),table);box.setPadding(new Insets(12));box.setPrefWidth(620);
        dialog.getDialogPane().setContent(box);dialog.getDialogPane().getButtonTypes().addAll(go,new ButtonType("Cancel",ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.showAndWait().filter(b->b==go).ifPresent(b->{ var bid=table.getSelectionModel().getSelectedItem();if(bid!=null)host.run(()->{ctl.sellPlayer(r.id(),bid);host.notice(r.line().name()+" was sold to "+world.club(bid.buyer()).name()+" for "+ManagerHost.money(bid.feeCents())+".");}); });
    }
    private void buttons() {
        var r=table.getSelectionModel().getSelectedItem();boolean starter=r!=null&&r.slot()>0;
        up.setDisable(!starter||order.indexOf(r.id())==0);down.setDisable(!starter||order.indexOf(r.id())==order.size()-1);caller.setDisable(!starter||r.id().equals(igl));
        swap.setDisable(r==null||(starter?bench.isEmpty():order.isEmpty()));sell.setDisable(r==null||dirty);apply.setDisable(!dirty);reset.setDisable(!dirty);dirtyHint.setText(dirty?"Unsaved lineup changes":"");
    }
    private void rebuild(CareerPlayerId select) {
        var s=host.controller().state();var own=host.controller().roster();var contracts=new HashMap<CareerPlayerId,ContractView.Row>();host.controller().contracts().contracts().forEach(c->contracts.put(c.player(),c));
        var lines=new HashMap<CareerPlayerId,RosterView.Line>();own.players().forEach(l->lines.put(l.id(),l));own.bench().forEach(l->lines.put(l.id(),l));
        var rows=new ArrayList<Row>();int slot=1;
        for(var id:order)rows.add(new Row(id,slot++,lines.get(id),Optional.ofNullable(contracts.get(id)),id.equals(igl)));
        for(var id:bench)rows.add(new Row(id,0,lines.get(id),Optional.ofNullable(contracts.get(id)),false));
        loading=true;table.getItems().setAll(rows);int h=Math.max(190,32*rows.size()+36);table.setPrefHeight(h);table.setMinHeight(h);table.setMaxHeight(h);
        rows.stream().filter(r->r.id().equals(select)).findFirst().ifPresentOrElse(r->table.getSelectionModel().select(r),()->{if(!rows.isEmpty())table.getSelectionModel().select(0);});
        loading=false;showDetail(table.getSelectionModel().getSelectedItem());buttons();
    }
    private void showDetail(Row r) {
        detail.getChildren().clear();if(r==null)return;var s=host.controller().state();
        detail.getChildren().add(Ui.row(Ui.label(r.line().name(),"big"),Ui.grow(),Ui.badge(r.caller()?"CALLER":r.slot()>0?"STARTER":"BENCH",r.caller()?"accent":"")));
        detail.getChildren().add(Ui.label(s.world().player(r.id()).fullName(),"muted"));
        var profile=Ui.button("Open profile — matches, statistics, history");profile.setId("squad-profile");profile.setOnAction(e->host.openPlayer(r.id()));detail.getChildren().add(profile);
        var pr=host.controller().profile(r.id());detail.getChildren().add(Ui.row(Ui.label("Potential","muted"),Ui.label(Math.round(pr.potentialLow())+" – "+Math.round(pr.potentialHigh())+" overall","strong")));
        detail.getChildren().add(Ui.row(Ui.label("Age "+r.line().age(),"muted"),Ui.label("Overall "+Math.round(r.overall()),"strong")));
        var a=r.line().attributes();
        var grid=new GridPane();grid.setHgap(10);grid.setVgap(5);
        for(int i=0;i<10;i++) { double v=attr(a,i);String tone=v>=75?"good":v>=55?"":v>=40?"warn":"bad";grid.add(Ui.label(NAMES[i],"muted"),0,i);grid.add(Ui.bar(v/100,tone,110),1,i);grid.add(Ui.label(Long.toString(Math.round(v)),"strong"),2,i); }
        detail.getChildren().addAll(Ui.label("SKILLS","card-title"),grid);
        var d=r.line().disposition();
        detail.getChildren().addAll(Ui.label("PLAYSTYLE","card-title"),Ui.label("Aggression "+String.format("%+.2f",d.aggression())+"  ·  Independence "+String.format("%+.2f",d.independence())+"  ·  Utility "+String.format("%+.2f",d.utilityFocus()),"muted"));
        r.contract().ifPresent(c->detail.getChildren().addAll(Ui.label("CONTRACT","card-title"),Ui.label(ManagerHost.money(c.weeklyCents())+" per week · "+c.weeksLeft()+" weeks left (ends before week "+c.endWeek()+")","")));
        host.controller().roster().development().ifPresent(dev->dev.players().stream().filter(p->p.player().equals(r.id())).findFirst().ifPresent(p->{
            detail.getChildren().addAll(Ui.label("FORM","card-title"),Ui.label("Load "+Math.round(p.current().load())+"  ·  Morale "+Math.round(p.current().morale()),"muted"));
            var before=p.seasonBefore().attributes();var now=p.current().attributes();var sb=new StringBuilder();
            for(int i=0;i<10;i++) { double diff=attr(now,i)-attr(before,i);if(Math.abs(diff)>=0.05)sb.append(NAMES[i]).append(' ').append(String.format("%+.1f",diff)).append("   "); }
            detail.getChildren().addAll(Ui.label("CHANGE THIS SEASON","card-title"),Ui.label(sb.length()==0?"No change yet.":sb.toString(),"muted"));
            var maps=new StringBuilder();for(int i=0;i<dev.mapIds().size();i++)maps.append(dev.mapIds().get(i)).append(' ').append(Math.round(p.current().mapKnowledge().get(i))).append("   ");
            detail.getChildren().addAll(Ui.label("MAP KNOWLEDGE","card-title"),Ui.label(maps.toString(),"muted"));
        }));
        for(var l:detail.getChildren())if(l instanceof Label label)label.setWrapText(true);
    }
    private static List<CareerPlayerId> concat(List<CareerPlayerId> a,List<CareerPlayerId> b) { var l=new ArrayList<>(a);l.addAll(b);return l; }
    @Override public void refresh() {
        var c=host.controller();if(c.state().controlledClub().isEmpty())return;
        var own=c.roster();var keep=table.getSelectionModel().getSelectedItem();
        if(dirty&&!new HashSet<>(concat(order,bench)).equals(new HashSet<>(concat(own.players().stream().map(RosterView.Line::id).toList(),own.bench().stream().map(RosterView.Line::id).toList()))))dirty=false;
        if(!dirty) { order.clear();bench.clear();own.players().forEach(l->order.add(l.id()));own.bench().forEach(l->bench.add(l.id()));igl=own.players().stream().filter(RosterView.Line::igl).findFirst().orElseThrow().id(); }
        rebuild(keep==null?null:keep.id());
    }
}
