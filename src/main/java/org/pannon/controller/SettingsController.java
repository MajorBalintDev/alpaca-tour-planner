package org.pannon.controller;

import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.pannon.service.EncryptedPreferencesService;

import java.util.prefs.Preferences;

public class SettingsController {

    @FXML private PasswordField passwordField;
    @FXML private TextField googleField;
    @FXML private TextField maptilerField;
    @FXML private TextField orsField;
    @FXML private Label statusLabel;

    private final EncryptedPreferencesService store = new EncryptedPreferencesService();
    private static final Preferences prefs =
            Preferences.userRoot().node("alpaca_planner_settings");


    @FXML
    private void onSave() {
        try {
            String pass = passwordField.getText();
            store.saveEncrypted(
                    googleField.getText(),
                    maptilerField.getText(),
                    orsField.getText(),
                    pass
            );
            statusLabel.setStyle("-fx-text-fill: green;");
            statusLabel.setText("Mentve!");
            prefs.put("settingsPassword", pass);
        } catch (Exception e) {
            statusLabel.setStyle("-fx-text-fill: red;");
            statusLabel.setText("Hiba: " + e.getMessage());
        }
    }

    @FXML
    private void onLoad() {
        try {
            String pass = passwordField.getText();

            googleField.setText(store.loadGoogle(pass));
            maptilerField.setText(store.loadMaptiler(pass));
            orsField.setText(store.loadOrs(pass));

            statusLabel.setStyle("-fx-text-fill: green;");
            statusLabel.setText("Betöltve.");

        } catch (Exception e) {
            statusLabel.setStyle("-fx-text-fill: red;");
            statusLabel.setText("Hibás jelszó vagy adat!");
        }
    }
    @FXML
    private void onForgot() {

        Alert confirm = new Alert(
                Alert.AlertType.CONFIRMATION,
                "A jelszó **nem visszaállítható**.\n\n" +
                        "A titkosított kulcsok törlődnek.\n" +
                        "Folytatod?",
                ButtonType.YES, ButtonType.NO
        );
        confirm.setTitle("Jelszó elfelejtve");

        // 🔒 Alert a Settings ablakhoz kötve, mindig fölötte jelenik meg
        Stage settingsStage = (Stage) passwordField.getScene().getWindow();
        confirm.initOwner(settingsStage);
        confirm.initModality(Modality.WINDOW_MODAL);

        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            store.clearAll();
            prefs.remove("settingsPassword");

            googleField.clear();
            maptilerField.clear();
            orsField.clear();

            statusLabel.setStyle("-fx-text-fill: green;");
            statusLabel.setText("Kulcsok törölve. Újra megadhatod őket.");
        }
    }


    @FXML
    private void onShowKeys() {
        try {
            String pass = passwordField.getText().trim();
            if (pass.isEmpty()) {
                statusLabel.setStyle("-fx-text-fill: red;");
                statusLabel.setText("Adj meg jelszót a kulcsok megtekintéséhez!");
                return;
            }

            // Kulcsok betöltése
            String google  = store.loadGoogle(pass);
            String maptiler = store.loadMaptiler(pass);
            String ors     = store.loadOrs(pass);

            if (google == null && maptiler == null && ors == null) {
                statusLabel.setStyle("-fx-text-fill: red;");
                statusLabel.setText("Hibás jelszó!");
                return;
            }

            // ----- Popup ablak -----
            Stage popup = new Stage();
            popup.setTitle("Kulcsok megtekintése");
            popup.initModality(Modality.APPLICATION_MODAL);

            Stage owner = (Stage) passwordField.getScene().getWindow();
            popup.initOwner(owner);

            // Tartalom
            VBox box = new VBox(10);
            box.setPadding(new javafx.geometry.Insets(15));

            Label l1 = new Label("Google API key:");
            TextField f1 = new TextField(google);
            f1.setEditable(false);

            Label l2 = new Label("MapTiler API key:");
            TextField f2 = new TextField(maptiler);
            f2.setEditable(false);

            Label l3 = new Label("OpenRouteService API key:");
            TextField f3 = new TextField(ors);
            f3.setEditable(false);

            Button close = new Button("Bezárás");
            close.setOnAction(e -> popup.close());

            box.getChildren().addAll(l1, f1, l2, f2, l3, f3, close);

            popup.setScene(new Scene(box, 420, 260));

            // Dark mode kezelés ugyanúgy
            Scene sc = popup.getScene();
            boolean dark = prefs.getBoolean("darkMode", false);
            sc.getStylesheets().add(getClass().getResource(
                    dark ? "/css/dark.css" : "/css/light.css"
            ).toExternalForm());

            popup.showAndWait();

        } catch (Exception e) {
            statusLabel.setStyle("-fx-text-fill: red;");
            statusLabel.setText("Hiba: " + e.getMessage());
        }
    }

    public void showNoKeysWarning() {
        statusLabel.setStyle("-fx-text-fill: orange;");
        statusLabel.setText(
                "⚠ Nincsenek API kulcsok és jelszó beállítva.\n" +
                        "A program nem tud elindulni, amíg ezeket meg nem adod."
        );
    }
}
