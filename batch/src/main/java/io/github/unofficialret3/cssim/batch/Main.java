package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Side;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** D1–D5 CLI for independent rounds, deterministic parallel batches and attribute sweeps. */
public final class Main {
    private Main() { }

    /**
     * Runs the CLI with concise errors and nonzero exit status for invalid input.
     * @param args CLI options; --help documents defaults
     */
    public static void main(String[] args) {
        int status = execute(args, System.out, System.err);
        if (status != 0) System.exit(status);
    }

    /**
     * Executes without exiting the JVM, so argument/error behavior is testable.
     * @param args command options
     * @param out status output
     * @param err error output
     * @return zero on success, two on invalid input or I/O failure
     */
    public static int execute(String[] args, PrintStream out, PrintStream err) {
        if (args.length > 0 && args[0].equals("match")) return MatchCli.execute(java.util.Arrays.copyOfRange(args,1,args.length),out,err);
        try {
            Map<String,String> options = parse(args);
            if (options.containsKey("help")) { out.println(help()); return 0; }
            if (options.containsKey("demo")) { RoundDemo.main(new String[0]); return 0; }
            Scenario scenario = new Scenario(Inputs.roster(options.getOrDefault("a", ""), true), Inputs.roster(options.getOrDefault("b", ""), false),
                    Inputs.map(options.getOrDefault("map", "arena_01")), Inputs.weapons(options.getOrDefault("weapons", "")), options.getOrDefault("weapon", "ak_47"),
                    Side.valueOf(options.getOrDefault("a-side", "T").toUpperCase(Locale.ROOT)), Inputs.aiWeights(options.getOrDefault("ai-weights", "")));
            if (options.containsKey("tactics")) {
                var graphs=io.github.unofficialret3.cssim.engine.tactics.TacticsJson.load(Path.of(options.get("tactics")),scenario.map(),Inputs.roles());
                scenario = new Scenario(scenario.a(),scenario.b(),scenario.map(),scenario.weapons(),scenario.weaponId(),scenario.aSide(),scenario.aiWeights(),List.of(),graphs);
                scenario.toRoundSetup().tactics().validate(scenario.toRoundSetup());
            }
            int count = Integer.parseInt(options.getOrDefault("n", "10"));
            long seed = Long.parseLong(options.getOrDefault("seed", "42"));
            boolean parallel = !options.containsKey("serial");
            Path path = Path.of(options.getOrDefault("out", "batch-results.csv"));
            if (options.containsKey("audit-out")) {
                Path audit = Path.of(options.get("audit-out"));
                if (path.toAbsolutePath().normalize().startsWith(audit.toAbsolutePath().normalize()))
                    throw new IllegalArgumentException("--out must be outside --audit-out");
                var report = EncounterAudit.run(scenario,count,seed,audit);
                out.println(describe(report));
                out.println("CSV files: " + CsvReports.write(path,scenario,report));
                out.println("Encounter audit: " + audit);
            } else if (options.containsKey("compare-a")) {
                var variant = new Scenario(Inputs.roster(options.get("compare-a"),true),scenario.b(),scenario.map(),
                        scenario.weapons(),scenario.weaponId(),scenario.aSide(),scenario.aiWeights(),scenario.candidatePlans(),scenario.planGraphs());
                var comparison = BatchRunner.compare(scenario,variant,count,seed,parallel);
                out.println("Baseline\n" + describe(comparison.baseline()));
                out.println("Variant\n" + describe(comparison.variant()));
                out.printf(Locale.ROOT,"Paired A win-rate change: %+.2f percentage points; gained %d, lost %d, unchanged %d (%d shared seeds, %d total rounds)%n",
                        100*comparison.winRateChange(),comparison.gainedWins(),comparison.lostWins(),comparison.unchanged(),count,2*count);
                ComparisonCsv.write(path,scenario,variant,comparison);
                out.println("Paired CSV: " + path);
            } else if (options.containsKey("sweep")) {
                Skill skill = Skill.valueOf(options.get("sweep").replace('-', '_').toUpperCase(Locale.ROOT));
                double from = Double.parseDouble(options.getOrDefault("from", "50")), to = Double.parseDouble(options.getOrDefault("to", "90")), step = Double.parseDouble(options.getOrDefault("step", "5"));
                var points = BatchRunner.sweep(scenario, skill, from, to, step, count, seed, parallel, ignored -> { }, () -> false);
                for (SweepPoint point : points) {
                    out.println(skill + "=" + point.value());
                    out.println(describe(point.report()));
                }
                out.println("CSV files: " + CsvReports.writeSweep(path, scenario, points));
            } else if (options.containsKey("events-out")) {
                Path events = Path.of(options.get("events-out"));
                Path reportParent = path.toAbsolutePath().getParent();
                java.nio.file.Files.createDirectories(reportParent);
                java.nio.file.Files.createDirectories(events.toAbsolutePath());
                if (java.nio.file.Files.isSameFile(reportParent,events.toAbsolutePath()))
                    throw new IllegalArgumentException("--out must be outside --events-out to avoid overwriting neutral tables");
                BatchReport report;
                try (var export = EventExport.open(events, scenario, seed, count)) {
                    report = BatchRunner.runWithEvents(scenario, count, seed, export);
                }
                out.println(describe(report));
                out.println("CSV files: " + CsvReports.write(path, scenario, report));
                out.println("Neutral event export (serial, raw events only): " + events.toAbsolutePath());
            } else {
                var report = BatchRunner.run(scenario, count, seed, parallel);
                out.println(describe(report));
                out.println("CSV files: " + CsvReports.write(path, scenario, report));
            }
            out.println("Independent rounds with F6 tactical AI, one shared weapon, no armor/economy. Retain input files and code revision for replay.");
            return 0;
        } catch (IllegalArgumentException | IOException | java.io.UncheckedIOException error) {
            err.println("Batch error: " + error.getMessage() + "\nUse --help for usage.");
            return 2;
        }
    }

