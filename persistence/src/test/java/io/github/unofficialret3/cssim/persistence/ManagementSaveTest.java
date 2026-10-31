package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.management.ManagementService;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
class ManagementSaveTest {
    @Test void scoutingLevelOrdersAndReportsSurviveASave(@TempDir Path dir) throws Exception {
        var base=ScriptedMarket.shortInputs();var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var me=new ClubId("club-25");
        var start=CareerState.initial(5,ScriptedMarket.fundedWorld(40),Optional.of(me),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var target=start.season().world().players().stream().map(p->p.id()).filter(id->start.season().world().ownerOf(id).filter(o->!o.equals(me)).isPresent()).findFirst().orElseThrow();
        var c=ManagementService.upgradeHq(ManagementService.upgrade(start));c=ManagementService.order(c,target);c=ManagementService.advance(c);
        assertFalse(c.management().isInitial());
        try(var db=Database.open(dir.resolve("m.db"))) {
            var store=new SqliteCareerStore(db);var id=store.create(5,ContentFingerprint.of(base));store.save(id,c);var loaded=store.load(id,base);
            assertEquals(c.management(),loaded.management());assertEquals(c.season().finance().ledger(me).cash(),loaded.season().finance().ledger(me).cash());
        }
    }
}
