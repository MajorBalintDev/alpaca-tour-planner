package org.pannon.service;

import org.pannon.model.*;

import java.time.LocalDateTime;
import java.util.*;

public class PlannerService {

    // 8 órás alap műszakidő (másodpercben)
    private static final long DAY_LIMIT = 8 * 3600L;

    // Egynapos NEM-körút esetén engedett +30 perc
    private static final long DAY_TOLERANCE = 30 * 60L;

    // Google Directions hazautas szakaszhoz
    private final RoutesService google = new RoutesService();

    //──────────────────────────
    // SEGÉD FÜGGVÉNYEK
    //──────────────────────────

    /** Műszak kezdete: most, másodpercre kerekítve. */
    private LocalDateTime computeShiftStart() {
        return LocalDateTime.now().withSecond(0).withNano(0);
    }

    /** Egy településen egy belépés + N alpaka munkaideje. */
    private long workSecondsFor(int alpacas) {
        // 25 perc / település + 20 perc / alpaka
        return (25 * 60L) + (alpacas * 20L * 60L);
    }

    /** Mennyi alpakát tud megnyírni a rendelkezésre álló időben (új belépéssel együtt). */
    private int maxAlpacasIn(long availableSec) {
        long afterSetup = availableSec - (25 * 60L);
        if (afterSetup <= 0) return 0;
        return (int) (afterSetup / (20 * 60L));
    }

