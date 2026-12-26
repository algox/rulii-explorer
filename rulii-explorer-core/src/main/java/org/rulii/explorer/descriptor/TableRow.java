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
 * A row of a decision table.
 *
 * @param number      its number, from 1.
 * @param id          its id; null when none.
 * @param description its description; null when none.
 * @param line        the line it is on in its file; null when it was given in Java, or when sources are hidden (NFR-4).
 * @param file        its file, when it is another than the table's {@code rowsFile}; null otherwise.
 * @param inputs      the input cells, in column order.
 * @param outputs     the output cells, in column order.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public record TableRow(int number, String id, String description, Integer line, String file, List<TableCell> inputs,
                       List<TableCell> outputs) {

    public TableRow {
        inputs = Lists.copy(inputs);
        outputs = Lists.copy(outputs);
    }
}
