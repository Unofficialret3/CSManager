package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class NameGeneratorTest {
    static long attributeHash(WorldState w) {
        long h=7;for(var p:w.players()) { h=h*31+p.id().value().hashCode();h=h*31+Double.hashCode(p.attributes().aim())+7*Double.hashCode(p.attributes().composure())+13*Double.hashCode(p.disposition().aggression())+p.age(); }
        return h;
    }
    @Test void clubsKeepOneFixedNameEachInEveryWorld() throws Exception {
        var a=WorldGenerator.generate(1,PrototypeRulesJson.bundledWorld());var b=WorldGenerator.generate(999,PrototypeRulesJson.bundledWorld());
        assertEquals(50,a.clubs().size());
        for(int i=0;i<50;i++)assertEquals(a.clubs().get(i).name(),b.clubs().get(i).name(),"club "+(i+1)+" is the same club in every world");
        assertEquals(50,a.clubs().stream().map(c->c.name()).distinct().count(),"every club has its own name");
        assertTrue(a.clubs().stream().noneMatch(c->c.name().startsWith("Club ")),"no placeholder names");
        assertEquals(a.clubs().getFirst().name(),WorldGenerator.generate(5,PrototypeRulesJson.bundled()).clubs().getFirst().name(),"the 8-team world uses the same list");
    }
    @Test void everyPlayerHasFirstNameSurnameAndAUniqueGamertag() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld());
        for(var p:w.players()) { assertFalse(p.firstName().isBlank(),p.id().value());assertFalse(p.lastName().isBlank());assertTrue(p.name().matches("[A-Za-z0-9_]+"),"gamertags are plain ASCII: "+p.name());
            assertTrue(p.fullName().contains("\""+p.name()+"\""),p.fullName()); }
        assertEquals(w.players().size(),w.players().stream().map(p->p.name().toLowerCase(Locale.ROOT)).distinct().count(),"no two players share a gamertag");
        System.out.println("SAMPLE "+w.players().subList(0,6).stream().map(CareerPlayer::fullName).toList());
    }
    @Test void namesNeverTouchSkillsAgesOrCharacterAndAreStablePerSeed() throws Exception {
        assertEquals(2929987949382953098L,attributeHash(WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld())),"attributes of the 50-club world are exactly what they were before names existed");
        assertEquals(5155957458359327483L,attributeHash(WorldGenerator.generate(42,PrototypeRulesJson.bundled())),"same for the 8-team world");
        assertEquals(WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld()),WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld()));
        assertNotEquals(WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld()).players().getFirst().fullName(),WorldGenerator.generate(43,PrototypeRulesJson.bundledWorld()).players().getFirst().fullName());
    }
    @Test void laterFreeAgentsAndProspectsAreNamedAndStayUniqueAmongExistingPlayers() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld());var taken=new LinkedHashSet<String>();w.players().forEach(p->taken.add(p.name().toLowerCase(Locale.ROOT)));
        var more=new ArrayList<>(ProspectGenerator.generate(42,2,8,taken));more.addAll(ProspectGenerator.topUpLarge(42,2,10,20,32,taken));
        assertEquals(18,more.size());
        for(var p:more) { assertFalse(p.firstName().isBlank());assertFalse(w.players().stream().anyMatch(x->x.name().equalsIgnoreCase(p.name())),"a new tag differs from every existing one: "+p.name()); }
        assertEquals(18,more.stream().map(p->p.name().toLowerCase(Locale.ROOT)).distinct().count());
    }
    @Test void worldCodecKeepsNamesAndStillReadsPlayersWithoutThem() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundledWorld());var p=w.players().getFirst();
        var back=io.github.unofficialret3.cssim.manager.persistence.WorldCodec.decodePlayer(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(io.github.unofficialret3.cssim.engine.data.JsonWriter.write(io.github.unofficialret3.cssim.manager.persistence.WorldCodec.encodePlayer(p))));
        assertEquals(p,back);
        var old=new CareerPlayer(p.id(),"Player 1",p.age(),p.attributes(),p.disposition(),p.personality(),p.iglProfile());
        var encoded=io.github.unofficialret3.cssim.manager.persistence.WorldCodec.encodePlayer(old);
        assertFalse(encoded.containsKey("first"),"a player without names is written exactly as before");
        assertEquals(old,io.github.unofficialret3.cssim.manager.persistence.WorldCodec.decodePlayer(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(io.github.unofficialret3.cssim.engine.data.JsonWriter.write(encoded))));
        assertEquals("Player 1",old.fullName());
    }
}
