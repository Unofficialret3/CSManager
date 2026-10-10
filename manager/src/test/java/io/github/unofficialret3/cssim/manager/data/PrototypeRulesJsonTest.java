package io.github.unofficialret3.cssim.manager.data;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PrototypeRulesJsonTest {
    @Test void bundledRulesAreValidAndStrict() throws Exception {
        var rules=PrototypeRulesJson.bundled();assertEquals(8,rules.teams());assertEquals(4,rules.weeks());assertEquals(3,rules.bestOf());
        String json=PrototypeRulesJson.write(rules);assertEquals(rules,PrototypeRulesJson.read(json));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"teams\":8","\"teams\":7")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"schemaVersion\":1","\"schemaVersion\":2")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"bestOf\":3","\"bestOf\":2")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"rankingK\":24","\"rankingK\":-1")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("{","{\"unknown\":1,")));
    }
}
