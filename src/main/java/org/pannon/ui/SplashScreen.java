package org.pannon.ui;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

public class SplashScreen {

    private final Stage stage = new Stage();

    public void show(Runnable onFinish) {

        // ---- LOGO ----
        ImageView logo = new ImageView(
                new Image(getClass().getResourceAsStream("/splash/alpaca_splash.png"))
        );
        logo.setPreserveRatio(true);
        logo.setFitWidth(340);

        Rectangle outline = new Rectangle(360, 360);
        outline.setFill(Color.TRANSPARENT);
        outline.setStroke(Color.WHITE);
        outline.setStrokeWidth(2.0);
        outline.setArcWidth(18);
        outline.setArcHeight(18);
        outline.setOpacity(0.28);

        ScaleTransition pulse = new ScaleTransition(Duration.seconds(1.8), outline);
        pulse.setFromX(1.0);
        pulse.setFromY(1.0);
        pulse.setToX(1.06);
        pulse.setToY(1.06);
        pulse.setAutoReverse(true);
        pulse.setCycleCount(Animation.INDEFINITE);
        pulse.play();

        StackPane center = new StackPane(outline, logo);

        VBox root = new VBox(center);
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #111111;");

        Scene scene = new Scene(root, 640, 480);

        stage.initStyle(StageStyle.UNDECORATED);

        stage.getIcons().add(new Image(
                getClass().getResourceAsStream("/images/alpaca_icon-4.png")
        ));

        stage.setScene(scene);
        stage.show();

        // ---- AUTOMATIKUS BEFEJEZÉS ----
        PauseTransition wait = new PauseTransition(Duration.seconds(2.6));
        wait.setOnFinished(e -> {
            FadeTransition ft = new FadeTransition(Duration.seconds(0.5), root);
            ft.setFromValue(1.0);
            ft.setToValue(0.0);
            ft.setOnFinished(ev -> {
                stage.close();
                if (onFinish != null) Platform.runLater(onFinish);
            });
            ft.play();
        });
        wait.play();
    }
}
