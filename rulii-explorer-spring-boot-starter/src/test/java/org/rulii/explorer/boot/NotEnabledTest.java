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
import org.rulii.explorer.boot.ui.UiPage;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code rulii.explorer.enabled} not set: the explorer stays off. It is opt-in so that a production
 * deployment never shows its rules unless someone turned it on. The context runner reads no
 * {@code application.properties}, unlike the {@code @SpringBootTest}s around it.
 */
class NotEnabledTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ExplorerTestApplication.class);

    @Test
    void offUnlessEnabled() {
        runner.run(context -> assertEquals(0, context.getBeanNamesForType(DescriptorService.class).length,
                "nothing is registered without rulii.explorer.enabled=true"));
        runner.withPropertyValues("rulii.explorer.enabled=true")
                .run(context -> assertEquals(1, context.getBeanNamesForType(DescriptorService.class).length));
    }

    /** The page comes with the explorer, and the hint an editor shows for the property says so. */
    @Test
    void thePageIsOnOnceTheExplorerIs() throws IOException {
        runner.withPropertyValues("rulii.explorer.enabled=true")
                .run(context -> assertEquals(1, context.getBeanNamesForType(UiPage.class).length));

        try (InputStream in = getClass().getResourceAsStream("/META-INF/spring-configuration-metadata.json")) {
            assertNotNull(in, "written by spring-boot-configuration-processor");
            JsonNode properties = JsonMapper.shared().readTree(in).get("properties");
            boolean found = false;

            for (JsonNode property : properties) {
                if (!"rulii.explorer.ui.enabled".equals(property.get("name").asString())) continue;
                found = true;
                assertTrue(property.get("defaultValue").asBoolean(), "the page is on unless it is turned off");
            }

            assertTrue(found);
        }
    }
}
