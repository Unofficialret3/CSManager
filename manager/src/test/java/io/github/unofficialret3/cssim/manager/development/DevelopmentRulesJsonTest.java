package io.github.unofficialret3.cssim.manager.development;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DevelopmentRulesJsonTest {
    @Test void strictRoundTripAndContentHash() throws Exception {
        var rules=DevelopmentRulesJson.bundled();String json=DevelopmentRulesJson.write(rules);
        assertEquals(rules,DevelopmentRulesJson.read(json));assertEquals(rules.contentHash(),DevelopmentRulesJson.read(json).contentHash());
        assertThrows(IllegalArgumentException.class,()->DevelopmentRulesJson.read(json.replace("\"schemaVersion\":1","\"schemaVersion\":2")));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRulesJson.read(json.replace("\"schemaVersion\":1","\"schemaVersion\":\"1\"")));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRulesJson.read(json.replace("\"initialLoad\":0","\"initialLoad\":\"0.0\"")));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRulesJson.read(json.replace("\"initialLoad\":0","\"initialLoad\":1e309")));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRulesJson.read(json.replaceFirst("\\{","{\"unexpected\":1,")));
        assertThrows(IllegalArgumentException.class,()->DevelopmentRulesJson.read(json.replace("\"initialLoad\":0,","")));
        var changed=new LinkedHashMap<>(rules.coefficients());changed.put("trainingRate",0.09);
        assertNotEquals(rules.contentHash(),new DevelopmentRules(1,changed).contentHash());
        changed.put("trainingRate",Double.NaN);assertThrows(IllegalArgumentException.class,()->new DevelopmentRules(1,changed));
    }
}
