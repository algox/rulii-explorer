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

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@code files.txt} names every file of the page: what is served without a Spring application is served by this list.
 * Run with {@code -Dfiles.update=true} to rewrite it after adding or removing a file.
 */
class PageFilesTest {

    private static final Path ROOT = Path.of("src", "main", "resources", "META-INF", "rulii-explorer");

    @Test
    void theListIsComplete() throws IOException {
        List<String> files;
        try (Stream<Path> walk = Files.walk(ROOT)) {
            files = walk.filter(Files::isRegularFile).map(f -> ROOT.relativize(f).toString().replace('\\', '/'))
                    .filter(f -> !f.equals("files.txt")).sorted().toList();
        }

        Path list = ROOT.resolve("files.txt");
        if (Boolean.getBoolean("files.update")) Files.writeString(list, String.join("\n", files) + "\n");
        assertEquals(files, Files.readAllLines(list), "run with -Dfiles.update=true after adding or removing a file");
    }
}
