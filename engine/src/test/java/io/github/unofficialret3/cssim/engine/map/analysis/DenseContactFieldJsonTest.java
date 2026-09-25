package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DenseContactFieldJsonTest {

    @Test
    void writeThenLoadRoundTripsEveryContactPointField(@TempDir Path dir) throws IOException {
        List<ContactPoint> contactPoints = List.of(
                new ContactPoint(new GridPosition(0, 0), new GridPosition(3, 0), 2),
                new ContactPoint(new GridPosition(3, 0), new GridPosition(6, 3), 5),
                new ContactPoint(new GridPosition(9, 9), new GridPosition(9, 9), 0));
        Path outputFile = dir.resolve("dense-json-test.dense-contact-field.json");

        DenseContactFieldJson.write(new MapId("dense-json-test"), 3, contactPoints, outputFile);
        List<ContactPoint> loaded = DenseContactFieldJson.load(outputFile);

        assertEquals(contactPoints, loaded);
    }

    @Test
    void writeThenLoadRoundTripsAnEmptyContactPointList(@TempDir Path dir) throws IOException {
        Path outputFile = dir.resolve("dense-json-empty-test.dense-contact-field.json");

        DenseContactFieldJson.write(new MapId("dense-json-empty-test"), 3, List.of(), outputFile);
        List<ContactPoint> loaded = DenseContactFieldJson.load(outputFile);

        assertEquals(List.of(), loaded);
    }
}
