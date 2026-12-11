package org.pannon.model;

public record Segment(Town from, Town to, double distanceKm, long driveSeconds) {}

// útvonal szakasz