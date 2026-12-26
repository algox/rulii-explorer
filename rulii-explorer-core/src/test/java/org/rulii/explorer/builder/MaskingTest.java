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

import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.rulii.explorer.beans.Beans;
import org.rulii.explorer.descriptor.Descriptor;
import org.rulii.explorer.descriptor.DescriptorJson;
import org.rulii.explorer.descriptor.Expression;
import org.rulii.explorer.expression.ExpressionAnalyzers;
import org.rulii.explorer.fixture.MapRegistry;
import org.rulii.model.ExpressionInfo;
import org.rulii.model.action.Action;
import org.rulii.model.condition.Condition;
import org.rulii.model.function.Function;
import org.rulii.registry.RuleRegistry;
import org.rulii.rule.Rule;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;
import org.rulii.script.Script;
import org.rulii.script.ScriptProcessorManager;
import org.rulii.validation.beans.BeanValidator;
import org.rulii.validation.beans.Bind;
import org.rulii.validation.beans.Expr;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Masked placeholders: neither the value nor the default written in the script is anywhere in the descriptor,
 * wherever the script sits and whether values are shown or not.
 */
class MaskingTest {

    private static final String SECRET = "'${app.password:changeme}'";

    private static Script<Object> script(String text) {
        return Script.builder().with("java", text).returnType(Object.class).build();
    }

