package ru.yandex.practicum.filmorate.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ru.yandex.practicum.filmorate.model.Event;
import ru.yandex.practicum.filmorate.model.Review;
import ru.yandex.practicum.filmorate.storage.EventStorage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:transaction_test;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always"
})
class TransactionIntegrationTest {

    @Autowired
    private FilmService filmService;

    @Autowired
    private UserService userService;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private EventStorage eventStorage;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM events");
        jdbcTemplate.update("DELETE FROM reviews");
        jdbcTemplate.update("DELETE FROM film_likes");
        jdbcTemplate.update("DELETE FROM friends");
        jdbcTemplate.update("DELETE FROM films");
        jdbcTemplate.update("DELETE FROM users");

        jdbcTemplate.update("""
                INSERT INTO users
                    (user_id, email, login, name, birthday)
                VALUES
                    (1, 'first@test.com', 'first', 'First', '2000-01-01'),
                    (2, 'second@test.com', 'second', 'Second', '2000-01-01')
                """);

        jdbcTemplate.update("""
                INSERT INTO films
                    (film_id, name, description, release_date, duration, mpa_id)
                VALUES
                    (1, 'Test Film', 'Description', '2020-01-01', 120, 1)
                """);

        when(eventStorage.addEvent(any(Event.class)))
                .thenThrow(new IllegalStateException(
                        "Ошибка сохранения события"
                ));
    }

    @Test
    void shouldRollbackLikeWhenEventCreationFails() {
        assertThrows(IllegalStateException.class,
                () -> filmService.addLike(1L, 2L));

        verify(eventStorage).addEvent(any(Event.class));

        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM film_likes
                WHERE film_id = 1 AND user_id = 2
                """, Integer.class);

        assertEquals(0, count);
    }

    @Test
    void shouldRollbackFriendshipWhenEventCreationFails() {
        assertThrows(IllegalStateException.class,
                () -> userService.addFriend(1L, 2L));

        verify(eventStorage).addEvent(any(Event.class));

        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM friends
                WHERE user_id = 1 AND friend_id = 2
                """, Integer.class);

        assertEquals(0, count);
    }

    @Test
    void shouldRollbackReviewWhenEventCreationFails() {
        Review review = new Review();
        review.setContent("Хороший фильм");
        review.setIsPositive(true);
        review.setUserId(1L);
        review.setFilmId(1L);

        assertThrows(IllegalStateException.class,
                () -> reviewService.create(review));

        verify(eventStorage).addEvent(any(Event.class));

        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM reviews
                WHERE user_id = 1 AND film_id = 1
                """, Integer.class);

        assertEquals(0, count);
    }
}