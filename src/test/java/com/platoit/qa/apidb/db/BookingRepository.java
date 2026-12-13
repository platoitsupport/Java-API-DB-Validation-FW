package com.platoit.qa.apidb.db;

import com.platoit.qa.apidb.config.FrameworkConfig;
import com.platoit.qa.apidb.model.BookingRow;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public final class BookingRepository implements AutoCloseable {

    private final HikariDataSource dataSource;

    public BookingRepository(FrameworkConfig config) {
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(config.jdbcUrl());
        hikariConfig.setUsername(config.databaseUsername());
        hikariConfig.setPassword(config.databasePassword());
        hikariConfig.setMaximumPoolSize(2);
        hikariConfig.setMinimumIdle(0);
        hikariConfig.setConnectionTimeout(5_000);
        hikariConfig.setPoolName("rbp-h2-test-pool");
        dataSource = new HikariDataSource(hikariConfig);
    }

    public void verifyReady() throws SQLException {
        String sql = "SELECT COUNT(*) FROM BOOKINGS";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            if (!result.next()) {
                throw new SQLException("The H2 BOOKINGS table did not return a result.");
            }
        }
    }

    public Optional<BookingRow> findById(int bookingId) throws SQLException {
        String sql = """
                SELECT bookingid, roomid, firstname, lastname, depositpaid, checkin, checkout
                FROM BOOKINGS
                WHERE bookingid = ?
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, bookingId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new BookingRow(
                        result.getInt("bookingid"),
                        result.getInt("roomid"),
                        result.getString("firstname"),
                        result.getString("lastname"),
                        result.getBoolean("depositpaid"),
                        result.getDate("checkin").toLocalDate(),
                        result.getDate("checkout").toLocalDate()
                ));
            }
        }
    }

    public int countByLastName(String lastName) throws SQLException {
        String sql = "SELECT COUNT(*) FROM BOOKINGS WHERE lastname = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, lastName);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    public void deleteById(int bookingId) throws SQLException {
        String sql = "DELETE FROM BOOKINGS WHERE bookingid = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, bookingId);
            statement.executeUpdate();
        }
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
