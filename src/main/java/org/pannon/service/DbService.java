package org.pannon.service;

import org.pannon.model.Town;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.util.*;

public class DbService implements AutoCloseable {

    private Connection conn;

    public DbService() {
        try {
            // ✔ Windows LocalAppData használata
            String baseDir = System.getenv("LOCALAPPDATA");

            Path dbDir = Paths.get(baseDir, "AlpakaPlanner", "db");
            Files.createDirectories(dbDir);

            // ✔ H2 adatbázis útvonala (kiterjesztés nélkül)
            Path dbFile = dbDir.resolve("alpaka_db");

            String url = "jdbc:h2:" + dbFile.toString()
                    + ";AUTO_SERVER=TRUE"
                    + ";MODE=MySQL"
                    + ";DATABASE_TO_UPPER=false"
                    + ";INIT=SET NAMES UTF8";

            conn = DriverManager.getConnection(url, "sa", "");

            initSchema();

        } catch (Exception e) {
            throw new RuntimeException("Nem sikerült kapcsolódni a H2 adatbázishoz", e);
        }
    }

    private void initSchema() throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
            CREATE TABLE IF NOT EXISTS TOWN(
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              name VARCHAR(255) UNIQUE,
              lat DOUBLE,
              lng DOUBLE
            );
        """);

            st.execute("""
            CREATE TABLE IF NOT EXISTS ALPACA_LOAD(
              town_id BIGINT,
              count INT,
              FOREIGN KEY (town_id) REFERENCES TOWN(id)
            );
        """);
        }

        // Migration: UNIQUE hozzáadása, ha még nincs
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE TOWN ADD UNIQUE (name);");
        } catch (SQLException e) {
            if (!e.getMessage().contains("already exists")) {  // H2-specifikus error check
                throw e;
            }
        }
    }

    public List<Town> loadTowns() throws SQLException {
        var list = new ArrayList<Town>();
        try (PreparedStatement ps = conn.prepareStatement("""
            SELECT TOWN.id, name, lat, lng, COALESCE(ALPACA_LOAD.count, 0) AS cnt
            FROM TOWN LEFT JOIN ALPACA_LOAD ON TOWN.id = ALPACA_LOAD.town_id
            ORDER BY name
        """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Town(
                        rs.getLong("id"),
                        rs.getString("name"),
                        rs.getDouble("lat"),
                        rs.getDouble("lng"),
                        rs.getInt("cnt")
                ));
            }
        }
        return list;
    }

    public long addTown(String name, double lat, double lng, int alpacas) throws SQLException {
        conn.setAutoCommit(false);
        try (PreparedStatement psTown = conn.prepareStatement(
                "INSERT INTO TOWN(name, lat, lng) VALUES (?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {

            psTown.setString(1, name);
            psTown.setDouble(2, lat);
            psTown.setDouble(3, lng);
            psTown.executeUpdate();

            long id;
            try (ResultSet keys = psTown.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Nincs generált ID az új településhez!");
                }
                id = keys.getLong(1);
            }

            try (PreparedStatement psLoad = conn.prepareStatement(
                    "INSERT INTO ALPACA_LOAD(town_id, count) VALUES (?, ?)")) {
                psLoad.setLong(1, id);
                psLoad.setInt(2, alpacas);
                psLoad.executeUpdate();
            }

            conn.commit();
            return id;

        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }


    public boolean deleteTownByName(String name) throws SQLException {
        conn.setAutoCommit(false);
        try {
            Long id = null;
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM TOWN WHERE name = ?")) {
                ps.setString(1, name);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) id = rs.getLong(1);
            }
            if (id == null) return false;

            try (PreparedStatement ps1 = conn.prepareStatement("DELETE FROM ALPACA_LOAD WHERE town_id = ?")) {
                ps1.setLong(1, id);
                ps1.executeUpdate();
            }
            try (PreparedStatement ps2 = conn.prepareStatement("DELETE FROM TOWN WHERE id = ?")) {
                ps2.setLong(1, id);
                ps2.executeUpdate();
            }
            conn.commit();
            return true;
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    public boolean updateAlpacaCount(String name, int newCount) throws SQLException {
        Long id = null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM TOWN WHERE name = ?")) {
            ps.setString(1, name);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) id = rs.getLong(1);
        }
        if (id == null) return false;

        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE ALPACA_LOAD SET count = ? WHERE town_id = ?")) {
            ps.setInt(1, newCount);
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public void close() throws SQLException {
        if (conn != null) conn.close();
    }
}
