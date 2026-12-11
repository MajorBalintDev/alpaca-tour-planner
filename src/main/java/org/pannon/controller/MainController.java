package org.pannon.controller;

import com.sun.net.httpserver.HttpServer;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.concurrent.Worker;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javafx.stage.Modality;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.pannon.model.*;
import org.pannon.proxy.GoogleProxyServer;
import org.pannon.proxy.TileProxy;
import org.pannon.service.*;
import org.pannon.util.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.sql.SQLException;
import java.util.*;
import java.util.prefs.Preferences;

public class MainController {

    // ───────────────── GUI ─────────────────

    @FXML private TextField startTownField;
    @FXML private Label startTownGhostLabel;

    @FXML private TextField townNameField;
    @FXML private Label addStatusLabel;

    @FXML private ChoiceBox<Mode> modeChoice;
    @FXML private CheckBox roundTripCheck;

    @FXML private TableView<Town> townTable;
    @FXML private TableColumn<Town, String> colTownName;
    @FXML private TableColumn<Town, Double> colLat;
    @FXML private TableColumn<Town, Double> colLng;
    @FXML private TableColumn<Town, Integer> colAlpaca;

    @FXML private TableView<DayEntry> planTable;
    @FXML private TableColumn<DayEntry, Integer> dayCol;
    @FXML private TableColumn<DayEntry, String> townsCol;
    @FXML private TableColumn<DayEntry, String> driveCol;
    @FXML private TableColumn<DayEntry, String> workCol;
    @FXML private TableColumn<DayEntry, String> tempCol;
    @FXML private TableColumn<DayEntry, String> rainCol;
    @FXML private TableColumn<DayEntry, String> rainChanceCol;
    @FXML private TableColumn<DayEntry, String> weatherIconCol;
    @FXML private TableColumn<DayEntry, String> hotelCol;



    @FXML private Label summaryLabel;
    @FXML private WebView mapView;
    @FXML private ToggleButton darkModeSwitch;
    @FXML private Label moonIcon;
    @FXML private Button exitButton;
    @FXML private ImageView exitIcon;


    // ─────────────── Fuzzy popup ───────────────

    private final Popup suggestionPopup = new Popup();
    private final ListView<Town> suggestionList = new ListView<>();

    // ─────────────── Services ───────────────

    private final DbService db = new DbService();

    private PlacesService places;
    private OrsRoutesService routes;
    private PlannerService planner;

    static final Preferences prefs =
            Preferences.userRoot().node("alpaca_planner_settings");

    private WebMapBridge mapBridge;
    private List<Town> allTowns = new ArrayList<>();
    private String maptilerKey;
    private HostServices hostServices;

    private String mapHtmlTemplate;

    private String lastPolyline = null;

    // ───────────────── INIT ─────────────────
    @FXML
    public void initialize() {

        GoogleProxyServer.start(8090);
        TileProxy.start();

        // HTML sablon betöltése...
        try (InputStream html = getClass().getResourceAsStream("/web/map.html")) {
            if (html != null) {
                mapHtmlTemplate = new String(html.readAllBytes());
            } else {
                System.err.println("❌ Nem található: /web/map.html");
            }
        } catch (Exception ignored) {}


        setupToggleSwitch();
        prepareSuggestionPopup();
        setupAutocomplete();
        setupTables();

        try { allTowns = db.loadTowns(); } catch (SQLException ignored) {}

        modeChoice.getItems().setAll(Mode.values());
        modeChoice.setValue(Mode.ONE_DAY);

        mapBridge = new WebMapBridge(mapView.getEngine());

        Platform.runLater(this::checkKeysOnStartup);

        mapView.getEngine().getLoadWorker().stateProperty().addListener((obs, old, st) -> {
            if (st == Worker.State.SUCCEEDED) {
                mapBridge.setLoaded(true);
                System.out.println("🌍 MAP READY");
            }
        });


        // 🟢 EXIT IKON biztos, hibamentes betöltése
        try {
            Image img = new Image(
                    Objects.requireNonNull(
                            getClass().getResourceAsStream("/images/exit_icon.png"),
                            "exit_icon.png hiányzik!"
                    )
            );
            exitIcon.setImage(img);
        } catch (Exception e) {
            System.err.println("❌ Exit ikon betöltése nem sikerült: " + e.getMessage());
        }
    }




    // ───────────────── MINI HTML SERVER ─────────────────

    private void startLocalServer(int port, String htmlContent) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/map", exchange -> {
                byte[] bytes = htmlContent.getBytes();
                exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            new Thread(server::start).start();
            System.out.println("🟢 Local map server: http://localhost:" + port + "/map");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ───────────────── GOOGLE-SZERŰ AUTOCOMPLETE ─────────────────

