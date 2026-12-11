package org.pannon.model;

import java.util.List;
import java.util.Optional;
import org.pannon.service.WeatherService;

public record DayPlan(
        int dayIndex,
        List<DayVisit> visits,
        Optional<String> hotelName,              // szállás neve (ha van)
        Optional<double[]> hotelLatLng,         // szállás koordinátái (ha vannak)
        Optional<WeatherService.Weather> weather
) {
    public long workSeconds() {
        return visits.stream().mapToLong(DayVisit::workSeconds).sum();
    }
}
