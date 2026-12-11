# Alpaca Tour Planner 2025

**A JavaFX desktop application for planning alpaca-shearing trips across towns in Hungary.**

[English](#english) | [Magyar](#magyar)

---

## English

### Overview

Alpaca Tour Planner helps plan one-day and multi-day trips between predefined towns. It combines town and alpaca data with route information, work-time estimates, weather forecasts and (for multi-day planning) nearby accommodation search.

### Key features

- Town database with editable alpaca counts.
- Route planning between a starting town and selected destinations.
- One-day and multi-day planning modes.
- Round-trip planning option.
- Work-time estimation based on **20 minutes per alpaca** and **25 minutes per town** for preparation and packing.
- Daily planning based on an **eight-hour workday**.
- Recommendation of a reduced one-day route when the planned work exceeds the time limit.
- Carry-over of unfinished alpaca shearing to the following day.
- Nearby accommodation lookup for multi-day plans.
- Weather information for planned locations.
- Route and itinerary information presented in the desktop UI and map view.

### Technology stack

- Java 21
- JavaFX
- Maven
- H2 Database
- Google Maps Platform (Directions and Places integrations)
- MapTiler
- OpenRouteService integration
- Open-Meteo

### Routing and planning notes

The current source includes a Google Directions API waypoint-optimization flow (`optimize:true`) to obtain an optimized order for intermediate stops. The route response provides leg distances, durations and an overview polyline. The project also contains an OpenRouteService client implementation. The planner applies its own scheduling rules to the resulting ordered route, including work durations, daily limits and accommodation lookup.

The project documentation describes the intended behavior and use cases in more detail. Service usage can vary by code path and configuration; consult the source code when assessing a specific integration.

### Configuration

The application requires API credentials for the configured Google Maps Platform and MapTiler features, and an OpenRouteService key for the ORS integration. Open-Meteo does not require an API key.

**Never commit real API keys, passwords, local configuration files or personal data.** Configure credentials locally through the application's settings. Keep secrets out of `application.properties`, source files, screenshots and documentation.

### Documentation

- [Hungarian project specification (DOCX)](docs/Alpaca_Tour_25_Specification_HU.docx)
- [English project specification (DOCX)](docs/Alpaca_Tour_25_Specification_EN.docx)

### Build

This is a Maven project. With JDK 21 and Maven installed, run:

```bash
mvn clean package
```

Review the project configuration and required JavaFX runtime setup before launching the packaged application.

---

## Magyar

### Áttekintés

Az Alpaca Tour Planner egy JavaFX-alapú asztali alkalmazás alpaka-nyíró utazások megtervezéséhez, előre megadott magyarországi települések között. A település- és alpakadatokat útvonal-információkkal, munkaidő-becsléssel, időjárás-előrejelzéssel, többnapos tervezés esetén pedig közeli szálláskereséssel kapcsolja össze.

### Főbb funkciók

- Szerkeszthető település-adatbázis alpakaszámokkal.
- Útvonaltervezés kiinduló település és célállomások között.
- Egynapos és többnapos tervezési mód.
- Körúttervezési lehetőség.
- Munkaidő-becslés **20 perc/alpaka**, valamint településenként **25 perc elő- és elpakolási idő** alapján.
- Napi tervezés **8 órás munkaidővel**.
- Egynapos útvonalajánlás, ha a teljes terv túllépi a rendelkezésre álló időt.
- A be nem fejezett nyírás átvitele a következő napra.
- Közeli szállások keresése többnapos utak esetén.
- Időjárási információk a tervezett helyszínekhez.
- Az útvonal és az útiterv adatainak megjelenítése az asztali felületen és a térképen.

### Technológiai háttér

- Java 21
- JavaFX
- Maven
- H2 Database
- Google Maps Platform (Directions és Places integrációk)
- MapTiler
- OpenRouteService integráció
- Open-Meteo

### Útvonaltervezési és tervezési megjegyzések

A jelenlegi forráskód Google Directions API-alapú köztespont-optimalizálást tartalmaz (`optimize:true`), amely visszaadja a köztes állomások optimalizált sorrendjét. Az útvonalválasz tartalmazza a szakaszok távolságát, menetidejét és az útvonal geometriáját. A projekt OpenRouteService kliensimplementációt is tartalmaz. A PlannerService a kapott sorrendre saját ütemezési szabályokat alkalmaz: munkaidő, napi időkorlát és szálláskeresés.

A részletes működési leírás és a használati esetek a specifikációs dokumentumokban találhatók. Az egyes szolgáltatások tényleges használata kódfolyamattól és konfigurációtól függhet; konkrét integráció megítéléséhez a forráskódot is érdemes áttekinteni.

### Konfiguráció és biztonság

Az alkalmazás konfigurált Google Maps Platform- és MapTiler-funkcióihoz API-kulcsok szükségesek, az OpenRouteService-integrációhoz pedig ORS-kulcs. Az Open-Meteo nem igényel API-kulcsot.

**Valódi API-kulcsot, jelszót, helyi konfigurációt vagy személyes adatot ne tölts fel a nyilvános repositoryba.** A hitelesítő adatokat helyben, az alkalmazás beállításain keresztül kezeld. A titkok ne kerüljenek az `application.properties` fájlba, a forráskódba, képernyőképekbe vagy dokumentációba.

### Dokumentáció

- [Magyar projekt-specifikáció (DOCX)](docs/Alpaca_Tour_25_Specification_HU.docx)
- [English project specification (DOCX)](docs/Alpaca_Tour_25_Specification_EN.docx)

### Fordítás

A projekt Maven-alapú. JDK 21 és Maven telepítése után a build parancs:

```bash
mvn clean package
```

Indítás előtt ellenőrizd a projekt konfigurációját és a JavaFX futtatókörnyezet beállításait.
