package org.pannon.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.util.prefs.Preferences;

public class GeocodeService {

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper om = new ObjectMapper();
    private final String key;   // lehet null → offline mód

    private int counter = 0;
    private static final int LIMIT = 2000;

    public record GeoResult(double lat, double lng) {}

    public GeocodeService() {
        String tmpKey = null;
        try {
            EncryptedPreferencesService enc = new EncryptedPreferencesService();
            String password = Preferences.userRoot()
                    .node("alpaca_planner_settings")
                    .get("settingsPassword", null);

            // Ha nincs jelszó vagy nincs elmentett Google-kulcs → offline mód
            if (password == null || password.isBlank()) {
                System.err.println("⚠ Nincs beállított jelszó – Geocode offline módban indul.");
            } else {
                tmpKey = enc.loadGoogle(password);
                if (tmpKey == null || tmpKey.isBlank()) {
                    System.err.println("⚠ Google Geocode API kulcs nincs beállítva – Geocode offline módban.");
                    tmpKey = null;
                }
            }

        } catch (Exception e) {
            System.err.println("⚠ Geocode API kulcs betöltése sikertelen, offline mód: " + e.getMessage());
            tmpKey = null;
        }

        this.key = tmpKey; // lehet null → majd resolve() ellenőrzi
    }

    public boolean isOverLimit() {
        return counter >= LIMIT;
    }

    public GeoResult resolve(String address) throws Exception {
        System.out.println("Input address before encode: " + address);
        // Itt jelezzük szépen, ha nincs kulcs
        if (key == null || key.isBlank()) {
            throw new IllegalStateException(
                    "Google Geocode API kulcs nincs beállítva. " +
                            "Állítsd be a Beállítások ablakban, hogy cím alapján tudjak keresni."
            );
        }

        if (counter++ >= LIMIT) {
            throw new RuntimeException("Google API napi limit túllépve!");
        }

        String encoded = URLEncoder.encode(address, "UTF-8");
        URI uri = URI.create("https://maps.googleapis.com/maps/api/geocode/json?address=" +
                encoded + "&key=" + key);

        System.out.println(uri);

        HttpRequest req = HttpRequest.newBuilder(uri).GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        JsonNode root = om.readTree(resp.body());

        if (root.path("status").asText().equals("REQUEST_DENIED")) {
            throw new RuntimeException("Google Geocode REQUEST_DENIED: " + root.toPrettyString());
        }

        JsonNode results = root.path("results");

        if (!results.isArray() || results.size() == 0) {
            throw new RuntimeException("Nincs találat a címre: " + address);
        }

        JsonNode loc = results.get(0).path("geometry").path("location");

        return new GeoResult(
                loc.path("lat").asDouble(),
                loc.path("lng").asDouble()
        );
    }
}
