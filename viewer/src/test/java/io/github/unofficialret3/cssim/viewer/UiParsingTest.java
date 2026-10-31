package io.github.unofficialret3.cssim.viewer;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiParsingTest {
    @Test void germanEuroAmountsParseExactly() {
        assertEquals(650_000,Ui.euros("6.500,00"));assertEquals(650_000,Ui.euros("6500"));assertEquals(75,Ui.euros("0,75"));assertEquals(650_050,Ui.euros("6.500,5"));
        assertEquals(100_000_000,Ui.euros("1.000.000"));assertEquals(0,Ui.euros("0,00"));assertEquals(150_000,Ui.euros(" 1.500 "));
    }
    @Test void ambiguousOrMalformedAmountsAreRefusedInsteadOfMisread() {
        for(var bad:new String[]{"6.5","0.75","1.5",",5","6,500,00","-5","abc","","1.50","12.34.567","1,234"})assertThrows(IllegalArgumentException.class,()->Ui.euros(bad),"'"+bad+"' must not become an amount");
    }
    @Test void wholeNumbersAreStrict() {
        assertEquals(8,Ui.whole(" 8 ","weeks"));
        for(var bad:new String[]{"","abc","8.5","-1","12345"})assertThrows(IllegalArgumentException.class,()->Ui.whole(bad,"weeks"));
    }
}
