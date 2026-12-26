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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import org.junit.jupiter.api.Test;
import org.rulii.decisiontable.DecisionTable;
import org.rulii.decisiontable.HitPolicy;
import org.rulii.decisiontable.InputColumn;
import org.rulii.decisiontable.NoMatchPolicy;
import org.rulii.decisiontable.OutputColumn;
import org.rulii.explorer.descriptor.Artifact;
import org.rulii.explorer.descriptor.ArtifactType;
import org.rulii.explorer.descriptor.BindingUsage;
import org.rulii.explorer.descriptor.DecisionTableDetails;
import org.rulii.explorer.descriptor.Descriptor;
import org.rulii.explorer.descriptor.DescriptorJson;
import org.rulii.explorer.descriptor.ExpressionKind;
import org.rulii.explorer.descriptor.Placeholder;
import org.rulii.explorer.descriptor.SourceFormat;
import org.rulii.explorer.descriptor.TableCell;
import org.rulii.explorer.descriptor.TableRow;
import org.rulii.explorer.descriptor.Token;
import org.rulii.explorer.fixture.MapRegistry;
import org.rulii.model.SourceDefinition;
import org.rulii.model.condition.Conditions;
import org.rulii.rule.Rule;
import org.rulii.ruleset.RuleSet;
import org.rulii.script.ScriptProcessorManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A decision table in the descriptor: columns, rows, words, reads, and nothing the configuration holds. */
class DecisionTablesTest {

    private static final UnaryOperator<String> RESOLVER = text -> text.replace("${free.from:100}", "4242")
            .replace("${carrier.secretRate:0.6}", "0.7777").replace("${days.none:12}", "15");

    /** As a rule file gives it: placeholders in a cell, in a script cell and in a default. */
    private static DecisionTable shipping() {
        ScriptProcessorManager.getInstance().setScriptTextResolver(RESOLVER);
        try {
            return DecisionTable.builder().with("shippingFee", "What an order costs to ship.")
                    .category("Orders/Shipping").tags("shipping", "fees").language("java").cellResolver(RESOLVER)
                    .source(SourceDefinition.forFile("rules/shipping.yaml", 9))
                    .input(InputColumn.of("tier", String.class).binding("customerTier").allowedValues("GOLD", "SILVER"))
                    .input(InputColumn.of("total", BigDecimal.class).expr("ctx.order.total"))
                    .input("weight", BigDecimal.class)
                    .output("fee", BigDecimal.class)
                    .output(OutputColumn.of("days", Integer.class).defaultValue("${days.none:12}"))
                    .rows("""
                            | id   | tier | total               | weight  | fee                                          | days |
                            | gold | GOLD | [50..100)           | -       | 2.50                                         | 3    |
                            |      |      | >= ${free.from:100} | <= 20   | 0                                            | 3    |
                            |      | -    | -                   | > 20    | = ctx.weight * ${carrier.secretRate:0.6}     |      |
                            """, "rules/shipping.yaml", 24)
                    .build();
        } finally {
            ScriptProcessorManager.getInstance().clearScriptTextResolver(RESOLVER);
        }
    }

    private static Artifact only(DescriptorBuilder builder) {
        List<Artifact> artifacts = builder.build().artifacts();
        assertEquals(1, artifacts.size(), "the rows are not artifacts");
        return artifacts.get(0);
    }

    private static DescriptorBuilder describe(RuleSet<?> table) {
        return DescriptorBuilder.of(new MapRegistry().register("shippingFee", table));
    }

    private static String words(TableCell cell) {
        return cell.plain() == null ? cell.text() : cell.plain().stream().map(Token::text).collect(Collectors.joining(" "));
    }

    @Test
    void columnsAndPolicies() {
        Artifact artifact = only(describe(shipping()));
        assertEquals(ArtifactType.RULESET, artifact.type(), "so that a 1.2 page knows it");
        assertEquals(SourceFormat.YAML, artifact.format());
        assertEquals("Orders/Shipping", artifact.category());
        assertEquals(List.of("shipping", "fees"), artifact.tags());
        assertEquals(List.of(), artifact.ruleSet().members());

        DecisionTableDetails table = artifact.ruleSet().decisionTable();
        assertEquals("first", table.hitPolicy());
        assertEquals("empty", table.noMatch());
        assertEquals("customerTier", table.inputs().get(0).binding());
        assertEquals("java.lang.String", table.inputs().get(0).type());
        assertEquals(List.of("GOLD", "SILVER"), table.inputs().get(0).allowedValues());
        assertNull(table.inputs().get(1).binding());
        assertEquals("ctx.order.total", table.inputs().get(1).expression().text());
        assertEquals("java", table.inputs().get(1).expression().language());
        assertNull(table.inputs().get(2).allowedValues());
        assertNull(table.outputs().get(0).defaultCell());
        assertEquals("${days.none:12}", table.outputs().get(1).defaultCell().text());
    }

