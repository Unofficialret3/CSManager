package io.github.unofficialret3.cssim.engine.data;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Shared parser regression tests; domain-specific checks remain with each loader. */
class JsonParserTest {
    /** Object order is preserved and valid JSON escapes/numbers continue to work. */
    @Test
    void preservesOrderAndDecodesValidValues() {
        var object = (Map<?, ?>) JsonParser.parse("{\"z\":1e2,\"a\":-0.5,\"s\":\"\\u0041\\n\",\"n\":null,\"b\":[true,false]}");
        assertEquals(List.of("z", "a", "s", "n", "b"), List.copyOf(object.keySet()));
        assertEquals(100.0, object.get("z"));
        assertEquals(-0.5, object.get("a"));
        assertEquals("A\n", object.get("s"));
        assertNull(object.get("n"));
        assertEquals(List.of(true, false), object.get("b"));
    }

    /** Ambiguous keys, malformed syntax and non-finite values fail consistently. */
    @Test
    void rejectsInvalidJsonRatherThanSilentlyCoercingIt() {
        for (String json : List.of("{\"a\":1,\"a\":2}", "{\"a\":null,\"a\":2}", "01", "+1", "1.",
                ".5", "1e", "1e999", "[1,]", "{\"a\":1,}", "\"\\u12", "\"\\u+123\"", "\"line\nbreak\"",
                "true false", "", "\u20031")) {
            assertThrows(IllegalArgumentException.class, () -> JsonParser.parse(json), json);
        }
    }
}
