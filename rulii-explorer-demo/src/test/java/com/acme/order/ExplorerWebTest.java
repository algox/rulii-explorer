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

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rulii.explorer.web.ExperimentalExplorerServer;
import org.rulii.explorer.web.ExplorerExport;
import org.rulii.explorer.web.ExplorerHandler;
import org.rulii.registry.RuleRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The explorer without its starter, in a browser: the experimental server and its warning, and an export in a sub-folder. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ExplorerWebTest {

    private static final Path OUT = Path.of("target", "screens");

    @Autowired
    private RuleRegistry registry;

    @TempDir
    private Path site;

    private ExplorerHandler explorer() {
        return ExplorerHandler.of(registry).path("/rules").describe(d -> d.applicationName("order-service")).build();
    }

    @Test
    void theExperimentalServerSaysWhatItIs() throws Exception {
        try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(explorer(), 0);
             Playwright playwright = Playwright.create(); Browser browser = playwright.chromium().launch()) {
            Page page = page(browser);
            List<String> errors = watch(page);
            page.navigate(server.address() + "#/decisiontable/shippingFee");
            page.waitForSelector(".rx-dt");
            assertTrue(page.innerText(".rx-notice").contains("Experimental. This explorer has no login."), page.innerText(".rx-notice"));
            assertEquals(Boolean.TRUE, page.evaluate("() => document.documentElement.scrollHeight <= innerHeight && document.querySelector('.rx-notice').getBoundingClientRect().top === 0"),
                    "the warning is on top and the page still fits the window");
            assertEquals(0, page.locator(".rx-source-chip, .rx-exported").count());
            screenshot(page, "experimental-server");
            assertEquals(List.of(), errors);
        }
    }

    @Test
    void anExportWorksInAnyFolder() throws Exception {
        ExplorerExport.write(explorer(), site.resolve("pricing/rules"));
        HttpServer server = files(site);
        server.start();
        try (Playwright playwright = Playwright.create(); Browser browser = playwright.chromium().launch()) {
            Page page = page(browser);
            List<String> errors = watch(page);
            page.navigate("http://localhost:" + server.getAddress().getPort() + "/pricing/rules/");
            page.waitForSelector(".rx-stats");
            assertTrue(page.innerText(".rx-exported").startsWith("Exported "), page.innerText(".rx-exported"));
            assertEquals(0, page.locator(".rx-notice").count());
            page.click(".rx-sidebar a[href='#/ruleflow/checkoutQuoteFlow']");
            page.waitForSelector(".rx-fnode");
            screenshot(page, "export");
            // One that may open other descriptors says the same in the button for that, and is not "Live"
            ExplorerExport.write(ExplorerHandler.of(registry).externalSources(true).build(), site.resolve("open"));
            page.navigate("http://localhost:" + server.getAddress().getPort() + "/open/");
            page.waitForSelector(".rx-stats");
            assertTrue(page.innerText(".rx-source-chip").trim().startsWith("Exported "), page.innerText(".rx-source-chip"));
            assertEquals(0, page.locator(".rx-exported, .rx-source-dot").count());
            assertEquals(List.of(), errors);
        } finally {
            server.stop(0);
        }
    }

    /** A web server for plain files, as an export needs: a folder is its index.html, a type is told by the extension. */
    private static HttpServer files(Path root) throws IOException {
        Map<String, String> types = Map.of("html", "text/html", "js", "text/javascript", "css", "text/css", "svg", "image/svg+xml", "json", "application/json", "woff2", "font/woff2");
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().getPath().substring(1);
                Path file = root.resolve(path.isEmpty() || path.endsWith("/") ? path + "index.html" : path);
                if (!Files.isRegularFile(file)) { exchange.sendResponseHeaders(404, -1); return; }
                byte[] body = Files.readAllBytes(file);
                exchange.getResponseHeaders().set("Content-Type", types.getOrDefault(file.toString().substring(file.toString().lastIndexOf('.') + 1), "text/plain"));
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        return server;
    }

    private static Page page(Browser browser) {
        return browser.newPage(new Browser.NewPageOptions().setViewportSize(1440, 900));
    }

    private static List<String> watch(Page page) {
        List<String> errors = new ArrayList<>();
        page.onConsoleMessage(m -> { if ("error".equals(m.type())) errors.add(m.text()); });
        page.onPageError(errors::add);
        return errors;
    }

    private static void screenshot(Page page, String name) {
        page.screenshot(new Page.ScreenshotOptions().setPath(OUT.resolve(name + ".png")));
    }
}
