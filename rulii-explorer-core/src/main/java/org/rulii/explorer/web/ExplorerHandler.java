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
import org.rulii.explorer.builder.DescriptorBuilder;
import org.rulii.explorer.descriptor.DescriptorJson;
import org.rulii.model.Runnable;
import org.rulii.registry.RuleRegistry;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The explorer for any web server, from just a {@link RuleRegistry}: it answers a path with a status, headers and
 * content, and leaves the serving, and who may see it, to the application. Route the {@code GET} requests under a path
 * of your own to it, inside your own security: anyone who can reach that path can read your rules.
 *
 * <pre>{@code
 * ExplorerHandler explorer = ExplorerHandler.of(registry)
 *         .path("/rules")
 *         .describe(d -> d.applicationName("pricing"))
 *         .build();
 *
 * ExplorerResponse response = explorer.handle(request.getPath(), request.getHeader("If-None-Match"));
 * }</pre>
 *
 * <p>It is live: the registry is read when the page asks for the rules, so a rule registered later is there on the next
 * load of the page. Describing them takes a moment (tens of milliseconds for a thousand rules) and is done again only
 * when the registry has changed. The work is done on the calling thread; on a server with event loops, call it from a
 * thread that may block.
 *
 * <p>Safe for use by several threads.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public final class ExplorerHandler {

    private static final System.Logger LOGGER = System.getLogger(ExplorerHandler.class.getName());

    /** The rules as last described: for which entries of which registry, and the JSON with its tag. */
    private record Described(RuleRegistry registry, List<String> names, List<Runnable<?>> entries, byte[] json, String etag) {

        /** Whether the registry still holds the very same objects; what they define does not change. */
        boolean isCurrent(RuleRegistry current, List<String> currentNames, List<Runnable<?>> currentEntries) {
            if (registry != current || !names.equals(currentNames)) return false;
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i) == null || entries.get(i) != currentEntries.get(i)) return false;
            }
            return true;
        }
    }

    private final Supplier<? extends RuleRegistry> registry;
    private final String path;
    private final Consumer<DescriptorBuilder> settings;
    private final boolean externalSources;
    private final ExplorerPage page = new ExplorerPage();

    private Described described;

    private ExplorerHandler(Builder builder) {
        super();
        this.registry = builder.registry;
        this.path = builder.path;
        this.settings = builder.settings;
        this.externalSources = builder.externalSources;
    }

    /**
     * @param registry the rules to show; must not be null.
     * @return a builder.
     */
    public static Builder of(RuleRegistry registry) {
        Objects.requireNonNull(registry, "registry cannot be null.");
        return new Builder(() -> registry);
    }

    /**
     * For an application that replaces its registry, to load rules anew: the supplier is asked at every request for the
     * rules.
     *
     * @param registry gives the rules to show; must not be null, nor give null.
     * @return a builder.
     */
    public static Builder of(Supplier<? extends RuleRegistry> registry) {
        return new Builder(Objects.requireNonNull(registry, "registry cannot be null."));
    }

    /**
     * Answers a {@code GET}, or a {@code HEAD} when the server leaves the body out.
     *
     * @param requestPath the path of the request, {@link Builder#path(String) the handler's own} included, without the query.
     * @return the response; never null. 404 for a path that is not the explorer's.
     */
    public ExplorerResponse handle(String requestPath) {
        return handle(requestPath, null);
    }

    /**
     * Answers a {@code GET}, or a {@code HEAD} when the server leaves the body out.
     *
     * @param requestPath the path of the request, {@link Builder#path(String) the handler's own} included, without the query.
     * @param ifNoneMatch the request's {@code If-None-Match} header; null when it has none.
     * @return the response; never null. 404 for a path that is not the explorer's.
     */
    public ExplorerResponse handle(String requestPath, String ifNoneMatch) {
        return handle(requestPath, ifNoneMatch, null);
    }

    /** @param notice a warning for the page to show; null for none. */
    ExplorerResponse handle(String requestPath, String ifNoneMatch, String notice) {
        String request = requestPath == null || requestPath.isEmpty() ? "/" : requestPath;

        // Without the slash the page's relative addresses would miss it. Relative itself, so that it holds behind a proxy.
        if (request.equals(path)) {
            return new ExplorerResponse(302, Map.of("Location", path.substring(path.lastIndexOf('/') + 1) + "/"), new byte[0]);
        }
        if (!request.startsWith(path + "/")) return notFound();

        String name = request.substring(path.length() + 1);
        if (name.isEmpty()) return ok(ExplorerPage.contentType("index.html"), "no-cache", null, page(notice, null));
        if (name.equals(ExplorerPage.DESCRIPTOR)) return descriptor(ifNoneMatch);

        String assets = page.segment() + "/";
        String file = name.startsWith(assets) ? name.substring(assets.length()) : null;
        if (file == null || !page.files().contains(file)) return notFound();
        return ok(ExplorerPage.contentType(file), "public, max-age=31536000, immutable", null, page.file(file));
    }

    /** The path it answers under, without a slash at the end; empty for the root. */
    String path() {
        return path;
    }

    ExplorerPage files() {
        return page;
    }

    byte[] page(String notice, String exported) {
        return page.render(externalSources, notice, exported).getBytes(StandardCharsets.UTF_8);
    }

    private ExplorerResponse descriptor(String ifNoneMatch) {
        Described current;

        try {
            current = describe();
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            // An error too, such as a class of an optional library that is missing: the page can say so.
            LOGGER.log(System.Logger.Level.ERROR, "The rulii explorer could not describe the rules", e);
            ObjectNode body = DescriptorJson.mapper().createObjectNode();
            body.put("descriptorVersion", Explorer.DESCRIPTOR_VERSION);
            body.putObject("error").put("message", "Could not build the descriptor. " + e.getClass().getSimpleName()
                    + (e.getMessage() != null ? ": " + e.getMessage() : ""));
            return response(500, "application/json", "no-store", null, DescriptorJson.mapper().writeValueAsBytes(body));
        }

        if (ifNoneMatch != null && ifNoneMatch.contains(current.etag())) {
            return new ExplorerResponse(304, Map.of("ETag", current.etag(), "Cache-Control", "no-cache"), new byte[0]);
        }
        return ok("application/json", "no-cache", current.etag(), current.json());
    }

    /** The rules as JSON, described anew when the registry holds others than last time. */
    byte[] json() {
        return describe().json();
    }

    private synchronized Described describe() {
        RuleRegistry current = Objects.requireNonNull(registry.get(), "The supplier gave no registry.");
        List<String> names = new ArrayList<>(new TreeSet<>(current.getNames()));
        List<Runnable<?>> entries = new ArrayList<>(names.size());
        for (String name : names) entries.add(entry(current, name));
        if (described != null && described.isCurrent(current, names, entries)) return described;

        DescriptorBuilder builder = DescriptorBuilder.of(current);
        settings.accept(builder);
        byte[] json = DescriptorJson.toJson(builder.build()).getBytes(StandardCharsets.UTF_8);
        String etag = "\"" + HexFormat.of().formatHex(ExplorerPage.sha256().digest(json), 0, 16) + "\"";
        described = new Described(current, names, entries, json, etag);
        return described;
    }

    /** Null for one the registry cannot give; the descriptor says what is wrong with it, and it is asked for again. */
    private static Runnable<?> entry(RuleRegistry registry, String name) {
        try {
            return registry.get(name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static ExplorerResponse ok(String type, String cache, String etag, byte[] body) {
        return response(200, type, cache, etag, body);
    }

    private static ExplorerResponse notFound() {
        return response(404, "text/plain; charset=utf-8", "no-store", null, "Not found".getBytes(StandardCharsets.UTF_8));
    }

    private static ExplorerResponse response(int status, String type, String cache, String etag, byte[] body) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", type);
        headers.put("Cache-Control", cache);
        if (etag != null) headers.put("ETag", etag);
        headers.put("X-Content-Type-Options", "nosniff");
        headers.put("Referrer-Policy", "same-origin");
        return new ExplorerResponse(status, headers, body);
    }

    /** Builds an {@link ExplorerHandler}. */
    public static final class Builder {

        private final Supplier<? extends RuleRegistry> registry;
        private String path = "";
        private Consumer<DescriptorBuilder> settings = d -> { };
        private boolean externalSources = false;

        private Builder(Supplier<? extends RuleRegistry> registry) {
            super();
            this.registry = registry;
        }

        /**
         * Where the application routes to the handler, such as {@code /rules}: the start of every path it is given.
         * Default: the root.
         *
         * @param path the path; null, empty or {@code /} for the root.
         * @return this builder.
         */
        public Builder path(String path) {
            String p = path == null ? "" : path.strip();
            while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
            this.path = p.isEmpty() || p.startsWith("/") ? p : "/" + p;
            return this;
        }

        /**
         * What the page shows: the application's name, whether files and classes are named, placeholder values and
         * masking, and every other setting of {@link DescriptorBuilder}. By default files and classes are named,
         * placeholder values are not shown, and the usual names of secrets are masked.
         *
         * @param settings sets up the builder each time the rules are described; must not be null.
         * @return this builder.
         */
        public Builder describe(Consumer<DescriptorBuilder> settings) {
            this.settings = Objects.requireNonNull(settings, "settings cannot be null.");
            return this;
        }

        /**
         * Whether the page may also open a descriptor from another address or a file. Default: no.
         *
         * @param externalSources true to allow it.
         * @return this builder.
         */
        public Builder externalSources(boolean externalSources) {
            this.externalSources = externalSources;
            return this;
        }

        /**
         * @return the handler; one serves the whole application.
         * @throws IllegalStateException if the page is not on the class path (rulii-explorer-ui).
         */
        public ExplorerHandler build() {
            return new ExplorerHandler(this);
        }
    }
}