    @Test
    void rowsAsWrittenAndInWords() {
        DecisionTableDetails table = only(describe(shipping())).ruleSet().decisionTable();
        assertEquals("rules/shipping.yaml", table.rowsFile());

        TableRow gold = table.rows().get(0);
        assertEquals(1, gold.number());
        assertEquals("gold", gold.id());
        assertEquals(25, gold.line());
        assertNull(gold.file());
        assertEquals(new TableCell("GOLD", null, null, null, null), gold.inputs().get(0));
        assertEquals("[50..100)", gold.inputs().get(1).text());
        assertEquals("50 to under 100", words(gold.inputs().get(1)));
        assertEquals(new TableCell("-", true, null, null, null), gold.inputs().get(2));

        TableRow free = table.rows().get(1);
        assertEquals(new TableCell(null, true, null, null, null), free.inputs().get(0));
        assertEquals("at least free.from (default 100)", words(free.inputs().get(1)));
        assertEquals(List.of(Placeholder.of("free.from", "100")), free.inputs().get(1).placeholders());

        TableRow heavy = table.rows().get(2);
        assertEquals("= ctx.weight * ${carrier.secretRate:" + PlaceholderFilter.MASK + "}", heavy.outputs().get(0).text());
        assertTrue(heavy.outputs().get(0).expression().plain().complete());
        assertEquals(new TableCell(null, null, null, null, null), heavy.outputs().get(1));
    }

    @Test
    void configuredValuesAreKeptBack() {
        String off = DescriptorJson.toJson(describe(shipping()).build());
        for (String value : new String[] {"4242", "0.7777", "0.6}", "15"}) assertFalse(off.contains(value), value + " in " + off);

        Descriptor on = describe(shipping()).placeholderValues(PlaceholderFilter.SHOW_ALL).build();
        String json = DescriptorJson.toJson(on);
        assertFalse(json.contains("0.7777"), "masked");
        DecisionTableDetails table = on.artifacts().get(0).ruleSet().decisionTable();
        assertEquals("4242", table.rows().get(1).inputs().get(1).placeholders().get(0).value());
        assertEquals("15", table.outputs().get(1).defaultCell().placeholders().get(0).value());
        assertEquals(">= ${free.from:100}", table.rows().get(1).inputs().get(1).text());
    }

    @Test
    void readsAreTheInputsNotTheEnginesOwn() {
        List<String> read = describe(shipping()).build().bindings().stream().filter(b -> b.readBy().contains("shippingFee")).map(BindingUsage::name).toList();
        assertEquals(List.of("customerTier", "order", "weight"), read);
        Artifact artifact = only(describe(shipping()));
        assertNull(artifact.ruleSet().initializer());
        assertNull(artifact.ruleSet().stopCondition());
        assertNull(artifact.ruleSet().resultExtractor());
        assertNull(artifact.ruleSet().errorHandler());
    }

    @Test
    void hiddenSourcesHideFilesAndLines() {
        String json = DescriptorJson.toJson(describe(shipping()).includeSources(false).build());
        assertFalse(json.contains("shipping.yaml"), json);
        assertFalse(json.contains("\"line\""), json);
        assertTrue(json.contains("\"format\""), "the format is known all the same");
    }

    @Test
    void builtInJava() {
        DecisionTable table = DecisionTable.builder().with("band").hitPolicy(HitPolicy.UNIQUE).noMatch(NoMatchPolicy.ERROR)
                .input("n", Integer.class).output("band", String.class)
                .row(Conditions.condition((Integer n) -> n > 5), "high")
                .rows(new StringReader("n,band\n<= 5,low\n"), "bands.csv")
                .build();
        Artifact artifact = only(describe(table));
        assertNull(artifact.description(), "rulii's filler text is not a description");
        DecisionTableDetails details = artifact.ruleSet().decisionTable();
        assertEquals("unique", details.hitPolicy());
        assertEquals("error", details.noMatch());
        assertNull(details.rowsFile());
        TableRow compiled = details.rows().get(0);
        assertNull(compiled.line());
        assertNull(compiled.inputs().get(0).text());
        assertEquals(ExpressionKind.COMPILED, compiled.inputs().get(0).expression().kind());
        assertEquals("bands.csv", details.rows().get(1).file(), "a row from another file says so");
        assertEquals(2, details.rows().get(1).line());
    }

    @Test
    void aRuleSetWithoutADescriptionHasNone() {
        Rule rule = Rule.builder().name("R").given(Conditions.condition(() -> true)).build();
        Descriptor descriptor = DescriptorBuilder.of(new MapRegistry().register("s", RuleSet.builder().with("s").rule(rule).build())).build();
        Artifact set = descriptor.artifacts().stream().filter(a -> a.type() == ArtifactType.RULESET).findFirst().orElseThrow();
        assertNull(set.description());
        assertNull(set.ruleSet().decisionTable());
        assertTrue(descriptor.problems().stream().anyMatch(p -> "s".equals(p.artifact()) && "MISSING_DESCRIPTION".equals(p.code())));
    }

    @Test
    void validAgainstTheSchemaAndReadsBack() throws IOException {
        Descriptor descriptor = describe(shipping()).placeholderValues(PlaceholderFilter.SHOW_ALL).build();
        String json = DescriptorJson.toJson(descriptor);
        assertEquals(descriptor, DescriptorJson.mapper().readValue(json, Descriptor.class));
        try (InputStream in = getClass().getResourceAsStream("/rulii-descriptor-1.schema.json")) {
            assertEquals(Set.of(), JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(in)
                    .validate(new ObjectMapper().readTree(json)));
        }
    }
}
