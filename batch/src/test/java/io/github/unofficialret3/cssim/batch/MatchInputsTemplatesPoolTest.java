package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Covers {@code MatchInputs.load}'s {@code "tacticsSource": {"kind":"templates"}}
 * per-map option (roadmap gate 2, §7) alongside the pre-existing explicit
 * {@code "tactics"} list. Builds a temp pool config that mirrors the real bundled
 * data layout (a {@code match-pools/} file with sibling {@code maps/}, {@code
 * maps/analysis/}, {@code tactics/templates/}, {@code rosters/} and {@code
 * match-rules/} directories) using real bundled Map1–Map7 content and their
 * stamped analyses/templates, so the test exercises the same relative-path
 * resolution the production active pool relies on. */
class MatchInputsTemplatesPoolTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));
    private static final List<String> MAP_NAMES = List.of("Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7");
    private static final List<String> TEMPLATE_IDS = List.of(
            "t-default", "t-push", "t-split", "ct-heavy", "ct-heavy-mid", "ct-explore", "ct-retake");

    /** Copies the real bundled content this pool config needs into a temp
     * directory laid out exactly like {@code data/}, then writes a seven-slot pool
     * config (the schema {@code MatchInputs.load} requires) into {@code
     * match-pools/pool.json} using the same relative-path style as {@code
     * active-v1.json}.
     * @param dir           temp root to populate
     * @param tacticsClauses one JSON clause (either {@code "tactics":[...]} or
     *                       {@code "tacticsSource":{...}}) per map slot, in order
     * @return the written pool config's path
     */
    private static Path buildPool(Path dir, List<String> tacticsClauses) throws IOException {
        Files.createDirectories(dir.resolve("match-pools"));
        Files.createDirectories(dir.resolve("maps/analysis"));
        Files.createDirectories(dir.resolve("tactics/templates"));
        Files.createDirectories(dir.resolve("rosters"));
        Files.createDirectories(dir.resolve("match-rules"));

        for (String mapName : MAP_NAMES) {
            Files.copy(DATA_DIR.resolve("maps/" + mapName + ".json"), dir.resolve("maps/" + mapName + ".json"));
            Files.copy(DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json"),
                    dir.resolve("maps/analysis/" + mapName + ".analysis.json"));
        }
        for (String templateId : TEMPLATE_IDS) {
            Files.copy(DATA_DIR.resolve("tactics/templates/" + templateId + ".json"),
                    dir.resolve("tactics/templates/" + templateId + ".json"));
        }
        Files.copy(DATA_DIR.resolve("rosters/team_a.json"), dir.resolve("rosters/team_a.json"));
        Files.copy(DATA_DIR.resolve("rosters/team_b.json"), dir.resolve("rosters/team_b.json"));
        Files.copy(DATA_DIR.resolve("match-rules/simulator-mr12-v2.json"), dir.resolve("match-rules/simulator-mr12-v2.json"));
        Files.copy(DATA_DIR.resolve("match-rules/buy-policy-v1.json"), dir.resolve("match-rules/buy-policy-v1.json"));

        StringBuilder maps = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (i > 0) maps.append(",");
            maps.append("""
                {"id":"%s","map":"../maps/%s.json",%s}
                """.formatted(MAP_NAMES.get(i), MAP_NAMES.get(i), tacticsClauses.get(i)));
        }
        String json = """
            {"schemaVersion":1.0,"name":"test pool","diagnostic":false,
             "teamA":"../rosters/team_a.json","teamB":"../rosters/team_b.json","designateFirstIgl":true,
             "rules":"../match-rules/simulator-mr12-v2.json","buyPolicy":"../match-rules/buy-policy-v1.json",
             "maps":[%s]}
            """.formatted(maps);
        Path poolFile = dir.resolve("match-pools/pool.json");
        Files.writeString(poolFile, json);
        return poolFile;
    }

    @Test
    void aPoolEntryWithTacticsSourceTemplatesLoadsAndValidates(@TempDir Path dir) throws IOException {
        String templatesClause = "\"tacticsSource\":{\"kind\":\"templates\"}";
        Path poolFile = buildPool(dir, List.of(templatesClause, templatesClause, templatesClause, templatesClause,
                templatesClause, templatesClause, templatesClause));

        var inputs = MatchInputs.load(poolFile.toString(), 1);

        assertEquals(7, inputs.setup().mapPool().size());
        for (var round : inputs.setup().mapPool()) {
            assertFalse(round.tactics().plans().isEmpty(), round.map().mapId() + ": no plans assembled");
            assertTrue(round.tactics().plans().stream().anyMatch(pl -> pl.side() == Side.T),
                    round.map().mapId() + ": no T plan assembled");
            assertTrue(round.tactics().plans().stream().anyMatch(pl -> pl.side() == Side.CT),
                    round.map().mapId() + ": no CT plan assembled");
        }
    }

    @Test
    void tacticsSourceAndExplicitTacticsTogetherIsRejected(@TempDir Path dir) throws IOException {
        String both = "\"tactics\":[],\"tacticsSource\":{\"kind\":\"templates\"}";
        String templatesClause = "\"tacticsSource\":{\"kind\":\"templates\"}";
        Path poolFile = buildPool(dir, List.of(both, templatesClause, templatesClause, templatesClause,
                templatesClause, templatesClause, templatesClause));

        assertThrows(IllegalArgumentException.class, () -> MatchInputs.load(poolFile.toString(), 1));
    }
}
