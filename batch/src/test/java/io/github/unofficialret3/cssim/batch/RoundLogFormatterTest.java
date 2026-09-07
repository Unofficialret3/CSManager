package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Tick;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoundLogFormatterTest {

    @Test
    void formatsTickAsIndexAndSeconds() {
        RoundLogFormatter formatter = new RoundLogFormatter();

        assertEquals("[tick   34] 3.4s", formatter.format(new Tick(34)), "must use a locale-independent decimal separator");
    }
}
