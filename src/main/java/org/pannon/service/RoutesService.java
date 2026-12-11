package org.pannon.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

public class RoutesService {

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper om = new ObjectMapper();
    private final String key;

    private static final Preferences prefs =
            Preferences.userRoot().node("alpaca_planner_settings");

    public record LatLng(double lat, double lng) {}
    public record RouteLeg(long seconds, double km) {}
    public record OptimizeResult(List<Integer> order, List<RouteLeg> legs,
                                 double totalKm, long totalSec, String polyline) {}

    public RoutesService() {
        try {
            EncryptedPreferencesService enc = new EncryptedPreferencesService();

            // 🔥 A HELYES út:
            // settingsPassword a Preferences-ben van
            String password = prefs.get("settingsPassword", null);

            if (password == null || password.isBlank()) {
                throw new RuntimeException("❌ Google Directions betöltése sikertelen: nincs settingsPassword elmentve!");
            }

            // 🔥 Directions API kulcs a Google KEY-ből jön (nem a Places-ből!)
            key = enc.loadGoogle(password);

            if (key == null || key.isBlank()) {
                throw new RuntimeException("❌ Google Directions API kulcs nem tölthető be! (loadGoogle → null)");
            }

        } catch (Exception e) {
            throw new RuntimeException("❌ Directions API kulcs betöltése sikertelen: " + e.getMessage(), e);
        }
    }


    //────────────────────────────────────────
    //   GOOGLE OPTIMALIZÁLT ROUTE
    //────────────────────────────────────────
    public OptimizeResult optimizeAndRoute(LatLng origin,
                                           LatLng dest,
                                           List<LatLng> waypoints) throws Exception {

        // Build waypoint param for Google
        String wpParam = "";
        if (waypoints != null && !waypoints.isEmpty()) {

            String wp = "optimize:true|" + String.join("|",
                    waypoints.stream().map(p -> p.lat() + "," + p.lng()).toList()
            );

            wpParam = "&waypoints=" +
                    java.net.URLEncoder.encode(wp, java.nio.charset.StandardCharsets.UTF_8);
        }

        String url =
                "https://maps.googleapis.com/maps/api/directions/json?origin=" +
                        origin.lat() + "," + origin.lng() +
                        "&destination=" + dest.lat() + "," + dest.lng() +
                        wpParam +
                        "&mode=driving&units=metric&key=" + key;


        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        JsonNode root = om.readTree(resp.body());

        if (!root.path("status").asText().equals("OK")) {
            throw new RuntimeException("Directions API hiba: " + root.toPrettyString());
        }

        JsonNode route = root.path("routes").get(0);

        List<Integer> order = new ArrayList<>();
        route.path("waypoint_order").forEach(n -> order.add(n.asInt()));

        List<RouteLeg> legs = new ArrayList<>();
        double totalKm = 0;
        long totalSec = 0;

        for (JsonNode leg : route.path("legs")) {
            double km = leg.path("distance").path("value").asDouble() / 1000.0;
            long sec = leg.path("duration").path("value").asLong();

            legs.add(new RouteLeg(sec, km));
            totalKm += km;
            totalSec += sec;
        }

        String poly = route.path("overview_polyline").path("points").asText();

        return new OptimizeResult(order, legs, totalKm, totalSec, poly);
    }

    public RouteLeg getLeg(LatLng from, LatLng to) throws Exception {
        String url = "https://maps.googleapis.com/maps/api/directions/json?origin=" +
                from.lat() + "," + from.lng() +
                "&destination=" + to.lat() + "," + to.lng() +
                "&mode=driving&units=metric&key=" + key;

        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        JsonNode root = om.readTree(resp.body());

        if (!root.path("status").asText().equals("OK")) {
            throw new RuntimeException("Directions API hiba: " + root.toPrettyString());
        }

        JsonNode leg = root.path("routes").get(0).path("legs").get(0);

        double km = leg.path("distance").path("value").asDouble() / 1000.0;
        long sec = leg.path("duration").path("value").asLong();

        return new RouteLeg(sec, km);
    }

}
