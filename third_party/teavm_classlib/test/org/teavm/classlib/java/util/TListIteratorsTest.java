// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package org.teavm.classlib.java.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;
import org.teavm.classlib.java.lang.TIllegalStateException;

/**
 * The iterators TArrayList and the immutable array list give of their own, run on the JVM (they are plain Java), each
 * held to the JDK's list of the same elements: the elements in order, the end, a removal, and what each refuses. The
 * module's own differential is //wasm:conformance_test's list.iterator family.
 */
class TListIteratorsTest {

    private static List<String> words(int count) {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            words.add("w" + i);
        }
        return words;
    }

    private static TArrayList<String> mutable(List<String> words) {
        TArrayList<String> list = new TArrayList<>();
        for (String w : words) {
            list.add(w);
        }
        return list;
    }

    /** What {@code it} gives, to its end. */
    private static List<String> read(TIterator<String> it) {
        List<String> read = new ArrayList<>();
        while (it.hasNext()) {
            read.add(it.next());
        }
        return read;
    }

    @Test
    void eachListGivesItsElementsInOrderAndThenNoMore() {
        for (int count = 0; count <= 40; count++) {
            List<String> words = words(count);
            TArrayList<String> mutable = mutable(words);
            TList<String> copy = TList.copyOf(mutable);
            for (TList<String> list : List.of(mutable, copy)) {
                assertEquals(count == 0, list.isEmpty());
                TIterator<String> it = list.iterator();
                assertEquals(words, read(it));
                assertFalse(it.hasNext());
                if (count > 0) {
                    // (an empty copy is the class library's one empty list, whose iterator is its own)
                    assertThrows(NoSuchElementException.class, it::next);
                }
            }
        }
        TList<String> of = TList.of("a", "b", "c", "d");
        assertEquals(List.of("a", "b", "c", "d"), read(of.iterator()));
        assertFalse(of.isEmpty());
    }

    @Test
    void anImmutableListsIteratorRemovesNothing() {
        TIterator<String> it = TList.of("a", "b", "c").iterator();
        assertThrows(UnsupportedOperationException.class, it::remove);
        it.next();
        assertThrows(UnsupportedOperationException.class, it::remove);
        assertEquals(List.of("b", "c"), read(it));
    }

    @Test
    void anArrayListsIteratorRemovesAsTheJdksDoes() {
        for (int count = 0; count <= 20; count++) {
            for (int step = 1; step <= 3; step++) {
                List<String> jdk = new ArrayList<>(words(count));
                TArrayList<String> list = mutable(words(count));
                Iterator<String> expected = jdk.iterator();
                TIterator<String> it = list.iterator();
                for (int i = 0; expected.hasNext(); i++) {
                    assertTrue(it.hasNext());
                    assertEquals(expected.next(), it.next());
                    if (i % step == 0) {
                        expected.remove();
                        it.remove();
                    }
                }
                assertFalse(it.hasNext());
                assertEquals(jdk, read(list.iterator()));
                assertEquals(jdk.size(), list.size());
            }
        }
    }

    @Test
    void anArrayListsIteratorRefusesWhatTheJdksRefuses() {
        TArrayList<String> list = mutable(words(3));
        TIterator<String> it = list.iterator();
        // nothing to remove before the first element, nor twice for one element
        assertThrows(TIllegalStateException.class, it::remove);
        it.next();
        it.remove();
        assertThrows(TIllegalStateException.class, it::remove);
        // a change made past the iterator is refused at the next element
        list.add("late");
        assertThrows(TConcurrentModificationException.class, it::next);
        TIterator<String> removing = list.iterator();
        removing.next();
        list.remove(0);
        assertThrows(TConcurrentModificationException.class, removing::remove);
    }
}
