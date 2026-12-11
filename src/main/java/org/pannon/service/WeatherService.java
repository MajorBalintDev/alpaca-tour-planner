package org.pannon.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class WeatherService {
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper om = new ObjectMapper();

    public record Weather(double tempC,
                          double windKph,
                          double precipMm,
                          int probability,
                          int cloudcover,
                          double visibility
    ) {}

    // ───────────────── SEGÉD: null-safe olvasók ─────────────────

    private double getDouble(JsonNode arr, int idx, double def) {
        if (arr == null || arr.isMissingNode()) return def;
        JsonNode n = arr.get(idx);
        if (n == null || n.isNull()) return def;
        return n.asDouble(def);
    }

    private int getInt(JsonNode arr, int idx, int def) {
        if (arr == null || arr.isMissingNode()) return def;
        JsonNode n = arr.get(idx);
        if (n == null || n.isNull()) return def;
        return n.asInt(def);
    }

    // ───────────────── FŐ FÜGGVÉNY ─────────────────

    public Weather getAtTime(double lat, double lng, LocalDateTime time) throws Exception {
        LocalDateTime now = LocalDateTime.now();

        // 1) Ha az érkezési idő korábbi, mint most
        //    → nem kérünk múltbeli adatot, vissza N/A
        if (time.isBefore(now)) {
            return new Weather(Double.NaN, Double.NaN, Double.NaN, 0, 0, Double.NaN);
        }

        String baseUrl = "https://api.open-meteo.com/v1/forecast";

        // Itt MÁR kérjük a "precipitation"-t is!
        String params =
                "?latitude=" + lat +
                        "&longitude=" + lng +
                        "&hourly=temperature_2m,precipitation,precipitation_probability,cloudcover,visibility,wind_speed_10m" +
                        "&forecast_days=7" +
                        "&timezone=Europe/Budapest";

        String url = baseUrl + params;

        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

        JsonNode root = om.readTree(resp.body());
        JsonNode hourly = root.path("hourly");

        JsonNode times  = hourly.path("time");
        JsonNode temps  = hourly.path("temperature_2m");
        JsonNode winds  = hourly.path("wind_speed_10m");
        JsonNode precs  = hourly.path("precipitation");
        JsonNode probs  = hourly.path("precipitation_probability");
        JsonNode clouds = hourly.path("cloudcover");
        JsonNode vis    = hourly.path("visibility");

        // Célidő egész órára kerekítve
        LocalDateTime targetTime = time
                .withMinute(0)
                .withSecond(0)
                .withNano(0);

        String target = targetTime.toString().substring(0, 13); // yyyy-MM-dd'T'HH

        // ── 1. próbálkozás: órára illesztés (yyyy-MM-dd'T'HH)
        for (int i = 0; i < times.size(); i++) {
            String jsonTime = times.get(i).asText(); // pl. "2025-12-06T14:00"

            if (jsonTime.startsWith(target)) {   // csak év-hó-nap-óra egyezés kell
                return new Weather(
                        getDouble(temps,  i, Double.NaN),
                        getDouble(winds,  i, Double.NaN),
                        getDouble(precs,  i, 0.0),
                        getInt   (probs,  i, 0),
                        getInt   (clouds, i, 0),
                        getDouble(vis,    i, Double.NaN)
                );
            }
        }

        // ── 2. fallback: előző óra pontos egyezéssel (ha valamiért csúszik)
        LocalDateTime prevHour = targetTime.minusHours(1);
        String prev = prevHour.toString(); // teljes string

        for (int i = 0; i < times.size(); i++) {
            if (times.get(i).asText().equals(prev)) {
                return new Weather(
                        getDouble(temps,  i, Double.NaN),
                        getDouble(winds,  i, Double.NaN),
                        getDouble(precs,  i, 0.0),
                        getInt   (probs,  i, 0),
                        getInt   (clouds, i, 0),
                        getDouble(vis,    i, Double.NaN)
                );
            }
        }

        // Ha semmit nem találunk → N/A
        return new Weather(Double.NaN, Double.NaN, Double.NaN, 0, 0, Double.NaN);
    }
}
