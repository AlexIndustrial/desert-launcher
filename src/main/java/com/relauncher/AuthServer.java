package com.relauncher;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.awt.*;
import java.io.*;
import java.net.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class AuthServer {

    private final HttpServer server;
    private final int port;
    private volatile Map<String, String> result;
    private final CountDownLatch latch = new CountDownLatch(1);

    public AuthServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        port = server.getAddress().getPort();
        server.createContext("/callback", this::handleCallback);
        server.setExecutor(null);
    }

    public int getPort() {
        return port;
    }

    public void start() {
        server.start();
        System.out.println("[DesertLauncher] Auth server listening on port " + port);
    }

    public void stop() {
        server.stop(0);
        System.out.println("[DesertLauncher] Auth server stopped.");
    }

    public Map<String, String> waitForCallback(long timeout, TimeUnit unit) {
        try {
            latch.await(timeout, unit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return result;
    }

    public void cancel() {
        latch.countDown();
    }

    private void handleCallback(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        System.out.println("[DesertLauncher] Callback received: " + query);

        Map<String, String> params = parseQuery(query);
        Map<String, String> data = new LinkedHashMap<>();
        for (String key : new String[]{"username", "uuid", "accessToken", "userType", "userProperties"}) {
            String val = params.get(key);
            if (val != null) data.put(key, val);
        }
        result = data;

        String html = "<html><body style='font-family:sans-serif;text-align:center;padding:80px'>"
                + "<h1>Authorization received!</h1>"
                + "<p>You can close this tab and return to Minecraft.</p>"
                + "</body></html>";
        byte[] resp = html.getBytes("UTF-8");
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, resp.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(resp);
        }
        latch.countDown();
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new LinkedHashMap<>();
        if (query == null || query.isEmpty()) return params;
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) {
                try {
                    params.put(URLDecoder.decode(kv[0], "UTF-8"), URLDecoder.decode(kv[1], "UTF-8"));
                } catch (UnsupportedEncodingException ignored) {
                }
            }
        }
        return params;
    }

    public static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                return;
            }
        } catch (Exception ignored) {
        }
        try {
            String os = System.getProperty("os.name").toLowerCase();
            String[] cmd;
            if (os.contains("mac")) {
                cmd = new String[]{"open", url};
            } else if (os.contains("win")) {
                cmd = new String[]{"rundll32", "url.dll,FileProtocolHandler", url};
            } else {
                cmd = new String[]{"xdg-open", url};
            }
            Runtime.getRuntime().exec(cmd);
        } catch (IOException e) {
            System.err.println("[DesertLauncher] Failed to open browser: " + e);
        }
    }

    public static Map<String, String> requestAuth(long timeoutSec) {
        AuthServer server = null;
        try {
            server = new AuthServer();
            server.start();

            String returnUrl = "http://localhost:" + server.getPort() + "/callback";
            String authUrl = "https://app.desert-chat.ru/?action=mcauth&return=" + URLEncoder.encode(returnUrl, "UTF-8");
            openBrowser(authUrl);

            return server.waitForCallback(timeoutSec, TimeUnit.SECONDS);
        } catch (Exception e) {
            System.out.println("[DesertLauncher] Auth server error: " + e);
            return null;
        } finally {
            if (server != null) server.stop();
        }
    }
}
