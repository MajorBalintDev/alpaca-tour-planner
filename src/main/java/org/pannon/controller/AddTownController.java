package org.pannon.controller;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.pannon.model.Town;
import org.pannon.service.DbService;
import org.pannon.service.GeocodeService;
import org.pannon.util.Fuzzy;

import java.util.List;

public class AddTownController {

    @FXML private TextField nameField;
    @FXML private TextField alpacaField;
    @FXML private Label statusLabel;

    private final DbService db = new DbService();
    private GeocodeService geocoder;

    private Runnable onSuccess;

    private MainController mainController;
    public void setMainController(MainController mc) {
        this.mainController = mc;
    }


    public void setOnSuccess(Runnable r) {
        this.onSuccess = r;
    }


    public void initialize() {
        try {
            geocoder = new GeocodeService();
        } catch (Exception e) {
            setError("API kulcs hiba: " + e.getMessage());
        }
    }


    @FXML
    private void onSave() {
        String name = nameField.getText().trim();
        String alpTxt = alpacaField.getText().trim();

        if (name.isEmpty()) {
            setError("Adj meg egy település nevet!");
            return;
        }

        // Alpakaszám parse
        int alpCount;
        try {
            alpCount = Integer.parseInt(alpTxt);
        } catch (Exception e) {
            setError("Érvénytelen alpakaszám!");
            return;
        }

        // FUZZY javítás
        //name = Fuzzy.correctTownName(name, db);

        try {
            boolean exists = existsTownExact(name);

            // API LIMIT FIGYELÉS
            if (geocoder.isOverLimit()) {
                setError("❌ Geocode API limit elérve!");
                return;
            }

            var geo = geocoder.resolve(name);

            db.addTown(name, geo.lat(), geo.lng(), alpCount);

            if (onSuccess != null) onSuccess.run();
            close();

        } catch (Exception e) {
            setError(e.getMessage());
        }
    }

    private boolean existsTownExact(String name) {
        if (mainController == null) {
            return false;  // Ha nincs mainController, fallback
        }
        List<Town> allTowns = mainController.getAllTowns();  // Új getter kell a MainController-be, lásd alább
        return allTowns.stream()
                .anyMatch(t -> t.name().equalsIgnoreCase(name));  // Exact match, case-insensitive
    }

    @FXML
    private void onCancel() {
        close();
    }

    private void close() {
        Stage st = (Stage) nameField.getScene().getWindow();
        st.close();
    }

    private void setError(String msg) {
        statusLabel.setText(msg);
        statusLabel.setStyle("-fx-text-fill: red;");
    }
}
