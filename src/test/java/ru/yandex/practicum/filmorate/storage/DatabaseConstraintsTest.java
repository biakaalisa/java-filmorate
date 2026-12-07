package ru.yandex.practicum.filmorate.storage;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

@JdbcTest
@AutoConfigureTestDatabase
class DatabaseConstraintsTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRejectNegativeDuration() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertFilm(-120, 1)
        );
    }

    @Test
    void shouldRejectZeroDuration() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertFilm(0, 1)
        );
    }

    @Test
    void shouldRejectNullMpa() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertFilm(120, null)
        );
    }

    @Test
    void shouldRejectNonexistentMpa() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertFilm(120, 999)
        );
    }

    @Test
    void shouldAcceptValidFilm() {
        assertEquals(1, insertFilm(120, 1));

        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM films
                WHERE name = 'Test Film'
                """, Integer.class);

        assertEquals(1, count);
    }

    private int insertFilm(int duration, Integer mpaId) {
        return jdbcTemplate.update("""
                INSERT INTO films (
                    name,
                    description,
                    release_date,
                    duration,
                    mpa_id
                )
                VALUES (?, ?, ?, ?, ?)
                """,
                "Test Film",
                "Test description",
                java.sql.Date.valueOf("2020-01-01"),
                duration,
                mpaId
        );
    }
}
