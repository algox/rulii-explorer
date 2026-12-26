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
import org.rulii.explorer.fixture.OrderFixture;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The explorer on a port of its own: it says what it is, and serves this machine only unless told otherwise. */
class ExperimentalExplorerServerTest {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    /** What is logged while something runs, through java.util.logging, where System.Logger goes by default. */
    private static List<LogRecord> logged(ThrowingRunnable action) throws Exception {
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) { records.add(record); }
            @Override
            public void flush() { }
            @Override
            public void close() { }
        };
        Logger logger = Logger.getLogger(ExperimentalExplorerServer.class.getName());
        logger.addHandler(handler);
        try {
            action.run();
        } finally {
            logger.removeHandler(handler);
        }
        return records;
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static ExplorerHandler handler(String path) {
        return ExplorerHandler.of(new OrderFixture().registry()).path(path).build();
    }

    private static HttpResponse<String> send(String method, URI address) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(address).method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void servesThePageWithItsWarning() throws Exception {
        try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler("/rules"), 0)) {
            assertEquals("localhost", server.address().getHost());
            assertEquals("/rules/", server.address().getPath());
            HttpResponse<String> page = send("GET", server.address());
            assertEquals(200, page.statusCode());
            assertTrue(page.body().contains("<meta name=\"rulii-notice\" content=\"This explorer has no login."), page.body());
            HttpResponse<String> rules = send("GET", server.address().resolve("descriptor.json"));
            assertTrue(rules.body().contains("\"MinTotalRule\""));
            assertEquals(302, send("GET", server.address().resolve("/rules")).statusCode());
            assertEquals(404, send("GET", server.address().resolve("/nope")).statusCode());
        }
    }

    @Test
    void readsOnly() throws Exception {
        try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler(null), 0)) {
            HttpResponse<String> head = send("HEAD", server.address());
            assertEquals(200, head.statusCode());
            assertEquals("", head.body());
            HttpResponse<String> post = send("POST", server.address().resolve("descriptor.json"));
            assertEquals(405, post.statusCode());
            assertEquals("GET, HEAD", post.headers().firstValue("Allow").orElseThrow());
        }
    }

    @Test
    void warnsAtEveryStart() throws Exception {
        String[] address = new String[1];
        List<LogRecord> records = logged(() -> {
            for (int i = 0; i < 2; i++) {
                try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler(null), 0)) { address[0] = server.address().toString(); }
            }
        });
        assertEquals(2, records.size());
        assertEquals(Level.WARNING, records.get(1).getLevel());
        assertEquals("EXPERIMENTAL: the rulii explorer is running at " + address[0] + " with no login. For development only, not for production.",
                records.get(1).getMessage());
    }

    @Test
    void warnsMoreWhenOthersCanReachIt() throws Exception {
        List<LogRecord> records = logged(() -> {
            try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler(null), new InetSocketAddress((InetAddress) null, 0))) {
                HttpResponse<String> page = send("GET", server.address());
                assertEquals(200, page.statusCode());
                assertTrue(page.body().contains("not for production. Anyone who can reach this address can read your rules.\""), "on the page too");
            }
        });
        assertTrue(records.get(0).getMessage().endsWith("Anyone who can reach this address can read your rules."), records.get(0).getMessage());
    }

    /** A web site whose name leads to this machine must not read the rules through the browser. */
    @Test
    void answersOnlyToTheNamesOfThisMachine() throws Exception {
        try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler(null), 0)) {
            int port = server.address().getPort();
            assertTrue(raw(port, "evil.example:" + port).startsWith("HTTP/1.1 403"));
            assertTrue(raw(port, "localhost.evil.example").startsWith("HTTP/1.1 403"));
            assertTrue(raw(port, "localhost:" + port).startsWith("HTTP/1.1 200"));
            assertTrue(raw(port, "127.0.0.1").startsWith("HTTP/1.1 200"));
            assertTrue(raw(port, "[::1]:" + port).startsWith("HTTP/1.1 200"));
        }
    }

    /** Any address of 127.0.0.0/8 is this machine, and is not what localhost stands for. */
    @Test
    void anotherAddressOfThisMachineWorks() throws Exception {
        InetSocketAddress other = new InetSocketAddress("127.0.0.2", 0);
        try (Socket probe = new Socket()) {
            assumeTrue(canBind(probe, other), "only 127.0.0.1 here");
        }
        try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler("/rules"), other)) {
            assertEquals("127.0.0.2", server.address().getHost());
            HttpResponse<String> page = send("GET", server.address());
            assertEquals(200, page.statusCode());
            assertFalse(page.body().contains("Anyone who can reach"), "it is still this machine only");
        }
    }

    private static boolean canBind(Socket socket, InetSocketAddress address) {
        try {
            socket.bind(address);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static String raw(int port, String host) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port); InputStream in = socket.getInputStream()) {
            socket.getOutputStream().write(("GET /descriptor.json HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            return new String(in.readNBytes(64), StandardCharsets.US_ASCII);
        }
    }

    @Test
    void closeStopsItAndNoThreadKeepsTheApplicationRunning() throws Exception {
        ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler(null), 0);
        URI address = server.address();
        send("GET", address);
        Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.getName().startsWith("rulii-explorer") || t.getName().startsWith("HTTP-Dispatcher"))
                .forEach(t -> assertTrue(t.isDaemon(), t.getName()));
        server.close();
        assertThrows(IOException.class, () -> send("GET", address));
        assertFalse(address.toString().isEmpty());
    }

    @Test
    void aPortInUseIsAnError() throws Exception {
        try (ExperimentalExplorerServer server = ExperimentalExplorerServer.start(handler(null), 0)) {
            assertThrows(IOException.class, () -> ExperimentalExplorerServer.start(handler(null), server.address().getPort()));
        }
    }
}
