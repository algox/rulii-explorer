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
 * An output column of a decision table.
 *
 * @param name          the column's name.
 * @param type          the type of its values, as a class name.
 * @param defaultCell   the value when no row matches; null when it has none.
 * @param allowedValues the only values a cell may name, as text; null when any may.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public record TableOutput(String name, String type, TableCell defaultCell, List<String> allowedValues) {

    public TableOutput {
        allowedValues = allowedValues == null || allowedValues.isEmpty() ? null : Lists.copy(allowedValues);
    }
}
