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
package org.rulii.explorer.ui;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.ConsoleMessage;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ColorScheme;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Drives the UI in a real browser (SOLUTION §10): the in-browser unit tests in
 * {@code src/test/resources/browser}, then every screen and state in light and dark, as
 * screenshots under {@code target/screens} compared with the baselines in
 * {@code src/test/resources/screens} when present ({@code -Dscreens.update=true} rewrites them,
 * {@code -Dscreens.compare=false} skips the comparison: the baselines are Windows renders).
 *
 * <p>The descriptor is the demo application's golden file, served by a small JDK HTTP server
 * together with the UI files, so no Spring Boot is involved and the pages are deterministic.
 *
 */
class BrowserTest {

    private static final Path UI = Path.of("src", "main", "resources", "META-INF", "rulii-explorer");
    /** The page as released with 1.2.0; the build unpacks it. */
    private static final Path OLD_UI = Path.of("target", "page-1.2.0", "META-INF", "rulii-explorer");
    private static final Path TESTS = Path.of("src", "test", "resources", "browser");
    private static final Path GOLDEN = Path.of("..", "rulii-explorer-demo", "src", "test", "resources", "golden", "order-service.json");
    private static final Path OUT = Path.of("target", "screens");
    private static final Path BASELINES = Path.of("src", "test", "resources", "screens");
    private static final Path AXE = Path.of("src", "test", "resources", "vendor", "axe", "axe.min.js");

    private static HttpServer server;
    private static String base;
    /** A second server on another port: "another application", so the cross-origin paths are real. */
    private static HttpServer remoteServer;
    private static String remote;
    private static Playwright playwright;
    private static Browser browser;
    private static String golden;
    private static String staging;

    @BeforeAll
    static void start() throws IOException {
        golden = Files.readString(GOLDEN);
        staging = golden.replace("\"name\": \"order-service\"", "\"name\": \"order-service (staging)\"");
        assertNotEquals(golden, staging, "the remote descriptor is recognisable by its application name");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", BrowserTest::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        remoteServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        remoteServer.createContext("/", BrowserTest::handleRemote);
        remoteServer.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        remoteServer.start();
        remote = "http://127.0.0.1:" + remoteServer.getAddress().getPort();
        playwright = Playwright.create();
        browser = playwright.chromium().launch();
        Files.createDirectories(OUT);
    }

    @AfterAll
    static void stop() {
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
        if (server != null) server.stop(0);
        if (remoteServer != null) remoteServer.stop(0);
    }

    private static String withDescriptor(String url, String route) {
        return "?descriptor=" + URLEncoder.encode(url, StandardCharsets.UTF_8) + "#" + route;
    }

