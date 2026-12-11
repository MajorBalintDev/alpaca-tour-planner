package org.pannon.proxy;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class GoogleProxyServer {

    public static void start(int port) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/", new ProxyHandler());
            new Thread(server::start).start();
            System.out.println("🚀 Google full proxy running on http://localhost:" + port);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static class ProxyHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().toString();
            String targetUrl = null;

            if (path.startsWith("/proxy?url=")) {
                targetUrl = URLDecoder.decode(path.substring("/proxy?url=".length()), StandardCharsets.UTF_8);
            } else if (path.contains("maps/vt") || path.contains("khms") || path.contains("mt0.google.com")) {
                targetUrl = "https://" + path.replaceFirst("^/", "");
            }

            if (targetUrl == null) {
                exchange.sendResponseHeaders(400, 0);
                exchange.close();
                return;
            }

            System.out.println("➡️ Proxying (safe): " + targetUrl);
            HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();

            conn.setInstanceFollowRedirects(false); // 🔥 ne engedjük a redirectet!
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
            conn.setRequestProperty("Referer", "https://maps.googleapis.com/");
            conn.setRequestProperty("Origin", "https://maps.googleapis.com");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);

            int code = conn.getResponseCode();

            // 🚫 Ha redirect (consent.google.com) jön, blokkoljuk és kézzel kérjük le újra
            if (code == 302) {
                String location = conn.getHeaderField("Location");
                if (location != null && location.contains("consent.google.com")) {
                    System.out.println("🚫 Blocked Google consent redirect, retrying raw JS API load...");

                    // A redirectet ignoráljuk, újrakérjük az eredeti URL-t cookie nélkül
                    HttpURLConnection jsConn = (HttpURLConnection) new URL(targetUrl).openConnection();
                    jsConn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
                    jsConn.setRequestProperty("Referer", "https://maps.googleapis.com/");
                    jsConn.setRequestProperty("Origin", "https://maps.googleapis.com");
                    jsConn.setConnectTimeout(8000);
                    jsConn.setReadTimeout(10000);

                    try (InputStream in = jsConn.getInputStream()) {
                        byte[] data = in.readAllBytes();
                        exchange.getResponseHeaders().add("Content-Type", "application/javascript");
                        exchange.sendResponseHeaders(200, data.length);
                        exchange.getResponseBody().write(data);
                        exchange.close();
                        return;
                    }
                }
            }

            String type = conn.getContentType();
            if (type == null) type = "application/octet-stream";
            exchange.getResponseHeaders().add("Content-Type", type);
            exchange.sendResponseHeaders(code, 0);

            try (InputStream in = conn.getInputStream();
                 OutputStream out = exchange.getResponseBody()) {
                in.transferTo(out);
            } catch (IOException e) {
                InputStream err = conn.getErrorStream();
                if (err != null) err.transferTo(exchange.getResponseBody());
            } finally {
                exchange.close();
            }
        }
    }


}
