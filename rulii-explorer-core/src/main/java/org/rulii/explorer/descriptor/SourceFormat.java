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
package org.rulii.explorer.descriptor;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/**
 * The format of the rule file an artifact was declared in, by the file's extension.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public enum SourceFormat {
    XML("xml"), YAML("yaml"), JSON("json");

    private final String json;

    SourceFormat(String json) {
        this.json = json;
    }

    /**
     * @param resource the file, as a path or a location; must not be null.
     * @return YAML for {@code .yaml} and {@code .yml}, JSON for {@code .json}, XML for any other.
     */
    public static SourceFormat of(String resource) {
        String name = resource.toLowerCase(Locale.ROOT);
        if (name.endsWith(".yaml") || name.endsWith(".yml")) return YAML;
        return name.endsWith(".json") ? JSON : XML;
    }

    /** The value used in the descriptor. */
    @JsonValue
    public String json() {
        return json;
    }
}
