// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.delta;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.RecordComponent;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * SPIKE (the edit-time delta of the body check): a structural fingerprint of a lookup's answer, 64 bits, over every
 * field of every record in it but where the text stands ({@code SourceInfo}), so the same element one line lower has
 * the same fingerprint. The records' own {@code hashCode} is not it: the protocol's value specifications hash and
 * compare by a chosen few fields (an applied function without {@code propertyCall}, {@code grouped}, {@code infix};
 * a float without its exact text), which is right for their uses and would call two different bodies the same here.
 * Reflective (method handles over the record components), the JVM only: a product would write each record's
 * fingerprint, or fingerprint an element's text.
 */
public final class Fp {

    private static final ClassValue<MethodHandle[]> ACCESSORS = new ClassValue<>() {
        @Override
        protected MethodHandle[] computeValue(Class<?> k) {
            if (!k.isRecord()) {
                return null;
            }
            try {
                java.util.List<MethodHandle> ms = new java.util.ArrayList<>();
                for (RecordComponent part : k.getRecordComponents()) {
                    if (part.getType() == com.legend.protocol.SourceInfo.class) {
                        continue;
                    }
                    java.lang.reflect.Method m = part.getAccessor();
                    m.setAccessible(true);
                    ms.add(MethodHandles.lookup().unreflect(m)
                            .asType(MethodType.methodType(Object.class, Object.class)));
                }
                return ms.toArray(new MethodHandle[0]);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    };
    private static final ClassValue<Long> NAMES = new ClassValue<>() {
        @Override
        protected Long computeValue(Class<?> k) {
            return str(k.getName());
        }
    };
    /** An answer this cannot read (a lambda, a class that is no record): never equal to anything, itself included. */
    public static final long OPAQUE = 0x5bd1e9955bd1e995L;

    /** The answers fingerprinted whole, each once a check: a function's or a class's typed element is the answer to
     *  many questions. */
    private final IdentityHashMap<Object, Long> memo = new IdentityHashMap<>();
    private final IdentityHashMap<Object, Boolean> tainted = new IdentityHashMap<>();
    public final java.util.Set<String> opaqueClasses = new java.util.TreeSet<>();
    /** Counts every answer part that could not be read: a caller compares it before and after. */
    public long opaqueCount;

    private static long mix(long h, long v) {
        h ^= v + 0x9e3779b97f4a7c15L + (h << 6) + (h >>> 2);
        h *= 0xff51afd7ed558ccdL;
        return h ^ (h >>> 32);
    }

    private static long str(String s) {
        // the string's own (kept) hash, its length and its ends: about 40 bits, a spike's measure
        int n = s.length();
        return n == 0 ? 3 : mix(((long) s.hashCode() << 20) ^ n, ((long) s.charAt(0) << 16) | s.charAt(n - 1));
    }

    /** The fingerprint of {@code o}; {@link #opaqueCount} rises when some part of it could not be read. */
    public long of(Object o) {
        return of(o, 0);
    }

    private long of(Object o, int depth) {
        if (o == null) {
            return 7;
        }
        if (o instanceof String s) {
            return str(s);
        }
        if (o instanceof Boolean b) {
            return b ? 11 : 13;
        }
        if (o instanceof Number n) {
            return mix(17, o instanceof Double || o instanceof Float ? Double.doubleToLongBits(n.doubleValue())
                    : o instanceof java.math.BigDecimal || o instanceof java.math.BigInteger ? str(o.toString())
                    : n.longValue());
        }
        if (o instanceof Character c) {
            return mix(19, c);
        }
        if (o instanceof Enum<?> e) {
            return mix(NAMES.get(e.getDeclaringClass()), e.ordinal());
        }
        if (o instanceof Class<?> c) {
            return mix(23, NAMES.get(c));
        }
        if (depth > 200) {
            // deeper than any element: a structure that holds itself
            opaqueCount++;
            return OPAQUE;
        }
        // an answer and what it directly lists (a function's overloads, a class's typed element) are kept; the
        // nodes inside are walked each time
        boolean kept = depth <= 2;
        if (kept) {
            Long known = memo.get(o);
            if (known != null) {
                if (tainted.containsKey(o)) {
                    opaqueCount++;
                }
                return known;
            }
        }
        long before = opaqueCount;
        long h = compound(o, depth);
        if (kept) {
            if (opaqueCount != before) {
                tainted.put(o, Boolean.TRUE);
            }
            memo.put(o, h);
        }
        return h;
    }

    private long compound(Object o, int depth) {
        if (o instanceof java.util.Optional<?> opt) {
            return mix(37, opt.isPresent() ? of(opt.get(), depth) : 41);
        }
        if (o instanceof java.util.List<?> l) {
            long h = 43;
            for (int i = 0, n = l.size(); i < n; i++) {
                h = mix(h, of(l.get(i), depth + 1));
            }
            return h;
        }
        if (o instanceof java.util.Map<?, ?> m) {
            boolean ordered = m instanceof java.util.LinkedHashMap || m instanceof java.util.SortedMap;
            long h = 47;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                long eh = mix(of(e.getKey(), depth + 1), of(e.getValue(), depth + 1));
                h = ordered ? mix(h, eh) : h + eh;
            }
            return mix(h, m.size());
        }
        if (o instanceof java.util.Collection<?> c) {
            boolean ordered = c instanceof java.util.LinkedHashSet || c instanceof java.util.SortedSet
                    || !(c instanceof java.util.Set);
            long h = 53;
            for (Object e : c) {
                long eh = of(e, depth + 1);
                h = ordered ? mix(h, eh) : h + mix(59, eh);
            }
            return mix(h, c.size());
        }
        if (o instanceof Object[] arr) {
            long h = 61;
            for (Object e : arr) {
                h = mix(h, of(e, depth + 1));
            }
            return h;
        }
        Class<?> k = o.getClass();
        MethodHandle[] accessors = ACCESSORS.get(k);
        if (accessors != null) {
            long h = NAMES.get(k);
            try {
                for (MethodHandle m : accessors) {
                    h = mix(h, of((Object) m.invokeExact(o), depth + 1));
                }
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
            return h;
        }
        opaqueCount++;
        opaqueClasses.add(k.getName());
        return OPAQUE;
    }
}
