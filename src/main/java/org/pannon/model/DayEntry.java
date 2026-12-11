package org.pannon.model;

import java.time.LocalDateTime;

public record DayEntry(
        int dayIndex,
        String townName,
        long driveSeconds,
        long workSeconds,

        double tempC,
        double windKph,
        double rainMm,
        int rainChance,
        String weatherIcon,

        String hotelText
) {}