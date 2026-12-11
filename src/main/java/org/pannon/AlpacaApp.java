package org.pannon;

import javafx.application.Application;
import javafx.stage.Stage;
import org.pannon.ui.SplashScreen;
import org.pannon.controller.MainUI;

public class AlpacaApp extends Application {

    @Override
    public void start(Stage primaryStage) {
        SplashScreen splash = new SplashScreen();

        splash.show(() -> {
            try {
                new MainUI().start(primaryStage, getHostServices());
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public static void main(String[] args) {
        launch(args);
    }
}
