package io.github.unofficialret3.cssim.batch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

/** Optional read-only encounter diagnostics, streamed one independent round at a time. */
public final class EncounterAudit {
    private EncounterAudit() { }

    /**
     * Runs the production setup with a read-only observer and writes diagnostic CSV tables.
     * Every round retains only its own tick snapshots; existing output directories are refused.
     * @param scenario immutable production setup
     * @param count independent rounds, in the normal batch range
     * @param seed first seed
     * @param directory new output directory
     * @return ordinary batch statistics, identical to an unobserved run
     * @throws IllegalArgumentException if count or seed range is invalid
     * @throws IOException if output exists or cannot be written
     * @throws NullPointerException if scenario or directory is null
     */
    public static BatchReport run(Scenario scenario, int count, long seed, Path directory) throws IOException {
        java.util.Objects.requireNonNull(scenario); java.util.Objects.requireNonNull(directory);
        if (count < 1 || count > BatchRunner.MAX_ROUNDS || seed > Long.MAX_VALUE-(count-1L))
            throw new IllegalArgumentException("Invalid audit count or seed range");
        Path absolute = directory.toAbsolutePath();
        Files.createDirectories(absolute.getParent());
        Files.createDirectory(absolute);
        Files.writeString(absolute.resolve("setup.txt"), "encounter-audit-v1\nscenario_hash="+scenario.fingerprint()
                +"\nfirst_seed="+seed+"\nrounds="+count+"\n"+scenario+"\n", StandardCharsets.UTF_8);
        var samples = new ArrayList<RoundSample>();
        try (var rounds = Files.newBufferedWriter(absolute.resolve("encounters.csv"));
             var deaths = Files.newBufferedWriter(absolute.resolve("deaths.csv"));
             var combat = Files.newBufferedWriter(absolute.resolve("combat.csv"));
             var actions = Files.newBufferedWriter(absolute.resolve("actions.csv"))) {
            rounds.write("seed,event_hash,winner,duration_s,first_los_s,first_directed_s,first_mutual_s,first_observer,first_target,first_acquired_s,first_fired_s,first_kill_tick_s,first_kill_exact_s,opening_killer,opening_victim\n");
            deaths.write("seed,event_index,tick,t_s,killer,killer_side,victim,victim_side,distance,killer_action,victim_action,killer_exposed_to_survivors,victim_teammates_targeting_killer,victim_nearest_mate_distance,traded_2s,traded_3s,traded_5s,trader,trade_delay_tick_s,trade_delay_exact_s,trader_already_targeting,trader_already_fired,trader_trade_action_at_death,trader_trade_action_after_death,trader_already_sees_killer,trader_distance_to_victim,killer_exposed_fraction_after_kill,killer_displacement_until_trade,killer_x,killer_y,victim_x,victim_y\n");
            combat.write("seed,event_index,tick,t_s,kind,player,target,side,distance,action,zone,target_zone,x,y,target_x,target_y,target_sees_player,facing,target_facing\n");
            actions.write("seed,tick,player,side,action,zone,x,y\n");
            for (int i = 0; i < count; i++) {
                var trace = new EncounterTrace(scenario, seed+i);
                var events = BatchRunner.play(scenario,seed+i,trace);
                trace.write(events,rounds,deaths,combat,actions);
                samples.add(Statistics.analyze(i,seed+i,scenario,events));
            }
        }
        return Statistics.summarize(samples);
    }
}
