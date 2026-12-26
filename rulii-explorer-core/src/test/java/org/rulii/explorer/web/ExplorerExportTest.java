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
import org.junit.jupiter.api.io.TempDir;
import org.rulii.explorer.fixture.MapRegistry;
import org.rulii.explorer.fixture.OrderFixture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The explorer as a folder of files. */
class ExplorerExportTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 25, 19, 40, 0, 0, ZoneId.of("America/New_York"));

    @TempDir
    private Path folder;

    private static List<Path> files(Path folder) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    @Test
    void writesWhatTheHandlerAnswers() throws IOException {
        ExplorerHandler handler = ExplorerHandler.of(new OrderFixture().registry()).path("/anywhere").build();
        Path target = folder.resolve("site/rules");
        ExplorerExport.write(handler, target, NOW);

        String page = Files.readString(target.resolve("index.html"));
        assertTrue(page.contains("<meta name=\"rulii-exported\" content=\"25 December 2026, 19:40 EST\">"), page);
        assertFalse(page.contains("rulii-notice"), page);
        assertArrayEquals(handler.handle("/anywhere/descriptor.json").body(), Files.readAllBytes(target.resolve("descriptor.json")));
        assertEquals(handler.files().files().size() + 2, files(target).size());
        for (String file : handler.files().files()) {
            assertArrayEquals(handler.handle("/anywhere/" + handler.files().segment() + "/" + file).body(),
                    Files.readAllBytes(target.resolve(handler.files().segment()).resolve(file)), file);
        }
    }

    @Test
    void theRulesCarryNoDateSoExportsCompare() throws IOException {
        ExplorerExport.write(ExplorerHandler.of(new OrderFixture().registry()).build(), folder.resolve("a"), NOW);
        ExplorerExport.write(ExplorerHandler.of(new OrderFixture().registry()).build(), folder.resolve("b"), NOW.plusDays(1));
        assertEquals(-1, Files.mismatch(folder.resolve("a/descriptor.json"), folder.resolve("b/descriptor.json")));
    }

    @Test
    void anotherExportOverwritesItsFilesAndLeavesTheRest() throws IOException {
        ExplorerHandler handler = ExplorerHandler.of(new MapRegistry()).build();
        Files.writeString(folder.resolve("mine.txt"), "mine");
        ExplorerExport.write(handler, folder, NOW);
        ExplorerExport.write(handler, folder, NOW.plusYears(1));
        assertTrue(Files.readString(folder.resolve("index.html")).contains("25 December 2027"));
        assertEquals("mine", Files.readString(folder.resolve("mine.txt")));
    }

    @Test
    void nothingIsWrittenWhenTheRulesCannotBeDescribed() throws IOException {
        Path target = folder.resolve("none");
        assertThrows(NullPointerException.class, () -> ExplorerExport.write(ExplorerHandler.of(() -> null).build(), target));
        assertFalse(Files.exists(target));
    }
}
