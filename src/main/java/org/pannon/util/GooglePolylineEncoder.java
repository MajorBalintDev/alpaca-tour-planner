package org.pannon.util;

import java.util.List;

public class GooglePolylineEncoder {

    public static String encode(List<double[]> points) {
        long lastLat = 0, lastLng = 0;
        StringBuilder result = new StringBuilder();

        for (double[] p : points) {
            long lat = Math.round(p[0] * 1e5);
            long lng = Math.round(p[1] * 1e5);

            long dLat = lat - lastLat;
            long dLng = lng - lastLng;

            encodeValue(dLat, result);
            encodeValue(dLng, result);

            lastLat = lat;
            lastLng = lng;
        }

        return result.toString();
    }

    private static void encodeValue(long v, StringBuilder result) {
        v = v < 0 ? ~(v << 1) : (v << 1);

        while (v >= 0x20) {
            result.append((char)((0x20 | (v & 0x1f)) + 63));
            v >>= 5;
        }

        result.append((char)(v + 63));
    }
}

