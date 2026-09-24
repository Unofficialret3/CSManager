package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.Damage;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.core.FireDamage;
import io.github.unofficialret3.cssim.engine.core.FireKill;
import io.github.unofficialret3.cssim.engine.core.Kill;
import io.github.unofficialret3.cssim.engine.core.PlayerBlinded;
import io.github.unofficialret3.cssim.engine.core.RoundEnded;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.core.UtilityActive;
import io.github.unofficialret3.cssim.engine.core.UtilityThrown;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Writes finished rounds into the neutral event schema that {@code tools/refstats} also
 * produces from real demo files (roadmap D6; the schema and the rules governing it are in
 * {@code data/reference/README.md}).
 *
 * <p><b>Raw facts only.</b> This exporter never writes a derived quantity — no opening
 * flag, no traded-death flag, no survival flag, no per-player totals. Those are computed
 * by the single shared metric implementation on both the simulated and the real side, and
 * the point of the golden test is that its results must reproduce {@link Statistics}'
 * independent Java reduction of the same rounds. Exporting the derived values here would
 * make that test compare a number against itself.
 *
 * <p><b>Empty means not applicable, never zero.</b> Columns the current simulation cannot
 * fill stay empty: there is no discrete headshot event ({@code DuelModel} scales the
 * expected magnitude of a landed hit rather than rolling a hit region), {@link Kill} and
 * {@link Damage} carry no positions or distance, and there is no economy, so equipment
 * values and buy types are unknown. {@code shots.csv} is written with its header and no
 * rows at all: expected-hit combat activity is not a physical shot count. An empty table states that
 * positively, where a missing file would be indistinguishable from a failed export.
 * {@code is_utility} and {@code has_armor} are written as {@code false} rather than empty:
 * those are true statements about the current scenario, not missing data.
 *
 * <p>Instances are not thread-safe and are used only from
 * {@link BatchRunner#runWithEvents}, which is serial for exactly this reason.
 */
public final class EventExport implements RoundEventSink, AutoCloseable {

    /** Value written into every row's {@code source} column. */
    public static final String SOURCE = "sim";
    /** Version of the neutral event schema this exporter writes. */
    public static final int SCHEMA_VERSION = 1;

    private static final String ROUNDS_HEADER =
            "round_id,source,seed,scenario_hash,map,ticks,duration_s,winner_side,end_reason,"
            + "bomb_planted,plant_s,defuse_s,eq_value_t,eq_value_ct,buy_type_t,buy_type_ct";
    private static final String KILLS_HEADER =
            "round_id,tick,t_s,attacker_id,attacker_side,victim_id,victim_side,weapon,headshot,"
            + "distance,attacker_x,attacker_y,victim_x,victim_y,event_index";
    private static final String DAMAGES_HEADER =
            "round_id,tick,t_s,attacker_id,victim_id,amount_health,amount_armor,weapon,is_utility,hitgroup,event_index";
    private static final String PLAYERS_HEADER =
            "round_id,player_id,team,name,side,equipment_value,has_armor,has_helmet";
    private static final String SHOTS_HEADER =
            "round_id,tick,t_s,attacker_id,weapon,distance,movement_state,hit,hitgroup,"
            + "dmg_health,dmg_armor,victim_id,victim_armored";

    private final Path directory;
    private final Scenario scenario;
    private final String scenarioHash;
    private final BufferedWriter rounds;
    private final BufferedWriter kills;
    private final BufferedWriter damages;
    private final BufferedWriter players;
    /** Batch-only raw utility diagnostics; never supplies decisions back to the engine. */
    private final BufferedWriter utility;
    private final BufferedWriter tactics;

    private EventExport(Path directory, Scenario scenario, BufferedWriter rounds, BufferedWriter kills,
                        BufferedWriter damages, BufferedWriter players, BufferedWriter utility, BufferedWriter tactics) {
        this.directory = directory;
        this.scenario = scenario;
        this.scenarioHash = scenario.fingerprint();
        this.rounds = rounds;
        this.kills = kills;
        this.damages = damages;
        this.players = players;
        this.utility = utility;
        this.tactics = tactics;
    }

    /**
     * Opens an export directory, replacing any table already there, and writes the headers
     * plus the {@code source.json} provenance sidecar that {@code tools/refstats} reads.
     *
     * @param directory destination directory; created together with missing parents
     * @param scenario the batch's read-only setup
     * @param firstSeed the batch's first seed, recorded for replay
     * @param count the number of rounds the batch will run, recorded for replay
     * @return an open exporter that must be closed to flush its tables
     * @throws IllegalArgumentException if count is invalid or the seed range overflows
     * @throws IOException if the directory or an initial file cannot be written
     * @throws NullPointerException if {@code directory} or {@code scenario} is null
     */
    public static EventExport open(Path directory, Scenario scenario, long firstSeed, int count) throws IOException {
        java.util.Objects.requireNonNull(directory);
        java.util.Objects.requireNonNull(scenario);
        if (count < 1 || count > BatchRunner.MAX_ROUNDS || firstSeed > Long.MAX_VALUE-(count-1L))
            throw new IllegalArgumentException("Invalid round count or overflowing seed range");
        Path absolute = directory.toAbsolutePath();
        Files.createDirectories(absolute);
        List<BufferedWriter> opened = new ArrayList<>();
        try {
            opened.add(writer(absolute, "rounds.csv", ROUNDS_HEADER));
            opened.add(writer(absolute, "kills.csv", KILLS_HEADER));
            opened.add(writer(absolute, "damages.csv", DAMAGES_HEADER));
            opened.add(writer(absolute, "players.csv", PLAYERS_HEADER));
            opened.add(writer(absolute, "utility.csv", "round_id,tick,t_s,event_index,event,kind,thrower_id,victim_id,target_x,target_y,zone,active_ticks,full_blind_ticks,fade_ticks"));
            opened.add(writer(absolute, "tactics.csv", "round_id,tick,side,player_id,reason,detail"));
            EventExport export = new EventExport(absolute, scenario, opened.get(0), opened.get(1), opened.get(2), opened.get(3), opened.get(4), opened.get(5));
            writer(absolute, "shots.csv", SHOTS_HEADER).close();
            Files.writeString(absolute.resolve("source.json"), export.provenance(firstSeed, count), StandardCharsets.UTF_8);
            return export;
        } catch (IOException | RuntimeException failure) {
            for (BufferedWriter writer : opened) {
                try { writer.close(); } catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
            }
            throw failure;
        }
    }

    /**
     * Absolute paths of the tables this exporter writes, in a stable order.
     *
     * @return rounds, kills, damages, players, shots, utility diagnostics and the provenance sidecar
     */
    public List<Path> paths() {
        return List.of("rounds.csv", "kills.csv", "damages.csv", "players.csv", "shots.csv", "utility.csv", "tactics.csv", "source.json")
                .stream().map(directory::resolve).toList();
    }

    /**
     * Appends one finished round to every table.
     *
     * @param index zero-based batch index, used as {@code round_id}
     * @param seed the actual engine seed for this round
     * @param stream the round's complete event stream
     * @throws IOException if a table cannot be appended to
     * @throws IllegalArgumentException if the stream contains no {@link RoundEnded} or unsupported fire damage/deaths
     */
    @Override
    public void accept(int index, long seed, EventStream stream) throws IOException {
        RoundEnded end = null;
        Integer plantTick = null;
        if (stream.events().stream().noneMatch(RoundEnded.class::isInstance))
            throw new IllegalArgumentException("Cannot export an unfinished round");
        if (stream.events().stream().anyMatch(e -> e instanceof FireDamage || e instanceof FireKill))
            throw new IllegalArgumentException("Fire damage/death export is not supported");
        int eventIndex = 0;
        for (Event event : stream.events()) {
            switch (event) {
                case Kill kill -> kills.write(Csv.row(List.of(index, kill.tickIndex(), seconds(kill.tickIndex()),
                        kill.killer().value(), side(kill.killer().value()), kill.victim().value(), side(kill.victim().value()),
                        kill.weapon().id(), "", "", "", "", "", "", eventIndex)));
                case Damage hit -> damages.write(Csv.row(Arrays.asList(index, hit.tickIndex(), seconds(hit.tickIndex()),
                        hit.attacker().value(), hit.victim().value(), Double.toString(hit.amount()), "", hit.weapon().id(), false, "", eventIndex)));
                case BombPlanted planted -> { if (plantTick == null) plantTick = planted.tickIndex(); }
                case RoundEnded ended -> end = ended;
                case io.github.unofficialret3.cssim.engine.core.EconomyAdjusted ignored -> throw new IllegalArgumentException("Round-only consumer cannot consume economy events");
                case io.github.unofficialret3.cssim.engine.core.RoundLifecycle ignored -> throw new IllegalArgumentException("Round-only consumer cannot consume a repeated-round stream");
                case io.github.unofficialret3.cssim.engine.core.CombatActivity ignored -> { }
                case Tick ignored -> { }
                case UtilityThrown thrown -> utility.write(Csv.row(List.of(index, thrown.tickIndex(), seconds(thrown.tickIndex()),
                        eventIndex, "THROWN", thrown.kind(), thrown.thrower().value(), "", thrown.target().x(), thrown.target().y(), "", "", "", "")));
                case UtilityActive active -> utility.write(Csv.row(List.of(index, active.tickIndex(), seconds(active.tickIndex()),
                        eventIndex, "ACTIVE", active.kind(), "", "", "", "", active.zone() == null ? "" : active.zone().value(), active.ticksLeft(), "", "")));
                case PlayerBlinded blind -> utility.write(Csv.row(List.of(index, blind.tickIndex(), seconds(blind.tickIndex()),
                        eventIndex, "BLINDED", "FLASH", blind.thrower().value(), blind.victim().value(), "", "", "", "", blind.fullBlindTicks(), blind.fadeTicks())));
                // The H4 AI never throws fire; fail rather than silently publish incomplete deaths/ADR.
                case FireDamage ignored -> throw new IllegalArgumentException("Fire damage export is not supported");
                case io.github.unofficialret3.cssim.engine.core.TacticEvent t -> tactics.write(Csv.row(List.of(index,t.tickIndex(),t.side(),t.player()==null ? "" : t.player().value(),t.kind(),t.detail())));
                case FireKill ignored -> throw new IllegalArgumentException("Fire kill export is not supported");
            }
            eventIndex++;
        }
        if (end == null) throw new IllegalArgumentException("Cannot export an unfinished round");
        rounds.write(Csv.row(Arrays.asList(index, SOURCE, seed, scenarioHash, scenario.map().mapId().value(),
                end.tickIndex(), seconds(end.tickIndex()), end.outcome().winner(), end.outcome().reason(),
                plantTick != null, plantTick == null ? "" : seconds(plantTick),
                end.outcome().reason() == io.github.unofficialret3.cssim.engine.core.RoundEndReason.BOMB_DEFUSED ? seconds(end.tickIndex()) : "", "", "", "", "")));
        for (int id = 1; id <= 10; id++) {
            players.write(Csv.row(Arrays.asList(index, id, id <= 5 ? "A" : "B", name(id), side(id), "", false, "")));
        }
    }

    /**
     * Flushes and closes every table.
     *
     * @throws IOException if a table cannot be flushed
     */
    @Override
    public void close() throws IOException {
        IOException failure = null;
        for (BufferedWriter writer : List.of(rounds, kills, damages, players, utility, tactics)) {
            try {
                writer.close();
            } catch (IOException error) {
                if (failure == null) failure = error;
                else failure.addSuppressed(error);
            }
        }
        if (failure != null) throw failure;
    }

    private static BufferedWriter writer(Path directory, String name, String header) throws IOException {
        BufferedWriter writer = Files.newBufferedWriter(directory.resolve(name), StandardCharsets.UTF_8);
        try {
            writer.write(header);
            writer.write('\n');
            return writer;
        } catch (IOException failure) {
            try { writer.close(); } catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
            throw failure;
        }
    }

    private String provenance(long firstSeed, int count) {
        List<String> fields = new ArrayList<>();
        fields.add(json("schemaVersion") + ": " + SCHEMA_VERSION);
        fields.add(json("source") + ": " + json(SOURCE));
        fields.add(json("scenarioHash") + ": " + json(scenarioHash));
        fields.add(json("map") + ": " + json(scenario.map().mapId().value()));
        fields.add(json("weaponRevision") + ": " + json(scenario.weapons().revision()));
        fields.add(json("weaponId") + ": " + json(scenario.weaponId()));
        fields.add(json("teamA") + ": " + json(scenario.a().name()));
        fields.add(json("teamB") + ": " + json(scenario.b().name()));
        fields.add(json("aSide") + ": " + json(scenario.aSide().toString()));
        fields.add(json("firstSeed") + ": " + firstSeed);
        fields.add(json("rounds") + ": " + count);
        fields.add(json("engineTickMs") + ": " + Engine.TICK_MS);
        fields.add(json("utilityPolicy") + ": " + json("H1-H4: one smoke and two flashes per player; no AI molotov; utility.csv contains raw exposures, not flash assists"));
        fields.add(json("note") + ": " + json("Raw engine events only. Empty cells mean not applicable, never zero. "
                + "Derived metrics are computed by tools/refstats, not by this exporter."));
        return "{\n  " + String.join(",\n  ", fields) + "\n}\n";
    }

    private static String json(String text) {
        var quoted = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> quoted.append("\\\"");
                case '\\' -> quoted.append("\\\\");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                case '\t' -> quoted.append("\\t");
                default -> {
                    if (c < 0x20) quoted.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
                    else quoted.append(c);
                }
            }
        }
        return quoted.append('"').toString();
    }

    private static double seconds(int tickIndex) {
        return tickIndex * Engine.TICK_MS / 1000.0;
    }

    private Side side(int playerId) {
        Side aSide = scenario.aSide();
        return playerId <= 5 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
    }

    private String name(int playerId) {
        Roster roster = playerId <= 5 ? scenario.a() : scenario.b();
        return roster.players().get((playerId - 1) % 5).name();
    }
}
