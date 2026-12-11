package org.pannon.util;

import org.pannon.model.Town;
import org.pannon.service.DbService;

import java.util.List;

/**
 * Fuzzy kereső + elütés javító
 */
public class Fuzzy {

    // Levenshtein távolság
    public static int dist(String a, String b) {
        a = a.toLowerCase();
        b = b.toLowerCase();

        int[][] dp = new int[a.length() + 1][b.length() + 1];

        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;

        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = (a.charAt(i - 1) == b.charAt(j - 1)) ? 0 : 1;
                dp[i][j] = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost
                );
            }
        }
        return dp[a.length()][b.length()];
    }

    /**
     * Elütés-javító: visszaadja a legközelebbi települést.
     * Pl.: "Nagykanisza" → "Nagykanizsa"
     */
    public static String correctTownName(String input, DbService db) {

        if (input == null || input.isBlank()) return input;

        List<Town> towns;

        try {
            towns = db.loadTowns();
        } catch (Exception e) {
            return input; // fallback
        }

        String best = input;
        int bestDist = 999;

        for (Town t : towns) {
            int d = dist(input, t.name());
            if (d < bestDist) {
                bestDist = d;
                best = t.name();
            }
        }

        // Küszöb: max 3 hiba engedélyezett
        if (bestDist <= 3) return best;

        return input;
    }
}