    private void prepareSuggestionPopup() {
        suggestionPopup.setAutoHide(true);
        suggestionPopup.setAutoFix(true);
        suggestionPopup.getContent().add(suggestionList);

        suggestionList.setPrefWidth(240);
        suggestionList.setMaxHeight(180);

        suggestionList.setOnMouseClicked(e -> applySelection());

        suggestionList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                applySelection();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                suggestionPopup.hide();
                e.consume();
            }
        });

        //Sötétmód ráhúzása a többi ablakra is
        startTownField.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.setUserData(MainController.this);
                loadSavedDarkModeSetting();
            }
        });
    }

    private void setupAutocomplete() {

        startTownField.textProperty().addListener((obs, old, text) -> {

            if (text == null || text.isBlank()) {
                startTownGhostLabel.setVisible(false);
                return;
            }

            String q = text.trim().toLowerCase();

            // találatok
            List<Town> matches = allTowns.stream()
                    .sorted(Comparator.comparingInt(t ->
                            Fuzzy.dist(q, t.name().toLowerCase())
                    ))
                    .filter(t ->
                            t.name().toLowerCase().startsWith(q) ||
                                    Fuzzy.dist(q, t.name().toLowerCase()) <= 2
                    )
                    .limit(1)
                    .toList();

            if (matches.isEmpty()) {
                startTownGhostLabel.setVisible(false);
                return;
            }

            // GHOST ajánlás beírása
            String full = matches.get(0).name();
            if (full.equalsIgnoreCase(text)) {
                startTownGhostLabel.setVisible(false);
                return;
            }

            // csak a beírt rész után írjuk ki a ghost-ot
            startTownGhostLabel.setText(text + full.substring(text.length()));
            startTownGhostLabel.setVisible(true);
        });

        // TAB vagy ENTER → autofill
        startTownField.setOnKeyPressed(e -> {
            if ((e.getCode() == KeyCode.TAB || e.getCode() == KeyCode.ENTER)
                    && startTownGhostLabel.isVisible()) {

                startTownField.setText(startTownGhostLabel.getText());
                startTownGhostLabel.setVisible(false);

                if (e.getCode() == KeyCode.TAB)
                    townNameField.requestFocus();

                e.consume();
            }
        });
    }


    private void showSuggestionPopup() {
        Bounds b = startTownField.localToScreen(startTownField.getBoundsInLocal());
        if (b == null) return;

        if (!suggestionPopup.isShowing()) {
            suggestionPopup.show(startTownField, b.getMinX(), b.getMaxY());

            var root = suggestionList;

            FadeTransition ft = new FadeTransition(Duration.millis(120), root);
            ft.setFromValue(0);
            ft.setToValue(1);

            TranslateTransition tt = new TranslateTransition(Duration.millis(120), root);
            tt.setFromY(-4);
            tt.setToY(0);

            new ParallelTransition(ft, tt).play();
        } else {
            suggestionPopup.setX(b.getMinX());
            suggestionPopup.setY(b.getMaxY());
        }
    }

    private void applySelection() {
        Town t = suggestionList.getSelectionModel().getSelectedItem();
        if (t != null) {
            startTownField.setText(t.name());
            suggestionPopup.hide();
            startTownGhostLabel.setVisible(false);
        }
    }

    // ───────────────── TÁBLÁK ─────────────────

    private void setupTables() {

        // ------------- Település tábla -------------
        colTownName.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().name()));

        colAlpaca.setCellValueFactory(c ->
                new SimpleIntegerProperty(c.getValue().alpacaCount()).asObject());

        // ------------- Napi bontás tábla (DayEntry!) -------------

        dayCol.setCellValueFactory(c ->
                new SimpleIntegerProperty(c.getValue().dayIndex()).asObject());

        townsCol.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().townName()));

        driveCol.setCellValueFactory(c ->
                new SimpleStringProperty(TimeFmt.hhmm(c.getValue().driveSeconds())));

        workCol.setCellValueFactory(c ->
                new SimpleStringProperty(TimeFmt.hhmm(c.getValue().workSeconds())));

        tempCol.setCellValueFactory(c -> {
            DayEntry e = c.getValue();
            String txt = Double.isNaN(e.tempC())
                    ? "N/A"
                    : String.format("%.1f °C", e.tempC());
            return new SimpleStringProperty(txt);
        });

        rainCol.setCellValueFactory(c -> {
            DayEntry e = c.getValue();
            String txt = Double.isNaN(e.rainMm())
                    ? "N/A"
                    : String.format("%.1f mm", e.rainMm());
            return new SimpleStringProperty(txt);
        });

        rainChanceCol.setCellValueFactory(c -> {
            DayEntry e = c.getValue();
            String txt = e.rainChance() <= 0
                    ? "-"
                    : e.rainChance() + " %";
            return new SimpleStringProperty(txt);
        });

        weatherIconCol.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().weatherIcon())
        );

        weatherIconCol.setCellFactory(col -> new TableCell<DayEntry, String>() {
            @Override
            protected void updateItem(String icon, boolean empty) {
                super.updateItem(icon, empty);

                if (empty || icon == null) {
                    setText(null);
                    return;
                }

                setText(icon);
                setStyle("-fx-alignment: CENTER; -fx-font-size: 16px;");
            }
        });


        hotelCol.setCellFactory(col -> new TableCell<DayEntry, String>() {

            private final Button btn = new Button("Szállások listázása");

            @Override
            protected void updateItem(String hotelText, boolean empty) {
                super.updateItem(hotelText, empty);

                if (empty || getTableRow() == null || getIndex() < 0) {
                    setGraphic(null);
                    setText(null);
                    return;
                }

                // Ha egynapos mód → SOHA ne jelenjen meg a gomb
                if (modeChoice.getValue() == Mode.ONE_DAY) {
                    setGraphic(null);
                    setText(hotelText);
                    return;
                }

                DayEntry entry = getTableView().getItems().get(getIndex());

                // Ez a település neve
                String townName = entry.townName();

                // Meg kell nézni → ez a NAP utolsó eleme?
                boolean isLastOfDay = isLastRowOfDay(entry);

                if (!isLastOfDay) {
                    // sima szállás szöveg
                    setGraphic(null);
                    setText(hotelText);
                    return;
                }

                // Ha utolsó rekord → gomb jelenik meg
                setText(null);
                setGraphic(btn);

                btn.setOnAction(e -> openHotelListWindow(townName));
            }
        });
    }


    // ───────────────── TELEPÜLÉS HOZZÁADÁS ─────────────────

    @FXML
    private void onAddTownToRoute() {
        String name = townNameField.getText().trim();
        if (name.isEmpty()) return;

        // kis elütés-javítás
        name = Fuzzy.correctTownName(name, db);

        String correctedName = name;
        Optional<Town> match = allTowns.stream()
                .filter(t -> t.name().equalsIgnoreCase(correctedName))
                .findFirst();

        if (match.isEmpty()) {
            setStatus("Nem található település!", true);
            return;
        }

        Town t = match.get();

        boolean exists = townTable.getItems().stream()
                .anyMatch(x -> x.name().equalsIgnoreCase(correctedName));

        if (exists) {
            setStatus("Ez már hozzá van adva!", true);
            return;
        }

        townTable.getItems().add(t);
        setStatus("Hozzáadva: " + t.name(), false);
    }

    private void setStatus(String msg, boolean err) {
        addStatusLabel.setText(msg);
        addStatusLabel.setStyle(err ? "-fx-text-fill: red;" : "-fx-text-fill: green;");
    }

    // ───────────────── ÚTVONALTERVEZÉS ─────────────────

    @FXML
    private void onPlan() {

        try {
            // 1️⃣ Kiinduló település
            String startText = startTownField.getText().trim();
            if (startText.isEmpty()) {
                summaryLabel.setText("Adj meg kiinduló települést!");
                return;
            }

            String corrected = Fuzzy.correctTownName(startText, db);
            if (!corrected.equals(startText)) {
                startTownField.setText(corrected);
            }

            Town startTown = allTowns.stream()
                    .filter(t -> t.name().equalsIgnoreCase(corrected))
                    .findFirst()
                    .orElse(null);

            if (startTown == null) {
                summaryLabel.setText("A kiinduló település nem található!");
                return;
            }

            // 2️⃣ Települések listája
            List<Town> originalTowns = new ArrayList<>(townTable.getItems());
            originalTowns.removeIf(t -> t.name().equalsIgnoreCase(startTown.name()));

            if (originalTowns.isEmpty()) {
                summaryLabel.setText("Adj meg legalább egy céltelepülést!");
                return;
            }

            boolean roundTrip = roundTripCheck.isSelected();

            // 3️⃣ GOOGLE OPTIMALIZÁCIÓ
            RoutesService google = new RoutesService();

            // START
            var start = new RoutesService.LatLng(startTown.lat(), startTown.lng());

            // WAYPOINT LISTA
            List<RoutesService.LatLng> wp = originalTowns.stream()
                    .map(t -> new RoutesService.LatLng(t.lat(), t.lng()))
                    .toList();

            //  DESTINATION – ez volt a hiba forrása!
            RoutesService.LatLng destination;

            if (roundTrip) {
                // körút → vissza a startba
                destination = start;
            } else {
                // nem körút → utolsó waypoint a cél
                destination = wp.get(wp.size() - 1);
            }

            // Google hívás
            RoutesService.OptimizeResult routeRes =
                    google.optimizeAndRoute(start, destination, wp);

            // 4️⃣ A Google szerinti sorrend → townsOptimal
            List<Town> townsOptimal = new ArrayList<>();
            for (int idx : routeRes.order()) {
                townsOptimal.add(originalTowns.get(idx));
            }

            // 5️⃣ TELEPÜLÉSEK TÁBLÁZATBA VISSZAÍRÁSA
            townTable.getItems().setAll(townsOptimal);

            // 6️⃣ Szakaszok összeállítása
            List<Town> ordered = new ArrayList<>();
            ordered.add(startTown);
            ordered.addAll(townsOptimal);

            // A szakaszok számát a két lista minimumára korlátozzuk
            int segmentCount = Math.min(routeRes.legs().size(), ordered.size() - 1);

            List<Segment> segments = new ArrayList<>();
            for (int i = 0; i < segmentCount; i++) {
                var leg = routeRes.legs().get(i);
                segments.add(new Segment(
                        ordered.get(i),
                        ordered.get(i + 1),
                        leg.km(),
                        leg.seconds()
                ));
            }

            // 7️⃣ PlannerService futtatása
            Object result = planner.plan(
                    modeChoice.getValue(),
                    roundTrip,
                    startTown,
                    townsOptimal,
                    segments,
                    this.places,
                    new WeatherService()
            );

            // Polyline elmentése – NINCS TÖBBÉ VÁGÁS!
            lastPolyline = routeRes.polyline();

            // 8️⃣ One-Day Suggestion
            if (result instanceof TripPlan.OneDaySuggestion suggestion) {
                handleOneDaySuggestion(suggestion, startTown, townsOptimal, segments);
                return;
            }

            // 9️⃣ Ha TripPlan → megjelenítés
            if (result instanceof TripPlan plan) {
                showTripPlan(plan, startTown);
                setStatus("Tervezés kész!", false);
            }

        } catch (Exception e) {
            e.printStackTrace();
            setStatus("Hiba történt: " + e.getMessage(), true);
        }
    }



    // ───────────────── ÚJ TERV ─────────────────

    @FXML
    private void onNewPlan() {
        townTable.getItems().clear();
        planTable.getItems().clear();
        startTownField.clear();
        suggestionPopup.hide();
        startTownGhostLabel.setVisible(false);
        townNameField.clear();
        summaryLabel.setText("");
        addStatusLabel.setText("");

        // 🔁 Polyline és térkép törlése
        lastPolyline = null;

        try {
            if (mapBridge != null) {
                mapBridge.clear();
            }
        } catch (Exception e) {
            System.err.println("Map clear failed: " + e.getMessage());
        }

        System.out.println("🆕 Új terv indítva – minden mező és lista törölve.");
    }


    // ───────────────── ADATBÁZIS ABLAK ─────────────────

    @FXML
    private void openDbWindow() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/ui/town_db.fxml"));
            Parent root = loader.load();

            TownDbController ctrl = loader.getController();

            // fő controller átadása
            ctrl.setMainController(this);

            // CALLBACK visszaállítása →
            // ez mondja meg, hogy a + gomb mit csináljon!
            ctrl.setOnTownSelected(t -> {
                if (townTable.getItems().stream().noneMatch(x -> x.name().equalsIgnoreCase(t.name()))) {
                    townTable.getItems().add(t);
                    setStatus("➕ Hozzáadva: " + t.name(), false);
                } else {
                    setStatus("Ez a település már szerepel!", true);
                }
            });

            Stage st = new Stage();
            st.setTitle("Település adatbázis");

            Scene sc = new Scene(root);
            st.setScene(sc);

            // Dark/Light mód
            applyThemeToScene(sc);

            st.show();

        } catch (Exception e) {
            e.printStackTrace();
            setStatus("Hiba az adatbázis ablak megnyitásakor: " + e.getMessage(), true);
        }
    }

    private VBox createEmptyPlaceholder() {
        VBox box = new VBox(5);
        box.setAlignment(Pos.CENTER);

        Label icon = new Label("📄");
        icon.getStyleClass().add("placeholder-icon");

        Label text = new Label("Nincs tartalom a táblázatban");
        text.getStyleClass().add("placeholder-text");

        box.getChildren().addAll(icon, text);
        return box;
    }


    // Sötét mód
    @FXML
    private void toggleDarkMode() {
        boolean enabled = darkModeSwitch.isSelected();

        prefs.putBoolean("darkMode", enabled);  // mentés

        Scene scene = startTownField.getScene();
        if (scene == null) return;

        // Fade animáció
        FadeTransition ft = new FadeTransition(Duration.millis(220), scene.getRoot());
        ft.setFromValue(1.0);
        ft.setToValue(0.0);

        ft.setOnFinished(ev -> {
            // stylesheet váltás
            scene.getStylesheets().clear();
            scene.getStylesheets().add(getClass().getResource(
                    enabled ? "/css/dark.css" : "/css/light.css"
            ).toExternalForm());

            scene.getStylesheets().add(getClass().getResource("/css/toggle.css").toExternalForm());

            // Fade vissza
            FadeTransition ft2 = new FadeTransition(Duration.millis(220), scene.getRoot());
            ft2.setFromValue(0.0);
            ft2.setToValue(1.0);
            ft2.play();
        });
        if (enabled) {
            moonIcon.setStyle("-fx-text-fill: #bbbbbb;"); // világos szürke
        } else {
            moonIcon.setStyle("-fx-text-fill: #000000;"); // fekete
        }


        ft.play();
    }


    //** Settings ablak
    @FXML
    private void openSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/ui/settings.fxml"));
            Parent root = loader.load();

            Stage st = new Stage();
            st.setTitle("API kulcsok beállítása");

            Scene sc = new Scene(root);
            applyThemeToScene(sc);

            st.setScene(sc);

            // 🔒 Modal + biztos owner
            Stage mainStage = (Stage) startTownField.getScene().getWindow();
            st.initOwner(mainStage);
            st.initModality(Modality.APPLICATION_MODAL);
            st.setAlwaysOnTop(true);

            st.showAndWait();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }



    private void setupToggleSwitch() {
        darkModeSwitch.getStyleClass().add("toggle-button");

        // Thumb node hozzáadása
        Label thumb = new Label();
        thumb.getStyleClass().add("thumb");

        darkModeSwitch.setGraphic(thumb);
    }

    private void loadSavedDarkModeSetting() {
        boolean dark = prefs.getBoolean("darkMode", false); // alapértelmezett: világos

        darkModeSwitch.setSelected(dark);

        Scene scene = startTownField.getScene();

        scene.getStylesheets().clear();
        scene.getStylesheets().add(getClass().getResource(
                dark ? "/css/dark.css" : "/css/light.css"
        ).toExternalForm());

        if (dark) {
            moonIcon.setStyle("-fx-text-fill: #bbbbbb;");
        } else {
            moonIcon.setStyle("-fx-text-fill: #000000;");
        }


        scene.getStylesheets().add(getClass().getResource("/css/toggle.css").toExternalForm());
    }

     //Többi ablakra is a sötét mód érvényesítése
    // ───────────────── APPLY THEME TO ANY SCENE ─────────────────
    public void applyThemeToScene(Scene sc) {
        boolean dark = prefs.getBoolean("darkMode", false);

        sc.getStylesheets().clear();

        sc.getStylesheets().add(getClass().getResource(
                dark ? "/css/dark.css" : "/css/light.css"
        ).toExternalForm());

        sc.getStylesheets().add(getClass().getResource("/css/toggle.css").toExternalForm());
    }

    //Segédfüggvény: utolsó rekord-e a napon belül
    private boolean isLastRowOfDay(DayEntry entry) {
        var items = planTable.getItems();

        for (int i = 0; i < items.size(); i++) {
            DayEntry e = items.get(i);
            if (e == entry) {
                // Ha a következő sor másik nap → ez a nap utolsó sora
                if (i == items.size() - 1) return true;
                return items.get(i + 1).dayIndex() != entry.dayIndex();
            }
        }
        return false;
    }

    //A külön „Szállások listázása” ablak megnyitása
    private void openHotelListWindow(String townName) {
        try {
            // 1) Város adatok megkeresése
            Town town = allTowns.stream()
                    .filter(t -> t.name().equalsIgnoreCase(townName))
                    .findFirst()
                    .orElse(null);

            if (town == null) return;

            // 2) Google Places hívás
            PlacesService places = this.places;
            var hotels = places.findNearestHotels(
                    town.lat(), town.lng(),
                    10,  // maximum 10 találat
                    town.name()
            );

            // 3) JavaFX TableView új ablak
            TableView<PlacesService.Hotel> table = new TableView<>();
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

            TableColumn<PlacesService.Hotel, String> colName = new TableColumn<>("Szállás neve");
            colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));

            TableColumn<PlacesService.Hotel, String> colAddress = new TableColumn<>("Címe");
            colAddress.setCellValueFactory(c ->
                    new SimpleStringProperty(c.getValue().address())
            );

            TableColumn<PlacesService.Hotel, String> colLink = new TableColumn<>("Link");
            colLink.setCellValueFactory(h -> {
                PlacesService.Hotel hotel = h.getValue();
                String url = "https://www.google.com/maps/place/?q=place_id:" + hotel.placeId();

                return new SimpleStringProperty(url);
            });

            // Kattintható link
            colLink.setCellFactory(tc -> new TableCell<>() {
                private final Hyperlink link = new Hyperlink();

                @Override
                protected void updateItem(String url, boolean empty) {
                    super.updateItem(url, empty);

                    if (empty || url == null) {
                        setGraphic(null);
                        return;
                    }

                    link.setText("Megnyitás");
                        link.setOnAction(e -> hostServices.showDocument(url));
                    setGraphic(link);
                }
            });

            table.getColumns().addAll(colName, colAddress, colLink);
            table.getItems().setAll(hotels);

            // 4) Ablak létrehozása
            Stage st = new Stage();
            st.setTitle(townName);
            st.setScene(new Scene(table, 600, 400));

            applyThemeToScene(st.getScene()); // dark mode támogatás
            st.show();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void setHostServices(HostServices hs) {
        this.hostServices = hs;
    }


    private void checkKeysOnStartup() {

        EncryptedPreferencesService enc = new EncryptedPreferencesService();

        if (!enc.hasAnyKey()) {

            // 🔒 Settings ablak megnyitása KULCSHIÁNY miatt
            boolean success = openSettings(true);

            if (!success) {
                System.err.println("❌ A kulcsokat nem állították be. Kilépés.");
                Platform.exit();
                System.exit(0);
                return;
            }
        }

        // 🔑 Megvannak a kulcsok → betöltjük
        loadServiceKeys();
    }

    private boolean openSettings(boolean missingKeys) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/ui/settings.fxml"));
            Parent root = loader.load();

            SettingsController ctrl = loader.getController();

            if (missingKeys) {
                ctrl.showNoKeysWarning();
            }

            Stage st = new Stage();
            st.setTitle("API kulcsok beállítása");

            Scene sc = new Scene(root);
            applyThemeToScene(sc);
            st.setScene(sc);

            Stage mainStage = (Stage) startTownField.getScene().getWindow();
            st.initOwner(mainStage);
            st.initModality(Modality.APPLICATION_MODAL);
            st.setAlwaysOnTop(true);

            // 🔥 HA X-szel zárja be → settings ablak bezáródik → megnézzük, vannak-e kulcsok
            st.showAndWait();

            // 🔍 Ellenőrzés: sikerült-e kulcsokat menteni?
            EncryptedPreferencesService enc = new EncryptedPreferencesService();
            return enc.hasAnyKey();

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }


    private void loadServiceKeys() {
        try {
            EncryptedPreferencesService enc = new EncryptedPreferencesService();

            String password = prefs.get("settingsPassword", null);
            if (password == null || password.isBlank()) {
                System.err.println("❌ Nincs jelszó mentve. Nyisd meg a Settings ablakot.");
                openSettings();
                return;
            }


            String orsKey     = enc.loadOrs(password);
            String googleKey  = enc.loadGoogle(password);
            String maptiler   = enc.loadMaptiler(password);
            this.places = new PlacesService(googleKey);

            if (orsKey == null || orsKey.isBlank()) {
                System.err.println("❌ ORS API kulcs üres!");
                return;
            }
            if (maptiler == null || maptiler.isBlank()) {
                System.err.println("❌ MapTiler API kulcs üres!");
                return;
            }

            this.routes      = new OrsRoutesService(orsKey);
            this.maptilerKey = maptiler;

            // 🔁 Itt indítjuk el a map szervert a HELYES kulccsal
            if (mapHtmlTemplate != null) {
                String htmlWithKey = mapHtmlTemplate.replace("__MAPTILER_KEY__", maptilerKey);
                startLocalServer(8089, htmlWithKey);

                mapView.getEngine().setUserAgent("Chrome"); //Mixed Content Fix
                mapView.getEngine().load("http://localhost:8089/map");
            }

            this.planner = new PlannerService();
            System.out.println("🔑 Kulcsok sikeresen betöltve!");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void onExit() {

        try {
            // 1) A bat fájl folyamatának kilövése
            Runtime.getRuntime().exec("taskkill /F /IM alpaka-run.bat");
            Runtime.getRuntime().exec("taskkill /F /IM cmd.exe");
        } catch (Exception e) {
            System.err.println("Nem sikerült kilőni a BAT folyamatot: " + e.getMessage());
        }

        // 2) JavaFX ablak bezárása
        Platform.exit();

        // 3) Biztonsági process exit
        System.exit(0);
    }

    private void showTripPlan(TripPlan plan, Town startTown) {

        mapBridge.clear();

        List<DayEntry> flat = new ArrayList<>();

        for (DayPlan dp : plan.days()) {
            String hotelText = dp.hotelName().orElse("Nincs");

            for (DayVisit v : dp.visits()) {

                  // 🔥 Napindító sor kiszűrése
                 // Csak azt az egy sort szűrjük ki,
                // ami a nap első sora és pontosan a startTown neve.
                boolean isPureStartRow =
                        dp.dayIndex() == 1 &&
                                v.town().name().equals(startTown.name()) &&
                                v.workSeconds() == 0 &&
                                v.alpacasDone() == 0;

                if (isPureStartRow) {
                    continue;
                }


                WeatherService.Weather w = v.weather();

                double temp  = (w == null) ? Double.NaN : w.tempC();
                double wind  = (w == null) ? Double.NaN : w.windKph();
                double rain  = (w == null) ? Double.NaN : w.precipMm();
                int prob     = (w == null) ? 0          : w.probability();
                String icon  = chooseIcon(w);

                flat.add(new DayEntry(
                        dp.dayIndex(),
                        v.town().name(),
                        v.driveSeconds(),
                        v.workSeconds(),
                        temp,
                        wind,
                        rain,
                        prob,
                        icon,
                        hotelText
                ));
            }
        }

        // tábla frissítése
        planTable.getItems().setAll(flat);

        long totalDrive = plan.totalDriveSeconds();
        long totalWork  = plan.totalWorkSeconds();

        long totalBoth = totalDrive + totalWork;

        int allAlpacas = plan.days().stream()
                .flatMap(dp -> dp.visits().stream())
                .mapToInt(DayVisit::alpacasDone)
                .sum();

        String driveHH = TimeFmt.hhmm(totalDrive);
        String workHH  = TimeFmt.hhmm(totalWork);
        String bothHH  = TimeFmt.hhmm(totalBoth);

        // összegzés
        summaryLabel.setText(
                "Összes alpaka: %d | Vezetés: %s | Munka: %s | Összesen: %s"
                        .formatted(allAlpacas, driveHH, workHH, bothHH)
        );


        // MARKER LISTA (csak megjelenítéshez)
        List<Map<String, Object>> markerPoints = new ArrayList<>();

        markerPoints.add(Map.of(
                "lat", startTown.lat(),
                "lng", startTown.lng(),
                "name", startTown.name()
        ));

        Set<String> seen = new HashSet<>();

        for (DayPlan dp : plan.days()) {
            for (DayVisit v : dp.visits()) {
                String n = v.town().name();
                if (n.equalsIgnoreCase(startTown.name())) continue;
                if (seen.contains(n)) continue;

                seen.add(n);

                markerPoints.add(Map.of(
                        "lat", v.town().lat(),
                        "lng", v.town().lng(),
                        "name", v.town().name()
                ));
            }
        }

        //Marker Kirajzolás
        mapBridge.drawRoute(markerPoints);


        // Polyline kirajzolás
        // (útvonalpontokat NEM innen generáljuk, hanem Google polyline-ból!)


        // SZÁLLÁSOK
        mapBridge.clearHotels();
        for (DayPlan dp : plan.days()) {
            dp.hotelLatLng().ifPresent(h -> mapBridge.addHotelMarker(h[0], h[1]));
        }

        // === POLYLINE RAJZOLÁS A LEGUTÓBBI GOOGLE ÚTVONALBÓL ===
        if (lastPolyline != null && !lastPolyline.isBlank()) {
            try {
                var decoded = GooglePolylineDecoder.decode(lastPolyline);
                mapBridge.drawPath(decoded);
            } catch (Exception e) {
                System.err.println("❌ Polyline decode hiba: " + e.getMessage());
            }
        }
    }

    /**
     * Egynapos útvonal ajánlat kezelése.
     * Meghívja a PlannerService ajánlatát, popupot jelenít meg,
     * elfogadás után a JAVASOLT ÚTVONALON IS ÚJRAOPTIMALIZÁL.
     */
    private void handleOneDaySuggestion(TripPlan.OneDaySuggestion suggestion,
                                        Town startTown,
                                        List<Town> towns,
                                        List<Segment> segments) {

        // --- 1) Üzenet összeállítása ---
        String msg =
                "A teljes út több mint 8 órát venne igénybe (vezetés + munka).\n\n" +
                        "Javasolt egynapos útvonal (8 órán belül):\n" +
                        String.join(", ",
                                suggestion.towns.stream()
                                        .map(Town::name)
                                        .toList()
                        ) +
                        "\n\nElfogadod ezt a tervet?";

        ButtonType accept = new ButtonType("Elfogadom", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Mégse", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, msg, accept, cancel);
        alert.setTitle("Egynapos útvonal javaslat");
        alert.setHeaderText("A teljes út nem fér bele 8 órába.");

        var res = alert.showAndWait();

        // =====================================================================
        // 2) USER ELFOGADJA A JAVASLATOT → ÚJRAOPTIMALIZÁLÁS CSAK A JAVASOLT LISTÁRA
        // =====================================================================
        if (res.isPresent() && res.get() == accept) {

            List<Town> suggested = suggestion.towns;

            // Csak azokat, amelyek nem a kezdő település
            List<Town> selectedTowns = suggested.stream()
                    .filter(t -> !t.name().equalsIgnoreCase(startTown.name()))
                    .toList();

            // TÁBLA FRISSÍTÉSE
            townTable.getItems().clear();
            townTable.getItems().addAll(selectedTowns);

            try {
                // --- ÚJRAOPTIMALIZÁLÁS ---
                RoutesService google = new RoutesService();

                RoutesService.LatLng start = new RoutesService.LatLng(
                        startTown.lat(), startTown.lng()
                );

                List<RoutesService.LatLng> wp = selectedTowns.stream()
                        .map(t -> new RoutesService.LatLng(t.lat(), t.lng()))
                        .toList();

                // Körút esetén visszatérés a startba
                RoutesService.LatLng dest = roundTripCheck.isSelected()
                        ? start
                        : wp.get(wp.size() - 1);

                // Google optimalizálás meghívása
                RoutesService.OptimizeResult opt =
                        google.optimizeAndRoute(start, dest, wp);

                // ÚJ sorrend
                List<Town> reOrdered = new ArrayList<>();
                for (int idx : opt.order()) {
                    reOrdered.add(selectedTowns.get(idx));
                }

                // ÚJ szakaszok
                List<Segment> selectedSegments = new ArrayList<>();
                List<Town> ordered = new ArrayList<>();
                ordered.add(startTown);
                ordered.addAll(reOrdered);

                for (int i = 0; i < ordered.size() - 1; i++) {
                    RoutesService.RouteLeg leg = opt.legs().get(i);
                    selectedSegments.add(
                            new Segment(ordered.get(i), ordered.get(i + 1),
                                    leg.km(), leg.seconds())
                    );
                }

                // Polyline frissítése
                lastPolyline = opt.polyline();

                // --- LIMIT NÉLKÜLI EGYNAPOS TERV ÚJRAOPTIMALIZÁLT LISTÁVAL ---
                TripPlan acceptedPlan = planner.planOneDayWithoutLimit(
                        roundTripCheck.isSelected(),
                        startTown,
                        reOrdered,
                        selectedSegments,
                        new WeatherService()
                );

                // Kirajzolás
                showTripPlan(acceptedPlan, startTown);

            } catch (Exception ex) {
                ex.printStackTrace();
                setStatus("Hiba történt az egynapos javasolt útvonal újraoptimalizálásakor: "
                        + ex.getMessage(), true);
            }

            return;
        }

        // =====================================================================
        // 3) USER NEM FOGADJA EL → TELJES NAP LIMIT NÉLKÜLI MEGJELENÍTÉSE
        // =====================================================================
        try {

            TripPlan planWithoutLimit = planner.planOneDayWithoutLimit(
                    roundTripCheck.isSelected(),
                    startTown,
                    towns,
                    segments,
                    new WeatherService()
            );

            showTripPlan(planWithoutLimit, startTown);

        } catch (Exception ex) {
            ex.printStackTrace();
            setStatus("Hiba történt a teljes egynapos (limit nélküli) terv készítésekor: "
                    + ex.getMessage(), true);
        }
    }


    private String chooseIcon(WeatherService.Weather w) {
        if (w == null) return "❓";

        double rain = w.precipMm();
        int prob = w.probability();
        double wind = w.windKph();
        int cloud = w.cloudcover();
        double vis = w.visibility(); // méter

        // 🌩 Vihar, heves esőzés
        if (rain > 4.0 || prob > 75) return "⛈";

        // 🌧 Erős eső
        if (rain > 1.0 || prob > 60) return "🌧";

        // 🌦 Enyhe eső / szitálás
        if (rain > 0.0 || prob > 30) return "🌦";

        // 🌫 Köd (rossz látótávolság)
        if (vis < 1000) return "🌫 - Köd";

        // ⛅ Felhős
        if (cloud > 50) return "⛅";

        // 💨 Erős szél
        if (wind > 30) return "💨";

        // ☀ Tiszta idő
        return "☀";
    }

    public List<Town> getAllTowns() {
        return allTowns;  // Vagy List.copyOf(allTowns), ha immutable akarod
    }
}
