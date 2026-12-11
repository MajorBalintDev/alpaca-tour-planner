package org.pannon.model;

import java.util.List;

public record TripPlan(
        List<DayPlan> days,
        List<Segment> segments,
        double totalKm,
        long totalDriveSeconds,
        long totalWorkSeconds
) {
    // Jelzés: ez nem útvonalterv, hanem ajánlás
    public static class OneDaySuggestion {
        public final List<Town> towns;
        public OneDaySuggestion(List<Town> towns) {
            this.towns = towns;
        }
    }
}
