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
package com.acme.order;

import org.junit.jupiter.api.Test;
import org.rulii.explorer.boot.RuliiDescriptors;
import org.rulii.explorer.descriptor.Artifact;
import org.rulii.explorer.descriptor.ArtifactKind;
import org.rulii.explorer.descriptor.ArtifactType;
import org.rulii.explorer.descriptor.Descriptor;
import org.rulii.explorer.descriptor.DescriptorJson;
import org.rulii.explorer.descriptor.Problem;
import org.rulii.explorer.descriptor.ProblemSeverity;
import org.rulii.explorer.problem.ProblemCodes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The order-service descriptor: the numbers from the design brief, the plain-English
 * translations of the XML rules, and the golden file the UI milestones build against. Rerun
 * with {@code -Dgolden.update=true} after an intended change and review the diff.
 */

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class OrderServiceDescriptorTest {

    private static final Path GOLDEN = Path.of("src/test/resources/golden/order-service.json");

    @Autowired
    private ApplicationContext context;

    private Descriptor descriptor() {
        return RuliiDescriptors.describe(context);
    }

    private static Artifact artifact(Descriptor descriptor, String id) {
        return descriptor.artifacts().stream().filter(a -> a.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("no artifact " + id + " in "
                        + descriptor.artifacts().stream().map(Artifact::id).toList()));
    }

    @Test
    void theNumbersFromTheBrief() {
        Descriptor descriptor = descriptor();
        assertEquals("order-service", descriptor.application().name());

        Map<ArtifactType, Long> byType = descriptor.artifacts().stream()
                .collect(Collectors.groupingBy(Artifact::type, Collectors.counting()));
        assertEquals(22L, byType.get(ArtifactType.RULE));
        assertEquals(7L, byType.get(ArtifactType.RULESET), "two of them decision tables");
        assertEquals(List.of("salesTax", "shippingFee"), descriptor.artifacts().stream()
                .filter(a -> a.ruleSet() != null && a.ruleSet().decisionTable() != null).map(Artifact::id).toList());
        assertEquals(4L, byType.get(ArtifactType.RULEFLOW));
        assertEquals(33, descriptor.artifacts().size());

        assertEquals(List.of("com.acme.order.config", "com.acme.order.rules", "rules/order", "rules/pricing"),
                descriptor.packages().stream().map(p -> p.id()).toList());

        Map<ArtifactKind, Long> ruleKinds = descriptor.artifacts().stream().filter(a -> a.type() == ArtifactType.RULE)
                .collect(Collectors.groupingBy(Artifact::kind, Collectors.counting()));
        assertEquals(14L, ruleKinds.get(ArtifactKind.XML_SCRIPT));
        assertEquals(2L, ruleKinds.get(ArtifactKind.PREDEFINED_VALIDATOR));
        assertEquals(2L, ruleKinds.get(ArtifactKind.RULE_CLASS));
        assertEquals(4L, ruleKinds.get(ArtifactKind.JAVA_BUILDER));
    }

    @Test
    void theProblemsFromTheBrief() {
        Map<ProblemSeverity, List<Problem>> bySeverity = descriptor().problems().stream()
                .collect(Collectors.groupingBy(Problem::severity));

        List<Problem> errors = bySeverity.get(ProblemSeverity.ERROR);
        assertEquals(2, errors.size(), "the flow's missing rule, and the Customer bean's (descriptor 1.1)");
        assertEquals(ProblemCodes.UNRESOLVED_TARGET, errors.get(0).code());
        assertEquals("com.acme.order.model.Customer", errors.get(0).artifact());
        assertEquals("properties.tier.validations[0]", errors.get(0).path());
        assertTrue(errors.get(0).message().contains("tierPolicyRule"));
        assertEquals(ProblemCodes.UNRESOLVED_TARGET, errors.get(1).code());
        assertEquals("nightlyRepriceFlow", errors.get(1).artifact());
        assertTrue(errors.get(1).message().contains("prefixRule"));

        List<Problem> warnings = bySeverity.get(ProblemSeverity.WARNING);
        assertEquals(1, warnings.size());
        assertEquals(ProblemCodes.NAME_MISMATCH_LOOKUP, warnings.get(0).code());
        assertTrue(warnings.get(0).message().contains("rangeCheckRule"), warnings.get(0).message());

        List<String> missing = bySeverity.get(ProblemSeverity.INFO).stream()
                .filter(p -> p.code().equals(ProblemCodes.MISSING_DESCRIPTION)).map(Problem::artifact).toList();
        assertEquals(List.of("ConsistentDatesRule", "StockAvailableRule"), missing);

        List<String> uncategorised = bySeverity.get(ProblemSeverity.INFO).stream()
                .filter(p -> p.code().equals(ProblemCodes.UNCATEGORISED)).map(Problem::artifact).toList();
        assertEquals(List.of("StockAvailableRule"), uncategorised, "the one artifact left without a category, on purpose");
    }

    @Test
    void categoriesAndTagsFromXmlDefaultsAnnotationsAndBuilders() {
        Descriptor descriptor = descriptor();
        Artifact points = artifact(descriptor, "LoyaltyPointsRule");
        assertEquals("Pricing/Loyalty", points.category(), "from <r:defaults> in loyalty.xml");
        assertEquals(List.of("loyalty", "vip"), points.tags(), "the file's tag, then the rule's own");
        assertEquals("Pricing/Catalogue", artifact(descriptor, "nightlyRepriceFlow").category(), "an element's category replaces the file default");
        assertEquals("Orders/Validation", artifact(descriptor, "ConsistentDatesRule").category(), "@Category on the class");
        assertEquals(List.of("orders", "dates"), artifact(descriptor, "ConsistentDatesRule").tags(), "@Tags on the class");
        assertEquals("Risk", artifact(descriptor, "fraudScoreRule").category(), "the builder");
        assertEquals(List.of("risk", "fraud"), artifact(descriptor, "fraudScoreRule").tags());
        assertEquals("Orders/Validation", artifact(descriptor, "EmailFormatRule").category(), "a predefined validator takes the file default");
        assertNull(artifact(descriptor, "StockAvailableRule").category());
        assertNull(artifact(descriptor, "StockAvailableRule").tags(), "absent, not empty, so the JSON leaves it out");
    }

    @Test
    void javaScriptRulesKeepTheirTextAndScanTheirBindings() {
        Descriptor descriptor = descriptor();
        Artifact points = artifact(descriptor, "LoyaltyPointsRule");
        assertEquals("js", points.rule().given().language());
        assertEquals("ctx.order.total.doubleValue() >= ${loyalty.minTotal:25}", points.rule().given().text());
        assertTrue(points.rule().given().plain().complete(), "JavaScript reads in plain English like SpEL");
        assertEquals("order total is at least loyalty.minTotal (default 25)",
                points.rule().given().plain().tokens().stream().map(t -> t.text()).collect(java.util.stream.Collectors.joining(" ")));
        assertEquals(List.of("order.total"), points.rule().given().reads(), "a method call ends the path");
        assertEquals(List.of("points"), points.rule().then().get(0).writes());
        Artifact upgrade = artifact(descriptor, "tierUpgradeRule");
        assertEquals(ArtifactKind.JAVA_BUILDER, upgrade.kind());
        assertEquals("js", upgrade.rule().then().get(0).language());
        assertEquals(List.of(), upgrade.rule().then().get(0).reads(), "a setter reads nothing");
        assertEquals(List.of("customer.tier", "upgraded"), upgrade.rule().then().get(0).writes(), "setTier writes customer tier");
        Artifact flow = artifact(descriptor, "loyaltyFlow");
        assertEquals("js", flow.ruleFlow().returning().language());
    }

    @Test
    void javaRulesReadInPlainEnglish() {
        Descriptor descriptor = descriptor();
        Artifact express = artifact(descriptor, "ExpressShippingRule");
        assertEquals("java", express.rule().given().language());
        assertEquals("ctx.order.getTotal().doubleValue() >= ${shipping.expressOver:200}", express.rule().given().text());
        assertTrue(express.rule().given().plain().complete(), "Java reads in plain English like SpEL and JavaScript");
        assertEquals("order total is at least shipping.expressOver (default 200)",
                express.rule().given().plain().tokens().stream().map(t -> t.text()).collect(java.util.stream.Collectors.joining(" ")));
        assertEquals(List.of("order.total"), express.rule().given().reads(), "a getter is the property");
        assertEquals(List.of("shippingMethod"), express.rule().then().get(0).writes());
        Artifact backorder = artifact(descriptor, "backorderRule");
        assertEquals(ArtifactKind.JAVA_BUILDER, backorder.kind());
        assertEquals("java", backorder.rule().then().get(0).language());
        assertEquals(List.of("backordered"), backorder.rule().then().get(0).writes());
    }

    @Test
    void xmlRulesAreTranslatedAndLocated() {
        Descriptor descriptor = descriptor();

        Artifact minTotal = artifact(descriptor, "MinTotalRule");
        assertEquals("rules/order", minTotal.packageId());
        assertEquals("classpath:rules/order/validation.xml", minTotal.source().resource());
        assertNotNull(minTotal.source().line());
        assertEquals("#ctx.order.total >= ${order.minTotal:100}", minTotal.rule().given().text());
        assertEquals("order total is at least order.minTotal (default 100)",
                minTotal.rule().given().plain().tokens().stream().map(t -> t.text()).collect(Collectors.joining(" ")));
        assertEquals(List.of("order.total"), minTotal.rule().given().reads());

        Artifact email = artifact(descriptor, "EmailFormatRule");
        assertEquals(ArtifactKind.PREDEFINED_VALIDATOR, email.kind());
        assertEquals("email", email.validation().validator());
        assertEquals("customer.email.invalid", email.validation().errorCode());
        assertEquals("#ctx.customer.email", email.validation().valueSource().expression().text());

        Artifact validation = artifact(descriptor, "orderValidationRules");
        assertTrue(validation.ruleSet().validating());
        assertEquals(8, validation.ruleSet().members().size());
        assertEquals("ConsistentDatesRule", validation.ruleSet().members().get(5), "class-scanned rules are members by bean name");

        Artifact fraud = artifact(descriptor, "fraudScoreRule");
        assertEquals("FraudScoreRule", fraud.name());
        assertEquals(ArtifactKind.JAVA_BUILDER, fraud.kind());
        assertEquals("com.acme.order.config.RiskConfig", fraud.source().className());
        assertEquals("fraudScoreRule", fraud.source().methodName());
        assertEquals("boolean test(Order order, Customer customer)", fraud.rule().given().signature());

        Artifact flow = artifact(descriptor, "orderProcessingFlow");
        assertEquals(7, flow.ruleFlow().commands().size());
        assertEquals("orderServices", flow.ruleFlow().commands().get(0).bind().label(), "bind ref keeps the bean name");
        assertEquals("fraudScoreRule", flow.ruleFlow().commands().get(3).target().id());
        assertEquals("immutable", flow.ruleFlow().commands().get(3).mode());
    }

    @Test
    void placeholderValuesAreSharedExceptTheExcludedOnes() {
        Descriptor descriptor = descriptor();
        assertTrue(descriptor.application().placeholderValues(), "the demo opts in");

        var minTotal = artifact(descriptor, "MinTotalRule").rule().given().placeholders().get(0);
        assertEquals("order.minTotal", minTotal.key());
        assertEquals("100", minTotal.defaultValue(), "as written in validation.xml");
        assertEquals("120", minTotal.value(), "as compiled from application.properties");

        var vip = artifact(descriptor, "VipDiscountRule").rule().then().get(0).placeholders().get(0);
        assertEquals("pricing.vipDiscount", vip.key());
        assertNull(vip.value(), "additional-exclude hides it");
        assertEquals(Boolean.TRUE, vip.hidden());
        assertFalse(DescriptorJson.toJson(descriptor).contains("0.15"), "the hidden value is nowhere in the descriptor");

        var gold = artifact(descriptor, "tierUpgradeRule").rule().given().placeholders().get(0);
        assertEquals("1000", gold.value(), "a Java-built JavaScript rule carries its value too");
    }

    @Test
    void matchesTheGoldenDescriptor() throws IOException {
        String json = DescriptorJson.toJson(descriptor());

        if (Boolean.getBoolean("golden.update") || !Files.exists(GOLDEN)) {
            Files.createDirectories(GOLDEN.getParent());
            Files.writeString(GOLDEN, json, StandardCharsets.UTF_8);
            fail("Golden descriptor written to " + GOLDEN.toAbsolutePath() + "; review it and run again.");
        }

        String golden = Files.readString(GOLDEN, StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(golden, json, "the order-service descriptor changed; rerun with -Dgolden.update=true if intended");
    }
}
