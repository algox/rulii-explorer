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
package org.rulii.explorer.boot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.rulii.explorer.boot.ui.UiPage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An application on WebFlux has no Spring MVC. Every other test here runs with both web stacks on
 * the classpath, where a WebFlux class that reaches for a Spring MVC one goes unnoticed; this one
 * runs in a test execution of its own that leaves {@code spring-webmvc} off the classpath (see
 * the surefire configuration in the pom), and nowhere else.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.endpoints.web.exposure.include=rulii", "spring.main.web-application-type=reactive"})
@ExtendWith(OutputCaptureExtension.class)
@EnabledIfSystemProperty(named = "explorer.test.stack", matches = "webflux-only")
class WebFluxOnlyTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UiPage page;

    @Test
    void springMvcIsNotOnTheClasspath() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("org.springframework.web.servlet.config.annotation.WebMvcConfigurer"),
                "this test proves nothing with Spring MVC on the classpath");
    }

    @Test
    void servesTheDescriptorAndTheUi() {
        assertEquals(200, Http.get(port, "/actuator/rulii").status());

        Http.Response html = Http.get(port, "/rulii");
        assertEquals(200, html.status());
        assertTrue(html.header().startsWith("text/html"), html.header());

        Http.Response asset = Http.get(port, "/rulii/" + page.assetSegment() + "/app/main.js", "Cache-Control");
        assertEquals(200, asset.status());
        assertTrue(asset.header().contains("immutable"), asset.header());
    }

    @Test
    void startsWithoutAnAnnotationWarning(CapturedOutput output) {
        assertFalse(output.getAll().contains("Failed to introspect"),
                "an annotation of the explorer names a class of the missing web stack:\n" + output.getAll());
    }
}
