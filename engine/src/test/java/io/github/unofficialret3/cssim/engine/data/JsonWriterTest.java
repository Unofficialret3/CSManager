package io.github.unofficialret3.cssim.engine.data;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonWriterTest {

    @Test
    void writesAndReparsesAStringLosslessly() {
        String json = JsonWriter.write("hello \"world\"\n");
        assertEquals("hello \"world\"\n", JsonParser.parse(json));
    }

    @Test
    void writesAndReparsesNumbersLosslessly() {
        assertEquals(42.0, JsonParser.parse(JsonWriter.write(42.0)));
        assertEquals(42.0, JsonParser.parse(JsonWriter.write(42)));
        assertEquals(-3.5, JsonParser.parse(JsonWriter.write(-3.5)));
    }

    @Test
    void writesAndReparsesBooleansAndNullLosslessly() {
        assertEquals(true, JsonParser.parse(JsonWriter.write(true)));
        assertEquals(false, JsonParser.parse(JsonWriter.write(false)));
        assertEquals(null, JsonParser.parse(JsonWriter.write(null)));
    }

    @Test
    void writesAndReparsesANestedStructureLosslessly() {
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("a", 1.0);
        inner.put("b", List.of("x", "y"));
        Map<String, Object> outer = new LinkedHashMap<>();
        outer.put("nested", inner);
        outer.put("flag", true);
        outer.put("nothing", null);

        String json = JsonWriter.write(outer);
        Object reparsed = JsonParser.parse(json);

        assertEquals(outer, reparsed);
    }

    @Test
    void writesAnEmptyMapAndEmptyListCorrectly() {
        assertEquals(Map.of(), JsonParser.parse(JsonWriter.write(Map.of())));
        assertEquals(List.of(), JsonParser.parse(JsonWriter.write(List.of())));
    }

    @Test
    void rejectsANonStringMapKey() {
        Map<Object, Object> badKey = new LinkedHashMap<>();
        badKey.put(42, "value");
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(badKey));
    }

    @Test
    void rejectsNonFiniteDoubles() {
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(Double.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsAnUnsupportedValueType() {
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.write(new Object()));
    }

    @Test
    void writesAndReparsesNegativeZeroLosslessly() {
        String json = JsonWriter.write(-0.0);
        Object reparsed = JsonParser.parse(json);
        // Use bit-pattern comparison, not assertEquals(-0.0, ...) which ignores sign bit
        assertEquals(Double.doubleToLongBits(-0.0), Double.doubleToLongBits((double) reparsed));
    }

    @Test
    void writesAndReparsesLargeNumbersInScientificNotationLosslessly() {
        double largeValue = 1e15;
        Object reparsed = JsonParser.parse(JsonWriter.write(largeValue));
        // Use bit-pattern comparison to ensure exact bit-identity
        assertEquals(Double.doubleToLongBits(largeValue), Double.doubleToLongBits((double) reparsed));
    }
}
