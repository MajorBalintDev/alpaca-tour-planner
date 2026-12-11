package org.pannon.proxy;

import com.sun.net.httpserver.HttpServer;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class TileProxy {

    private static boolean running = false;

    public static void start() {
        if (running) return; // ne induljon duplán
        running = true;

        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(8091), 0);

            server.createContext("/tile", exchange -> {
                try {
                    String path = exchange.getRequestURI().getPath().replace("/tile/", "");

                    // Eredeti OSM tile URL
                    String url = "https://tile.openstreetmap.org/" + path;

                    HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                            .header("User-Agent",
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                                            + "AppleWebKit/537.36 (KHTML, like Gecko) "
                                            + "Chrome/120.0.0.0 Safari/537.36 JavaFXTileProxy")
                            .GET()
                            .build();

                    HttpResponse<InputStream> resp =
                            HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofInputStream());

                    byte[] data = resp.body().readAllBytes();

                    exchange.getResponseHeaders().add("Content-Type", "image/png");
                    exchange.sendResponseHeaders(200, data.length);

                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(data);
                    }

                } catch (Exception ex) {
                    ex.printStackTrace();
                    exchange.sendResponseHeaders(500, 0);
                    exchange.getResponseBody().close();
                }
            });

            new Thread(server::start).start();
            System.out.println("🟢 TileProxy fut: http://localhost:8091/tile/{z}/{x}/{y}.png");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}


