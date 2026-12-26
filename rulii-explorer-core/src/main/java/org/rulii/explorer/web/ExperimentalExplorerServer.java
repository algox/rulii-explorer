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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/**
 * <strong>Experimental, for development only, not for production:</strong> the explorer on a port of its own. It has no
 * login, so anyone who can reach the address can read your rules. It says so in the log at every start and on the page.
 * In production, route to an {@link ExplorerHandler} from your own server, inside your own security.
 *
 * <pre>{@code
 * try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(ExplorerHandler.of(registry).build(), 8090)) {
 *     System.out.println(server.address());   // http://localhost:8090/
 *     ...
 * }
 * }</pre>
 *
 * <p>It listens on this machine only unless told otherwise, and its threads do not keep the application running.
 * It uses the web server of the JDK (the module {@code jdk.httpserver}).
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public final class ExperimentalExplorerServer implements AutoCloseable {

    private static final System.Logger LOGGER = System.getLogger(ExperimentalExplorerServer.class.getName());
    private static final String NOTICE = "This explorer has no login. It is meant for development, not for production.";
    private static final String OPEN = "Anyone who can reach this address can read your rules.";
    private static final Set<String> LOCAL_NAMES = Set.of("localhost", "127.0.0.1", "[::1]");
    /** The addresses the name localhost stands for. */
    private static final Set<String> LOCALHOST = Set.of("127.0.0.1", "0:0:0:0:0:0:0:1");

    private final ExplorerHandler handler;
    private final HttpServer server;
    private final ExecutorService executor;
    private final boolean local;

    private ExperimentalExplorerServer(ExplorerHandler handler, InetSocketAddress address) throws IOException {
        super();
        this.handler = handler;
        this.local = address.getAddress() != null && address.getAddress().isLoopbackAddress();
        this.server = HttpServer.create(address, 0);
        this.executor = Executors.newFixedThreadPool(4, task -> {
            Thread thread = new Thread(task, "rulii-explorer");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/", this::answer);
    }

    /**
     * Starts the server, for this machine only.
     *
     * @param handler what to serve; must not be null.
     * @param port    the port; 0 for any that is free, see {@link #address()}.
     * @return the running server.
     * @throws IOException if the port cannot be used.
     */
    public static ExperimentalExplorerServer start(ExplorerHandler handler, int port) throws IOException {
        return start(handler, new InetSocketAddress(InetAddress.getLoopbackAddress(), port));
    }

    /**
     * Starts the server on an address of your choice. Other than on this machine, anyone who can reach it can read your
     * rules.
     *
     * @param handler what to serve; must not be null.
     * @param address the address to listen on; must not be null.
     * @return the running server.
     * @throws IOException if the address cannot be used.
     */
    public static ExperimentalExplorerServer start(ExplorerHandler handler, InetSocketAddress address) throws IOException {
        Objects.requireNonNull(handler, "handler cannot be null.");
        Objects.requireNonNull(address, "address cannot be null.");
        ExperimentalExplorerServer result = new ExperimentalExplorerServer(handler, address);
        result.run();
        LOGGER.log(System.Logger.Level.WARNING, "EXPERIMENTAL: the rulii explorer is running at " + result.address()
                + " with no login. For development only, not for production."
                + (result.local ? "" : " " + OPEN));
        return result;
    }

    /** The JDK's server starts its own thread, which is a daemon when the one that starts it is. */
    private void run() {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread starter = new Thread(server::start, "rulii-explorer-start");
        starter.setDaemon(true);
        starter.setUncaughtExceptionHandler((thread, e) -> failure.set(e));
        starter.start();

        try {
            starter.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (failure.get() != null) throw new IllegalStateException("The explorer server did not start", failure.get());
    }

    /** Where to open the explorer. */
    public URI address() {
        return URI.create("http://" + host() + ":" + server.getAddress().getPort() + handler.path() + "/");
    }

    private String host() {
        InetSocketAddress bound = server.getAddress();
        if (bound.getAddress().isAnyLocalAddress() || LOCALHOST.contains(bound.getAddress().getHostAddress())) return "localhost";
        String host = local ? bound.getAddress().getHostAddress() : bound.getHostString();
        return host.contains(":") ? "[" + host + "]" : host;
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            boolean head = "HEAD".equals(exchange.getRequestMethod());

            if (!head && !"GET".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            // A web site can make its own name lead to this machine, and so read what is served here only for this machine.
            String host = hostOf(exchange.getRequestHeaders().getFirst("Host"));
            if (local && !LOCAL_NAMES.contains(host) && !host.equals(host())) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }

            ExplorerResponse response = handler.handle(exchange.getRequestURI().getPath(), exchange.getRequestHeaders().getFirst("If-None-Match"), local ? NOTICE : NOTICE + " " + OPEN);
            response.headers().forEach((name, value) -> exchange.getResponseHeaders().set(name, value));
            exchange.sendResponseHeaders(response.status(), head || response.body().length == 0 ? -1 : response.body().length);
            if (!head && response.body().length > 0) exchange.getResponseBody().write(response.body());
        }
    }

    private static String hostOf(String header) {
        if (header == null) return "";
        int port = header.lastIndexOf(':');
        return (port > header.lastIndexOf(']') ? header.substring(0, port) : header).toLowerCase(Locale.ROOT);
    }

    /** Stops the server. */
    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
