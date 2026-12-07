package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.model.Film;

import java.util.*;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class FilmLikeStorage {

    private final JdbcTemplate jdbcTemplate;

    public void addLike(Long filmId, Long userId) {
        String sql = """
                INSERT INTO film_likes (film_id, user_id)
                SELECT ?, ?
                WHERE NOT EXISTS (
                    SELECT 1
                    FROM film_likes
                    WHERE film_id = ? AND user_id = ?
                )
                """;

        jdbcTemplate.update(
                sql,
                filmId,
                userId,
                filmId,
                userId
        );
    }

    public void removeLike(Long filmId, Long userId) {
        String sql = """
                DELETE FROM film_likes
                WHERE film_id = ? AND user_id = ?
                """;

        jdbcTemplate.update(sql, filmId, userId);
    }

    public boolean hasLike(Long filmId, Long userId) {
        String sql = """
                SELECT COUNT(*)
                FROM film_likes
                WHERE film_id = ? AND user_id = ?
                """;

        Integer count = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                filmId,
                userId
        );

        return count != null && count > 0;
    }

    public void fillLikes(List<Film> films) {
        if (films.isEmpty()) {
            return;
        }

        List<Long> filmIds = films.stream()
                .map(Film::getId)
                .toList();

        Map<Long, Set<Long>> likesByFilmId =
                findLikesByFilmIds(filmIds);

        for (Film film : films) {
            film.setLikes(
                    likesByFilmId.getOrDefault(
                            film.getId(),
                            new HashSet<>()
                    )
            );
        }
    }

    private Map<Long, Set<Long>> findLikesByFilmIds(
            List<Long> filmIds
    ) {
        if (filmIds.isEmpty()) {
            return Map.of();
        }

        String placeholders = filmIds.stream()
                .map(id -> "?")
                .collect(Collectors.joining(", "));

        String sql = """
                SELECT film_id, user_id
                FROM film_likes
                WHERE film_id IN (%s)
                """.formatted(placeholders);

        Map<Long, Set<Long>> result = new HashMap<>();

        jdbcTemplate.query(
                sql,
                rs -> {
                    Long filmId = rs.getLong("film_id");
                    Long userId = rs.getLong("user_id");

                    result.computeIfAbsent(
                            filmId,
                            key -> new HashSet<>()
                    ).add(userId);
                },
                filmIds.toArray()
        );

        return result;
    }

    public List<Long> findLikedFilmIds(Long userId) {
        String sql = """
            SELECT film_id
            FROM film_likes
            WHERE user_id = ?
            ORDER BY film_id
            """;

        return jdbcTemplate.queryForList(
                sql,
                Long.class,
                userId
        );
    }

    public Map<Long, List<Long>> findLikedFilmIdsByUserIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }

        String placeholders = userIds.stream()
                .map(id -> "?")
                .collect(Collectors.joining(", "));

        String sql = """
                SELECT user_id, film_id
                FROM film_likes
                WHERE user_id IN (%s)
                ORDER BY user_id, film_id
                """.formatted(placeholders);

        Map<Long, List<Long>> result = new HashMap<>();
        jdbcTemplate.query(sql, rs -> {
            Long userId = rs.getLong("user_id");
            Long filmId = rs.getLong("film_id");
            result.computeIfAbsent(userId, key -> new ArrayList<>()).add(filmId);
        }, userIds.toArray());

        return result;
    }
}
