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

import org.rulii.explorer.Explorer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The page and its files, from the rulii-explorer-ui jar. Only the files of its list ({@code files.txt}) are known,
 * so no path leads to anything else on the class path. All addresses in the page are relative.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
final class ExplorerPage {

    static final String DESCRIPTOR = "descriptor.json";

    private static final String ROOT = "/META-INF/rulii-explorer/";
    private static final String INDEX = "index.html";
    private static final Pattern DESCRIPTOR_META = Pattern.compile("<meta name=\"rulii-descriptor\" content=\"[^\"]*\">");
    private static final Pattern SOURCES_META = Pattern.compile("<meta name=\"rulii-sources\" content=\"[^\"]*\">");
    private static final Map<String, String> TYPES = Map.of("html", "text/html; charset=utf-8", "js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8", "svg", "image/svg+xml", "woff2", "font/woff2", "json", "application/json");

    private final Set<String> files;
    private final String segment;
    private final String template;

    ExplorerPage() {
        super();
        Set<String> listed = new LinkedHashSet<>(new String(read("files.txt"), StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank()).toList());
        this.template = new String(read(INDEX), StandardCharsets.UTF_8);
        listed.remove(INDEX);
        this.files = Collections.unmodifiableSet(listed);
        this.segment = segment();
    }

    /** The files the page loads, relative to {@link #segment()}. */
    Set<String> files() {
        return files;
    }

    /**
     * The folder the files are served from. It is new with every version, so that browsers may keep them for a year.
     * Snapshots share a version, so theirs follows the content.
     */
    String segment() {
        if (segment != null) return segment;
        String version = Explorer.version();
        if (!version.endsWith("-SNAPSHOT") && !version.equals("unknown")) return version;

        MessageDigest digest = sha256();
        files.forEach(file -> digest.update(read(file)));
        return version + "-" + HexFormat.of().formatHex(digest.digest(), 0, 4);
    }

    byte[] file(String name) {
        return read(name);
    }

    static String contentType(String name) {
        return TYPES.getOrDefault(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), "text/plain; charset=utf-8");
    }

    /**
     * @param externalSources whether the page may show a descriptor from another address or a file.
     * @param notice          a warning to show above everything; null for none.
     * @param exported        when the page was exported, as it is to be read; null for a live one.
     * @return the page.
     */
    String render(boolean externalSources, String notice, String exported) {
        String html = template.replace("\"./", "\"./" + segment + "/");
        String metas = "<meta name=\"rulii-descriptor\" content=\"" + DESCRIPTOR + "\">"
                + (notice != null ? "\n    <meta name=\"rulii-notice\" content=\"" + escape(notice) + "\">" : "")
                + (exported != null ? "\n    <meta name=\"rulii-exported\" content=\"" + escape(exported) + "\">" : "");
        html = DESCRIPTOR_META.matcher(html).replaceFirst(Matcher.quoteReplacement(metas));
        return SOURCES_META.matcher(html).replaceFirst("<meta name=\"rulii-sources\" content=\"" + (externalSources ? "any" : "application") + "\">");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
    }

    private static byte[] read(String name) {
        try (InputStream in = ExplorerPage.class.getResourceAsStream(ROOT + name)) {
            if (in == null) throw new IllegalStateException("rulii-explorer-ui is not on the class path, or is of another version: no " + ROOT + name);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + ROOT + name, e);
        }
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }
}
