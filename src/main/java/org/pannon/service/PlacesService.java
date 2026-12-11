package org.pannon.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PlacesService {

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper om = new ObjectMapper();
    private final String apiKey;

    private static final Locale LOCALE = Locale.US;

    // Radius körök
    private static final int[] RADII = {3000, 6000, 10000};

    // TextSearch fallback kulcsszavak
    private static final String[] TEXT_KEYWORDS = {
            "%s hotel",
            "%s szállás",
            "%s apartman",
            "%s panzió",
            "%s accomodation"
    };

    private final Map<String, List<Hotel>> cache = new ConcurrentHashMap<>();

    public record Hotel(String name, String address, double lat, double lng, String placeId) {}

    public PlacesService(String googleKey) {
        this.apiKey = googleKey;
    }

    //──────────────────────────────────────────────
    // FŐ FÜGGVÉNY
    //──────────────────────────────────────────────
    public List<Hotel> findNearestHotels(double lat, double lng, int limit, String townName) {

        String key = "%.3f,%.3f,%s".formatted(lat, lng, townName.toLowerCase());
        if (cache.containsKey(key)) return cache.get(key);

        try {
            // 🔥 MINDENT gyűjtünk egy helyre
            Set<Hotel> all = new LinkedHashSet<>();

            // 1) Több radius Nearby
            for (int radius : RADII) {
                all.addAll(queryNearby(lat, lng, radius));
            }

            // 2) ÖT külön TextSearch lekérdezés (hotel, szállás, apartman stb.)
            for (String pattern : TEXT_KEYWORDS) {
                String query = pattern.formatted(townName);
                all.addAll(queryTextSearch(query));
            }

            // Ha semmi – cache üres lista
            if (all.isEmpty()) {
                cache.put(key, List.of());
                return List.of();
            }

            // 3) Az adott város nevét tartalmazó szállások előre
            List<Hotel> sorted = prioritizeTown(new ArrayList<>(all), townName);

            // 4) Limitálás
            List<Hotel> out = sorted.stream().limit(limit).toList();

            cache.put(key, out);
            return out;

        } catch (Exception e) {
            e.printStackTrace();
            return List.of();
        }
    }


    //──────────────────────────────────────────────
    private List<Hotel> queryNearby(double lat, double lng, int radius) throws Exception {

        String url = String.format(
                LOCALE,
                "https://maps.googleapis.com/maps/api/place/nearbysearch/json?" +
                        "location=%f,%f&radius=%d&type=lodging&key=%s",
                lat, lng, radius, apiKey
        );

        return fetch(url);
    }

    private List<Hotel> queryTextSearch(String query) throws Exception {

        String encoded = URLEncoder.encode(query, "UTF-8");

        String url = String.format(
                LOCALE,
                "https://maps.googleapis.com/maps/api/place/textsearch/json?" +
                        "query=%s&key=%s",
                encoded, apiKey
        );

        return fetch(url);
    }

    //──────────────────────────────────────────────
    private List<Hotel> fetch(String url) throws Exception {

        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        JsonNode root = om.readTree(resp.body());
        List<Hotel> out = new ArrayList<>();

        for (JsonNode r : root.path("results")) {

            JsonNode loc = r.path("geometry").path("location");

            String addr = Optional.ofNullable(r.path("vicinity").asText())
                    .filter(s -> !s.isBlank())
                    .orElse(r.path("formatted_address").asText());

            if (addr == null || addr.isBlank()) addr = "Ismeretlen cím";

            out.add(new Hotel(
                    r.path("name").asText(),
                    addr,
                    loc.path("lat").asDouble(),
                    loc.path("lng").asDouble(),
                    r.path("place_id").asText()
            ));
        }

        return out;
    }

    //──────────────────────────────────────────────
    private List<Hotel> prioritizeTown(List<Hotel> hotels, String townName) {

        String town = townName.toLowerCase();

        List<Hotel> exact = new ArrayList<>();
        List<Hotel> rest  = new ArrayList<>();

        for (Hotel h : hotels) {
            String t = (h.address() + " " + h.name()).toLowerCase();
            if (t.contains(town)) exact.add(h);
            else rest.add(h);
        }

        exact.addAll(rest);
        return exact;
    }
}
