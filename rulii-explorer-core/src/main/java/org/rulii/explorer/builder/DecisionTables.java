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
package org.rulii.explorer.builder;

import org.rulii.decisiontable.CellSource;
import org.rulii.decisiontable.DecisionRow;
import org.rulii.decisiontable.DecisionTable;
import org.rulii.decisiontable.InputColumn;
import org.rulii.decisiontable.OutputColumn;
import org.rulii.explorer.descriptor.DecisionTableDetails;
import org.rulii.explorer.descriptor.Expression;
import org.rulii.explorer.descriptor.TableCell;
import org.rulii.explorer.descriptor.TableInput;
import org.rulii.explorer.descriptor.TableOutput;
import org.rulii.explorer.descriptor.TableRow;
import org.rulii.explorer.descriptor.Token;
import org.rulii.explorer.expression.plain.CellWords;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Describes a decision table: columns, rows and policies, the cells as written and in words. A cell's configured
 * values are kept back as those of a script are: only placeholders the filters let through show one.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
final class DecisionTables {

    private final Expressions expressions;
    private final boolean includeSources;

    DecisionTables(Expressions expressions, boolean includeSources) {
        super();
        this.expressions = expressions;
        this.includeSources = includeSources;
    }

    DecisionTableDetails describe(DecisionTable table) {
        List<TableInput> inputs = new ArrayList<>();
        for (InputColumn<?> column : table.getInputs()) {
            inputs.add(new TableInput(column.getName(), column.getType().getName(), column.getBinding(),
                    expressions.mapFunction(table.getInputExpression(column.getName())), column.getAllowedValues()));
        }

        List<TableOutput> outputs = new ArrayList<>();
        for (OutputColumn<?> column : table.getOutputs()) {
            CellSource source = table.getDefaultSource(column.getName());
            outputs.add(new TableOutput(column.getName(), column.getType().getName(),
                    source != null ? output(source, column) : null, column.getAllowedValues()));
        }

        String rowsFile = includeSources && !table.getRows().isEmpty() ? table.getRows().get(0).getSourceName() : null;
        return new DecisionTableDetails(table.getHitPolicy().name().toLowerCase(Locale.ROOT),
                table.getNoMatchPolicy().name().toLowerCase(Locale.ROOT), inputs, outputs, rowsFile,
                table.getRows().stream().map(row -> row(table, row, rowsFile)).toList());
    }

    private TableRow row(DecisionTable table, DecisionRow row, String rowsFile) {
        List<TableCell> inputs = new ArrayList<>();
        for (int i = 0; i < table.getInputs().size(); i++) inputs.add(input(row.getInputSources().get(i), table.getInputs().get(i)));
        List<TableCell> outputs = new ArrayList<>();
        for (int j = 0; j < table.getOutputs().size(); j++) outputs.add(output(row.getOutputSources().get(j), table.getOutputs().get(j)));

        boolean ownFile = includeSources && !Objects.equals(row.getSourceName(), rowsFile);
        return new TableRow(row.getNumber(), row.getId(), Expressions.blankToNull(row.getDescription()),
                includeSources && row.getLine() > 0 ? row.getLine() : null, ownFile ? row.getSourceName() : null, inputs, outputs);
    }

    private TableCell input(CellSource source, InputColumn<?> column) {
        if (source.expression() != null) return code(source, expressions.mapCondition(source.expression()));
        String text = Expressions.blankToNull(expressions.mask(source.written()));
        if (text == null || text.strip().equals("-")) return new TableCell(text, Boolean.TRUE, null, null, null);
        return literal(source, text, CellWords.input(text, column.getType()));
    }

    private TableCell output(CellSource source, OutputColumn<?> column) {
        if (source.expression() != null) return code(source, expressions.mapFunction(source.expression()));
        String text = Expressions.blankToNull(expressions.mask(source.written()));
        return literal(source, text, text == null ? null : CellWords.output(text, column.getType()));
    }

    private TableCell literal(CellSource source, String text, List<Token> plain) {
        return new TableCell(text, null, plain, null, expressions.placeholders(source.written(), source.resolved()));
    }

    /** A script cell reads as {@code = script}; a condition or a function given in Java has no text. */
    private static TableCell code(CellSource source, Expression expression) {
        return new TableCell(expression != null && expression.text() != null ? "= " + expression.text() : null, null, null, expression, null);
    }
}
