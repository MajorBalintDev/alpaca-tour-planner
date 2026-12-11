package org.pannon.service;

public class AppState {

    private static String password;

    public static void setPassword(String pass) {
        password = pass;
    }

    public static String getPassword() {
        return password;
    }
}
