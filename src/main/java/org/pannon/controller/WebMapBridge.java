package org.pannon.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;
import javafx.scene.web.WebEngine;

import java.util.List;
import java.util.Map;

public class WebMapBridge {

    private final WebEngine engine;
    private final ObjectMapper mapper = new ObjectMapper();
    private boolean loaded = false;

    public WebMapBridge(WebEngine engine) {
        this.engine = engine;
    }

    public void setLoaded(boolean v) {
        loaded = v;
    }

    /** Biztonságos JS futtatás */
    private void exec(String js) {
        if (engine == null) return;

        Platform.runLater(() -> {
            try {
                engine.executeScript(js);
            } catch (Exception e) {
                System.err.println("⚠ JS error: " + e.getMessage());
            }
        });
    }

    //────────────────────────────────────────────────────────
    //   POLYLINE – a Google/ORS dekódolt görbe rajzolása
    //────────────────────────────────────────────────────────
    public void drawPath(List<double[]> coords) {

        if (coords == null || coords.size() < 2) {
            System.out.println("⚠ drawPath: nincs elég pont");
            return;
        }

        if (!loaded) {
            System.out.println("⏳ Map not ready → delaying polyline");
            Platform.runLater(() -> {
                try { Thread.sleep(150); } catch (Exception ignored) {}
                drawPath(coords);
            });
            return;
        }

        try {
            StringBuilder sb = new StringBuilder("[");
            for (double[] c : coords) {
                sb.append("[")
                        .append(c[0])   // lat
                        .append(",")
                        .append(c[1])   // lng
                        .append("],");
            }
            sb.append("]");

            //System.out.println("🔵 Polyline JS: drawRoutePath(" + sb + ")");
            exec("drawRoutePath(" + sb + ");");

        } catch (Exception e) {
            System.err.println("⚠ drawPath hiba: " + e.getMessage());
        }
    }


    //────────────────────────────────────────────────────────
    //   MARKEREK – többpontos útvonal jelölése
    //────────────────────────────────────────────────────────
    public void drawRoute(List<Map<String, Object>> points) {
        try {
            String json = mapper.writeValueAsString(points);
            exec("drawMultiRoute(" + json + ");");
        } catch (Exception e) {
            System.err.println("⚠ JSON hiba: " + e.getMessage());
        }
    }

    //────────────────────────────────────────────────────────
    //   HOTEL MARKER
    //────────────────────────────────────────────────────────
    public void addHotelMarker(double lat, double lng) {
        exec("addHotelMarker(" + lat + "," + lng + ");");
    }

    public void clearHotels() {
        exec("clearHotelMarkers();");
    }

    //────────────────────────────────────────────────────────
    //   TELJES TÉRKÉP TÖRLÉSE
    //────────────────────────────────────────────────────────
    public void clear() {
        exec("clearRoute();");
    }
}
