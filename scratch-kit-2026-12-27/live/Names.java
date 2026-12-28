import java.util.*; import java.io.*; import java.nio.file.*;
/** A heap dump's live strings: how many, how many distinct, and the bytes of the copies. Reads only what HotSpot writes (HPROF, 8-byte ids). */
public class Names {
    static DataInputStream in; static long left;
    static byte[] take(int n) throws IOException { byte[] b = new byte[n]; in.readFully(b); left -= n; return b; }
    static long id() throws IOException { left -= 8; return in.readLong(); } static int i4() throws IOException { left -= 4; return in.readInt(); }
    static int u2() throws IOException { left -= 2; return in.readUnsignedShort(); } static int u1() throws IOException { left -= 1; return in.readUnsignedByte(); }
    static void skip(long n) throws IOException { left -= n; while (n > 0) { long k = in.skip(n); if (k <= 0) { in.readByte(); k = 1; } n -= k; } }
    static int size(int t) { return switch (t) { case 2 -> 8; case 4, 8 -> 1; case 5, 9 -> 2; case 6, 10 -> 4; case 7, 11 -> 8; default -> throw new IllegalStateException("type " + t); }; }
    public static void main(String[] a) throws Exception {
        in = new DataInputStream(new BufferedInputStream(new FileInputStream(a[0]), 1 << 20)); while (in.readByte() != 0) { } in.readInt(); in.readLong();
        Map<Long, String> utf = new HashMap<>(); Map<Long, Long> nameOf = new HashMap<>(); Map<Long, byte[]> arrays = new HashMap<>(); List<Long> values = new ArrayList<>(); long string = -1; long objects = 0;
        while (true) { int tag; try { tag = in.readUnsignedByte(); } catch (EOFException e) { break; } in.readInt(); left = in.readInt() & 0xffffffffL;
            if (tag == 1) { long id = id(); utf.put(id, new String(take((int) left), "UTF-8")); } else if (tag == 2) { i4(); long c = id(); i4(); long n = id(); if ("java/lang/String".equals(utf.get(n))) string = c; }
            else if (tag == 0x1c || tag == 0x0c) { while (left > 0) { int s = u1(); switch (s) {
                case 0xff, 0x05, 0x07 -> skip(8); case 0x01 -> skip(16); case 0x02, 0x03 -> skip(16); case 0x04, 0x06 -> skip(12); case 0x08 -> skip(16);
                case 0x20 -> { skip(8 + 4 + 8 * 6 + 4); for (int n = u2(); n > 0; n--) { u2(); skip(size(u1())); } for (int n = u2(); n > 0; n--) { skip(8); skip(size(u1())); } for (int n = u2(); n > 0; n--) { skip(9); } }
                case 0x21 -> { objects++; id(); i4(); long c = id(); int n = i4(); if (c == string) { values.add(id()); skip(n - 8); } else skip(n); }
                case 0x22 -> { objects++; id(); i4(); int n = i4(); skip(8 + 8L * n); }
                case 0x23 -> { objects++; long id = id(); i4(); int n = i4(); int t = u1(); if (t == 8 && n < 4096) arrays.put(id, take(n)); else skip((long) n * size(t)); }
                default -> throw new IllegalStateException("sub " + s); } } } else skip(left); }
        Map<String, int[]> seen = new HashMap<>(); long bytes = 0, copies = 0, small = 0; for (long v : values) { byte[] b = arrays.get(v); if (b == null) continue; small++; String s = new String(b, "ISO-8859-1"); int[] c = seen.computeIfAbsent(s, k -> new int[1]); if (c[0]++ > 0) { copies++; bytes += 24 + ((16 + b.length + 7) & ~7); } }
        System.out.printf("%d objects alive; %d strings under 4 KB, %d distinct, so %d copies holding %.1f MB%n", objects, small, seen.size(), copies, bytes / 1e6);
        seen.entrySet().stream().sorted((x, y) -> y.getValue()[0] - x.getValue()[0]).limit(12).forEach(e -> System.out.print(e.getValue()[0] + "x" + (e.getKey().length() > 34 ? e.getKey().substring(0, 34) + "~" : e.getKey()).replace('\n', ' ') + "  ")); System.out.println(); } }
