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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.rulii.explorer.descriptor.Artifact;
import org.rulii.explorer.descriptor.ArtifactKind;
import org.rulii.explorer.descriptor.SourceFormat;
import org.rulii.explorer.descriptor.SourceType;
import org.rulii.explorer.fixture.MapRegistry;
import org.rulii.explorer.fixture.OrderFixture;
import org.rulii.model.SourceDefinition;
import org.rulii.model.condition.Conditions;
import org.rulii.rule.Rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The format of a rule file, by its extension; also when file names are hidden. */
class SourceFormatTest {

    @ParameterizedTest
    @CsvSource({"classpath:rules/a.yaml, YAML", "rules/a.YML, YAML", "file:/c:/rules/a.json, JSON", "rules/a.xml, XML", "rules/a.rules, XML"})
    void byExtension(String file, SourceFormat format) {
        Rule rule = Rule.builder().name("R").given(Conditions.condition(() -> true)).source(SourceDefinition.forFile(file, 7)).build();
        MapRegistry registry = new MapRegistry().register("r", rule);
        Artifact artifact = DescriptorBuilder.of(registry).build().artifacts().get(0);
        assertEquals(format, artifact.format());
        assertEquals(ArtifactKind.XML_SCRIPT, artifact.kind(), "any rule file, so that a 1.2 page still knows it");
        assertEquals(SourceType.XML, artifact.source().type());
        assertEquals(7, artifact.source().line());

        Artifact hidden = DescriptorBuilder.of(registry).includeSources(false).build().artifacts().get(0);
        assertNull(hidden.source());
        assertEquals(format, hidden.format());
    }

    @Test
    void javaHasNone() {
        DescriptorBuilder.of(new OrderFixture().registry()).build().artifacts().forEach(a -> assertNull(a.format(), a.id()));
    }
}
