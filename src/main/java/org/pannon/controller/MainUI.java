package org.pannon.controller;

import javafx.application.HostServices;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

public class MainUI {

    public void start(Stage stage, HostServices host) throws Exception {

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/ui/main.fxml"));
        Parent root = loader.load();

        // Controller lekérése
        MainController controller = loader.getController();
        controller.setHostServices(host);     // <-- 🔥 LÉNYEGES!!!

        Scene scene = new Scene(root);

        // 🟢 Ikon
        stage.getIcons().add(new Image(
                MainUI.class.getResourceAsStream("/images/alpaca_icon-4.png")
        ));

        stage.setTitle("Alpaka Planner");
        stage.setScene(scene);
        stage.show();
    }
}

