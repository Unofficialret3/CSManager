package io.github.unofficialret3.cssim.manager.world;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SeedDerivationTest {
    @Test void usesPortableUnambiguousDomains() {
        long fixture=SeedDerivation.derive(42,"fixture-v1","week-1-qf-1");
        assertEquals(-1284865661328616560L,fixture);
        assertEquals(fixture,SeedDerivation.derive(42,"fixture-v1","week-1-qf-1"));
        assertNotEquals(fixture,SeedDerivation.derive(42,"regular-draw-v1","week-1-qf-1"));
        assertNotEquals(SeedDerivation.derive(42,"a","bc"),SeedDerivation.derive(42,"ab","c"));
        assertThrows(IllegalArgumentException.class,()->SeedDerivation.derive(42,"","x"));
    }
}
