import com.legend.Compiler; import java.nio.file.*; import java.util.*;
public class Joins { static volatile Object keep;
  public static void main(String[] a) throws Exception { var mx=(com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
    Class<?> ed=Class.forName(a[0]); int runs=Integer.parseInt(a[1]);
    for (String e : List.of("LITE","ENGINE")) { Object edition=ed.getField(e).get(null); var m=Compiler.class.getMethod("compileFailures",String.class,ed);
      for (int f=2; f<a.length; f++) { String s=Files.readString(Path.of(a[f])); List<?> r=null; for (int i=0;i<runs;i++) r=(List<?>) m.invoke(null,s,edition);
        double[] t=new double[runs]; long b0=mx.getThreadAllocatedBytes(Thread.currentThread().threadId()); for (int i=0;i<runs;i++){ long x=System.nanoTime(); keep=m.invoke(null,s,edition); t[i]=(System.nanoTime()-x)/1e6; } long b=(mx.getThreadAllocatedBytes(Thread.currentThread().threadId())-b0)/runs; Arrays.sort(t);
        System.out.printf("%-6s %-14s %7.1f ms %8.1f MB  mistakes %d %s%n",e,Path.of(a[f]).getFileName().toString().replace(".pure",""),t[runs/2],b/1e6,r.size(),r.isEmpty()?"":String.valueOf(((Throwable) r.get(0)).getMessage()).replaceAll("\\s+"," ").substring(0,Math.min(160,String.valueOf(((Throwable) r.get(0)).getMessage()).replaceAll("\\s+"," ").length()))); } } } }
