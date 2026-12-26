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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * Writes the explorer to a folder, for a web server to serve as plain files, at any path: the page, its files and the
 * rules as they are now. It does not follow later changes; the page says when it was written.
 *
 * <pre>{@code
 * ExplorerExport.write(ExplorerHandler.of(registry).describe(d -> d.applicationName("pricing")).build(), Path.of("target/rules"));
 * }</pre>
 *
 * <p>There is no login in front of a folder: anyone who can open it can read your rules, with the names of files and
 * classes unless {@code describe(d -> d.includeSources(false))} leaves them out. Browsers do not run the page when it is
 * opened from the disk; it needs a web server.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public final class ExplorerExport {

    private static final DateTimeFormatter WRITTEN = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm z", Locale.ENGLISH);

    private ExplorerExport() {
        super();
    }

    /**
     * Writes the explorer. Files of an earlier export are overwritten; nothing is deleted.
     *
     * @param handler what to export; must not be null. Its path does not matter here.
     * @param folder  the folder to write to, created when it does not exist; must not be null.
     * @throws IOException      if a file cannot be written.
     * @throws RuntimeException if the rules cannot be described; nothing is written then.
     */
    public static void write(ExplorerHandler handler, Path folder) throws IOException {
        write(handler, folder, ZonedDateTime.now());
    }

    static void write(ExplorerHandler handler, Path folder, ZonedDateTime now) throws IOException {
        Objects.requireNonNull(handler, "handler cannot be null.");
        Objects.requireNonNull(folder, "folder cannot be null.");
        byte[] json = handler.json();
        byte[] html = handler.page(null, WRITTEN.format(now));

        ExplorerPage page = handler.files();
        Path assets = folder.resolve(page.segment());
        for (String name : page.files()) {
            Path file = assets.resolve(name);
            Files.createDirectories(file.getParent());
            Files.write(file, page.file(name));
        }
        Files.write(folder.resolve(ExplorerPage.DESCRIPTOR), json);
        // Last: the page is there only when all it needs is.
        Files.write(folder.resolve("index.html"), html);
    }
}
