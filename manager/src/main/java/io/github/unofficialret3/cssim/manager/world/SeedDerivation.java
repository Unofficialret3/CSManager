package io.github.unofficialret3.cssim.manager.world;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Objects;
/** Domain-separated portable seed derivation independent of engine RNG consumption. */
public final class SeedDerivation {
    /** Stateless utility. */
    private SeedDerivation() { }
    /** Hashes length-prefixed UTF-8 decimal seed, domain and entity with SHA-256.
     * @param worldSeed initial world seed
     * @param domain nonblank versioned random domain
     * @param entityId nonblank stable entity
     * @return first eight digest bytes as a big-endian signed long
     * @throws NullPointerException if domain or entityId is null
     * @throws IllegalArgumentException if domain or entityId is blank
     */
    public static long derive(long worldSeed,String domain,String entityId) {
        Objects.requireNonNull(domain);Objects.requireNonNull(entityId);
        if(domain.isBlank()||entityId.isBlank())throw new IllegalArgumentException("Empty random domain/entity");
        try {
            var digest=MessageDigest.getInstance("SHA-256");
            for(String field:java.util.List.of(Long.toString(worldSeed),domain,entityId)) {
                byte[] bytes=field.getBytes(StandardCharsets.UTF_8);digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());digest.update(bytes);
            }
            return ByteBuffer.wrap(digest.digest()).getLong();
        } catch(NoSuchAlgorithmException impossible) { throw new AssertionError("SHA-256 required by Java",impossible); }
    }
}
