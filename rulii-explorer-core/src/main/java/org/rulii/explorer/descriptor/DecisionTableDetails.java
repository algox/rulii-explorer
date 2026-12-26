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
package org.rulii.explorer.descriptor;

import java.util.List;

/**
 * The decision table a rule set is (descriptor 1.2): its columns, its rows and how it picks among them. The rows are
 * rules when the table runs, but not artifacts: they are here only, and the rule set's members are empty.
 *
 * @param hitPolicy which matching rows decide: {@code first}, {@code unique} or {@code collect}.
 * @param noMatch   what a run gives when no row matches and there are no defaults: {@code empty} or {@code error}.
 * @param inputs    the input columns, in order.
 * @param outputs   the output columns, in order.
 * @param rowsFile  the file the rows were read from; null when they were given in Java, or when sources are hidden (NFR-4).
 * @param rows      the rows, in order.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public record DecisionTableDetails(String hitPolicy, String noMatch, List<TableInput> inputs, List<TableOutput> outputs,
                                   String rowsFile, List<TableRow> rows) {

    public DecisionTableDetails {
        inputs = Lists.copy(inputs);
        outputs = Lists.copy(outputs);
        rows = Lists.copy(rows);
    }
}
