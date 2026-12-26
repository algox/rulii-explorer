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

import org.rulii.explorer.descriptor.DescriptorJson;
import org.rulii.explorer.descriptor.Expression;
import org.rulii.explorer.expression.ExpressionAnalyzers;
import org.rulii.explorer.fixture.MapRegistry;
import org.rulii.explorer.web.ExplorerHandler;
import org.rulii.model.ExpressionInfo;
import org.rulii.model.condition.Condition;
import org.rulii.rule.Rule;
import org.rulii.script.Script;

/** What {@code WithoutSpringTest} runs in a JVM without Spring: a rule on the page, and scripts of the other languages. */
public final class WithoutSpringMain {

    private WithoutSpringMain() {
        super();
    }

    public static void main(String[] args) {
        for (String name : new String[] {"org.springframework.expression.ParseException", "org.springframework.core.SpringVersion", "org.rulii.validation.beans.BeanValidator"}) {
            try {
                Class.forName(name);
                System.out.println("present: " + name);
            } catch (ClassNotFoundException e) {
                // as it should be
            }
        }

        Rule java = Rule.builder().name("Big").given(Condition.builder().build(Script.builder().build("java", "ctx.price > 100"))).build();
        MapRegistry registry = new MapRegistry().register("big", java);
        System.out.println("page: " + ExplorerHandler.of(registry).build().handle("/").status());
        System.out.println("java: " + DescriptorJson.toJson(DescriptorBuilder.of(registry).build()).contains("is more than"));

        // Their engines are not here; the explorer reads the text of a script, it does not run it.
        for (String[] script : new String[][] {{"js", "ctx.order.total > 100"}, {"el", "#order.total > 100"}}) {
            Expression expression = new Expressions(ExpressionAnalyzers.defaults(), null, null).map(ExpressionInfo.script(script[0], script[1]));
            System.out.println(script[0] + ": " + expression.text() + " | " + (expression.plain() == null ? "as written"
                    : String.join(" ", expression.plain().tokens().stream().map(t -> t.text()).toList())));
        }
    }
}
