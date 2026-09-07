package io.github.unofficialret3.cssim.batch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Paired raw outcomes retain both scenario fingerprints and event hashes for auditing. */
public final class ComparisonCsv {
    private ComparisonCsv() { }

    /**
     * Writes one row per shared seed, using UTF-8 and stable LF line endings.
     * @param path destination; parent directories are created
     * @param baseline reference inputs used to produce the report
     * @param variant changed inputs used to produce the report
     * @param report aligned results
     * @throws IOException if directories or output cannot be written
     * @throws NullPointerException if an argument is null
     */
    public static void write(Path path, Scenario baseline, Scenario variant, ComparisonReport report) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(path,format(baseline,variant,report),StandardCharsets.UTF_8);
    }

    /**
     * Formats paired observations; delta is variant minus baseline for team A.
     * @param baseline reference inputs
     * @param variant changed inputs
     * @param report paired results
     * @return deterministic CSV containing numeric fields, enum names and hexadecimal hashes
     * @throws NullPointerException if an argument is null
     */
    public static String format(Scenario baseline, Scenario variant, ComparisonReport report) {
        var text = new StringBuilder("index,seed,baseline_scenario,variant_scenario,baseline_a_side,variant_a_side,baseline_a_win,variant_a_win,a_win_delta,baseline_ticks,variant_ticks,baseline_reason,variant_reason,baseline_event_hash,variant_event_hash\n");
        String aHash = baseline.fingerprint(), bHash = variant.fingerprint();
        for (int i = 0; i < report.baseline().rounds().size(); i++) {
            var a = report.baseline().rounds().get(i); var b = report.variant().rounds().get(i);
            int aWin = a.winner() == a.aSide() ? 1 : 0, bWin = b.winner() == b.aSide() ? 1 : 0;
            text.append(i).append(',').append(a.seed()).append(',').append(aHash).append(',').append(bHash)
                    .append(',').append(a.aSide()).append(',').append(b.aSide()).append(',').append(aWin).append(',').append(bWin)
                    .append(',').append(bWin-aWin).append(',').append(a.ticks()).append(',').append(b.ticks())
                    .append(',').append(a.reason()).append(',').append(b.reason()).append(',').append(a.eventHash()).append(',').append(b.eventHash()).append('\n');
        }
        return text.toString();
    }
}
