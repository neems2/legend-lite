package com.legend.model;

import com.legend.base.Nullable;
import com.legend.protocol.spec.ValueSpecification;
import java.util.AbstractList;
import java.util.List;

/**
 * Spike, not for merge. The body of a relational set's function held as the set's record: the rows it maps and its
 * lines, with no construction written. The type-checker builds the function's typed body from the record. As a list it is the same set written as Pure, written
 * when something first reads it: what a reader of the written body gets, and what a shape the builder does not build
 * is typed from.
 */
public final class SetBody extends AbstractList<ValueSpecification> {

    /** One line of the set: a property and where its value comes from. */
    public sealed interface Line permits Read, Written {
        String property();
    }

    /** A property read from a column of the set's own row. */
    public record Read(String property, PropertyMapping.Column column) implements Line { }

    /** A property whose value the normalizer wrote as Pure: a line of any other kind. */
    public record Written(String property, ValueSpecification value, boolean local) implements Line { }

    /** What only the normalizer can answer about the set. */
    public interface Source {
        /** The set written as Pure. */
        List<ValueSpecification> written();

        /** The column's value written as Pure where it is converted to the property's declared type; null where the
         *  column is read as it is. */
        @Nullable ValueSpecification converted(PropertyMapping.Column column);
    }

    /** Spike's own counts: why a set was written as Pure and not held as its record. */
    public static final java.util.Map<String, Integer> REFUSED = new java.util.TreeMap<>();

    private static final boolean TRACE = "true".equals(System.getProperty("legend.spike.trace"));

    public static void refused(String why) {
        REFUSED.merge(why, 1, Integer::sum);
    }

    private final String classFqn;
    private final ValueSpecification rows;
    private final List<Line> lines;
    private final Source source;
    private @Nullable List<ValueSpecification> written;

    public SetBody(String classFqn, ValueSpecification rows, List<Line> lines, Source source) {
        this.classFqn = classFqn;
        this.rows = rows;
        this.lines = List.copyOf(lines);
        this.source = source;
    }

    public String classFqn() {
        return classFqn;
    }

    /** The rows the set maps, as the normalizer wrote them. */
    public ValueSpecification rows() {
        return rows;
    }

    public List<Line> lines() {
        return lines;
    }

    public Source source() {
        return source;
    }

    /** The set written as Pure, written at the first call. */
    public List<ValueSpecification> written() {
        List<ValueSpecification> w = written;
        if (w == null) {
            refused("(read as Pure after all)");
            if (TRACE && REFUSED.getOrDefault("(read as Pure after all)", 0) <= 3) {
                new RuntimeException("a recorded set read as Pure").printStackTrace();
            }
            w = List.copyOf(source.written());
            written = w;
        }
        return w;
    }

    @Override
    public ValueSpecification get(int index) {
        return written().get(index);
    }

    @Override
    public int size() {
        return written().size();
    }
}
