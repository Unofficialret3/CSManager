package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** The week of one club as a list of messages: results, invitations, contract and money warnings, open offers and finished scouting. Everything is derived from the state; nothing is stored.
 * @param club viewed club
 * @param week current absolute week
 * @param items messages, most important first
 */
public record InboxView(ClubId club,int week,List<Item> items) {
    /** One message.
     * @param category {@code RESULT}, {@code INVITATION}, {@code CONTRACT}, {@code MONEY}, {@code MARKET}, {@code SCOUTING} or {@code RANKING}
     * @param text readable message
     */
    public record Item(String category,String text) { }
    /** Copies the list.
     * @throws NullPointerException if input is null
     */
    public InboxView { items=List.copyOf(items);Objects.requireNonNull(club); }
    /** Builds the inbox.
     * @param career current career
     * @param club viewed club
     * @return messages of the current and the previous week
     * @throws IllegalArgumentException if the club is unknown
     */
    public static InboxView of(CareerState career,ClubId club) {
        var s=career.season();s.world().club(club);var out=new ArrayList<Item>();int now=s.absoluteWeek();
        var office=OfficeView.of(career,club);
        if(office.debt().isPresent())out.add(new Item("MONEY","DEBT: "+office.debt().get().club().value()+" is below zero and needs a decision in the Office."));
        for(var w:office.warnings())out.add(new Item("MONEY",w));
        if(office.cash()<office.reserveCents())out.add(new Item("MONEY","Cash is below the liquidity reserve of "+office.reserveCents()/100+" € held for the next weeks; new signings will be refused."));
        var contracts=ContractView.of(career,club);
        for(var w:contracts.warnings())out.add(new Item("CONTRACT",w));
        for(var w:contracts.rosterIssues())out.add(new Item("CONTRACT",w));
        if(s.rules().largeWorld()) {
            for(var inv:CalendarView.of(s,club).invitations())out.add(new Item("INVITATION","Invited to "+inv.title()+" (week "+inv.week()+", seed "+inv.seed()+"). Decline it in the Calendar tab before the week ends."));
        }
        var market=TransferView.of(career,club);
        for(var m:market.mail())out.add(new Item("MARKET","Open offer "+m.offer().id()+" for "+s.world().player(m.offer().player()).name()+(m.sellerAccepted()?" — club agreed":"")+(m.playerAccepted()?" — player agreed":"")+"."));
        for(var o:market.recent())if(o.week()>=now-1)out.add(new Item("MARKET","A market offer was "+(o.accepted()?"accepted":"rejected — "+o.reason())+" (week "+o.week()+")."));
        for(var rep:career.management().reports())if(rep.week()>=now-1)out.add(new Item("SCOUTING",s.world().player(rep.player()).name()+" is now known to ±"+rep.margin()+(rep.complete()?" (finished)":"")+"."));
        for(var r:s.results()) {
            var fixture=s.preparedFor(r.fixtureId());if(fixture.isEmpty())continue;var p=fixture.get();
            if(!p.clubA().equals(club)&&!p.clubB().equals(club))continue;
            var t=s.tournamentOf(r.fixtureId());if(t.isEmpty()||t.get().weekOf(t.get().fixture(r.fixtureId()))<s.week()-1)continue;
            boolean isA=p.clubA().equals(club);var other=isA?p.clubB():p.clubA();boolean won=r.winner().equals(club);
            out.add(new Item("RESULT",(won?"Won":"Lost")+" against "+s.world().club(other).name()+" "+(isA?r.scoreA():r.scoreB())+":"+(isA?r.scoreB():r.scoreA())+"."));
        }
        OpponentReportView.next(career).ifPresent(o->{var r=OpponentReportView.of(career,club,o);out.add(new Item("OPPONENT","Next opponent: "+r.name()+" (rank "+r.rank()+", "+r.points()+" points); head-to-head "+r.wins()+":"+r.losses()+"."));});
        for(var g:BoardGoalsView.of(career,club).goals())if(g.status()==BoardGoalsView.Status.AT_RISK||g.status()==BoardGoalsView.Status.FAILED)out.add(new Item("BOARD","Board goal "+g.status().name().toLowerCase().replace('_',' ')+": "+g.text()+" — now "+g.current()+"."));
        int rank=s.ranking().position(club)+1;
        out.add(new Item("RANKING","You are ranked "+rank+" of "+s.ranking().entries().size()+(s.rules().largeWorld()?" ("+Tiers.name(Tiers.tierOf(s.ranking(),s.rules().world().orElseThrow(),club))+")":"")+" with "+s.ranking().rating(club)+" points."));
        return new InboxView(club,now,out);
    }
}
