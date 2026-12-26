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
package org.rulii.explorer.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.rulii.explorer.descriptor.Descriptor;
import org.rulii.explorer.descriptor.DescriptorJson;
import org.rulii.explorer.fixture.MapRegistry;
import org.rulii.explorer.fixture.OrderFixture;
import org.rulii.model.condition.Conditions;
import org.rulii.registry.RuleRegistry;
import org.rulii.rule.Rule;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The handler, asked as a web server would ask it. */
class ExplorerHandlerTest {

    private static Rule rule(String name) {
        return Rule.builder().name(name).given(Conditions.condition(() -> true)).build();
    }

    static String text(ExplorerResponse response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    private static Descriptor rules(ExplorerHandler handler) {
        ExplorerResponse response = handler.handle("/descriptor.json");
        assertEquals(200, response.status());
        return DescriptorJson.fromJson(text(response));
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL, ''", "/, ''", "/rules, /rules", "rules/, /rules", "/a/b/, /a/b"}, nullValues = "NULL")
    void answersUnderItsPath(String configured, String path) {
        ExplorerHandler handler = ExplorerHandler.of(new OrderFixture().registry()).path(configured).build();
        ExplorerResponse page = handler.handle(path + "/");
        assertEquals(200, page.status());
        assertEquals("text/html; charset=utf-8", page.headers().get("Content-Type"));
        assertEquals("no-cache", page.headers().get("Cache-Control"));
        assertEquals("nosniff", page.headers().get("X-Content-Type-Options"));
        String html = text(page);
        assertTrue(html.contains("<meta name=\"rulii-descriptor\" content=\"descriptor.json\">"), html);
        assertTrue(html.contains("<meta name=\"rulii-sources\" content=\"application\">"), html);
        assertFalse(html.contains("rulii-notice"), html);

        // Every file the page names is there, by a relative address
        Matcher address = Pattern.compile("(?:href|src)=\"\\./([^\"]+)\"").matcher(html);
        int found = 0;
        while (address.find()) {
            ExplorerResponse file = handler.handle(path + "/" + address.group(1));
            assertEquals(200, file.status(), address.group(1));
            assertTrue(file.headers().get("Cache-Control").contains("immutable"));
            found++;
        }
        assertTrue(found >= 6, "files named by the page: " + found);
        assertEquals("application/json", handler.handle(path + "/descriptor.json").headers().get("Content-Type"));
        assertEquals(404, handler.handle(path + "x/").status());
        assertEquals(404, handler.handle("/elsewhere").status());
    }

    @Test
    void withoutTheSlashItSendsTheBrowserToThePage() {
        ExplorerHandler handler = ExplorerHandler.of(new MapRegistry()).path("/app/rules").build();
        ExplorerResponse response = handler.handle("/app/rules");
        assertEquals(302, response.status());
        assertEquals("rules/", response.headers().get("Location"), "relative, so that a prefix a proxy adds is kept");
        assertEquals(200, ExplorerHandler.of(new MapRegistry()).build().handle("").status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"../rulii-descriptor-1.schema.json", "../../org/rulii/explorer/rulii-explorer.properties", "app/../../../x", "index.html",
            "files.txt", "app", "app/", "", "app/nope.js", "%2e%2e/x"})
    void onlyFilesOfThePageAreServed(String name) {
        ExplorerHandler handler = ExplorerHandler.of(new MapRegistry()).build();
        assertEquals(404, handler.handle("/" + handler.files().segment() + "/" + name).status());
        assertEquals(404, handler.handle("/" + (name.isEmpty() ? "app" : name)).status());
    }

    @Test
    void contentTypes() {
        ExplorerHandler handler = ExplorerHandler.of(new MapRegistry()).build();
        for (String file : handler.files().files()) {
            ExplorerResponse response = handler.handle("/" + handler.files().segment() + "/" + file);
            assertEquals(200, response.status(), file);
            assertTrue(response.body().length > 0, file);
            if (file.endsWith(".js")) assertEquals("text/javascript; charset=utf-8", response.headers().get("Content-Type"), file);
            if (file.endsWith(".woff2")) assertEquals("font/woff2", response.headers().get("Content-Type"), file);
        }
    }

    @Test
    void aRuleAddedLaterIsThere() {
        MapRegistry registry = new MapRegistry().register("one", rule("One"));
        ExplorerHandler handler = ExplorerHandler.of(registry).describe(d -> d.applicationName("live")).build();
        Descriptor first = rules(handler);
        assertEquals("live", first.application().name());
        assertEquals(1, first.artifacts().size());
        registry.register("two", rule("Two"));
        assertEquals(2, rules(handler).artifacts().size());
        registry.register("two", rule("Changed"));
        assertEquals("Changed", rules(handler).artifacts().get(1).name(), "the same name, another rule");
    }

    @Test
    void aReplacedRegistryIsFollowed() {
        AtomicReference<RuleRegistry> current = new AtomicReference<>(new MapRegistry().register("one", rule("One")));
        ExplorerHandler handler = ExplorerHandler.of(current::get).build();
        assertEquals("One", rules(handler).artifacts().get(0).name());
        current.set(new MapRegistry().register("three", rule("Three")));
        assertEquals("Three", rules(handler).artifacts().get(0).name());
    }

    @Test
    void anUnchangedRegistryIsDescribedOnce() {
        AtomicInteger times = new AtomicInteger();
        ExplorerHandler handler = ExplorerHandler.of(new OrderFixture().registry()).describe(d -> times.incrementAndGet()).build();
        ExplorerResponse first = handler.handle("/descriptor.json");
        assertSame(first.body(), handler.handle("/descriptor.json").body());
        assertEquals(1, times.get());

        String etag = first.headers().get("ETag");
        ExplorerResponse again = handler.handle("/descriptor.json", "W/" + etag);
        assertEquals(304, again.status());
        assertEquals(0, again.body().length);
        assertEquals(200, handler.handle("/descriptor.json", "\"another\"").status());
    }

    @Test
    void aFailureIsReportedAndTriedAgain() {
        AtomicReference<RuleRegistry> current = new AtomicReference<>();
        ExplorerHandler handler = ExplorerHandler.of(current::get).build();
        ExplorerResponse failed = handler.handle("/descriptor.json");
        assertEquals(500, failed.status());
        assertEquals("no-store", failed.headers().get("Cache-Control"));
        assertTrue(text(failed).contains("\"descriptorVersion\"") && text(failed).contains("The supplier gave no registry."), text(failed));
        assertEquals(200, handler.handle("/").status(), "the page is there to say so");
        current.set(new MapRegistry());
        assertEquals(200, handler.handle("/descriptor.json").status());
    }

    /** A class of an optional library that is not there is an error, not an exception. */
    @Test
    void anErrorIsReportedToo() {
        Supplier<RuleRegistry> broken = () -> { throw new NoClassDefFoundError("com/acme/Missing"); };
        ExplorerResponse failed = ExplorerHandler.of(broken).build().handle("/descriptor.json");
        assertEquals(500, failed.status());
        assertTrue(text(failed).contains("NoClassDefFoundError: com/acme/Missing"), text(failed));
    }

    @Test
    void aRuleThatCannotBeReadDoesNotHideTheOthers() {
        ExplorerHandler handler = ExplorerHandler.of(new MapRegistry().register("one", rule("One")).registerFailing("bad", new IllegalStateException("no"))).build();
        Descriptor descriptor = rules(handler);
        assertTrue(descriptor.artifacts().stream().anyMatch(a -> a.name().equals("One")));
        assertTrue(descriptor.problems().stream().anyMatch(p -> p.code().equals("UNDESCRIBABLE")));
    }

    @Test
    void otherSourcesOnRequest() {
        assertTrue(text(ExplorerHandler.of(new MapRegistry()).externalSources(true).build().handle("/")).contains("<meta name=\"rulii-sources\" content=\"any\">"));
    }
}
