package org.pannon.controller;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.pannon.model.Town;
import org.pannon.service.DbService;

import java.util.List;
import java.util.function.Consumer;

import static org.pannon.controller.MainController.prefs;


public class TownDbController {

    @FXML private TextField searchField;
    @FXML private TableView<Town> table;

    @FXML private TableColumn<Town, String> nameCol;
    @FXML private TableColumn<Town, String> latCol;
    @FXML private TableColumn<Town, String> lngCol;
    @FXML private TableColumn<Town, Number> alpacaCol;
    @FXML private TableColumn<Town, Void> addCol;

    @FXML private Label statusLabel;

    private final DbService db = new DbService();
    private MainController mainController;

    // Callback → MainController beállítja
    private Consumer<Town> onTownSelected;

    public void setMainController(MainController mc) {
        this.mainController = mc;
    }

    public void setOnTownSelected(Consumer<Town> callback) {
        this.onTownSelected = callback;
    }

    @FXML
    public void initialize() {

        // --- OSZLOPOK BEÁLLÍTÁSA ---
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));
        latCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.6f", c.getValue().lat())));
        lngCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.6f", c.getValue().lng())));
        alpacaCol.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().alpacaCount()));

        // "+" GOMBOS OSZLOP
        addCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button("+");

            {
                btn.setOnAction(e -> {
                    Town selected = getTableView().getItems().get(getIndex());
                    if (onTownSelected != null) {
                        onTownSelected.accept(selected);
                        setStatus("➕ Hozzáadva az útvonalhoz: " + selected.name(), false);
                    }
                });
                btn.setMaxWidth(Double.MAX_VALUE);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btn);
            }
        });

        // Élő fuzzy keresés (gépelés közben)
        searchField.textProperty().addListener((obs, old, text) -> {
            try {
                List<Town> all = db.loadTowns();

                if (text == null || text.isBlank()) {
                    table.getItems().setAll(all);
                    return;
                }

                String q = text.toLowerCase();

                // fuzzy rangsorolás
                List<Town> filtered = all.stream()
                        .filter(t -> fuzzyScore(t.name(), q) < 999)  // minden találat befér
                        .sorted((a, b) ->
                                Integer.compare(fuzzyScore(a.name(), q), fuzzyScore(b.name(), q))
                        )
                        .toList();

                table.getItems().setAll(filtered);

            } catch (Exception e) {
                e.printStackTrace();
            }
        });




        //Enter gombra keresés
        searchField.setOnAction(e -> onSearch());
        // Induláskor töltsük be az összes várost
        refreshTable();
    }

    // ---------------------------------------------------------------
    //             KERESÉS
    // ---------------------------------------------------------------
    @FXML
    private void onSearch() {
        String text = searchField.getText().trim();

        try {
            List<Town> all = db.loadTowns();

            if (text.isEmpty()) {
                table.getItems().setAll(all);
                setStatus("🔍 Összes rekord betöltve.", false);
                return;
            }

            List<Town> filtered = all.stream()
                    .filter(t -> t.name().toLowerCase().contains(text.toLowerCase()))
                    .toList();

            table.getItems().setAll(filtered);
            setStatus("🔍 Találatok: " + filtered.size(), false);

        } catch (Exception e) {
            e.printStackTrace();
            setStatus("Hiba: " + e.getMessage(), true);
        }
    }
    /*
    // ---------------------------------------------------------------
    //             ÚJ TELEPÜLÉS HOZZÁADÁSA
    // ---------------------------------------------------------------
    @FXML
    private void onAddTown() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Új település");
        dialog.setHeaderText("Add meg a település adatait (név, lat, lng, alpaka):");
        dialog.setContentText("Formátum: Név;lat;lng;alpaka");

        dialog.showAndWait().ifPresent(input -> {
            try {
                String[] parts = input.split(";");
                if (parts.length != 4) throw new IllegalArgumentException("4 adat szükséges!");

                String name = parts[0].trim();
                double lat = Double.parseDouble(parts[1].trim());
                double lng = Double.parseDouble(parts[2].trim());
                int alp = Integer.parseInt(parts[3].trim());

                long id = db.addTown(name, lat, lng, alp);

                table.getItems().add(new Town(id, name, lat, lng, alp));
                setStatus("✅ Hozzáadva: " + name, false);

            } catch (Exception e) {
                setStatus("Hiba: " + e.getMessage(), true);
            }
        });
    }

     */

    // ---------------------------------------------------------------
    //             ALPAKASZÁM MÓDOSÍTÁS
    // ---------------------------------------------------------------
    @FXML
    private void onModifyTown() {
        Town sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            setStatus("Válassz ki egy települést!", true);
            return;
        }

        TextInputDialog dialog = new TextInputDialog(String.valueOf(sel.alpacaCount()));
        dialog.setTitle("Alpakaszám módosítása");
        dialog.setHeaderText("Település: " + sel.name());
        dialog.setContentText("Új alpakaszám:");

        // Sötét mód alkalmazása a dialog scene-re
        boolean isDark = prefs.getBoolean("darkMode", false);  // Olvasd a Preferences-ből
        dialog.initModality(Modality.APPLICATION_MODAL);  // Opcionális, de jó
        Scene dialogScene = dialog.getDialogPane().getScene();
        if (dialogScene != null) {
            dialogScene.getStylesheets().clear();
            dialogScene.getStylesheets().add(getClass().getResource(
                    isDark ? "/css/dark.css" : "/css/light.css"
            ).toExternalForm());
            dialogScene.getStylesheets().add(getClass().getResource("/css/toggle.css").toExternalForm());  // Ha kell
        }

        dialog.showAndWait().ifPresent(input -> {
            try {
                int newCount = Integer.parseInt(input.trim());

                boolean ok = db.updateAlpacaCount(sel.name(), newCount);
                if (!ok) throw new RuntimeException("Nem található!");

                refreshTable();
                setStatus("🔁 Módosítva: " + sel.name() + " → " + newCount, false);

            } catch (Exception e) {
                setStatus("Hiba: " + e.getMessage(), true);
            }
        });
    }

    // ---------------------------------------------------------------
    //             REKORD TÖRLÉS
    // ---------------------------------------------------------------
    @FXML
    private void onDeleteTown() {
        Town sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            setStatus("Válassz ki egy törlendő települést!", true);
            return;
        }

        try {
            boolean ok = db.deleteTownByName(sel.name());
            if (!ok) {
                setStatus("❌ Nem található az adatbázisban.", true);
                return;
            }

            refreshTable();
            setStatus("🗑️ Törölve: " + sel.name(), false);

        } catch (Exception e) {
            setStatus("Hiba: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onAddTown() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/ui/add_town.fxml"));
            Parent root = loader.load();

            AddTownController ctrl = loader.getController();
            ctrl.setOnSuccess(() -> {
                refreshTable();
                setStatus("Új település hozzáadva!", false);
            });

