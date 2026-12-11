package org.pannon.model;

public enum Mode {
    ONE_DAY("Egynapos"),
    MULTI_DAY("Többnapos");

    private final String label;
    Mode(String label) { this.label = label; }
    @Override public String toString() { return label; }
}


// ONE_DAY / MULTI_DAY enum