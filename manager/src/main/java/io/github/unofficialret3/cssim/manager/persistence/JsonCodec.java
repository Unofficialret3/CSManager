package io.github.unofficialret3.cssim.manager.persistence;
import java.util.*;
/** Strict helpers shared by all codecs: explicit field order on write, exact keys and types on read, no coercion.
 * Longs beyond 2^53 are written as decimal strings by the codecs; everything else is a JSON number. */
public final class JsonCodec {
    /** Largest integer a double represents exactly. */
    private static final double EXACT=9_007_199_254_740_992.0;
    /** Statics only. */
    private JsonCodec() { }
    /** Builds an object with the given field order.
     * @param pairs alternating key and value
     * @return insertion-ordered map
     */
    public static Map<String,Object> obj(Object... pairs) { var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m; }
    /** Requires an object with exactly the listed keys.
     * @param value parsed value
     * @param keys the only allowed keys, all required
     * @return the object
     * @throws IllegalArgumentException if it is not an object or keys are missing or unexpected
     */
    public static Map<?,?> exact(Object value,String... keys) {
        if(!(value instanceof Map<?,?> m)||!m.keySet().equals(new LinkedHashSet<>(Arrays.asList(keys))))throw new IllegalArgumentException("Unexpected fields, expected "+Arrays.toString(keys)+" but got "+(value instanceof Map<?,?> x?x.keySet():String.valueOf(value)));
        return m;
    }
    /** Reads a string field.
     * @param m object
     * @param key field
     * @return the string
     * @throws IllegalArgumentException if absent or not a string
     */
    public static String str(Map<?,?> m,String key) { if(!(m.get(key) instanceof String s))throw new IllegalArgumentException("Expected string: "+key);return s; }
    /** Reads an integral field that fits an int.
     * @param m object
     * @param key field
     * @return the int
     * @throws IllegalArgumentException if absent, fractional, out of range or not a number
     */
    public static int integer(Map<?,?> m,String key) { long v=lng(m,key);if(v<Integer.MIN_VALUE||v>Integer.MAX_VALUE)throw new IllegalArgumentException("Out of int range: "+key);return (int)v; }
    /** Reads an integral field that is exactly representable.
     * @param m object
     * @param key field
     * @return the long
     * @throws IllegalArgumentException if absent, fractional, beyond 2^53 or not a number
     */
    public static long lng(Map<?,?> m,String key) {
        if(!(m.get(key) instanceof Number n))throw new IllegalArgumentException("Expected number: "+key);
        double d=n.doubleValue();if(d!=Math.rint(d)||Math.abs(d)>EXACT)throw new IllegalArgumentException("Expected exact integer: "+key);return (long)d;
    }
    /** Reads a long stored as a decimal string, used for seeds and hashes of unbounded range.
     * @param m object
     * @param key field
     * @return the long
     * @throws IllegalArgumentException if absent or not a decimal long string
     */
    public static long lngString(Map<?,?> m,String key) { try { return Long.parseLong(str(m,key)); } catch(NumberFormatException e) { throw new IllegalArgumentException("Expected decimal long: "+key,e); } }
    /** Reads a finite double field, bit-exact as written.
     * @param m object
     * @param key field
     * @return the double
     * @throws IllegalArgumentException if absent or not a number
     */
    public static double dbl(Map<?,?> m,String key) { if(!(m.get(key) instanceof Number n))throw new IllegalArgumentException("Expected number: "+key);return n.doubleValue(); }
    /** Reads a boolean field.
     * @param m object
     * @param key field
     * @return the boolean
     * @throws IllegalArgumentException if absent or not a boolean
     */
    public static boolean bool(Map<?,?> m,String key) { if(!(m.get(key) instanceof Boolean b))throw new IllegalArgumentException("Expected boolean: "+key);return b; }
    /** Reads an array field.
     * @param m object
     * @param key field
     * @return the list
     * @throws IllegalArgumentException if absent or not an array
     */
    public static List<?> list(Map<?,?> m,String key) { if(!(m.get(key) instanceof List<?> l))throw new IllegalArgumentException("Expected array: "+key);return l; }
    /** Reads an array of strings.
     * @param m object
     * @param key field
     * @return the strings
     * @throws IllegalArgumentException if any element is not a string
     */
    public static List<String> strings(Map<?,?> m,String key) { var out=new ArrayList<String>();for(var o:list(m,key)) { if(!(o instanceof String s))throw new IllegalArgumentException("Expected string element: "+key);out.add(s); }return out; }
    /** Reads a nested object field.
     * @param m object
     * @param key field
     * @return the nested map
     * @throws IllegalArgumentException if absent or not an object
     */
    public static Map<?,?> map(Map<?,?> m,String key) { if(!(m.get(key) instanceof Map<?,?> x))throw new IllegalArgumentException("Expected object: "+key);return x; }
    /** Reads a nullable string.
     * @param m object
     * @param key field
     * @return present string or empty for JSON null
     * @throws IllegalArgumentException if present but neither string nor null
     */
    public static Optional<String> optStr(Map<?,?> m,String key) { var v=m.get(key);if(v==null)return Optional.empty();if(!(v instanceof String s))throw new IllegalArgumentException("Expected string or null: "+key);return Optional.of(s); }
}