// FŐCONTROLLER ÁTADÁSA
            ctrl.setMainController(mainController);

            Stage st = new Stage();
            Scene sc = new Scene(root);
            st.setScene(sc);

// Sötét mód
            mainController.applyThemeToScene(sc);

            st.show();


        } catch (Exception e) {
            e.printStackTrace();
            setStatus("Hiba: " + e.getMessage(), true);
        }
    }


    // ---------------------------------------------------------------
    //             SEGÉDFÜGGVÉNYEK
    // ---------------------------------------------------------------
    private void refreshTable() {
        try {
            table.getItems().setAll(db.loadTowns());
        } catch (Exception e) {
            e.printStackTrace();
            setStatus("Hiba betöltés közben!", true);
        }
    }

    private void setStatus(String msg, boolean error) {
        statusLabel.setText(msg);
        statusLabel.setStyle(error ? "-fx-text-fill: red;" : "-fx-text-fill: green;");
    }

    private boolean fuzzy(String target, String query) {
        int ti = 0, qi = 0;
        while (ti < target.length() && qi < query.length()) {
            if (target.charAt(ti) == query.charAt(qi)) {
                qi++;
            }
            ti++;
        }
        return qi == query.length();
    }

    /**
     * JOBB fuzzy keresés – rangsorolja a találatokat.
     * Minél kisebb a score, annál jobb a találat.
     */
    private int fuzzyScore(String target, String query) {
        target = target.toLowerCase();
        query = query.toLowerCase();

        // 1️⃣ Tökéletes egyezés → legjobb
        if (target.equals(query)) return 0;

        // 2️⃣ Előtag egyezés → nagyon jó
        if (target.startsWith(query)) return 1;

        // 3️⃣ Subsequence (a karakterek sorrendben szerepelnek)
        if (isSubsequence(target, query)) return 2;

        // 4️⃣ Levenshtein távolság – általános fuzzy
        return 3 + levenshtein(target, query);
    }

    /** Subsequence check – gyors */
    private boolean isSubsequence(String target, String query) {
        int ti = 0, qi = 0;
        while (ti < target.length() && qi < query.length()) {
            if (target.charAt(ti) == query.charAt(qi)) qi++;
            ti++;
        }
        return qi == query.length();
    }

    /** Levenshtein distance (optimalizált) */
    private int levenshtein(String a, String b) {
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

}
