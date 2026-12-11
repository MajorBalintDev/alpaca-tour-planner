package org.pannon.util;

public class TimeFmt {
    public static String hhmm(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        return String.format("%02d:%02d", h, m);
    }
}


// idő- és formázási segédosztályok