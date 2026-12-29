import org.junit.platform.launcher.*; import org.junit.platform.launcher.core.*; import org.junit.platform.launcher.listeners.*; import org.junit.platform.engine.discovery.DiscoverySelectors; import java.nio.file.*; import java.util.*;
/** RunEach <list file> <done dir>: takes the next class no other process has taken, runs it, and says at once what failed. */
public final class RunEach {
    public static void main(String[] a) throws Exception {
        for (String c : Files.readAllLines(Path.of(a[0]))) {
            try { Files.createFile(Path.of(a[1], c)); } catch (FileAlreadyExistsException taken) { continue; }
            long t = System.nanoTime(); var l = new SummaryGeneratingListener();
            LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request().selectors(DiscoverySelectors.selectClass(c)).build(), l);
            var s = l.getSummary(); StringBuilder o = new StringBuilder("CLASS " + c + " found " + s.getTestsFoundCount() + " failed " + s.getTotalFailureCount() + " ms " + (System.nanoTime() - t) / 1_000_000 + "\n");
            s.getFailures().forEach(f -> { o.append("  FAIL ").append(c.substring(c.lastIndexOf('.') + 1)).append(" | ").append(f.getTestIdentifier().getDisplayName()).append(": ").append(String.valueOf(f.getException()).replace("\n", "<NL>")).append("\n");
                if (System.getenv("STACK") != null) for (Throwable x = f.getException(); x != null; x = x.getCause()) { o.append("    ^ ").append(String.valueOf(x.getMessage()).split("\n")[0]).append("\n"); int n = 0; for (StackTraceElement e : x.getStackTrace()) if (e.getClassName().startsWith("com.legend") && n++ < 30) o.append("      at ").append(e).append("\n"); } });
            System.out.print(o); System.out.flush(); Files.writeString(Path.of(a[1], c), "done");
        }
        System.exit(0);
    }
}
