package io.github.unofficialret3.cssim.manager.career;
import java.nio.file.Path;
/** Child-process entry used by the integration test to prove byte-identical output of independent JVMs. */
public final class ShortCareerMain {
    private ShortCareerMain() { }
    /** Runs the scripted funded three-season career.
     * @param args seed and fresh output directory
     * @throws Exception on any failure
     */
    public static void main(String[] args) throws Exception {
        var result=CareerRunner.run(Long.parseLong(args[0]),ScriptedMarket.fundedCard(),ScriptedMarket.shortInputs(),3,r->{ },ScriptedMarket::firstWindow);
        result.report().write(Path.of(args[1]));
    }
}