    /**
     * Formats principal metrics for both teams.
     * @param report completed batch
     * @return locale-independent human-readable summary
     */
    public static String describe(BatchReport report) {
        var text = new StringBuilder(report.rounds().size() + " independent rounds\n");
        for (TeamSummary team : report.teams()) text.append(String.format(Locale.ROOT,
                "%s: wins %d | win %.1f%% [95%% CI %.1f–%.1f%%] | kills/round %.2f | ADR %.2f | KAST %.1f%% | opening win %s | plant %.1f%%%n",
                team.team(), team.wins(), team.winRate().estimate()*100, team.winRate().low()*100, team.winRate().high()*100,
                team.killsPerRound(), team.adr(), team.kast()*100, Double.isNaN(team.openingWinRate()) ? "N/A" : String.format(Locale.ROOT,"%.1f%%",team.openingWinRate()*100),team.plantRate()*100));
        var d = report.duration();
        text.append(String.format(Locale.ROOT, "Duration: mean %.1fs | min %.1fs | p50 %.1fs | p90 %.1fs | max %.1fs",d.mean(),d.min(),d.median(),d.p90(),d.max()));
        return text.toString();
    }

    private static Map<String,String> parse(String[] args) {
        List<String> flags = List.of("help", "serial", "parallel", "demo");
        List<String> values = List.of("a", "b", "map", "weapons", "weapon", "n", "seed", "out", "a-side", "compare-a", "sweep", "from", "to", "step", "events-out", "ai-weights", "audit-out", "tactics");
        Map<String,String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--")) throw new IllegalArgumentException("Expected option, got " + args[i]);
            String key = args[i].substring(2);
            if (options.containsKey(key)) throw new IllegalArgumentException("Duplicate option --"+key);
            if (flags.contains(key)) options.put(key,"true");
            else if (values.contains(key) && i+1 < args.length && !args[i+1].startsWith("--")) options.put(key,args[++i]);
            else throw new IllegalArgumentException("Unknown option or missing value: --"+key);
        }
        if (options.containsKey("compare-a") && options.containsKey("sweep")) throw new IllegalArgumentException("Choose --compare-a or --sweep");
        if (options.containsKey("serial") && options.containsKey("parallel")) throw new IllegalArgumentException("Choose serial or parallel");
        if (!options.containsKey("sweep") && (options.containsKey("from") || options.containsKey("to") || options.containsKey("step"))) throw new IllegalArgumentException("Sweep bounds require --sweep");
        if (options.containsKey("demo") && options.size() != 1) throw new IllegalArgumentException("--demo is standalone");
        if (options.containsKey("events-out") && (options.containsKey("sweep") || options.containsKey("compare-a")))
            throw new IllegalArgumentException("--events-out cannot be combined with --sweep or --compare-a: round IDs would collide across points/arms");
        if (options.containsKey("events-out") && options.containsKey("parallel"))
            throw new IllegalArgumentException("--events-out streams one round at a time and therefore runs serially");
        if (options.containsKey("audit-out") && (options.containsKey("sweep") || options.containsKey("compare-a")
                || options.containsKey("events-out") || options.containsKey("parallel")))
            throw new IllegalArgumentException("--audit-out is serial and cannot combine with sweep/compare/events-out/parallel");
        return options;
    }

    private static String help() {
        return """
                batch --a teamA.json --b teamB.json --map arena_01 --n 10 --seed 42 --out r.csv
                Options: --a/--b roster JSON (default bundled average teams), --map ID or JSON path
                         --weapons catalog path, --weapon ID (default ak_47), --a-side T|CT (default T)
                         --n rounds per batch/point (1–100000, default 10), --seed first seed (default 42)
                         --serial | --parallel (default parallel), --out raw CSV (default batch-results.csv)
                         --ai-weights JSON path (default bundled scoring weights)
                         --tactics DIR (recursive compatible graph library; roster iglName enables selection)
                Sweep:   --sweep AIM|RIFLING|AWPING|REACTION|GAME_SENSE|CONSISTENCY|COMMUNICATION|DISCIPLINE
                         --from 50 --to 90 --step 5 (team A only; same seeds per point)
                Compare: --compare-a variantA.json (same seeds; --n pairs, 2*n rounds; paired CSV at --out)
                Events:  --events-out DIR writes the neutral event schema (rounds/kills/damages/
                         players/shots CSV plus source.json) for tools/refstats. Raw events only,
                         no derived metrics; runs serially; not combinable with sweep/compare.
                Audit:   --audit-out NEW_DIR writes read-only geometry/action/combat/death diagnostics, serially.
                Outputs: raw rounds, sibling -summary.csv and -players.csv. Undefined rates are blank.
                         One sample is one independent round; full matches arrive in Block J.
                Full match: batch match --help (series, replay, map diagnostics; separate from round mode).
                --demo retains the C5 single-round text log. --help prints this text.
                """;
    }
}
