package com.legend.error;
/** Scratch, never committed: which parts of a check this build leaves out, to time what each costs. */
public final class Skip {
    private static final String WHAT = "typesets,writesets";
    public static final boolean TYPE_SETS = WHAT.contains("typesets");
    public static final boolean TYPE_GENERATED = WHAT.contains("typegenerated");
    public static final boolean TYPE_WRITTEN = WHAT.contains("typewritten");
    public static final boolean WRITE_SETS = WHAT.contains("writesets");
    public static final boolean DECIDE = WHAT.contains("decide");
    public static final boolean TYPE_CHILDREN = WHAT.contains("typechildren");
    public static boolean keep;
    public static final java.util.List<Object> KEPT = new java.util.ArrayList<>();
    public static final boolean SCAN = WHAT.contains("scan");
    public static final boolean DROP = WHAT.contains("drop");
    public static final boolean BODIES = WHAT.contains("bodies");
}