    @Test
    void sourceSwitching() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            // The chip says the descriptor is live; the dialog opens from it and from the palette
            page.navigate(base + "/case/ok/#/");
            page.waitForSelector(".rx-stats");
            assertEquals("Live", page.textContent(".rx-source-chip-text").trim());
            page.click(".rx-source-chip");
            page.waitForSelector(".rx-source[open]");
            page.keyboard().press("Escape");
            page.waitForFunction("() => !document.querySelector('.rx-source').open");
            page.keyboard().press("Control+k");
            page.waitForSelector(".rx-palette[open]");
            page.click(".rx-palette-foot .rx-palette-help:has-text('open a descriptor')");
            page.waitForSelector(".rx-source[open]");
            // A bad address is refused in place
            page.fill("#rx-source-url", "nope");
            page.click(".rx-source button[type=submit]");
            page.waitForSelector(".rx-source-problem");
            // A remote Actuator with CORS: the address carries it, the chip names the host, the page shows its rules
            page.fill("#rx-source-url", remote + "/cors/descriptor");
            page.click(".rx-source button[type=submit]");
            page.waitForFunction("() => document.querySelector('.rx-app-name span') && document.querySelector('.rx-app-name span').textContent.includes('(staging)')");
            assertTrue(page.url().contains("?descriptor=" + URLEncoder.encode(remote + "/cors/descriptor", StandardCharsets.UTF_8)), page.url());
            assertTrue(page.url().endsWith("#/"), "a switch starts at the overview: " + page.url());
            assertEquals(remote.substring("http://".length()), page.textContent(".rx-source-chip-text").trim());
            // A reload keeps it
            page.reload();
            page.waitForSelector(".rx-stats");
            assertTrue(page.textContent(".rx-app-name").contains("(staging)"));
            // Back to the application clears the address
            page.click(".rx-source-chip");
            page.waitForSelector(".rx-source[open]");
            page.click(".rx-source-foot button");
            page.waitForFunction("() => document.querySelector('.rx-app-name span') && document.querySelector('.rx-app-name span').textContent.trim() === 'order-service'");
            assertFalse(page.url().contains("descriptor="), page.url());
            // A file from this machine: the chip shows its name, a reload asks for it again, choosing it again restores the page
            page.click(".rx-source-chip");
            page.waitForSelector(".rx-source[open]");
            page.setInputFiles(".rx-source input[type=file]", GOLDEN);
            page.waitForSelector(".rx-source-chip-file");
            page.waitForSelector(".rx-stats");
            assertEquals("order-service.json", page.textContent(".rx-source-chip-text").trim());
            page.reload();
            page.waitForSelector(".rx-state");
            assertTrue(page.textContent(".rx-state h2").contains("order-service.json"), page.textContent(".rx-state h2"));
            page.click(".rx-state .rx-btn-primary");
            page.waitForSelector(".rx-source[open]");
            page.setInputFiles(".rx-source input[type=file]", GOLDEN);
            page.waitForSelector(".rx-stats");
            // A dropped file opens too
            page.evaluate("async () => { const text = await (await fetch('/case/empty/descriptor')).text(); const dt = new DataTransfer(); dt.items.add(new File([text], 'empty.json', {type: 'application/json'})); "
                    + "window.dispatchEvent(new DragEvent('drop', {dataTransfer: dt, bubbles: true, cancelable: true})); }");
            page.waitForSelector(".rx-state");
            assertEquals("empty.json", page.textContent(".rx-source-chip-text").trim());
            page.click(".rx-state .rx-btn-ghost:has-text('Back to this application')");
            page.waitForSelector(".rx-stats");
            // A locked page has no chip and ignores the address
            page.navigate(base + "/case/locked/" + withDescriptor(remote + "/cors/descriptor", "/"));
            page.waitForSelector(".rx-stats");
            assertEquals(0, page.locator(".rx-source-chip").count(), "no chip when the page allows only its own descriptor");
            assertEquals("order-service", page.textContent(".rx-app-name span").trim());
            assertEquals(List.of(), errors, "console errors");
        }
    }

    @Test
    void unitTestsPassInTheBrowser() {
        try (BrowserContext context = browser.newContext(); ) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/test/runner.html");
            page.waitForFunction("() => window.__rxDone === true");
            @SuppressWarnings("unchecked")
            Map<String, Object> results = (Map<String, Object>) page.evaluate("() => window.__rxResults");
            @SuppressWarnings("unchecked")
            List<String> failures = (List<String>) results.get("failures");
            assertEquals(List.of(), failures, "browser unit tests failed");
            assertEquals(List.of(), errors, "console errors");
            assertEquals(0, ((Number) results.get("failed")).intValue(), "failed browser tests");
            assertTrue(((Number) results.get("passed")).intValue() >= 17, "ran " + results.get("passed") + " tests");
        }
    }

    @Test
    void keyboardOnlyPath() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/case/ok/#/");
            page.waitForSelector(".rx-stats");
            // The palette from the keyboard: open, type, move, open the result
            page.keyboard().press("Control+k");
            page.waitForSelector(".rx-palette[open]");
            page.keyboard().type("min total");
            page.waitForSelector(".rx-option");
            page.keyboard().press("ArrowDown");
            page.keyboard().press("ArrowUp");
            page.keyboard().press("Enter");
            page.waitForSelector(".rx-summary");
            assertTrue(page.url().contains("#/rule/MinTotalRule"), page.url());
            assertEquals("hidden", page.evaluate("() => document.querySelector('.rx-palette').open ? 'open' : 'hidden'"));
            // Escape closes the palette without navigating
            page.keyboard().press("Control+k");
            page.waitForSelector(".rx-palette[open]");
            page.keyboard().press("Escape");
            page.waitForFunction("() => !document.querySelector('.rx-palette').open");
            // The help sheet: ? opens it, Escape closes it, and the palette footer opens it too
            page.keyboard().press("?");
            page.waitForSelector(".rx-help[open]");
            page.keyboard().press("Escape");
            page.waitForFunction("() => !document.querySelector('.rx-help').open");
            page.keyboard().press("Control+k");
            page.waitForSelector(".rx-palette[open]");
            page.click(".rx-palette-help");
            page.waitForSelector(".rx-help[open]");
            page.waitForFunction("() => !document.querySelector('.rx-palette').open");
            page.click(".rx-help button[aria-label='Close help']");
            page.waitForFunction("() => !document.querySelector('.rx-help').open");
            // F fits a flowchart from the keyboard: the zoom changes from the fitted value after zooming in
            page.navigate(base + "/case/ok/#/ruleflow/orderProcessingFlow");
            page.waitForSelector(".rx-fnode");
            page.click(".rx-zoom button[aria-label='Zoom in']");
            page.click(".rx-zoom button[aria-label='Zoom in']");
            String zoomed = (String) page.evaluate("() => document.querySelector('.rx-zoom-pct').textContent");
            page.focus("main");
            page.keyboard().press("f");
            page.waitForFunction("z => document.querySelector('.rx-zoom-pct').textContent !== z", zoomed);
            // Tab reaches the sidebar, the actions and the content, and every stop is visible
            page.navigate(base + "/case/ok/#/ruleflow/orderProcessingFlow?view=outline");
            page.waitForSelector(".rx-outline");
            int stops = 0;
            String first = null;
            for (int i = 0; i < 60; i++) {
                page.keyboard().press("Tab");
                String id = (String) page.evaluate("() => { const e = document.activeElement; if (!e || e === document.body) return 'body'; const r = e.getBoundingClientRect(); return (r.width > 0 && r.height > 0 ? '' : 'INVISIBLE ') + e.tagName + '.' + e.className; }");
                assertFalse(id.startsWith("INVISIBLE"), "tab stop " + i + " is not visible: " + id);
                if (first == null) first = id;
                if (!"body".equals(id)) stops++;
            }
            assertTrue(stops >= 40, "keyboard reaches the page: " + stops + " stops");
            // Opening a rule reveals its category branch; the reader can then collapse it and it stays collapsed
            page.navigate(base + "/case/ok/#/rule/LoyaltyPointsRule");
            page.waitForSelector(".rx-nav-row[aria-current='page']");
            assertEquals("true", page.getAttribute(".rx-nav-row-cat[href='#/category/Pricing']", "aria-expanded"));
            assertEquals("true", page.getAttribute(".rx-nav-row-cat[href='#/category/Pricing/Loyalty']", "aria-expanded"));
            page.click(".rx-nav-row-cat[href='#/category/Pricing']");
            page.waitForFunction("() => document.querySelector(\".rx-nav-row-cat[href='#/category/Pricing']\").getAttribute('aria-expanded') === 'false'");
            // Another branch toggles freely (it may already be open from the rule the palette opened earlier)
            String ordersBefore = page.getAttribute(".rx-nav-row-cat[href='#/category/Orders']", "aria-expanded");
            page.click(".rx-nav-row-cat[href='#/category/Orders']");
            page.waitForFunction("v => document.querySelector(\".rx-nav-row-cat[href='#/category/Orders']\").getAttribute('aria-expanded') === v", "true".equals(ordersBefore) ? "false" : "true");
            assertEquals("false", page.getAttribute(".rx-nav-row-cat[href='#/category/Pricing']", "aria-expanded"), "a collapsed branch stays collapsed after other changes");
            page.click(".rx-nav-row-cat[href='#/category/Pricing']"); // and the current rule's branch opens again on demand
            page.waitForSelector(".rx-nav-row[aria-current='page']");
            // Expand all opens every category (and the rule sets' members); collapse all closes them again
            page.click("button[aria-label='Expand all categories']");
            page.waitForFunction("() => [...document.querySelectorAll('.rx-nav-row-cat')].every(e => e.getAttribute('aria-expanded') === 'true')");
            assertTrue(page.isDisabled("button[aria-label='Expand all categories']"), "nothing left to expand");
            page.click("button[aria-label='Collapse all categories']");
            page.waitForFunction("() => [...document.querySelectorAll('.rx-nav-row-cat')].every(e => e.getAttribute('aria-expanded') === 'false')");
            assertTrue(page.isDisabled("button[aria-label='Collapse all categories']"), "nothing left to collapse");
            page.click("button[aria-label='Expand all rule sets']");
            page.waitForFunction("() => [...document.querySelectorAll('.rx-nav-toggle')].every(e => e.getAttribute('aria-expanded') === 'true')");
            page.click("button[aria-label='Collapse all rule sets']");
            page.waitForFunction("() => [...document.querySelectorAll('.rx-nav-toggle')].every(e => e.getAttribute('aria-expanded') === 'false')");
            // A graph node is reachable and selectable from the keyboard
            page.navigate(base + "/case/ok/#/graph?focus=pricingRules");
            page.waitForSelector(".rx-gnode");
            page.focus(".rx-gnode[data-id='FreeShippingRule']");
            page.keyboard().press("Enter");
            page.waitForFunction("() => location.hash.includes('selected=FreeShippingRule')");
            assertEquals(List.of(), errors, "console errors");
        }
    }

    /** One test per screen and theme, so a failure names the screen. */
    @TestFactory
    Stream<DynamicTest> screens() {
        return Stream.of(
                screen("overview", "ok", "", ".rx-stats", true),
                screen("rule", "ok", "/rule/MinTotalRule", ".rx-summary", true),
                screen("rule-raw", "ok", "/rule/MinTotalRule", ".rx-summary", false, p -> { p.click(".rx-seg button:nth-child(2)"); p.waitForSelector(".rx-raw-grid"); }),
                screen("rule-hidden-placeholder", "ok", "/rule/VipDiscountRule", ".rx-ph-hidden", false),
                screen("validator", "ok", "/rule/EmailFormatRule", ".rx-summary", false),
                screen("compiled", "ok", "/rule/fraudScoreRule", ".rx-signature", false),
                screen("rule-js", "ok", "/rule/LoyaltyPointsRule", ".rx-summary", true),
                screen("ruleset-js", "ok", "/ruleset/loyaltyRules", ".rx-members", false),
                screen("rule-java", "ok", "/rule/ExpressShippingRule", ".rx-summary", true),
                screen("rule-java-builder", "ok", "/rule/backorderRule", ".rx-summary", false),
                screen("ruleset", "ok", "/ruleset/orderValidationRules", ".rx-members", true),
                screen("decision-table", "ok", "/decisiontable/shippingFee", ".rx-dt", true),
                screen("decision-table-open", "ok", "/decisiontable/shippingFee?row=2", ".rx-dt-detail", true),
                screen("decision-table-raw", "ok", "/decisiontable/shippingFee", ".rx-dt", false, p -> { p.click(".rx-dt-bar .rx-seg button:nth-child(2)"); p.waitForSelector(".rx-dt-as-written"); }),
                screen("decision-table-rows-file", "ok", "/decisiontable/salesTax", ".rx-dt", false),
                screen("decision-table-wide", "tables", "/decisiontable/creditPricing", ".rx-dt-wide", true),
                screen("decision-table-large", "tables", "/decisiontable/postalZones", ".rx-dt", false),
                screen("decision-table-long-cells", "longcells", "/decisiontable/surcharge", ".rx-dt", true),
                screen("flowchart-tables", "ok", "/ruleflow/checkoutQuoteFlow", ".rx-fnode", false),
                screen("graph-focus-table", "ok", "/graph?focus=checkoutQuoteFlow", ".rx-gnode", false),
                screen("flow-outline", "ok", "/ruleflow/orderProcessingFlow?view=outline", ".rx-outline", true),
                screen("flow-step", "ok", "/ruleflow/nightlyRepriceFlow?view=outline&step=commands%5B1%5D.body%5B1%5D", ".rx-step[aria-selected]", false),
                screen("flowchart", "ok", "/ruleflow/orderProcessingFlow", ".rx-fnode", true),
                screen("flowchart-step", "ok", "/ruleflow/orderProcessingFlow?view=flowchart&step=commands%5B1%5D", ".rx-fnode-selected", false),
                screen("flowchart-nightly", "ok", "/ruleflow/nightlyRepriceFlow", ".rx-fnode", false),
                screen("flowchart-js", "ok", "/ruleflow/loyaltyFlow", ".rx-fnode", false),
                screen("graph-focus", "ok", "/graph?focus=orderValidationRules", ".rx-gnode", true),
                screen("graph-focus-flow", "ok", "/graph?focus=orderProcessingFlow&depth=2", ".rx-gnode", false),
                screen("graph-all", "ok", "/graph", ".rx-gnode", true),
                screen("graph-all-selected", "ok", "/graph?selected=nightlyRepriceFlow", ".rx-gnode", false, p -> p.waitForSelector(".rx-gaside")),
                screen("binding", "ok", "/binding/order", ".rx-xref", false),
                screen("package", "ok", "/package/rules/order", ".rx-rows", false),
                screen("problems", "ok", "/problems", ".rx-article", true),
                screen("search", "ok", "", ".rx-stats", true, p -> { p.keyboard().press("Control+k"); p.waitForSelector(".rx-palette[open]"); p.keyboard().type("total"); p.waitForSelector(".rx-option"); }),
                screen("help", "ok", "", ".rx-stats", true, p -> { p.keyboard().press("?"); p.waitForSelector(".rx-help[open]"); }),
                screen("loading", "slow", "", ".rx-progress", false),
                screen("state-empty", "empty", "", ".rx-state", false),
                screen("state-not-exposed", "notexposed", "", ".rx-state", false),
                screen("state-sign-in", "unauthorized", "", ".rx-state", false),
                screen("state-forbidden", "forbidden", "", ".rx-state", false),
                screen("state-failed", "failed", "", ".rx-state", false),
                screen("state-partial", "partial", "", ".rx-note-warning", false),
                screen("state-partial-rule", "partial", "/rule/StockAvailableRule", ".rx-undescribed-card", false),
                screen("missing", "ok", "/rule/Nope", ".rx-state", false),
                screen("sidebar-categories", "ok", "/rule/LoyaltyPointsRule", ".rx-summary", true),
                screen("sidebar-expanded", "ok", "/category/Pricing", ".rx-rows", false, p -> { p.click("button[aria-label='Expand all categories']"); p.waitForFunction("() => [...document.querySelectorAll('.rx-nav-row-cat')].every(e => e.getAttribute('aria-expanded') === 'true')"); }),
                screen("sidebar-resized", "ok", "/category/Pricing", ".rx-rows", false, p -> { p.click("button[aria-label='Expand all categories']"); p.mouse().move(264, 500); p.mouse().down(); p.mouse().move(400, 500); p.mouse().up(); p.waitForFunction("() => document.querySelector('.rx-sidebar').getBoundingClientRect().width === 400"); }),
                screen("category", "ok", "/category/Pricing", ".rx-rows", true),
                screen("category-leaf", "ok", "/category/Pricing/Loyalty", ".rx-rows", false),
                screen("search-tag", "ok", "", ".rx-stats", false, p -> { p.keyboard().press("Control+k"); p.waitForSelector(".rx-palette[open]"); p.keyboard().type("tag:vip"); p.waitForSelector(".rx-option"); }),
                screen("overview-no-categories", "nocategories", "", ".rx-stats", false, p -> { p.click(".rx-nav-toggle"); p.waitForSelector(".rx-nav-children"); }),
                screen("rule-no-categories", "nocategories", "/rule/MinTotalRule", ".rx-summary", false),
                screen("source-dialog", "ok", "", ".rx-stats", true, p -> { p.click(".rx-source-chip"); p.waitForSelector(".rx-source[open]"); }),
                screen("source-remote", "ok", withDescriptor(remote + "/cors/descriptor", "/"), ".rx-stats", true),
                screen("source-file", "ok", "", ".rx-stats", false, p -> { p.click(".rx-source-chip"); p.waitForSelector(".rx-source[open]"); p.setInputFiles(".rx-source input[type=file]", GOLDEN); p.waitForSelector(".rx-source-chip-file"); p.waitForSelector(".rx-stats"); }),
                screen("state-file-again", "ok", "", ".rx-stats", false, p -> { p.click(".rx-source-chip"); p.waitForSelector(".rx-source[open]"); p.setInputFiles(".rx-source input[type=file]", GOLDEN); p.waitForSelector(".rx-source-chip-file"); p.reload(); p.waitForSelector(".rx-state"); }),
                screen("state-remote-missing", "ok", withDescriptor(remote + "/cors/missing", "/"), ".rx-state", false),
                screen("state-remote-sign-in", "ok", withDescriptor(remote + "/cors/unauthorized", "/"), ".rx-state", false),
                screen("state-remote-not-descriptor", "ok", withDescriptor(remote + "/cors/page", "/"), ".rx-state", false),
                screen("state-cors", "ok", withDescriptor(remote + "/nocors/descriptor", "/"), ".rx-state", false),
                // The Beans section (descriptor 1.1)
                screen("beans-overview", "ok", "/beans", ".rx-bmap", true),
                screen("bean", "ok", "/bean/com.acme.order.model.Order", ".rx-props", true),
                screen("bean-constraint-open", "ok", "/bean/com.acme.order.model.Order?member=properties.total", ".rx-prop-current", false, p -> { p.locator(".rx-prop-current .rx-con").nth(1).click(); p.waitForSelector(".rx-con-detail"); }),
                screen("bean-raw", "ok", "/bean/com.acme.order.model.Order?member=properties.requestedDeliveryDate", ".rx-prop-current", false, p -> { p.click(".rx-seg button:nth-child(2)"); p.click(".rx-prop-current .rx-con-expr"); p.waitForSelector(".rx-con-detail"); }),
                screen("bean-problem", "ok", "/bean/com.acme.order.model.Customer?member=properties.tier", ".rx-prop-current", false, p -> { p.click(".rx-prop-current .rx-con-missing"); p.waitForSelector(".rx-con-detail"); }),
                screen("beans-problems", "ok", "/beans/problems", ".rx-article", true),
                screen("beans-search", "ok", "/beans", ".rx-bmap", false, p -> { p.keyboard().press("Control+k"); p.waitForSelector(".rx-palette[open]"); p.keyboard().type("notblank"); p.waitForSelector(".rx-option"); }),
                screen("beans-empty", "beansempty", "/beans", ".rx-state", true),
                screen("beans-absent", "nobeans", "/beans", ".rx-state", false),
                screen("rule-used-by-bean", "ok", "/rule/ConsistentDatesRule", ".rx-summary", false),
                screen("beans-graph", "ok", "/beans/graph", ".rx-gnode", true),
                screen("beans-graph-focus", "ok", "/beans/graph?focus=com.acme.order.model.Order", ".rx-gnode", false),
                screen("beans-graph-selected", "ok", "/beans/graph?selected=com.acme.order.model.Customer", ".rx-gnode", false, p -> p.waitForSelector(".rx-gaside"))
        ).flatMap(s -> s);
    }

    /**
     * A click in the sidebar leaves the sidebar as it is, whatever is clicked; arriving from elsewhere opens the
     * artifact's category and shows it there.
     */
    @Test
    void sidebarStaysPutWhenClicked() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 800))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/case/ok/#/");
            page.waitForSelector(".rx-stats");
            page.click(".rx-sidebar .rx-nav-row-folder"); // All rules
            for (String route : List.of("ruleflow/orderProcessingFlow", "ruleset/pricingRules", "decisiontable/salesTax", "rule/VipDiscountRule")) {
                String row = ".rx-sidebar a[href='#/" + route + "']";
                page.locator(row).last().scrollIntoViewIfNeeded();
                double before = page.locator(row).last().boundingBox().y;
                page.locator(row).last().click();
                page.waitForFunction("r => document.querySelector(\".rx-sidebar a[aria-current='page']\")?.getAttribute('href') === '#/' + r", route);
                page.waitForTimeout(150);
                assertEquals(before, page.locator(row).last().boundingBox().y, 1, route + " stays under the pointer");
                assertEquals(0, page.locator(".rx-nav-row-cat[aria-expanded='true']").count(), route + " opens no category");
            }
            String inView = "() => { const s = document.querySelector('.rx-sidebar').getBoundingClientRect(); const e = document.querySelector('.rx-sidebar .rx-nav-row-child[aria-current=\"page\"]'); if (!e) return false; const r = e.getBoundingClientRect(); return r.top >= s.top && r.bottom <= s.bottom; }";
            page.navigate(base + "/case/ok/#/rule/LoyaltyPointsRule"); // an address, with the sidebar scrolled down
            page.waitForFunction(inView);
            assertEquals("true", page.getAttribute(".rx-nav-row-cat[href='#/category/Pricing/Loyalty']", "aria-expanded"));
            page.click("a.rx-used-row"); // a link on the page: its rule set
            page.waitForFunction("() => location.hash === '#/ruleset/loyaltyRules'");
            page.waitForFunction(inView);
            assertEquals(List.of(), errors, "console errors");
        }
    }

    /**
     * The decision table page (1.3): rows open by mouse and keyboard without moving a column, the filter and "Show all"
     * reach every row, an address opens a row, Raw shows what was typed, and the results of a wide table stay in view.
     */
    @Test
    void decisionTablePage() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/case/tables/#/decisiontable/shippingFee");
            page.waitForSelector(".rx-dt");
            String columns = "() => [...document.querySelectorAll('.rx-dt thead th')].map(t => Math.round(t.getBoundingClientRect().left)).join()";
            Object before = page.evaluate(columns);
            assertEquals(0, page.locator(".rx-dt-detail").count(), "nothing is open at first");
            page.click("tr[data-row='3']");
            page.waitForSelector(".rx-dt-detail");
            assertTrue(page.textContent(".rx-dt-words").contains("50 to under 100"), page.textContent(".rx-dt-words"));
            assertTrue(page.textContent(".rx-dt-src").contains("Line "), page.textContent(".rx-dt-src"));
            assertEquals(before, page.evaluate(columns), "opening a row moves no column");
            page.focus("tr[data-row='1'] button");
            page.keyboard().press("Enter");
            page.waitForFunction("() => document.querySelectorAll('.rx-dt-detail').length === 2");
            page.click("tr[data-row='3']");
            page.waitForFunction("() => document.querySelectorAll('.rx-dt-detail').length === 1");
            assertEquals(0, page.locator(".rx-dt-filter").count(), "a short table needs no filter");
            page.click(".rx-dt-bar .rx-seg button:nth-child(2)");
            page.waitForSelector(".rx-dt-as-written");
            assertTrue(page.innerText("tr[data-row='2']").contains(">= ${shipping.freeOver:100}"), page.innerText("tr[data-row='2']"));
            page.click(".rx-dt-bar .rx-seg button:nth-child(1)");
            // The palette leads from what a row says to the row
            page.keyboard().press("Control+k");
            page.waitForSelector(".rx-palette[open]");
            page.keyboard().type("heavy parcels");
            page.waitForSelector(".rx-option");
            page.keyboard().press("Enter");
            page.waitForSelector("tr[data-row='6'][data-open]");
            assertTrue(page.url().endsWith("?row=6"), page.url());
            assertEquals("rules/order/shipping.yaml", page.innerText(".rx-dt-file").trim(), "one file, named once");
            // Rows in a file of their own: the file that declares the table, and theirs
            page.navigate(base + "/case/tables/#/decisiontable/salesTax?row=5");
            page.waitForSelector("tr[data-row='5'][data-open]");
            assertEquals("rules/pricing/tax.yaml, rows in sales-tax.csv", page.innerText(".rx-dt-file").trim());
            assertEquals("Line 6 of sales-tax.csv.", page.innerText(".rx-dt-src").trim());
            // 500 rows: the first 200, a filter over all of them, and all on demand
            page.navigate(base + "/case/tables/#/decisiontable/postalZones");
            page.waitForFunction("() => document.querySelectorAll('.rx-dt-row').length === 200");
            page.fill(".rx-dt-filter input", "10432");
            page.waitForFunction("() => document.querySelectorAll('.rx-dt-row').length === 1");
            assertEquals("1 matching row", page.innerText(".rx-dt-bar p").trim());
            page.fill(".rx-dt-filter input", "nowhere");
            page.waitForFunction("() => document.querySelector('.rx-dt-more').textContent.includes('No row has that')");
            page.fill(".rx-dt-filter input", "");
            page.click(".rx-dt-more button");
            page.waitForFunction("() => document.querySelectorAll('.rx-dt-row').length === 500");
            page.navigate(base + "/case/tables/#/decisiontable/postalZones?row=431");
            page.waitForFunction("() => { const r = document.querySelector(\"tr[data-row='431'][data-open]\"); if (!r) return false; const b = r.getBoundingClientRect(); return b.top > 0 && b.bottom < innerHeight; }");
            // A wide table: the results are in view wherever the conditions are scrolled to
            page.navigate(base + "/case/tables/#/decisiontable/creditPricing");
            page.waitForSelector(".rx-dt-wide");
            String lastResult = "() => { const c = document.querySelector('.rx-dt-scroll').getBoundingClientRect(); return [...document.querySelectorAll(\"tr[data-row='1'] .rx-dt-o\")].every(o => { const b = o.getBoundingClientRect(); return b.left >= c.left && b.right <= c.right + 1; }); }";
            assertEquals(Boolean.TRUE, page.evaluate(lastResult));
            page.evaluate("() => { document.querySelector('.rx-dt-scroll').scrollLeft = 700; }");
            assertEquals(Boolean.TRUE, page.evaluate(lastResult));
            // A long script or list takes three lines and never widens the table; as written, opening the row shows all of it
            page.navigate(base + "/case/longcells/#/decisiontable/surcharge");
            page.waitForSelector(".rx-dt");
            String fits = "() => { const s = document.querySelector('.rx-dt-scroll'); return s.scrollWidth <= s.clientWidth + 1; }";
            String lines = "() => Math.round(document.querySelector(\"tr[data-row='1'] .rx-dt-long\").getBoundingClientRect().height / parseFloat(getComputedStyle(document.querySelector(\"tr[data-row='1'] .rx-dt-long\")).lineHeight))";
            assertEquals(Boolean.TRUE, page.evaluate(fits), "in words");
            assertEquals(3, page.evaluate(lines));
            assertEquals(0, page.locator("tr[data-row='2'] .rx-dt-o .rx-dt-long").count(), "a short cell is left alone");
            page.click(".rx-dt-bar .rx-seg button:nth-child(2)");
            page.waitForSelector(".rx-dt-as-written");
            assertEquals(Boolean.TRUE, page.evaluate(fits), "as written, with a long script in the heading");
            assertEquals(3, page.evaluate(lines));
            page.click("tr[data-row='1'] button");
            page.waitForSelector(".rx-dt-detail");
            assertTrue((Integer) page.evaluate(lines) > 3, "all of it");
            page.click(".rx-dt-bar .rx-seg button:nth-child(1)");
            assertEquals(List.of(), errors, "console errors");
        }
    }

    /** An application without decision tables is not offered them. */
    @Test
    void withoutDecisionTables() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            for (String scenario : List.of("ok", "notables")) {
                page.navigate(base + "/case/" + scenario + "/#/graph");
                page.waitForSelector(".rx-gnode");
                int expected = scenario.equals("ok") ? 1 : 0;
                assertEquals(expected, page.locator(".rx-gchip:has-text('Decision tables')").count(), scenario);
                assertEquals(expected, page.locator(".rx-legend-grid span:has-text('Decision table')").count(), scenario);
            }
        }
    }

    /**
     * The page of 1.2 opens a descriptor of today (NFR-54): what is new is left out or, for a decision table, shown as the
     * rule set it also is, without an error.
     */
    @Test
    void thePageOf12OpensTheDescriptorOfToday() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/old/#/");
            page.waitForSelector(".rx-stats");
            assertTrue(page.innerText(".rx-app-name").contains("order-service"));
            page.navigate(base + "/old/#/ruleset/salesTax");
            page.waitForSelector("h1:has-text('salesTax')");
            assertTrue(page.innerText("main").contains("Tax rate by country"), page.innerText("main"));
            page.navigate(base + "/old/#/ruleflow/checkoutQuoteFlow");
            page.waitForSelector(".rx-fnode");
            page.navigate(base + "/old/#/graph");
            page.waitForSelector(".rx-gnode");
            page.navigate(base + "/old/#/beans");
            page.waitForSelector(".rx-bmap");
            assertEquals(List.of(), errors, "console errors");
        }
    }

    /**
     * The Beans section is a separate section (FR-70): the switch appears only with beans, the
     * Rules section renders the same with and without them, and a bean deep link highlights its
     * member.
     */
    @Test
    void beansSection() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            // Without beans: no switch, and the beans address explains itself
            page.navigate(base + "/case/nobeans/#/");
            page.waitForSelector(".rx-stats");
            assertEquals(0, page.locator(".rx-section-switch").count(), "no switch without beans");
            String sidebarWithout = page.innerText(".rx-sidebar");
            String statsWithout = page.innerText(".rx-stats");
            page.navigate(base + "/case/nobeans/#/beans");
            page.waitForSelector(".rx-state");
            assertTrue(page.textContent(".rx-state h2").contains("Beans aren’t described"), page.textContent(".rx-state h2"));
            // With beans: the Rules section is unchanged, the switch moves between the sections
            page.navigate(base + "/case/ok/#/");
            page.waitForSelector(".rx-section-switch");
            assertEquals(sidebarWithout, page.innerText(".rx-sidebar"), "the Rules sidebar does not change because beans exist");
            assertEquals(statsWithout, page.innerText(".rx-stats"), "nor do the Rules counts");
            assertFalse(page.innerText(".rx-problem-list").contains("tierPolicyRule"), "a bean's problem is not among the rules' problems");
            page.click(".rx-section-switch a[href='#/beans']");
            page.waitForSelector(".rx-bmap");
            assertTrue(page.url().endsWith("#/beans"), page.url());
            assertEquals("3", page.textContent(".rx-stat-bean .rx-stat-num").trim());
            assertTrue(page.innerText(".rx-sidebar").contains("com.acme.order.model"), "beans by package");
            // The palette searches beans only here, and opens one
            page.keyboard().press("Control+k");
            page.waitForSelector(".rx-palette[open]");
            page.keyboard().type("order");
            page.waitForSelector(".rx-option");
            assertEquals("Beans", page.textContent(".rx-palette-group span").trim());
            page.keyboard().press("Enter");
            page.waitForSelector(".rx-props");
            assertTrue(page.url().contains("#/bean/com.acme.order.model.Order"), page.url());
            // A member deep link highlights the member; a constraint opens into its rule
            page.navigate(base + "/case/ok/#/bean/com.acme.order.model.Order?member=properties.total");
            page.waitForSelector(".rx-prop-current");
            assertEquals("total", page.textContent(".rx-prop-current .rx-prop-name").trim());
            page.locator(".rx-prop-current .rx-con").nth(1).click();
            page.waitForSelector(".rx-con-detail");
            assertTrue(page.textContent(".rx-con-detail").contains("total_decimalMin"), page.textContent(".rx-con-detail"));
            // The rule page names the bean that runs it, and the bean's problem links back to the member
            page.navigate(base + "/case/ok/#/rule/ConsistentDatesRule");
            page.waitForSelector(".rx-summary");
            assertTrue(page.innerText("aside[aria-label='Connections']").contains("Order"), "Used by names the bean");
            page.navigate(base + "/case/ok/#/beans/problems");
            page.waitForSelector(".rx-article");
            page.click(".rx-article .rx-link");
            page.waitForSelector(".rx-prop-current");
            assertEquals("tier", page.textContent(".rx-prop-current .rx-prop-name").trim());
            page.click(".rx-section-switch a[href='#/']");
            page.waitForSelector(".rx-stats");
            assertEquals(List.of(), errors, "console errors");
        }
    }

    /**
     * The sidebar's right edge resizes it: by drag, by the arrow keys on the handle, double-click
     * to put it back; the width survives a reload and the default is not stored.
     */
    @Test
    void sidebarResize() {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/case/ok/#/category/Pricing");
            page.waitForSelector(".rx-rows");
            assertEquals(264.0, sidebarWidth(page));
            // Drag the edge
            page.mouse().move(264, 500);
            page.mouse().down();
            page.mouse().move(300, 500);
            page.mouse().move(380, 500);
            page.mouse().up();
            assertEquals(380.0, sidebarWidth(page), "dragged");
            page.reload();
            page.waitForSelector(".rx-rows");
            assertEquals(380.0, sidebarWidth(page), "remembered");
            // The keyboard on the handle
            page.focus(".rx-sidebar-handle");
            page.keyboard().press("ArrowLeft");
            assertEquals(364.0, sidebarWidth(page), "one step narrower");
            page.keyboard().press("End");
            assertEquals(480.0, sidebarWidth(page), "the maximum");
            page.mouse().move(900, 500);
            page.mouse().down();
            page.mouse().move(100, 500);
            page.mouse().up();
            assertEquals(480.0, sidebarWidth(page), "a drag that did not start on the handle does nothing");
            // Double-click puts it back, and the default is not stored
            page.dblclick(".rx-sidebar-handle");
            assertEquals(264.0, sidebarWidth(page), "reset");
            assertEquals("", page.evaluate("() => localStorage.getItem('rx.sidebarWidth') || ''"));
            assertEquals(List.of(), errors, "console errors");
        }
    }

    private static double sidebarWidth(Page page) {
        return ((Number) page.evaluate("() => document.querySelector('.rx-sidebar').getBoundingClientRect().width")).doubleValue();
    }

    private interface Action {
        void run(Page page);
    }

    private Stream<DynamicTest> screen(String name, String scenario, String route, String waitFor, boolean dark) {
        return screen(name, scenario, route, waitFor, dark, null);
    }

    private Stream<DynamicTest> screen(String name, String scenario, String route, String waitFor, boolean dark, Action action) {
        List<DynamicTest> tests = new ArrayList<>();
        tests.add(DynamicTest.dynamicTest(name + " (light)", () -> capture(name + "-light", scenario, route, waitFor, false, action)));
        if (dark) tests.add(DynamicTest.dynamicTest(name + " (dark)", () -> capture(name + "-dark", scenario, route, waitFor, true, action)));
        return tests.stream();
    }

    private void capture(String file, String scenario, String route, String waitFor, boolean dark, Action action) throws IOException {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1440, 900).setDeviceScaleFactor(1).setColorScheme(dark ? ColorScheme.DARK : ColorScheme.LIGHT))) {
            Page page = context.newPage();
            List<String> errors = watch(page);
            page.navigate(base + "/case/" + scenario + "/" + (route.startsWith("?") ? route : "#" + route));
            page.waitForSelector(waitFor, new Page.WaitForSelectorOptions().setTimeout(15000));
            if (action != null) action.run(page);
            page.evaluate("() => document.fonts.ready");
            page.waitForTimeout(150);
            Path actual = OUT.resolve(file + ".png");
            page.screenshot(new Page.ScreenshotOptions().setPath(actual));
            assertEquals(List.of(), errors, file + ": console errors");
            compareWithBaseline(file, actual);
            assertEquals(List.of(), accessibilityViolations(page), file + ": accessibility violations (serious or critical)");
        }
    }

    private static void compareWithBaseline(String file, Path actual) throws IOException {
        Path baseline = BASELINES.resolve(file + ".png");
        if (Boolean.getBoolean("screens.update")) {
            Files.createDirectories(BASELINES);
            Files.copy(actual, baseline, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        // The baselines are Windows renders: another platform's Chromium antialiases text differently
        // (3-4% of pixels on Linux), so CI passes -Dscreens.compare=false and keeps the screenshots
        // as a build artifact instead.
        if ("false".equalsIgnoreCase(System.getProperty("screens.compare"))) return;
        if (!Files.exists(baseline)) return;
        double differing = Screens.differingFraction(baseline, actual);
        assertTrue(differing <= 0.005, file + ": " + String.format("%.2f%%", differing * 100) + " of pixels differ from the baseline (" + actual + ")");
    }

    /**
     * Runs axe-core (WCAG 2.1 A and AA rules) on the current page and returns the serious and
     * critical violations as readable lines (NFR-31). Minor and moderate ones are printed.
     */
    @SuppressWarnings("unchecked")
    static List<String> accessibilityViolations(Page page) {
        page.addScriptTag(new Page.AddScriptTagOptions().setPath(AXE));
        List<Map<String, Object>> violations = (List<Map<String, Object>>) page.evaluate(
                "async () => { const r = await axe.run(document, {runOnly: {type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']}}); "
                + "return r.violations.map(v => ({id: v.id, impact: v.impact, help: v.help, nodes: v.nodes.slice(0, 4).map(n => n.target.join(' ') + (n.failureSummary ? ' :: ' + n.failureSummary.slice(0, 160) : ''))})); }");
        List<String> serious = new ArrayList<>();
        for (Map<String, Object> v : violations) {
            String line = v.get("id") + " [" + v.get("impact") + "] " + v.get("help") + " -> " + v.get("nodes");
            if ("serious".equals(v.get("impact")) || "critical".equals(v.get("impact"))) serious.add(line);
            else System.out.println("axe (" + v.get("impact") + "): " + line);
        }
        return serious;
    }

    /** Collects console errors and uncaught exceptions; expected failed loads of the descriptor are not errors of the UI. */
    private static List<String> watch(Page page) {
        List<String> errors = new CopyOnWriteArrayList<>();
        page.onConsoleMessage((ConsoleMessage m) -> {
            if ("error".equals(m.type()) && !m.text().contains("Failed to load resource") && !m.text().contains("blocked by CORS policy")) errors.add(m.text());
        });
        page.onPageError(e -> errors.add("pageerror: " + e));
        return errors;
    }

    // ── The test server ──────────────────────────────────────────────────────

    private static void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try {
            if (path.startsWith("/test/")) { file(exchange, TESTS.resolve(path.substring("/test/".length()))); return; }
            if (path.equals("/actuator/rulii")) { send(exchange, 200, "application/json", golden); return; }
            if (path.startsWith("/rulii-explorer/")) { file(exchange, UI.resolve(path.substring("/rulii-explorer/".length()))); return; }
            if (path.equals("/old/")) { send(exchange, 200, "text/html; charset=utf-8", Files.readString(OLD_UI.resolve("index.html"))); return; }
            if (path.startsWith("/old/")) { file(exchange, OLD_UI.resolve(path.substring("/old/".length()))); return; }
            if (path.startsWith("/case/")) {
                String[] parts = path.substring("/case/".length()).split("/", 2);
                String scenario = parts[0];
                String rest = parts.length > 1 ? parts[1] : "";
                if (rest.equals("descriptor")) { descriptor(exchange, scenario); return; }
                if (rest.isEmpty() || rest.equals("index.html")) {
                    String html = Files.readString(UI.resolve("index.html")).replace("content=\"/actuator/rulii\"", "content=\"/case/" + (scenario.equals("locked") ? "ok" : scenario) + "/descriptor\"");
                    if (scenario.equals("locked")) html = html.replace("<meta name=\"rulii-sources\" content=\"any\">", "<meta name=\"rulii-sources\" content=\"application\">");
                    send(exchange, 200, "text/html; charset=utf-8", html);
                    return;
                }
                file(exchange, UI.resolve(rest));
                return;
            }
            send(exchange, 404, "text/plain", "not found");
        } catch (RuntimeException e) {
            send(exchange, 500, "text/plain", e.toString());
        }
    }

    /**
     * The other application. Under {@code /cors/} it allows every origin, as
     * {@code management.endpoints.web.cors.allowed-origins=*} would; under {@code /nocors/} it does not.
     */
    private static void handleRemote(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path.startsWith("/cors/")) exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        switch (path.substring(path.lastIndexOf('/') + 1)) {
            case "descriptor" -> send(exchange, 200, "application/json", staging);
            case "unauthorized" -> send(exchange, 401, "text/plain", "");
            case "page" -> send(exchange, 200, "text/html", "<!doctype html><html><body>Welcome to staging</body></html>");
            default -> send(exchange, 404, "text/plain", "not found");
        }
    }

    private static void descriptor(HttpExchange exchange, String scenario) throws IOException {
        switch (scenario) {
            case "empty" -> send(exchange, 200, "application/json",
                    "{\"descriptorVersion\":\"1.0\",\"application\":{\"name\":\"order-service\",\"ruliiVersion\":\"2.1.0\",\"explorerVersion\":\"1.0.0\"},\"packages\":[],\"artifacts\":[],\"references\":[],\"bindings\":[],\"problems\":[]}");
            case "notexposed" -> send(exchange, 404, "application/json", "{\"timestamp\":\"now\",\"status\":404,\"error\":\"Not Found\"}");
            case "unauthorized" -> send(exchange, 401, "text/plain", "");
            case "forbidden" -> send(exchange, 403, "text/plain", "");
            case "failed" -> send(exchange, 500, "application/json",
                    "{\"descriptorVersion\":\"1.0\",\"error\":{\"message\":\"Could not build the descriptor. IllegalStateException: Rule 'StockAvailableRule' has no when method\"}}");
            case "slow" -> {
                try { Thread.sleep(4000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                send(exchange, 200, "application/json", golden);
            }
            case "nocategories" -> send(exchange, 200, "application/json", withoutCategories(golden));
            case "notables" -> send(exchange, 200, "application/json", golden.replace("\"decisionTable\":", "\"later\":"));
            case "tables" -> send(exchange, 200, "application/json", withBigTables(golden));
            case "longcells" -> send(exchange, 200, "application/json", withLongCells(golden));
            case "nobeans" -> send(exchange, 200, "application/json", withoutBeans(golden));
            case "beansempty" -> send(exchange, 200, "application/json", withoutBeans(golden).replace("\n  \"problems\": [", "\n  \"beans\": [],\n  \"problems\": ["));
            case "partial" -> send(exchange, 200, "application/json", golden.replace("\"problems\": [",
                    "\"problems\": [ {\"severity\": \"error\", \"code\": \"UNDESCRIBABLE\", \"artifact\": \"StockAvailableRule\", \"message\": \"IllegalStateException: Could not read the rule definition of bean 'StockAvailableRule'\"},"));
            default -> send(exchange, 200, "application/json", golden);
        }
    }

    /** The golden descriptor as an application that does not describe beans: no beans section, no bean problems, no bean references. */
    static String withoutBeans(String json) {
        int beans = json.indexOf("\n  \"beans\": [");
        String cut = beans < 0 ? json : json.substring(0, beans).replaceAll(",\\s*$", "") + "\n}\n";
        return cut.replaceAll(",?\\s*\\{\\s*\"severity\": \"[a-z]+\",\\s*\"code\": \"[A-Z_]+\",\\s*\"artifact\": \"com\\.acme\\.order\\.model\\.[^\"]*\"[^}]*\\}", "")
                .replaceAll(",?\\s*\\{\\s*\"from\": \"com\\.acme\\.order\\.model\\.[^\"]*\"[^}]*\\}", "")
                .replaceAll("\\[\\s*,", "[");
    }

    /** The golden descriptor with a wide decision table (16 inputs, 4 outputs) and a long one (500 rows). */
    static String withBigTables(String json) {
        String head = "{\"id\": \"%1$s\", \"name\": \"%1$s\", \"type\": \"ruleset\", \"kind\": \"xml\", \"format\": \"yaml\", \"registered\": true, \"packageId\": \"rules/pricing\", \"description\": \"%2$s\", \"category\": \"Pricing/Credit\", \"parameters\": [], \"ruleSet\": {\"validating\": false, \"members\": [], \"decisionTable\": {\"hitPolicy\": \"%3$s\", \"noMatch\": \"error\", \"rowsFile\": \"rules/pricing/%1$s.csv\", ";
        String[] inputs = {"creditScore", "loanToValue", "debtToIncome", "loanAmount", "product", "occupancy", "propertyType", "units", "purpose", "term", "documentation", "firstTimeBuyer", "channel", "lockDays", "escrow", "state"};
        String[] outputs = {"rateAdjustment", "points", "approval", "reason"};
        StringBuilder wide = new StringBuilder(head.formatted("creditPricing", "Rate adjustment for a mortgage, by borrower, property and loan.", "unique")).append("\"inputs\": [");
        for (int i = 0; i < inputs.length; i++) wide.append(i > 0 ? "," : "").append("{\"name\": \"%s\", \"type\": \"%s\", \"binding\": \"%s\"}".formatted(inputs[i], i < 4 ? "java.math.BigDecimal" : "java.lang.String", inputs[i]));
        wide.append("], \"outputs\": [");
        for (int j = 0; j < outputs.length; j++) wide.append(j > 0 ? "," : "").append("{\"name\": \"%s\", \"type\": \"%s\"}".formatted(outputs[j], j < 2 ? "java.math.BigDecimal" : "java.lang.String"));
        wide.append("], \"rows\": [");
        for (int r = 1; r <= 12; r++) {
            wide.append(r > 1 ? "," : "").append("{\"number\": ").append(r).append(", \"line\": ").append(r + 1).append(", \"inputs\": [");
            for (int i = 0; i < inputs.length; i++) {
                wide.append(i > 0 ? "," : "").append((r + i) % 3 == 0 ? "{\"text\": \"-\", \"any\": true}"
                        : i < 4 ? "{\"text\": \"[%1$d..%2$d)\", \"plain\": [{\"t\": \"literal\", \"text\": \"%1$d\"}, {\"t\": \"op\", \"text\": \"to under\"}, {\"t\": \"literal\", \"text\": \"%2$d\"}]}".formatted(r * 40, r * 40 + 40)
                        : "{\"text\": \"%s\"}".formatted(inputs[i].toUpperCase(Locale.ROOT)));
            }
            wide.append("], \"outputs\": [{\"text\": \"0.%d\"}, {\"text\": \"%d.00\"}, {\"text\": \"%s\"}, {\"text\": \"Band %d\"}]}".formatted(r * 25, r % 3, r % 2 == 0 ? "REVIEW" : "AUTO", r));
        }
        StringBuilder large = new StringBuilder(head.formatted("postalZones", "The delivery zone of a postal code.", "first"))
                .append("\"inputs\": [{\"name\": \"country\", \"type\": \"java.lang.String\", \"binding\": \"country\"}, {\"name\": \"postalCode\", \"type\": \"java.lang.Integer\", \"binding\": \"postalCode\"}], \"outputs\": [{\"name\": \"zone\", \"type\": \"java.lang.Integer\"}], \"rows\": [");
        for (int r = 1; r <= 500; r++) large.append(r > 1 ? "," : "").append("{\"number\": %1$d, \"line\": %2$d, \"inputs\": [{\"text\": \"%3$s\"}, {\"text\": \"%4$d\"}], \"outputs\": [{\"text\": \"%5$d\"}]}".formatted(r, r + 1, r % 2 == 0 ? "US" : "CA", 10000 + r, r % 9));
        return json.replaceFirst("\"artifacts\": \\[", Matcher.quoteReplacement("\"artifacts\": [" + wide + "]}}}," + large + "]}}},"));
    }

    /** The golden descriptor with a decision table of long cells: a script in words, one that has none, a list, and a script as input. */
    static String withLongCells(String json) {
        String words = "ctx.order.total > 100" + " && ctx.customer.lastOrders.total > 50".repeat(9);
        String unread = "ctx.lookup(ctx.order.id" + ", ctx.customer.address.postalCode.trim()".repeat(12) + ")";
        String script = "{\"text\": \"= %1$s\", \"expression\": {\"kind\": \"script\", \"language\": \"js\", \"text\": \"%1$s\"%2$s, \"reads\": [], \"writes\": []}}";
        String plain = ", \"plain\": {\"complete\": true, \"tokens\": [{\"t\": \"op\", \"text\": \"%s\"}]}".formatted("order total is more than 100" + " and the total of the last orders is more than 50".repeat(9));
        String table = "{\"id\": \"surcharge\", \"name\": \"surcharge\", \"type\": \"ruleset\", \"kind\": \"xml\", \"format\": \"yaml\", \"registered\": true, \"packageId\": \"rules/pricing\", \"description\": \"What is added to an order.\", \"category\": \"Pricing/Credit\", \"parameters\": [], \"ruleSet\": {\"validating\": false, \"members\": [], \"decisionTable\": {\"hitPolicy\": \"first\", \"noMatch\": \"empty\", \"inputs\": ["
                + "{\"name\": \"order\", \"type\": \"java.lang.String\", \"expression\": {\"kind\": \"script\", \"language\": \"js\", \"text\": \"" + unread + "\", \"reads\": [], \"writes\": []}}, {\"name\": \"country\", \"type\": \"java.lang.String\", \"binding\": \"country\"}],"
                + " \"outputs\": [{\"name\": \"surcharge\", \"type\": \"java.math.BigDecimal\"}], \"rows\": ["
                + "{\"number\": 1, \"inputs\": [" + script.formatted(words, plain) + ", {\"text\": \"CA\"}], \"outputs\": [{\"text\": \"5.00\"}]},"
                + "{\"number\": 2, \"inputs\": [" + script.formatted(unread, "") + ", {\"text\": \"US\"}], \"outputs\": [{\"text\": \"7.50\"}]},"
                + "{\"number\": 3, \"inputs\": [{\"text\": \"-\", \"any\": true}, {\"text\": \"" + "GB, DE, FR, ES, IT, ".repeat(5) + "NL\"}], \"outputs\": [{\"text\": \"9.00\"}]}]}}}";
        return json.replaceFirst("\"artifacts\": \\[", Matcher.quoteReplacement("\"artifacts\": [" + table + ","));
    }

    /** The golden descriptor as an application that never categorised anything: no categories, no tags, no UNCATEGORISED problems. */
    static String withoutCategories(String json) {
        return json.replaceAll("\\s*\"category\": \"[^\"]*\",", "")
                .replaceAll("\\s*\"tags\": \\[[^\\]]*\\],", "")
                .replaceAll(",?\\s*\\{\\s*\"severity\": \"info\",\\s*\"code\": \"UNCATEGORISED\"[^}]*\\}", "");
    }

    private static void file(HttpExchange exchange, Path file) throws IOException {
        if (!Files.isRegularFile(file)) { send(exchange, 404, "text/plain", "not found: " + file); return; }
        byte[] bytes = Files.readAllBytes(file);
        exchange.getResponseHeaders().set("Content-Type", contentType(file.toString()));
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) { out.write(bytes); }
    }

    private static void send(HttpExchange exchange, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream out = exchange.getResponseBody()) { if (bytes.length > 0) out.write(bytes); }
    }

    private static String contentType(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".woff2")) return "font/woff2";
        if (name.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }
}
