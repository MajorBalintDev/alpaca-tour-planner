package org.pannon.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;

public class OrsRoutesService {

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper om = new ObjectMapper();
    private final String key;

    public record LatLng(double lat, double lng) {}
    public record RouteLeg(long seconds, double km) {}
    public record OptimizeResult(List<Integer> order, List<RouteLeg> legs,
                                 double totalKm, long totalSec,
                                 String polyline) {}

    public OrsRoutesService(String key) {
        this.key = key;
    }

    private void ensureKey() {
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("ORS API kulcs nincs megadva!");
        }
    }

    private boolean isValidCoordinate(LatLng point) {
        return point != null
                && Double.isFinite(point.lat())
                && Double.isFinite(point.lng())
                && point.lat() >= -90 && point.lat() <= 90
                && point.lng() >= -180 && point.lng() <= 180;
    }


    //────────────────────────────────────────
    //   MAIN: optimalizálás + route
    //────────────────────────────────────────
    public OptimizeResult optimizeAndRoute(LatLng origin,
                                           LatLng dest,
                                           List<LatLng> waypoints) throws Exception {

        ensureKey();

        if (origin == null || dest == null) {
            throw new IllegalArgumentException("A kezdőpont és a célpont megadása kötelező.");
        }

        if (!isValidCoordinate(origin) || !isValidCoordinate(dest)) {
            throw new IllegalArgumentException("Érvénytelen kezdő- vagy célkoordináta.");
        }

        if (waypoints != null) {
            for (LatLng point : waypoints) {
                if (!isValidCoordinate(point)) {
                    throw new IllegalArgumentException("Érvénytelen köztes koordináta.");
                }
            }
        }

        List<LatLng> all = new ArrayList<>();
        all.add(origin);
        if (waypoints != null) all.addAll(waypoints);
        all.add(dest);

        // ORS body JSON készítése
        String body = buildBody(all);

        String url = "https://api.heigit.org/openrouteservice/v2/directions/driving-car/geojson";

        HttpRequest req = HttpRequest.newBuilder()
                .uri(new URI(url))
                .header("Authorization", key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        // HTTP-válasz ellenőrzése
        int statusCode = resp.statusCode();

        if (statusCode < 200 || statusCode >= 300) {
            System.err.println("ORS HTTP hiba (" + statusCode + "): " + resp.body());

            throw new RuntimeException(
                    "OpenRouteService API hiba. HTTP státuszkód: " + statusCode
                            + "\nRészletek: " + resp.body()
            );
        }

        JsonNode root = om.readTree(resp.body());

        // hibakezelés
        if (root.has("error")) {
            System.err.println("❌ ORS ERROR: " + root);
            throw new RuntimeException("ORS route hiba!");
        }

        JsonNode featuresArray = root.path("features");

        if (!featuresArray.isArray() || featuresArray.isEmpty()) {
            throw new RuntimeException("Az OpenRouteService nem adott vissza útvonalat.");
        }

        JsonNode features = featuresArray.get(0);

        JsonNode segments = features.path("properties").path("segments");
        JsonNode geometry = features.path("geometry").path("coordinates");

        if (!segments.isArray() || segments.isEmpty()) {
            throw new RuntimeException("Az ORS válaszában nem találhatók útvonalszegmensek.");
        }

        if (!geometry.isArray() || geometry.isEmpty()) {
            throw new RuntimeException("Az ORS válaszában nem található útvonal-geometria.");
        }

        List<RouteLeg> legs = new ArrayList<>();

        double totalDist = 0;
        long totalTime = 0;

        for (JsonNode seg : segments) {
            double km = seg.path("distance").asDouble() / 1000.0;
            long sec = seg.path("duration").asLong();

            legs.add(new RouteLeg(sec, km));

            totalDist += km;
            totalTime += sec;
        }

        // polyline készítése
        String polyline = encodePolyline(geometry);

        // waypoints sorrend: ORS nem optimalizálja → return: 0,1,2,…,n
        List<Integer> order = new ArrayList<>();
        if (waypoints != null) {
            for (int i = 0; i < waypoints.size(); i++) order.add(i);
        }

        return new OptimizeResult(order, legs, totalDist, totalTime, polyline);
    }

    //────────────────────────────────────────
    // ORS request body
    //────────────────────────────────────────
    private String buildBody(List<LatLng> coords) {

        StringBuilder sb = new StringBuilder();
        sb.append("{\"coordinates\":[");

        for (int i = 0; i < coords.size(); i++) {
            LatLng c = coords.get(i);
            sb.append("[").append(c.lng()).append(",").append(c.lat()).append("]");
            if (i < coords.size() - 1) sb.append(",");
        }

        sb.append("]}");
        return sb.toString();
    }

    //────────────────────────────────────────
    // Polyline encode (Google-style)
    //────────────────────────────────────────
    private String encodePolyline(JsonNode coords) {

        StringBuilder out = new StringBuilder();
        long lastLat = 0, lastLng = 0;

        for (JsonNode n : coords) {
            long lng = Math.round(n.get(0).asDouble() * 1e5);
            long lat = Math.round(n.get(1).asDouble() * 1e5);

            long dLat = lat - lastLat;
            long dLng = lng - lastLng;

            encodeValue(dLat, out);
            encodeValue(dLng, out);

            lastLat = lat;
            lastLng = lng;
        }

        return out.toString();
    }

    private void encodeValue(long v, StringBuilder out) {
        v = v < 0 ? ~(v << 1) : v << 1;
        while (v >= 0x20) {
            out.append((char) ((0x20 | (v & 0x1f)) + 63));
            v >>= 5;
        }
        out.append((char)(v + 63));
    }
}
