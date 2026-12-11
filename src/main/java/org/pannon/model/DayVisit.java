package org.pannon.model;

import org.pannon.service.WeatherService;

import java.time.LocalDateTime;

public record DayVisit(
        Town town,          // melyik település
        int alpacasDone,    // hány alpaka készült el ezen a napon itt
        long driveSeconds,  // ide vezető út ezen a napon
        long workSeconds,    // ezen a napon végzett munkaidő
        LocalDateTime arrival,
        WeatherService.Weather weather
) {}