    /** A secret default in a rule's three places, a rule set's hook and parameter, and a flow's result. */
    private static MapRegistry registry() {
        UnaryOperator<String> resolver = text -> text.replace("'${app.password:changeme}'", "\"s3cret\"");
        ScriptProcessorManager.getInstance().setScriptTextResolver(resolver);
        try {
            Condition condition = Condition.builder().build(script("ctx.password == " + SECRET));
            Action action = Action.builder().build(script("ctx.password = " + SECRET + ";"));
            Rule rule = Rule.builder().name("Login").given(condition).then(action).otherwise(action).build();
            RuleSet<?> ruleSet = RuleSet.builder().with("LoginRules").rule(rule).stopCondition(condition).build();
            RuleFlow<?> flow = RuleFlow.builder().name("LoginFlow").run(rule)
                    .returning(Function.builder().build(script(SECRET))).build();
            return new MapRegistry().register("login", rule).register("loginRules", ruleSet).register("loginFlow", flow);
        } finally {
            ScriptProcessorManager.getInstance().clearScriptTextResolver(resolver);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aMaskedKeyShowsNeitherValueNorDefault(boolean values) {
        Descriptor descriptor = DescriptorBuilder.of(registry()).placeholderValues(values ? PlaceholderFilter.SHOW_ALL : null).build();
        String json = DescriptorJson.toJson(descriptor);
        assertFalse(json.contains("changeme"), json);
        assertFalse(json.contains("s3cret"), json);
        assertTrue(json.contains("app.password"), "the name stays readable");
        assertTrue(json.contains("${app.password:" + PlaceholderFilter.MASK + "}"), json);
    }

    @Test
    void withoutMaskingTheDefaultIsThere() {
        assertTrue(DescriptorJson.toJson(DescriptorBuilder.of(registry()).maskPlaceholders(null).build()).contains("changeme"));
    }

    @Test
    void anApplicationNamesItsOwnKeys() {
        List<String> keys = new ArrayList<>(PlaceholderFilter.DEFAULT_EXCLUDES);
        keys.add("*username*");
        assertEquals("ctx.user == '${app.username:" + PlaceholderFilter.MASK + "}' && ctx.total > ${order.minTotal:100}",
                text("ctx.user == '${app.username:guest}' && ctx.total > ${order.minTotal:100}", PlaceholderFilter.excluding(keys)));
    }

    @Test
    void aSecretInsideAnotherDefaultIsMasked() {
        String masked = text("ctx.a == '${label:${app.password:changeme}}'", PlaceholderFilter.excluding(PlaceholderFilter.DEFAULT_EXCLUDES));
        assertFalse(masked.contains("changeme"), masked);
        assertFalse(text("ctx.a == '${app.password:${other:changeme}}'", PlaceholderFilter.excluding(PlaceholderFilter.DEFAULT_EXCLUDES)).contains("changeme"));
    }

    @Test
    void aKeyMadeOfAnotherPlaceholderIsMasked() {
        PlaceholderFilter filter = PlaceholderFilter.excluding(PlaceholderFilter.DEFAULT_EXCLUDES);
        String mask = PlaceholderFilter.MASK;
        assertEquals("ctx.a == '${${env}.password:" + mask + "}'", text("ctx.a == '${${env}.password:changeme}'", filter));
        assertEquals("ctx.a == '${${env:dev}.password:" + mask + "}'", text("ctx.a == '${${env:dev}.password:changeme}'", filter));
        assertEquals("ctx.a == '${${app.token:" + mask + "}.name}'", text("ctx.a == '${${app.token:changeme}.name}'", filter), "a secret in the key");
        assertEquals("ctx.a == '${label:" + mask + "}' && ctx.b", text("ctx.a == '${label:${app.password:changeme}}' && ctx.b", filter), "the braces match");

        String source = "ctx.a == '${${app.token:changeme}.name:x}'";
        Expression expression = new Expressions(ExpressionAnalyzers.defaults(), PlaceholderFilter.SHOW_ALL, filter).map(ExpressionInfo.script("js", source, "ctx.a == 's3cret'"));
        assertFalse((expression + " " + expression.placeholders()).contains("changeme"), expression.toString());
        assertFalse(expression.toString().contains("s3cret"), expression.toString());
    }

    @Expr(value = "ctx.name != '${app.password:changeme}'", lang = "java", errorCode = "account.name")
    @Bind(name = "limit", expr = "'${app.secret:changeme}'.length()", lang = "java", type = Integer.class)
    public static class Account {

        @Expr(value = "ctx.name != '${app.token:changeme}'", lang = "java", errorCode = "account.name")
        private String name;

        @Expr(value = "ctx.first != '${app.private:changeme}'", lang = "java", errorCode = "account.name")
        public void rename(@NotNull String first) {
            this.name = first;
        }
    }

    /** The scripts of a bean's annotations are masked as those of rules are. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void theScriptsOfBeansAreMasked(boolean values) {
        UnaryOperator<String> resolver = text -> text.replaceAll("'\\$\\{app\\.[a-z]+:changeme}'", "\"s3cret\"");
        ScriptProcessorManager.getInstance().setScriptTextResolver(resolver);
        try {
            RuleRegistry registry = RuleRegistry.builder().build();
            BeanValidator validator = BeanValidator.builder().registry(registry).build();
            String json = DescriptorJson.toJson(DescriptorBuilder.of(registry).placeholderValues(values ? PlaceholderFilter.SHOW_ALL : null)
                    .beans(Beans.of(validator).classes(List.of(Account.class)).build()).build());
            for (String key : List.of("app.password", "app.secret", "app.token", "app.private")) {
                assertTrue(json.contains("${" + key + ":" + PlaceholderFilter.MASK + "}"), key + " in " + json);
            }
            assertFalse(json.contains("changeme"), json);
            assertFalse(json.contains("s3cret"), json);
        } finally {
            ScriptProcessorManager.getInstance().clearScriptTextResolver(resolver);
        }
    }

    @Test
    void aMaskedKeyWithoutADefaultStaysAsWritten() {
        assertEquals("ctx.a == '${app.password}'", text("ctx.a == '${app.password}'", PlaceholderFilter.excluding(PlaceholderFilter.DEFAULT_EXCLUDES)));
    }

    /** Jakarta EL writes its expressions so: the text is the script, whatever words are in it. */
    @Test
    void jakartaElIsShownAsWritten() {
        String text = "${customer.passwordAge > 90 ? 'expired' : 'ok'}";
        Expression expression = describe(Script.builder().with("jakarta-el", text).returnType(Object.class).build());
        assertEquals(text, expression.text());
        assertNull(expression.placeholders());
        assertNull(describe(Script.builder().with("jakarta-el", "${customer.password}").returnType(Object.class).build()).placeholders(), "a property of a binding");
    }

    /** A script compiled as written: an expression in a template literal is its own, a property key is masked all the same. */
    @Test
    void aTemplateLiteralIsShownAsWritten() {
        String literal = "`${ctx.user.token ? 'signed in' : 'guest'}`";
        Expression expression = expressions().map(ExpressionInfo.script("js", literal, literal));
        assertEquals(literal, expression.text());
        assertNull(expression.placeholders());

        String key = "ctx.a == '${app.password:changeme}'";
        assertEquals("ctx.a == '${app.password:" + PlaceholderFilter.MASK + "}'", expressions().map(ExpressionInfo.script("js", key, key)).text());
        // Where placeholders are replaced, a key with a space in it is one like any other
        String odd = "ctx.a == '${app password:changeme}'";
        assertFalse(expressions().map(ExpressionInfo.script("js", odd, "ctx.a == 's3cret'")).text().contains("changeme"));
        assertFalse(expressions().map(ExpressionInfo.script("js", odd)).text().contains("changeme"), "nor where it is not known");
    }

    private static Expression describe(Script<Object> script) {
        return expressions().of(Function.builder().build(script));
    }

    private static Expressions expressions() {
        return new Expressions(ExpressionAnalyzers.defaults(), null, PlaceholderFilter.excluding(PlaceholderFilter.DEFAULT_EXCLUDES));
    }

    private static String text(String script, PlaceholderFilter unmasked) {
        Expression expression = new Expressions(ExpressionAnalyzers.defaults(), null, unmasked)
                .map(ExpressionInfo.script("js", script));
        return expression.text();
    }
}
