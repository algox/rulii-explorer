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
 * A cell of a decision table.
 *
 * @param text         the cell as written, the defaults of masked placeholders replaced; null when it is empty or compiled code.
 * @param any          true for an input cell that accepts any value; null otherwise.
 * @param plain        the cell in words, {@code 50 to under 100} for {@code [50..100)}; null when that is the text itself.
 * @param expression   what a script cell, or a condition or function given in Java, runs; null for a literal.
 * @param placeholders the placeholders of a literal cell, as for an {@link Expression}; null when none.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public record TableCell(String text, Boolean any, List<Token> plain, Expression expression, List<Placeholder> placeholders) {

    public TableCell {
        plain = plain == null ? null : Lists.copy(plain);
        placeholders = placeholders == null ? null : Lists.copy(placeholders);
    }
}
