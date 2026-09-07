package io.github.unofficialret3.cssim.batch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Locale-independent CSV reports, with seed hashes and explicit metric denominators. */
public final class CsvReports {
    private CsvReports() { }

    /**
     * Writes raw rounds plus sibling summary and player CSVs. Existing chosen outputs are replaced.
     * @param out raw-round CSV path
     * @param scenario baseline setup
     * @param report finished batch
     * @return the three written absolute paths
     * @throws IOException if an output cannot be written
     */
    public static List<Path> write(Path out, Scenario scenario, BatchReport report) throws IOException {
        return writePoints(out, scenario, List.of(new SweepPoint(null, -1, report)));
    }

    /**
     * Writes a sweep's raw results and aggregate win-rate curves, preserving point and seed order.
     * @param out raw-round CSV path
     * @param scenario baseline setup
     * @param points completed sweep
     * @return the three written absolute paths
     * @throws IOException if writing fails
     * @throws IllegalArgumentException if no points exist
     */
    public static List<Path> writeSweep(Path out, Scenario scenario, List<SweepPoint> points) throws IOException {
        return writePoints(out, scenario, points);
    }

    /**
     * Serializes only raw round results, useful for serial/parallel reproducibility checks.
     * @param scenario input setup
     * @param report completed batch
     * @return canonical UTF-8-ready CSV text with LF line endings
     */
    public static String roundsCsv(Scenario scenario, BatchReport report) {
        return texts(scenario, List.of(new SweepPoint(null, -1, report))).get(0);
    }

    private static List<Path> writePoints(Path out, Scenario scenario, List<SweepPoint> points) throws IOException {
        if (points.isEmpty()) throw new IllegalArgumentException("No sweep points to export");
        List<String> texts = texts(scenario, points);
        Path absolute = out.toAbsolutePath();
        Files.createDirectories(absolute.getParent());
        String name = absolute.getFileName().toString();
        String stem = name.endsWith(".csv") ? name.substring(0, name.length()-4) : name;
        List<Path> paths = List.of(absolute, absolute.resolveSibling(stem+"-summary.csv"), absolute.resolveSibling(stem+"-players.csv"));
        for (int i = 0; i < paths.size(); i++) Files.writeString(paths.get(i), texts.get(i), StandardCharsets.UTF_8);
        return paths;
    }

    private static List<String> texts(Scenario scenario, List<SweepPoint> points) {
        String common = "skill,value,scenario_hash,map,weapon_revision,weapon,team_a,team_b,a_side";
        var rounds = new StringBuilder(common+",index,seed,winner,reason,ticks,seconds,planted,event_hash\n");
        var summary = new StringBuilder(common+",team,rounds,wins,win_rate,ci95_low,ci95_high,kills_per_round,adr_per_player_round,kast,opening_rate,opening_win_rate,plant_rate,mean_seconds,min_seconds,p50_seconds,p90_seconds,max_seconds\n");
        var players = new StringBuilder(common+",team,player_id,player_name,rounds,kills_per_round,deaths_per_round,assists_per_round,adr,kast,opening_attempt_rate,opening_win_rate\n");
        for (SweepPoint point : points) {
            Scenario actual = point.skill() == null ? scenario : scenario.varying(point.skill(), point.value());
            List<Object> prefix = List.of(point.skill() == null ? "" : point.skill(), point.skill() == null ? "" : point.value(),
                    actual.fingerprint(), scenario.map().mapId().value(), scenario.weapons().revision(), scenario.weaponId(), scenario.a().name(), scenario.b().name(), scenario.aSide());
            BatchReport report = point.report();
            for (RoundSample round : report.rounds()) append(rounds, prefix, round.index(), round.seed(), round.winner(), round.reason(), round.ticks(),
                    round.ticks()*io.github.unofficialret3.cssim.engine.core.Engine.TICK_MS/1000.0, round.planted(), round.eventHash());
            for (TeamSummary team : report.teams()) {
                var d = report.duration();
                append(summary, prefix, team.team(), report.rounds().size(), team.wins(), team.winRate().estimate(), team.winRate().low(), team.winRate().high(),
                        team.killsPerRound(), team.adr(), team.kast(), team.openingRate(), team.openingWinRate(), team.plantRate(), d.mean(), d.min(), d.median(), d.p90(), d.max());
            }
            for (PlayerSummary player : report.players()) append(players, prefix, player.team(), player.id(), player.name(), report.rounds().size(), player.killsPerRound(),
                    player.deathsPerRound(), player.assistsPerRound(), player.adr(), player.kast(), player.openingAttemptRate(), player.openingWinRate());
        }
        return List.of(rounds.toString(), summary.toString(), players.toString());
    }

    private static void append(StringBuilder text, List<Object> prefix, Object... values) {
        List<Object> row = new ArrayList<>(prefix); row.addAll(List.of(values));
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) text.append(',');
            Object value = row.get(i);
            String cell = value instanceof Double d ? (Double.isFinite(d) ? String.format(Locale.ROOT, "%.8f", d) : "") : value.toString();
            text.append('"').append(cell.replace("\"", "\"\"")).append('"');
        }
        text.append('\n');
    }
}
