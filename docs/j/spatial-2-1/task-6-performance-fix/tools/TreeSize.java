import io.github.unofficialret3.cssim.engine.data.JsonParser;
import java.lang.management.*; import java.nio.file.*;
public class TreeSize { public static void main(String[] a) throws Exception {
  var mx=ManagementFactory.getMemoryMXBean();
  for (String f: a) { String t=Files.readString(Path.of(f)); System.gc(); long b=mx.getHeapMemoryUsage().getUsed();
    long t0=System.nanoTime(); Object tree=JsonParser.parse(t); long ms=(System.nanoTime()-t0)/1000000; System.gc(); long c=mx.getHeapMemoryUsage().getUsed();
    System.out.println(Path.of(f).getFileName()+" json="+t.length()/1024+"KiB parseTreeRetained="+(c-b)/1048576+"MiB parseMs="+ms+" "+(tree!=null)); } } }
