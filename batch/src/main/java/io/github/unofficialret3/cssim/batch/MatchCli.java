package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.TeamId;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Full-series CLI entry point, distinct from independent round measurement. */
public final class MatchCli {
    /** Static CLI only. */
    private MatchCli() { }
    /** Runs complete series or replays through the same paced session as the desktop.
     * @param args match-mode options
     * @param out normal output
     * @param err diagnostic errors
     * @return 0 on completion, 2 for invalid input/I/O, 3 for a safety abort
     */
    public static int execute(String[] args,PrintStream out,PrintStream err) {
        try {
            var options=new LinkedHashMap<String,String>();
            for(int i=0;i<args.length;i++) {
                String key=args[i];
                if(key.equals("--help")) { out.println("batch match [--config pool.json|diagnostic] [--best-of 1|3|5] [--seed 42] [--n 1] --out NEW_DIR [--replay replay.json] [--budget 2000] [--maps-only] [--force-map MAPID]");return 0; }
                if(key.equals("--maps-only")) { if(options.put(key,"true")!=null)throw new IllegalArgumentException("Duplicate option");continue; }
                if(!List.of("--config","--best-of","--seed","--n","--out","--replay","--budget","--force-map").contains(key)||i+1==args.length)
                    throw new IllegalArgumentException("Unknown/missing match option: "+key);
                if(options.put(key,args[++i])!=null)throw new IllegalArgumentException("Duplicate match option: "+key);
            }
            int count=Integer.parseInt(options.getOrDefault("--n","1")),budget=Integer.parseInt(options.getOrDefault("--budget","2000"));
            long seed=Long.parseLong(options.getOrDefault("--seed","42"));
            if(count<1||count>1000||budget<1||seed>Long.MAX_VALUE-count+1)throw new IllegalArgumentException("Invalid count/budget/seed range");
            if(options.containsKey("--replay") && (count!=1 || options.containsKey("--seed") || options.containsKey("--best-of") || options.containsKey("--maps-only")))
                throw new IllegalArgumentException("Replay uses its recorded seed/format and cannot combine with map-only mode or multiple runs");
            var inputs=MatchInputs.load(options.getOrDefault("--config",""),Integer.parseInt(options.getOrDefault("--best-of","3")));
            Map<TeamId,List<MapId>> forcedPreferences=Map.of();
            if(options.containsKey("--force-map")) {
                var forced=new MapId(options.get("--force-map"));
                boolean inPool=inputs.setup().mapPool().stream().anyMatch(round->round.map().mapId().equals(forced));
                if(!inPool)throw new IllegalArgumentException("--force-map is not in the loaded map pool: "+forced.value());
                forcedPreferences=Map.of(inputs.setup().teamA().id(),List.of(forced),inputs.setup().teamB().id(),List.of(forced));
            }
            Path destination=Path.of(options.getOrDefault("--out","match-results"));
            if(Files.exists(destination))throw new IllegalArgumentException("Output already exists: "+destination);
            var reports=inputs.setup().mapPool().stream().map(MapReadiness::inspect).toList();
            Files.createDirectories(destination);
            Files.writeString(destination.resolve("map-readiness.json"),JsonWriter.write(reports));
            out.println(inputs.name());
            if(options.containsKey("--maps-only"))return 0;
            boolean aborted=false;
            for(int i=0;i<count;i++) {
                var session=options.containsKey("--replay")?MatchSession.replay(inputs,Files.readString(Path.of(options.get("--replay"))))
                        :options.containsKey("--force-map")?new MatchSession(inputs,seed+i,forcedPreferences):new MatchSession(inputs,seed+i);
                while(!session.engine().isFinished()&&!session.atReplayPrefixEnd()) session.advance(budget,true);
                if(session.atReplayPrefixEnd())throw new IllegalArgumentException("Replay is a valid prefix, not a completed series; resume in desktop");
                MatchExport.write(destination.resolve(String.format(Locale.ROOT,"series-%04d",i+1)),session);
                out.println(MatchExport.summary(session));aborted|=session.engine().isAborted();
            }
            return aborted?3:0;
        } catch(IOException|UncheckedIOException|IllegalArgumentException|IllegalStateException error) { err.println(error.getMessage());return 2; }
    }
}
