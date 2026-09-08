package io.github.unofficialret3.cssim.batch;

import java.util.List;
import java.util.Locale;

/**
 * The single quoted-CSV convention shared by this module's tabular reports: every cell is
 * quoted, embedded quotes are doubled, finite doubles are written with eight decimals and
 * a decimal point regardless of locale, and {@code null} or a non-finite double becomes an
 * empty cell meaning <em>undefined</em> — never zero.
 *
 * <p>Package-private on purpose. The format is an internal contract between
 * {@link CsvReports} and {@link EventExport}; having it in one place is what keeps a
 * reference comparison from silently comparing two differently-formatted files
 * (see {@code data/reference/README.md}). {@link ComparisonCsv} deliberately keeps its own
 * unquoted paired layout and is not routed through here.
 */
final class Csv {
    private Csv() { }

    /**
     * Formats one row terminated by a single LF.
     *
     * @param values the row's cells in column order; entries may be null
     * @return the quoted, LF-terminated row
     * @throws NullPointerException if {@code values} itself is null
     */
    static String row(List<Object> values) {
        var text = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) text.append(',');
            text.append('"').append(cell(values.get(i)).replace("\"", "\"\"")).append('"');
        }
        return text.append('\n').toString();
    }

    /**
     * Formats one cell's text without quoting it.
     *
     * @param value the cell value, possibly null
     * @return canonical text; empty for null and for a non-finite double
     */
    static String cell(Object value) {
        if (value == null) return "";
        if (value instanceof Double number) return Double.isFinite(number) ? String.format(Locale.ROOT, "%.8f", number) : "";
        return value.toString();
    }
}
