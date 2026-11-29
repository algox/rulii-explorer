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
 * The twin of {@link WebFluxOnlyTest}: an application on Spring MVC has no WebFlux. Runs in a test
 * execution of its own that leaves {@code spring-webflux} off the classpath, and nowhere else.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.endpoints.web.exposure.include=rulii", "spring.main.web-application-type=servlet"})
@ExtendWith(OutputCaptureExtension.class)
@EnabledIfSystemProperty(named = "explorer.test.stack", matches = "mvc-only")
class MvcOnlyTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UiPage page;

    @Test
    void webFluxIsNotOnTheClasspath() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("org.springframework.web.reactive.config.WebFluxConfigurer"),
                "this test proves nothing with WebFlux on the classpath");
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
