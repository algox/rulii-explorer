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
package org.rulii.explorer.expression;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.rulii.convert.ConverterRegistry;
import org.rulii.decisiontable.CellTest;
import org.rulii.explorer.descriptor.Token;
import org.rulii.explorer.expression.plain.CellWords;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cells of a decision table in words. Every cell here is one rulii reads. */
class CellWordsTest {

    private static String words(List<Token> tokens, String text) {
        return tokens == null ? text : tokens.stream().map(Token::text).collect(Collectors.joining(" "));
    }

    private static void check(String cell, Class<?> type, String expected) {
        if (!cell.contains("${")) assertDoesNotThrow(() -> { CellTest.parse(cell, type, null, ConverterRegistry.builder().build()); });
        assertEquals(expected, words(CellWords.input(cell, type), cell));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "GOLD | GOLD", "US, CA | US or CA", "not(US, CA) | not US or CA", "null | missing", "not(null) | not missing",
            "\"a, b\", c | a, b or c", "\"null\" | null", "GOLD, null | GOLD or missing", "\"say \\\"hi\\\"\" | say \"hi\""})
    void text(String cell, String expected) {
        check(cell, String.class, expected);
    }

    /** Not the same as a cell that is empty, which accepts any value (input) or gives none (output). */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"\"\" | empty text", "\" \" | blank text", "not(\"\") | not empty text", "GOLD, \"\" | GOLD or empty text"})
    void emptyTextIsNamed(String cell, String expected) {
        check(cell, String.class, expected);
        if (!cell.startsWith("\"")) return;
        CellTest test = CellTest.parse(cell, String.class, null, ConverterRegistry.builder().build());
        assertTrue(test.test(cell.substring(1, cell.length() - 1), null));
        assertFalse(test.test("GOLD", null));
        assertEquals(expected, words(CellWords.output(cell, String.class), cell));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "100 | 100", ">= 1000 | at least 1000", "<=20 | at most 20", "> 5 | more than 5", "< 620 | less than 620",
            "[50..100) | 50 to under 100", "(2..20] | over 2 to 20", "[1..4] | 1 to 4", "(0..1) | over 0 to under 1", "[-5..-1] | -5 to -1",
            "[1.5..2.5], > 9 | 1.5 to 2.5 or more than 9", "not([1..4]) | not 1 to 4",
            ">= ${free.from:100} | at least free.from (default 100)", "[${low:1}..${high:9}) | low (default 1) to under high (default 9)",
            "${tiers:1,2} | tiers (default 1,2)", "${band:[1..5]} | band (default [1..5])"})
    void numbers(String cell, String expected) {
        check(cell, BigDecimal.class, expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            ">= 2026-07-01 | from 2026-07-01", "<= 2026-07-01 | on or before 2026-07-01", "< 2026-07-01 | before 2026-07-01",
            "> 2026-07-01 | after 2026-07-01", "[2026-01-01..2026-07-01) | 2026-01-01 to before 2026-07-01",
            "(2026-01-01..2026-07-01] | after 2026-01-01 to 2026-07-01"})
    void dates(String cell, String expected) {
        check(cell, LocalDate.class, expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"true | yes", "false | no", "not(true) | not yes"})
    void yesOrNo(String cell, String expected) {
        check(cell, Boolean.class, expected);
    }

    /** The words say what rulii does with the cell: which of these values it matches. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "NULL", value = {
            "decimal | [50..100) | 50 to under 100 | 50, 99.99 | 49.99, 100, NULL",
            "decimal | (2..20] | over 2 to 20 | 2.01, 20 | 2, 20.01",
            "decimal | (0..1) | over 0 to under 1 | 0.5 | 0, 1",
            "decimal | [1..4] | 1 to 4 | 1, 4 | 0, 5",
            "decimal | >= 1000 | at least 1000 | 1000 | 999",
            "decimal | <= 20 | at most 20 | 20 | 21",
            "decimal | < 620 | less than 620 | 619 | 620",
            "decimal | > 5 | more than 5 | 6 | 5",
            "decimal | [1..2], > 9 | 1 to 2 or more than 9 | 1, 10 | 3, 9",
            "decimal | not([1..4]) | not 1 to 4 | 0, 5 | 1, 4",
            "date | >= 2026-07-01 | from 2026-07-01 | 2026-07-01 | 2026-06-30",
            "date | <= 2026-07-01 | on or before 2026-07-01 | 2026-07-01 | 2026-07-02",
            "date | < 2026-07-01 | before 2026-07-01 | 2026-06-30 | 2026-07-01",
            "date | > 2026-07-01 | after 2026-07-01 | 2026-07-02 | 2026-07-01",
            "date | [2026-01-01..2026-07-01) | 2026-01-01 to before 2026-07-01 | 2026-01-01, 2026-06-30 | 2025-12-31, 2026-07-01",
            "date | (2026-01-01..2026-07-01] | after 2026-01-01 to 2026-07-01 | 2026-01-02, 2026-07-01 | 2026-01-01",
            "text | US, CA | US or CA | US, CA | GB, NULL",
            "text | not(US, CA) | not US or CA | GB | US, CA",
            "text | null | missing | NULL | US",
            "text | not(null) | not missing | US | NULL",
            "text | GOLD, null | GOLD or missing | GOLD, NULL | SILVER",
            "yesNo | true | yes | true | false, NULL"})
    void theWordsSayWhatTheCellDoes(String kind, String cell, String expected, String matches, String others) {
        ConverterRegistry converters = ConverterRegistry.builder().build();
        Class<?> type = Map.of("decimal", BigDecimal.class, "date", LocalDate.class, "text", String.class, "yesNo", Boolean.class).get(kind);
        check(cell, type, expected);
        CellTest test = CellTest.parse(cell, type, null, converters);
        for (Object value : values(matches, type)) assertTrue(test.test(value, null), cell + " matches " + value);
        for (Object value : values(others, type)) assertFalse(test.test(value, null), cell + " does not match " + value);
    }

    private static List<Object> values(String list, Class<?> type) {
        List<Object> result = new ArrayList<>();
        for (String text : (list == null ? "NULL" : list).split(",\\s*")) {
            result.add(text.equals("NULL") ? null : type == BigDecimal.class ? new BigDecimal(text) : type == LocalDate.class ? LocalDate.parse(text)
                    : type == Boolean.class ? Boolean.valueOf(text) : text);
        }
        return result;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"[1..2 | [1..2", "\"open | \"open", "a,, b | a,, b", ">= | >="})
    void whatCannotBeReadStaysAsWritten(String cell, String expected) {
        assertEquals(expected, words(CellWords.input(cell, String.class), cell));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"0.20 | 0.20", "\"quoted\" | quoted", ">= 5 | >= 5", "US, CA | US, CA"})
    void anOutputIsAValueNotATest(String cell, String expected) {
        assertEquals(expected, words(CellWords.output(cell, String.class), cell));
    }
}
