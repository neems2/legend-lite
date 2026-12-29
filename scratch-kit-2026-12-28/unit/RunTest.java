import org.junit.platform.launcher.*; import org.junit.platform.launcher.core.*; import org.junit.platform.launcher.listeners.*; import org.junit.platform.engine.discovery.DiscoverySelectors; import java.io.*;
public final class RunTest {
    public static void main(String[] a) {
        var b = LauncherDiscoveryRequestBuilder.request();
        for (String c : a) b.selectors(DiscoverySelectors.selectClass(c));
        var l = new SummaryGeneratingListener();
        LauncherFactory.create().execute(b.build(), l);
        var s = l.getSummary();
        System.out.println("tests " + s.getTestsFoundCount() + ", passed " + s.getTestsSucceededCount() + ", failed " + s.getTestsFailedCount());
        s.getFailures().forEach(f -> {
            System.out.println("  " + f.getTestIdentifier().getDisplayName() + ": " + String.valueOf(f.getException()).replace("\n", "<NL>"));
            if (System.getenv("STACK") != null) {
                for (Throwable t = f.getException(); t != null; t = t.getCause()) {
                    System.out.println("    ^ " + String.valueOf(t.getMessage()).split("\n")[0]);
                    int n = 0;
                    for (StackTraceElement e : t.getStackTrace()) if (e.getClassName().startsWith("com.legend") && n++ < 30) System.out.println("      at " + e);
                }
            }
        });
        System.exit(0);
    }
}
