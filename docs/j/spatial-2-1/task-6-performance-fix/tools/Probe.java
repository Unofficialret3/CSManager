package io.github.unofficialret3.cssim.batch;
import io.github.unofficialret3.cssim.engine.core.*;
import java.lang.management.*;
public final class Probe {
  // args: mode(load|run) fixtureIndex matches pauseSeconds
  public static void main(String[] a) throws Exception {
    long t=System.nanoTime();
    var inputs=MatchInputs.load("",1);
    System.out.println("loadMs="+(System.nanoTime()-t)/1000000);
    report("after-load");
    if (a[0].equals("run")) {
      int idx=Integer.parseInt(a[1]), n=Integer.parseInt(a[2]);
      for(int i=0;i<n;i++){ int f = idx<0? i%8 : idx; var s=SpatialAcceptance.fixture(inputs,f,210100L+f);
        while(!s.engine().isFinished()) s.advance(2000,true);
        System.out.println("match "+i+" fixture "+f+" ticks "+s.engine().state().tickIndex()+" events "+s.engine().state().eventStream().events().size());
        report("after-match-"+i);
        if (i==n-1 && a.length>3) { System.out.println("PAUSE pid="+ProcessHandle.current().pid()); System.out.flush(); Thread.sleep(Integer.parseInt(a[3])*1000L); System.out.println(s.hashCode()); }
      }
    } else if (a.length>3) { System.out.println("PAUSE pid="+ProcessHandle.current().pid()); System.out.flush(); Thread.sleep(Integer.parseInt(a[3])*1000L);}    
    System.out.println("atlasRepoRetainedBytes="+io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository.ACTIVE.retainedBytes()+" residentAtlases="+io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository.ACTIVE.residentAtlasCount()); report("end");
  }
  static void report(String l){ System.gc(); var m=ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
    long peak=ManagementFactory.getMemoryPoolMXBeans().stream().filter(p->p.getType()==MemoryType.HEAP).mapToLong(p->p.getPeakUsage().getUsed()).sum();
    long comm=m.getCommitted();
    System.out.println(l+" liveAfterGC="+m.getUsed()/1048576+"MiB committed="+comm/1048576+"MiB poolPeakSum="+peak/1048576+"MiB"); }
}
