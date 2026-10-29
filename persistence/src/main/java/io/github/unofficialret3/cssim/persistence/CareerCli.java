package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import java.nio.file.*;
import java.util.*;
/** Headless multi-season career with a savegame: {@code --db FILE} saves at every window and at the end; {@code --resume ID} continues a stored career;
 * {@code --list} shows the stored careers. AI clubs act under the same rules as the human; no market actions are scripted here. */
public final class CareerCli {
    private CareerCli() { }
    /** Runs the CLI.
     * @param args paired options: --db, --seasons, --seed, --resume, --rules, --config, --threads (parallel simulation, same result as one thread), --out; or --list with --db
     * @throws Exception if rules, content, the savegame or the output cannot be handled
     */
    public static void main(String[] args) throws Exception {
        var options=new LinkedHashMap<String,String>();boolean list=false;
        for(int i=0;i<args.length;i++) {
            if(args[i].equals("--list")) { list=true;continue; }
            if(i+1>=args.length||!List.of("--db","--seasons","--seed","--resume","--rules","--config","--out","--threads").contains(args[i])||options.put(args[i],args[i+1])!=null)
                throw new IllegalArgumentException("Usage: --db FILE (--list | [--seed N] [--seasons N] [--resume ID] [--rules JSON] [--config POOL] [--threads N] [--out DIR])");
            i++;
        }
        if(!options.containsKey("--db"))throw new IllegalArgumentException("--db is required");
        try(var db=Database.open(Path.of(options.get("--db")))) {
            var store=new SqliteCareerStore(db);
            if(list) { for(var c:store.list())System.out.println(c.id().value()+"  seed "+c.seed()+"  revision "+c.revision()+"  created "+c.createdUtc());return; }
            var rules=options.containsKey("--rules")?PrototypeRulesJson.read(Files.readString(Path.of(options.get("--rules")))):PrototypeRulesJson.bundled();
            var content=MatchInputs.load(options.getOrDefault("--config",""),rules.bestOf());int seasons=Integer.parseInt(options.getOrDefault("--seasons","1"));
            CareerState start;SqliteCareerStore.CareerId id;
            if(options.containsKey("--resume")) { id=new SqliteCareerStore.CareerId(options.get("--resume"));start=store.load(id,content);System.out.println("Resuming at season "+start.clock().seasonIndex()+" week "+start.clock().weekInSeason()); }
            else {
                var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();long seed=Long.parseLong(options.getOrDefault("--seed","42"));
                start=CareerState.initial(seed,rules,Optional.empty(),DevelopmentRulesJson.bundled(),maps);id=store.create(seed,ContentFingerprint.of(content));store.save(id,start);
            }
            final var career=id;int[] count={0};
            int threads=Integer.parseInt(options.getOrDefault("--threads","1"));
            CareerRunner.Result result;
            try(var pool=threads>1?CareerRunner.parallel(threads):null) {
                result=CareerRunner.resume(start,content,seasons,r->System.out.println("Series "+(++count[0])+": "+r.fixtureId().value()+" winner="+r.winner().value()),c->c,
                    (label,c)->{ if(label.startsWith("window-start:"))store.save(career,c); },false,pool!=null?pool:CareerRunner.engine());
            }
            store.save(career,result.career());
            System.out.println("Career "+id.value()+" saved at revision "+result.career().revision()+(result.report().collapse().map(c->"; ended early in season "+c.season()+" week "+c.week()+": "+c.reason()).orElse("")));
            if(options.containsKey("--out"))result.report().write(Path.of(options.get("--out")));
        }
    }
}
