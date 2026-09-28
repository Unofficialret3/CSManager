package io.github.unofficialret3.cssim.engine.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Dependency-free JSON decoding shared by map and weapon loaders. Objects retain
 * insertion order; domain validation belongs to the loader consuming the result.
 * Public only so loaders in different engine packages can share one implementation.
 */
public final class JsonParser {

    // Compiled once: String.matches recompiled the pattern for every number, which
    // dominated cold-load allocation for the multi-MiB spatial atlas artifacts.
    private static final Pattern NUMBER = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");
    // Same pattern String.matches used for Unicode escapes, compiled once for the same reason.
    private static final Pattern HEX4 = Pattern.compile("[0-9a-fA-F]{4}");

    private final String text;
    private int pos;
    // Lookup-only (never iterated): one canonical instance per distinct object key in
    // this document, so large artifacts with millions of repeated keys (the spatial
    // atlases' per-approach objects) don't retain a separate String per occurrence.
    private final Map<String, String> keys = new LinkedHashMap<>();

    private JsonParser(String text) {
        this.text = text;
        this.pos = 0;
    }

    /**
     * Parses a complete JSON document.
     *
     * @param text the JSON text
     * @return the parsed value: a {@link Map}, {@link List}, {@link String},
     *         {@link Double}, {@link Boolean}, or {@code null}
     * @throws IllegalArgumentException if the JSON is invalid, has duplicate object keys,
     *                                  or contains a number outside finite double range
     * @throws NullPointerException if {@code text} is null
     */
    public static Object parse(String text) {
        JsonParser parser = new JsonParser(text);
        parser.skipWhitespace();
        Object value = parser.parseValue();
        parser.skipWhitespace();
        if (parser.pos != text.length()) {
            throw new IllegalArgumentException("unexpected trailing content at position " + parser.pos);
        }
        return value;
    }

    private Object parseValue() {
        char c = peek();
        return switch (c) {
            case '{' -> parseObject();
            case '[' -> parseArray();
            case '"' -> parseString();
            case 't', 'f' -> parseBoolean();
            case 'n' -> parseNull();
            default -> parseNumber();
        };
    }

    private Map<String, Object> parseObject() {
        Map<String, Object> result = new LinkedHashMap<>();
        expect('{');
        skipWhitespace();
        if (peek() == '}') {
            pos++;
            return result;
        }
        while (true) {
            skipWhitespace();
            String key = canonicalKey(parseString());
            skipWhitespace();
            expect(':');
            skipWhitespace();
            if (result.containsKey(key)) {
                throw new IllegalArgumentException("duplicate JSON key: " + key);
            }
            result.put(key, parseValue());
            skipWhitespace();
            char c = next();
            if (c == '}') {
                break;
            }
            if (c != ',') {
                throw new IllegalArgumentException("expected ',' or '}' at position " + (pos - 1));
            }
        }
        return result;
    }

    // Equal keys are interchangeable as map keys and values; sharing one instance
    // changes only memory footprint, never the parsed result.
    private String canonicalKey(String key) {
        String canonical = keys.putIfAbsent(key, key);
        return canonical == null ? key : canonical;
    }

    private List<Object> parseArray() {
        List<Object> result = new ArrayList<>();
        expect('[');
        skipWhitespace();
        if (peek() == ']') {
            pos++;
            return result;
        }
        while (true) {
            skipWhitespace();
            result.add(parseValue());
            skipWhitespace();
            char c = next();
            if (c == ']') {
                break;
            }
            if (c != ',') {
                throw new IllegalArgumentException("expected ',' or ']' at position " + (pos - 1));
            }
        }
        return result;
    }

    private String parseString() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '"') {
                break;
            }
            if (c == '\\') {
                char escaped = next();
                switch (escaped) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (pos + 4 > text.length()) {
                            throw new IllegalArgumentException("incomplete Unicode escape");
                        }
                        String hex = text.substring(pos, pos + 4);
                        if (!HEX4.matcher(hex).matches()) {
                            throw new IllegalArgumentException("invalid Unicode escape");
                        }
                        pos += 4;
                        sb.append((char) Integer.parseInt(hex, 16));
                    }
                    default -> throw new IllegalArgumentException("invalid escape '\\" + escaped + "'");
                }
            } else {
                if (c < 0x20) throw new IllegalArgumentException("unescaped control character");
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private Boolean parseBoolean() {
        if (text.startsWith("true", pos)) {
            pos += 4;
            return Boolean.TRUE;
        }
        if (text.startsWith("false", pos)) {
            pos += 5;
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("invalid literal at position " + pos);
    }

    private Object parseNull() {
        if (text.startsWith("null", pos)) {
            pos += 4;
            return null;
        }
        throw new IllegalArgumentException("invalid literal at position " + pos);
    }

    private Double parseNumber() {
        int start = pos;
        if (peek() == '-') {
            pos++;
        }
        while (pos < text.length() && isNumberChar(text.charAt(pos))) {
            pos++;
        }
        if (pos == start) {
            throw new IllegalArgumentException("expected a number at position " + pos);
        }
        String token = text.substring(start, pos);
        if (!NUMBER.matcher(token).matches()) {
            throw new IllegalArgumentException("invalid JSON number: " + token);
        }
        double value = Double.parseDouble(token);
        if (!Double.isFinite(value)) throw new IllegalArgumentException("non-finite JSON number");
        return value;
    }

    private static boolean isNumberChar(char c) {
        return Character.isDigit(c) || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-';
    }

    private void skipWhitespace() {
        while (pos < text.length() && (text.charAt(pos) == ' ' || text.charAt(pos) == '\t'
                || text.charAt(pos) == '\r' || text.charAt(pos) == '\n')) {
            pos++;
        }
    }

    private char peek() {
        if (pos >= text.length()) {
            throw new IllegalArgumentException("unexpected end of input");
        }
        return text.charAt(pos);
    }

    private char next() {
        char c = peek();
        pos++;
        return c;
    }

    private void expect(char expected) {
        char actual = next();
        if (actual != expected) {
            throw new IllegalArgumentException(
                    "expected '" + expected + "' but got '" + actual + "' at position " + (pos - 1));
        }
    }
}