    private Optional<PlacesService.Hotel> findHotel(PlacesService places, Town t) {
        try {
            var hotels = places.findNearestHotels(t.lat(), t.lng(), 15, t.name());
            if (hotels.isEmpty()) return Optional.empty();
            return Optional.of(hotels.get(0));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Érkezési idő: shiftStart + (eddig felhasznált másodpercek + extra utazás). */
    private LocalDateTime arrivalAt(LocalDateTime shiftStart,
                                    long usedSeconds,
                                    long extraDrive) {
        return shiftStart.plusSeconds(usedSeconds + extraDrive);
    }

    //──────────────────────────
    // FŐ BELÉPÉSI PONT
    //──────────────────────────

    /**
     * Fő belépési pont a tervezéshez.
     * mode == ONE_DAY → egynapos logika (ajánlattal)
     * egyébként → többnapos logika
     */
    public Object plan(
            Mode mode,
            boolean roundTrip,
            Town startTown,
            List<Town> townsWithoutStart,
            List<Segment> segments,
            PlacesService places,
            WeatherService weatherService
    ) throws Exception {

        // Start + meglévő városok
        List<Town> routeTowns = new ArrayList<>();
        routeTowns.add(startTown);
        routeTowns.addAll(townsWithoutStart);

        // Szakaszok másolata
        List<Segment> allSegments = new ArrayList<>(segments);

        // Körút esetén: hazautas szakasz beszúrása a végére (csak ha nem ugyanaz az utolsó város)
        if (roundTrip && !routeTowns.isEmpty()) {
            Town lastTown = routeTowns.get(routeTowns.size() - 1);
            if (!lastTown.name().equalsIgnoreCase(startTown.name())) {
                RoutesService.LatLng a = new RoutesService.LatLng(lastTown.lat(), lastTown.lng());
                RoutesService.LatLng b = new RoutesService.LatLng(startTown.lat(), startTown.lng());

                RoutesService.RouteLeg backLeg = google.getLeg(a, b);

                allSegments.add(new Segment(
                        lastTown,
                        startTown,
                        backLeg.km(),
                        backLeg.seconds()
                ));

                routeTowns.add(startTown); // hazatérés
            }
        }

        if (mode == Mode.ONE_DAY) {
            // Egynapos logika (ajánlatot is adhat)
            return oneDayPlan(routeTowns, allSegments, weatherService, roundTrip);
        } else {
            // Többnapos logika
            return multiDayPlan(routeTowns, allSegments, places, weatherService);
        }
    }

    //──────────────────────────
    // EGYNAPOS LOGIKA + AJÁNLAT
    //──────────────────────────

    /**
     * Egynapos tervezés:
     * - ha belefér a limitbe → TripPlan
     * - ha nem fér bele → OneDaySuggestion (mely települések férnek bele)
     */
    private Object oneDayPlan(
            List<Town> routeTowns,
            List<Segment> segments,
            WeatherService weatherService,
            boolean roundTrip
    ) throws Exception {

        long used = 0;
        LocalDateTime shiftStart = computeShiftStart();

        List<Town> accepted = new ArrayList<>();
        accepted.add(routeTowns.get(0)); // start

        // i: a routeTowns indexe (start = 0, első cél = 1, stb.)
        for (int i = 1; i < routeTowns.size(); i++) {
            Town t = routeTowns.get(i);
            Segment seg = segments.get(i - 1);

            long drive = seg.driveSeconds();
            long work = workSecondsFor(t.alpacaCount());

            long arrivalUsed = used + drive;      // idáig vezetés
            long projected   = arrivalUsed + work; // vezetés + munka

            // 1️⃣ Műszakidő túllépés munka miatt
            if (projected > DAY_LIMIT) {
                // Nem fér be → javaslat az eddig elfogadott városokra
                return new TripPlan.OneDaySuggestion(accepted);
            }

            // 2️⃣ Utazás + munka utáni „tűréshatár”
            if (!roundTrip) {
                // Nem körút → max 8 óra + 30 perc
                if (projected > DAY_LIMIT + DAY_TOLERANCE) {
                    return new TripPlan.OneDaySuggestion(accepted);
                }
            }
            // Körútnál engedjük tovább (nincs külön extra szabály, csak 8 órás alap a munka-checknél)

            // Ha idáig jó → elfogadjuk a települést
            accepted.add(t);
            used = projected;
        }

        // Ha minden belefért → konkrét egynapos terv felépítése
        return buildOneDayPlan(accepted, segments, weatherService);
    }

    /**
     * Egynapos terv felépítése a már kiválasztott sorrend alapján.
     * A műszak kezdete: LocalDateTime.now(), a te kérésed szerint.
     */
    private TripPlan buildOneDayPlan(
            List<Town> routeTowns,
            List<Segment> segments,
            WeatherService weatherService
    ) throws Exception {

        LocalDateTime shiftStart = computeShiftStart();
        long used = 0;

        List<DayVisit> visits = new ArrayList<>();

        // Kiinduló település – 0 munka, 0 utazás, kezdő időpont
        Town startTown = routeTowns.get(0);
        WeatherService.Weather w0 =
                weatherService.getAtTime(startTown.lat(), startTown.lng(), shiftStart);

        visits.add(new DayVisit(
                startTown,
                0,
                0,
                0,
                shiftStart,
                w0
        ));

        // Városok bejárása
        for (int i = 1; i < routeTowns.size(); i++) {
            Town t = routeTowns.get(i);
            Segment seg = segments.get(i - 1);

            long drive = seg.driveSeconds();
            long work  = workSecondsFor(t.alpacaCount());

            LocalDateTime arr = arrivalAt(shiftStart, used, drive);

            // idő kerekítés időjáráshoz
            LocalDateTime weatherTime = arr
                    .withMinute(0)
                    .withSecond(0)
                    .withNano(0);

            WeatherService.Weather w =
                    weatherService.getAtTime(t.lat(), t.lng(), weatherTime);

            visits.add(new DayVisit(
                    t,
                    t.alpacaCount(),
                    drive,
                    work,
                    arr,
                    w
            ));

            used += drive + work;
        }

        double totalKm = segments.stream().mapToDouble(Segment::distanceKm).sum();
        long totalDrive = segments.stream().mapToLong(Segment::driveSeconds).sum();
        long totalWork  = used;

        DayPlan day = new DayPlan(
                1,
                visits,
                Optional.empty(),
                Optional.empty(),
                Optional.of(visits.get(visits.size() - 1).weather())
        );

        return new TripPlan(
                List.of(day),
                segments,
                totalKm,
                totalDrive,
                totalWork
        );
    }

    /**
     * Egynapos terv 8 órás limit nélkül (adatbázis nézet + javaslat elfogadása).
     * → Ezt hívja a MainController.handleOneDaySuggestion, ezért **MEGMARAD**.
     */
    public TripPlan planOneDayWithoutLimit(
            boolean roundTrip,
            Town startTown,
            List<Town> townsWithoutStart,
            List<Segment> segments,
            WeatherService weatherService
    ) throws Exception {

        List<Town> routeTowns = new ArrayList<>();
        routeTowns.add(startTown);
        routeTowns.addAll(townsWithoutStart);

        List<Segment> allSegments = new ArrayList<>(segments);

        // körút esetén vissza a startba (ha még nincs a listában a végén)
        if (roundTrip && !routeTowns.isEmpty()) {
            Town last = routeTowns.get(routeTowns.size() - 1);
            if (!last.name().equalsIgnoreCase(startTown.name())) {
                RoutesService.LatLng a = new RoutesService.LatLng(last.lat(), last.lng());
                RoutesService.LatLng b = new RoutesService.LatLng(startTown.lat(), startTown.lng());
                RoutesService.RouteLeg backLeg = google.getLeg(a, b);

                allSegments.add(new Segment(
                        last,
                        startTown,
                        backLeg.km(),
                        backLeg.seconds()
                ));

                routeTowns.add(startTown);
            }
        }

        // itt NINCS 8 órás limit → csak felépítjük a teljes napot
        return buildOneDayPlan(routeTowns, allSegments, weatherService);
    }

    //──────────────────────────
    // TÖBBNAPOS LOGIKA (3–4. eset)
    //──────────────────────────

    private static class Task {
        final Town town;
        final long driveSec;
        final double distanceKm;
        int remainingAlpacas;
        boolean isContinuation = false;

        Task(Town town, long driveSec, double distanceKm, int remainingAlpacas) {
            this.town = town;
            this.driveSec = driveSec;
            this.distanceKm = distanceKm;
            this.remainingAlpacas = remainingAlpacas;
        }
    }

    private TripPlan multiDayPlan(
            List<Town> routeTowns,
            List<Segment> segments,
            PlacesService places,
            WeatherService weatherService
    ) throws Exception {

        // Task lista: minden szakasz céltelepülése + oda vezető út + alpakák
        Deque<Task> tasks = new ArrayDeque<>();
        for (int i = 1; i < routeTowns.size(); i++) {
            Town t = routeTowns.get(i);
            Segment s = segments.get(i - 1);
            tasks.addLast(new Task(t, s.driveSeconds(), s.distanceKm(), t.alpacaCount()));
        }

        List<DayPlan> days = new ArrayList<>();
        List<DayVisit> visits = new ArrayList<>();

        int dayIndex = 1;
        long used = 0;

        LocalDateTime shiftStart = computeShiftStart();

        // Első nap indulása a kiinduló településről
        Town startTown = routeTowns.get(0);
        WeatherService.Weather startWeather =
                weatherService.getAtTime(startTown.lat(), startTown.lng(), shiftStart);
        visits.add(new DayVisit(startTown, 0, 0, 0, shiftStart, startWeather));

        while (!tasks.isEmpty()) {

            Task task = tasks.peekFirst();
            Town town = task.town;

            long drive = task.isContinuation ? 0 : task.driveSec;
            long arrivalBeforeWork = used + drive;

            LocalDateTime arr = arrivalAt(shiftStart, used, drive);

            WeatherService.Weather w;
            try {
                w = weatherService.getAtTime(
                        town.lat(),
                        town.lng(),
                        arr.withMinute(0).withSecond(0).withNano(0)
                );
            } catch (Exception ex) {
                w = null;
            }

            long remainingToday = DAY_LIMIT - arrivalBeforeWork;
            if (remainingToday < 0) remainingToday = 0;

            int done = 0;
            long workSec = 0;

            if (task.remainingAlpacas > 0) {
                int canToday = maxAlpacasIn(remainingToday);

                if (canToday == 0 && task.remainingAlpacas > 0) {
                    // Nem fér bele ma → lezárjuk a napot, megyünk másnapra
                    closeDay(days, dayIndex, visits, used, places, weatherService, true, arr);
                    dayIndex++;
                    // következő nap 6:00-kor indulunk
                    shiftStart = arr.plusDays(1).withHour(6).withMinute(0).withSecond(0).withNano(0);
                    used = 0;
                    visits = new ArrayList<>();
                    continue;
                }

                done = Math.min(canToday, task.remainingAlpacas);
                workSec = (done > 0) ? workSecondsFor(done) : 0;
            }

            // Napba beleírjuk a mai utazást + munkát
            visits.add(new DayVisit(
                    town,
                    done,
                    drive,
                    workSec,
                    arr,
                    w
            ));

            used += drive + workSec;
            task.remainingAlpacas -= done;
            if (task.remainingAlpacas < 0) task.remainingAlpacas = 0;

            // Ha ezen a településen minden kész → továbblépünk
            if (task.remainingAlpacas == 0) {
                tasks.removeFirst();
            } else {
                task.isContinuation = true;
            }

            // Ha tele a nap → lezárás
            if (used >= DAY_LIMIT) {
                closeDay(days, dayIndex, visits, used, places, weatherService, !tasks.isEmpty(), arr);
                dayIndex++;
                shiftStart = arr.plusDays(1).withHour(6).withMinute(0).withSecond(0).withNano(0);
                used = 0;
                visits = new ArrayList<>();
            }
        }

        // Utolsó nap – szállás már nem kötelező
        if (!visits.isEmpty()) {
            LocalDateTime endTime = arrivalAt(shiftStart, used, 0);
            closeDay(days, dayIndex, visits, used, places, weatherService, false, endTime);
        }

        // Összesítés
        double totalKm = segments.stream().mapToDouble(Segment::distanceKm).sum();
        long totalDrive = segments.stream().mapToLong(Segment::driveSeconds).sum();
        long totalWork =
                days.stream().mapToLong(DayPlan::workSeconds).sum();

        return new TripPlan(days, segments, totalKm, totalDrive, totalWork);
    }

    //──────────────────────────
    // NAP LEZÁRÁSA SZÁLLÁSSAL / ANÉLKÜL
    //──────────────────────────

    private void closeDay(
            List<DayPlan> days,
            int dayIndex,
            List<DayVisit> visits,
            long usedSeconds,
            PlacesService places,
            WeatherService weatherService,
            boolean withHotel,
            LocalDateTime endTime
    ) {

        if (visits.isEmpty()) return;

        Town lastTown = visits.get(visits.size() - 1).town();

        WeatherService.Weather wEnd;
        try {
            wEnd = weatherService.getAtTime(
                    lastTown.lat(),
                    lastTown.lng(),
                    endTime.withMinute(0).withSecond(0).withNano(0)
            );
        } catch (Exception ex) {
            wEnd = null;
        }

        Optional<String> hotelName = Optional.empty();
        Optional<double[]> hotelLatLng = Optional.empty();

        if (withHotel) {
            var hotelOpt = findHotel(places, lastTown);
            if (hotelOpt.isPresent()) {
                PlacesService.Hotel h = hotelOpt.get();
                hotelName = Optional.ofNullable(h.name());
                hotelLatLng = Optional.of(new double[]{h.lat(), h.lng()});
            }
        }

        days.add(new DayPlan(
                dayIndex,
                List.copyOf(visits),
                hotelName,
                hotelLatLng,
                Optional.ofNullable(wEnd)
        ));
    }
}