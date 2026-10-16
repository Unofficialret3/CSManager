package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import java.nio.file.Path;
/** Child-process entry: loads a saved career in a fresh JVM, plays on to the last season and writes the canonical summary. */
public final class ResumeMain {
    private ResumeMain() { }
    /** Runs the resumed career.
     * @param args database file, career id, last season, "true" if saved after the scripted window actions, output directory
     * @throws Exception on any failure
     */
    public static void main(String[] args) throws Exception {
        var base=ScriptedMarket.shortInputs();
        try(var db=Database.open(Path.of(args[0]))) {
            var store=new SqliteCareerStore(db);var career=store.load(new SqliteCareerStore.CareerId(args[1]),base);
            var result=CareerRunner.resume(career,base,Integer.parseInt(args[2]),r->{ },ScriptedMarket::firstWindow,(label,c)->{ },Boolean.parseBoolean(args[3]));
            result.report().write(Path.of(args[4]));
        }
    }
}
