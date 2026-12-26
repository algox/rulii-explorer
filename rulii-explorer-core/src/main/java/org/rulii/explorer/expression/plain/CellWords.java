/*
 * This software is licensed under the Apache 2 license, quoted below.
 *
 * Copyright (c) 1999-2026, Algorithmx Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.rulii.explorer.expression.plain;

import org.rulii.explorer.descriptor.Token;

import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The cells of a decision table in words: {@code [50..100)} reads "50 to under 100", {@code not(US, CA)} "not US or
 * CA", {@code >= 2026-07-01} "from 2026-07-01". The grammar is rulii's (the package {@code org.rulii.decisiontable});
 * a cell this class cannot read is left as written, never guessed at.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public final class CellWords {

    private static final String[] OPERATORS = {"<=", ">=", "<", ">"};
    private static final String[] NUMBER_WORDS = {"at most", "at least", "less than", "more than"};
    private static final String[] DATE_WORDS = {"on or before", "from", "before", "after"};

    private final boolean date;
    private final boolean yesNo;
    private final List<Token> tokens = new ArrayList<>();

    private CellWords(Class<?> type) {
        super();
        this.date = Temporal.class.isAssignableFrom(type) || Date.class.isAssignableFrom(type);
        this.yesNo = type == Boolean.class || type == boolean.class;
    }

    /**
     * @param text a literal input cell; not empty and not {@code -}.
     * @param type the column's type.
     * @return the cell in words; null when they are the text itself, or it cannot be read.
     */
    public static List<Token> input(String text, Class<?> type) {
        String s = text.strip();
        CellWords words = new CellWords(type);
        boolean read;

        if (s.startsWith("not(") && s.endsWith(")")) {
            words.tokens.add(Token.op("not"));
            read = words.list(s.substring(4, s.length() - 1));
        } else {
            read = words.list(s);
        }

        return read ? words.unlessSame(s) : null;
    }

    /**
     * @param text a literal output cell; not empty.
     * @param type the column's type.
     * @return the cell in words; null when they are the text itself.
     */
    public static List<Token> output(String text, Class<?> type) {
        String s = text.strip();
        CellWords words = new CellWords(type);
        words.literal(s);
        return words.unlessSame(s);
    }

    private List<Token> unlessSame(String s) {
        return tokens.size() == 1 && Token.LITERAL.equals(tokens.get(0).t()) && tokens.get(0).text().equals(s) ? null : tokens;
    }

    private boolean list(String text) {
        List<String> items = split(text, ",");
        if (items == null) return false;
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) tokens.add(Token.op("or"));
            if (!item(items.get(i).strip())) return false;
        }
        return true;
    }

    private boolean item(String s) {
        if (s.isEmpty()) return false;
        if (s.equals("null")) return tokens.add(Token.keyword("missing"));

        for (int i = 0; i < OPERATORS.length; i++) {
            if (!s.startsWith(OPERATORS[i])) continue;
            tokens.add(Token.op(date ? DATE_WORDS[i] : NUMBER_WORDS[i]));
            return literal(s.substring(OPERATORS[i].length()).strip());
        }

        if ((s.startsWith("[") || s.startsWith("(")) && (s.endsWith("]") || s.endsWith(")"))) return range(s);
        return literal(s);
    }

    private boolean range(String s) {
        List<String> ends = split(s.substring(1, s.length() - 1), "..");
        if (ends == null || ends.size() != 2) return false;
        if (s.charAt(0) == '(') tokens.add(Token.op(date ? "after" : "over"));
        if (!literal(ends.get(0).strip())) return false;
        tokens.add(Token.op(s.endsWith("]") ? "to" : date ? "to before" : "to under"));
        return literal(ends.get(1).strip());
    }

    private boolean literal(String s) {
        if (s.isEmpty()) return false;
        String text = unquote(s);
        // Drawn as it is, "" would look like a cell that accepts any value.
        if (text.isBlank()) return tokens.add(Token.keyword(text.isEmpty() ? "empty text" : "blank text"));
        List<Placeholders.Span> spans = Placeholders.find(text);

        if (spans.isEmpty()) {
            boolean flag = yesNo && (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false"));
            return tokens.add(Token.literal(flag ? text.equalsIgnoreCase("true") ? "yes" : "no" : text));
        }

        int at = 0;
        for (Placeholders.Span span : spans) {
            if (span.start() > at) tokens.add(Token.literal(text.substring(at, span.start())));
            tokens.add(Token.placeholder(span.key(), span.defaultValue()));
            at = span.end();
        }
        if (at < text.length()) tokens.add(Token.literal(text.substring(at)));
        return true;
    }

    /** The parts between separators that are outside quotes, brackets and placeholders; null when a quote is left open. */
    private static List<String> split(String text, String separator) {
        List<Placeholders.Span> spans = Placeholders.find(text);
        List<String> result = new ArrayList<>();
        boolean quoted = false;
        int depth = 0;
        int from = 0;

        for (int i = 0; i < text.length(); i++) {
            int at = i;
            Placeholders.Span span = spans.stream().filter(p -> p.start() == at).findFirst().orElse(null);
            if (span != null) {
                i = span.end() - 1;
                continue;
            }

            char c = text.charAt(i);
            if (quoted) {
                if (c == '\\') i++;
                else if (c == '"') quoted = false;
            } else if (c == '"') {
                quoted = true;
            } else if (c == '[' || c == '(') {
                depth++;
            } else if (c == ']' || c == ')') {
                depth--;
            } else if (depth == 0 && text.startsWith(separator, i)) {
                result.add(text.substring(from, i));
                i += separator.length() - 1;
                from = i + 1;
            }
        }

        if (quoted) return null;
        result.add(text.substring(from));
        return result;
    }

    private static String unquote(String s) {
        if (s.length() < 2 || s.charAt(0) != '"' || s.charAt(s.length() - 1) != '"') return s;
        StringBuilder result = new StringBuilder(s.length());
        for (int i = 1; i < s.length() - 1; i++) {
            char c = s.charAt(i);
            result.append(c == '\\' && i + 1 < s.length() - 1 ? s.charAt(++i) : c);
        }
        return result.toString();
    }
}
