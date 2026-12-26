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
import org.rulii.explorer.builder.PlaceholderFilter;
import org.rulii.explorer.descriptor.DescriptorJson;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Values off, the default: the keys that would be hidden are masked all the same, so that the defaults written in
 * the scripts do not show. The list, {@code additional-exclude} and the application's sanitizing functions all count.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "rulii.explorer.placeholders.additional-exclude=pricing.vipDiscount")
@Import(PlaceholderValuesTest.Rules.class)
class MaskedDefaultsTest {

    @Autowired
    private DescriptorService service;

    @Test
    void defaultsOfMaskedKeysAreNotShown() {
        assertFalse(service.snapshot().descriptor().application().placeholderValues());
        String json = DescriptorJson.toJson(service.snapshot().descriptor());
        assertTrue(json.contains("${order.minTotal:100}"), json);
        for (String key : new String[] {"vendor.secretLimit", "pricing.vipDiscount", "risk.band"}) {
            assertTrue(json.contains("${" + key + ":" + PlaceholderFilter.MASK + "}"), key + " in " + json);
        }
    }
}
