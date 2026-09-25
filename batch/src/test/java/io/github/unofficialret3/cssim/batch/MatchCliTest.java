package io.github.unofficialret3.cssim.batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class MatchCliTest {
    @Test void installedModeRunsAndReplaysTheSameFullSeries(@TempDir Path temp) throws Exception {
        var out=new PrintStream(new ByteArrayOutputStream());var errors=new ByteArrayOutputStream();var err=new PrintStream(errors);
        Path first=temp.resolve("live"),second=temp.resolve("replay");
        assertEquals(0,Main.execute(new String[]{"match","--config",MatchInputs.DIAGNOSTIC_POOL,"--best-of","1","--seed","101","--out",first.toString()},out,err),errors.toString());
        Path replay=first.resolve("series-0001/replay.json");assertTrue(Files.exists(replay));
        assertEquals(0,Main.execute(new String[]{"match","--config",MatchInputs.DIAGNOSTIC_POOL,"--replay",replay.toString(),"--budget","1","--out",second.toString()},out,err),errors.toString());
        assertEquals(Files.readString(first.resolve("series-0001/result.json")),Files.readString(second.resolve("series-0001/result.json")));
        assertEquals(Files.readString(first.resolve("series-0001/players.csv")),Files.readString(second.resolve("series-0001/players.csv")));
        assertEquals(2,Main.execute(new String[]{"match","--config",MatchInputs.DIAGNOSTIC_POOL,"--out",first.toString()},out,err));
    }
    @Test void invalidMatchOptionsDoNotFallThroughToRoundMode(@TempDir Path temp) {
        var stream=new PrintStream(new ByteArrayOutputStream());
        assertEquals(2,Main.execute(new String[]{"match","--config",MatchInputs.DIAGNOSTIC_POOL,"--budget","0","--out",temp.resolve("invalid").toString()},stream,stream));
        assertEquals(2,Main.execute(new String[]{"match","--config",MatchInputs.DIAGNOSTIC_POOL,"--replay","x","--seed","42"},stream,stream));
        assertFalse(Files.exists(temp.resolve("invalid")));
    }
}
