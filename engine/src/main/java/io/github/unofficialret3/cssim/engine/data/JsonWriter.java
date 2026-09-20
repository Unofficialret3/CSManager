package io.github.unofficialret3.cssim.engine.data;

import java.util.List;
import java.util.Map;

/**
 * Dependency-free JSON encoding, the write-side counterpart to {@link JsonParser}
 * (roadmap I, P8c) — accepts exactly the value shapes {@link JsonParser#parse}
 * produces ({@link Map}, {@link List}, {@link String}, a {@link Number}, {@link
 * Boolean}, {@code null}), so a round-trip through both is lossless for anything
 * {@link JsonParser} can read back. {@link Map} keys are written in iteration
 * order — callers needing deterministic output (roadmap 1.1) pass a {@link
 * java.util.LinkedHashMap}, never a {@code HashMap}, the same rule every other
 * decision-relevant collection in this project already follows.
 */
public final class JsonWriter {

    private JsonWriter() {
    }

    /**
     * Encodes a value as JSON text.
     *
     * @param value a {@code Map<String, ?>}, {@code List<?>}, {@link String}, a
     *              {@link Number}, {@link Boolean}, or {@code null}; nested
     *              structures follow the same rules recursively
     * @return the encoded JSON text
     * @throws IllegalArgumentException if {@code value} (or anything nested inside
     *                                  it) is not one of the supported shapes, if a
     *                                  {@link Map} has a non-{@link String} key, or
     *                                  if a {@link Double}/{@link Float} is
     *                                  non-finite (JSON has no representation for
     *                                  NaN/Infinity)
     */
    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        writeValue(value, out);
        return out.toString();
    }

    private static void writeValue(Object value, StringBuilder out) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String text) {
            writeString(text, out);
        } else if (value instanceof Boolean bool) {
            out.append(bool);
        } else if (value instanceof Number number) {
            writeNumber(number, out);
        } else if (value instanceof Map<?, ?> map) {
            writeObject(map, out);
        } else if (value instanceof List<?> list) {
            writeArray(list, out);
        } else {
            throw new IllegalArgumentException("unsupported value type: " + value.getClass());
        }
    }

    private static void writeObject(Map<?, ?> map, StringBuilder out) {
        out.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new IllegalArgumentException("map keys must be strings, got: "
                        + (entry.getKey() == null ? "null" : entry.getKey().getClass()));
            }
            if (!first) {
                out.append(',');
            }
            first = false;
            writeString(key, out);
            out.append(':');
            writeValue(entry.getValue(), out);
        }
        out.append('}');
    }

    private static void writeArray(List<?> list, StringBuilder out) {
        out.append('[');
        boolean first = true;
        for (Object element : list) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeValue(element, out);
        }
        out.append(']');
    }

    private static void writeString(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static void writeNumber(Number number, StringBuilder out) {
        double value = number.doubleValue();
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("cannot encode a non-finite number: " + value);
        }
        if (value == Math.rint(value) && Double.doubleToRawLongBits(value) != 0x8000000000000000L && Math.abs(value) < 1e15) {
            out.append((long) value);
        } else {
            out.append(value);
        }
    }
}
