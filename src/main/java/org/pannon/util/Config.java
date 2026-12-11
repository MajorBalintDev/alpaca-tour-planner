package org.pannon.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class Config {
    private static final Properties props = new Properties();

    static {
        try (InputStream is = Config.class.getResourceAsStream("/application.properties")) {
            if (is != null) props.load(is);
            else System.err.println("⚠️ application.properties nem található!");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static String get(String key) {
        return props.getProperty(key);
    }
}
