import io.github.unofficialret3.cssim.batch.Gate4SpatialCapture;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/** Reuses immutable match inputs while capturing independent, default-decision series. */
public final class Gate4SpatialBatch {
    /** Prevents construction of this command-line helper. */
    private Gate4SpatialBatch() { }

    /** Captures an inclusive index range; each seed has a fresh MatchSession and RNG.
     * @param args output directory, first seed, first index, last index, pool, best-of, optional forced map
     * @throws Exception if input loading, simulation, or writing fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 6 || args.length > 7) throw new IllegalArgumentException("OUT_DIR FIRST_SEED FIRST_INDEX LAST_INDEX POOL BEST_OF [FORCE_MAP]");
        Path outputDirectory = Path.of(args[0]);
        long firstSeed = Long.parseLong(args[1]);
        int first = Integer.parseInt(args[2]);
        int last = Integer.parseInt(args[3]);
        int bestOf = Integer.parseInt(args[5]);
        if (first < 1 || last < first) throw new IllegalArgumentException("Invalid series range");
        var inputs = MatchInputs.load(args[4], bestOf);
        Map<io.github.unofficialret3.cssim.engine.core.TeamId, List<MapId>> preferences = Map.of();
        if (args.length == 7) {
            if (bestOf != 1) throw new IllegalArgumentException("Forced map requires BO1");
            var map = new MapId(args[6]);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map)))
                throw new IllegalArgumentException("Forced map is not in pool");
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map),
                                 inputs.setup().teamB().id(), List.of(map));
        }
        for (int index = first; index <= last; index++) {
            long seed = firstSeed + index - 1;
            Path output = outputDirectory.resolve(String.format("series-%04d.jsonl.gz", index));
            var session = new MatchSession(inputs, seed, preferences);
            try (var writer = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(output, StandardOpenOption.CREATE_NEW)),
                    StandardCharsets.UTF_8))) {
                Gate4SpatialCapture.capture(session, writer);
            }
            System.out.println(index + " " + seed + " " + session.engine().state().eventStream().contentHash());
            System.out.flush();
        }
    }
}
