package io.github.unofficialret3.cssim.manager.data;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PrototypeRulesJsonTest {
    @Test void bundledRulesAreValidAndStrict() throws Exception {
        var rules=PrototypeRulesJson.bundled();assertEquals(8,rules.teams());assertEquals(4,rules.weeks());assertEquals(3,rules.bestOf());
        String json=PrototypeRulesJson.write(rules);assertEquals(rules,PrototypeRulesJson.read(json));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"teams\":8","\"teams\":7")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"schemaVersion\":2","\"schemaVersion\":1")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"bestOf\":3","\"bestOf\":2")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"rankingK\":24","\"rankingK\":-1")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("{","{\"unknown\":1,")));
        assertEquals(3_000_000,rules.finance().startCash());assertEquals(1_050_000,rules.finance().loanRepayment());
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"startCash\":3000000","\"startCash\":3000001")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"weeklyWage\":100000","\"weeklyWage\":-1")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"loanTermWeeks\":4","\"loanTermWeeks\":4,\"extra\":1")));
        assertThrows(IllegalArgumentException.class,()->PrototypeRulesJson.read(json.replace("\"weeklyWage\":100000","\"weeklyWage\":\"100000\"")));
    }
}
