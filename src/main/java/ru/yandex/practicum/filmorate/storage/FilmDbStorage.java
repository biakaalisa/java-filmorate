package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.filmorate.enums.DirectorFilmsSortBy;
import ru.yandex.practicum.filmorate.model.Film;

import java.sql.Statement;
import java.util.stream.Collectors;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class FilmDbStorage implements FilmStorage {

    private final JdbcTemplate jdbcTemplate;
    private final FilmRowMapper filmRowMapper;
    private final FilmRelationStorage filmRelationStorage;
    private final FilmLikeStorage filmLikeStorage;

    private void fillFilmDetails(List<Film> films) {
        filmRelationStorage.fillRelations(films);
        filmLikeStorage.fillLikes(films);
    }


    @Transactional
    @Override
    public Film create(Film film) {
        String sql = """
                INSERT INTO films (name, description, release_date, duration, mpa_id)
                VALUES (?, ?, ?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            var ps = connection.prepareStatement(
                    sql,
                    Statement.RETURN_GENERATED_KEYS
            );

            ps.setString(1, film.getName());
            ps.setString(2, film.getDescription());
            ps.setObject(3, film.getReleaseDate());
            ps.setInt(4, film.getDuration());
            ps.setInt(5, film.getMpa().getId());

            return ps;
        }, keyHolder);

        if (keyHolder.getKey() == null) {
            throw new IllegalStateException("Не удалось получить id фильма");
        }

        film.setId(keyHolder.getKey().longValue());

        filmRelationStorage.saveRelations(film);

        fillFilmDetails(List.of(film));

        return film;
    }

    @Transactional
    @Override
    public Film update(Film film) {
        String sql = """
            UPDATE films
            SET name = ?,
                description = ?,
                release_date = ?,
                duration = ?,
                mpa_id = ?
            WHERE film_id = ?
            """;

        jdbcTemplate.update(
                sql,
                film.getName(),
                film.getDescription(),
                film.getReleaseDate(),
                film.getDuration(),
                film.getMpa().getId(),
                film.getId()
        );

        filmRelationStorage.updateRelations(film);

        fillFilmDetails(List.of(film));

        return film;
    }

    @Override
    public void delete(Long id) {
        jdbcTemplate.update("DELETE FROM films WHERE film_id = ?", id);
    }

    @Override
    public Optional<Film> findById(Long id) {
        String sql = """
            SELECT f.film_id,
                   f.name,
                   f.description,
                   f.release_date,
                   f.duration,
                   m.mpa_id,
                   m.name AS mpa_name
            FROM films f
            JOIN mpa m ON f.mpa_id = m.mpa_id
            WHERE f.film_id = ?
            """;

        List<Film> films = jdbcTemplate.query(
                sql,
                filmRowMapper,
                id
        );

        if (films.isEmpty()) {
            return Optional.empty();
        }

        fillFilmDetails(films);

        return Optional.of(films.get(0));
    }

    @Override
    public List<Film> findAll() {
        String sql = """
                SELECT f.film_id,
                       f.name,
                       f.description,
                       f.release_date,
                       f.duration,
                       m.mpa_id,
                       m.name AS mpa_name
                FROM films f
                JOIN mpa m ON f.mpa_id = m.mpa_id
                ORDER BY f.film_id
                """;

        List<Film> films = jdbcTemplate.query(sql, filmRowMapper);

        fillFilmDetails(films);

        return films;
    }

    @Override
    public void addLike(Long filmId, Long userId) {
        filmLikeStorage.addLike(filmId, userId);
    }

    @Override
    public void removeLike(Long filmId, Long userId) {
        filmLikeStorage.removeLike(filmId, userId);
    }

    @Override
    public List<Film> findPopular(int count) {
        return findPopular(count, null, null);
    }

    @Override
    public List<Film> findPopular(int count, Integer genreId, Integer year) {
        String sql = """
                SELECT f.film_id,
                f.name,
                f.description,
                f.release_date,
                f.duration,
                m.mpa_id,
                m.name AS mpa_name,
                COUNT(fl.user_id) AS likes_count
            FROM films f
            JOIN mpa m ON f.mpa_id = m.mpa_id
            LEFT JOIN film_likes fl ON f.film_id = fl.film_id
            WHERE (? IS NULL OR EXISTS (
                SELECT 1
                FROM film_genres fg
                WHERE fg.film_id = f.film_id
                  AND fg.genre_id = ?
            ))
              AND (? IS NULL OR EXTRACT(YEAR FROM f.release_date) = ?)
            GROUP BY f.film_id,
                     f.name,
                     f.description,
                     f.release_date,
                     f.duration,
                     m.mpa_id,
                     m.name
            ORDER BY likes_count DESC, f.film_id
            LIMIT ?
            """;

        List<Film> films = jdbcTemplate.query(
                sql,

                filmRowMapper,
                genreId, genreId,
                year, year,
                count
        );

        fillFilmDetails(films);

        return films;
    }

    @Override
    public List<Film> findByDirector(Integer directorId, DirectorFilmsSortBy sortBy) {

        String orderBy = switch (sortBy) {
            case YEAR -> "EXTRACT(YEAR FROM f.release_date) ASC, f.film_id ASC";
            case LIKES -> "likes_count DESC, f.film_id ASC";
        };

        String sql = """
                SELECT f.film_id,
                       f.name,
                       f.description,
                       f.release_date,
                       f.duration,
                       m.mpa_id,
                       m.name AS mpa_name,
                       COALESCE(l.likes_count, 0) AS likes_count
                FROM films f
                JOIN mpa m ON m.mpa_id = f.mpa_id
                JOIN film_directors fd ON fd.film_id = f.film_id
                LEFT JOIN (
                    SELECT film_id, COUNT(*) AS likes_count
                    FROM film_likes
                    GROUP BY film_id
                ) l ON l.film_id = f.film_id
                WHERE fd.director_id = ?
                ORDER BY %s
                """.formatted(orderBy);

        List<Film> films = jdbcTemplate.query(
                sql,
                filmRowMapper,
                directorId
        );

        fillFilmDetails(films);

        return films;
    }

    @Override
    public List<Film> findCommon(Long userId, Long friendId) {

        String sql = """
            SELECT f.film_id,
                   f.name,
                   f.description,
                   f.release_date,
                   f.duration,
                   m.mpa_id,
                   m.name AS mpa_name,
                   COUNT(fl.user_id) AS likes_count
            FROM films f
            JOIN mpa m ON f.mpa_id = m.mpa_id
            JOIN film_likes l1 ON f.film_id = l1.film_id AND l1.user_id = ?
            JOIN film_likes l2 ON f.film_id = l2.film_id AND l2.user_id = ?
            LEFT JOIN film_likes fl ON f.film_id = fl.film_id
            GROUP BY f.film_id, f.name, f.description, f.release_date,
                     f.duration, m.mpa_id, m.name
            ORDER BY likes_count DESC, f.film_id
            """;

        List<Film> films = jdbcTemplate.query(
                sql,
                filmRowMapper,
                userId,
                friendId
        );

        fillFilmDetails(films);

        return films;
    }

    @Override
    public List<Film> searchFilms(String query, List<String> searchBy) {
        boolean searchTitle = searchBy.contains("title");
        boolean searchDirector = searchBy.contains("director");

        String searchCondition;

        if (searchTitle && searchDirector) {
            searchCondition = """
                LOWER(f.name) LIKE ? ESCAPE '\\' OR EXISTS (
                    SELECT 1
                    FROM film_directors fd
                    JOIN directors d ON d.director_id = fd.director_id
                    WHERE fd.film_id = f.film_id
                      AND LOWER(d.name) LIKE ? ESCAPE '\\'
                )
                """;
        } else if (searchTitle) {
            searchCondition = "LOWER(f.name) LIKE ? ESCAPE '\\'";
        } else {
            searchCondition = """
                EXISTS (
                    SELECT 1
                    FROM film_directors fd
                    JOIN directors d ON d.director_id = fd.director_id
                    WHERE fd.film_id = f.film_id
                      AND LOWER(d.name) LIKE ? ESCAPE '\\'
                )
                """;
        }

        String sql = """
            SELECT f.film_id,
                   f.name,
                   f.description,
                   f.release_date,
                   f.duration,
                   m.mpa_id,
                   m.name AS mpa_name,
                   COUNT(fl.user_id) AS likes_count
            FROM films f
            JOIN mpa m ON f.mpa_id = m.mpa_id
            LEFT JOIN film_likes fl ON f.film_id = fl.film_id
            WHERE %s
            GROUP BY f.film_id,
                     f.name,
                     f.description,
                     f.release_date,
                     f.duration,
                     m.mpa_id,
                     m.name
            ORDER BY likes_count DESC, f.film_id ASC
            """.formatted(searchCondition);

        String escapedQuery = query.toLowerCase(java.util.Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");

        String searchQuery = "%" + escapedQuery + "%";

        List<Film> films;

        if (searchTitle && searchDirector) {
            films = jdbcTemplate.query(
                    sql,
                    filmRowMapper,
                    searchQuery,
                    searchQuery
            );
        } else {
            films = jdbcTemplate.query(
                    sql,
                    filmRowMapper,
                    searchQuery
            );
        }

        fillFilmDetails(films);

        return films;
    }

    @Override
    public boolean hasLike(Long filmId, Long userId) {
        return filmLikeStorage.hasLike(filmId, userId);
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

    @Override

    public Map<Long, List<Long>> findLikedFilmIdsByUserIds(
            List<Long> userIds
    ) {
        return filmLikeStorage.findLikedFilmIdsByUserIds(userIds);
    }

    @Override
    public List<Film> findByIds(Set<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }

        String placeholders = ids.stream()
                .map(id -> "?")
                .collect(Collectors.joining(", "));

        String sql = """
            SELECT f.film_id,
                   f.name,
                   f.description,
                   f.release_date,
                   f.duration,
                   m.mpa_id,
                   m.name AS mpa_name
            FROM films f
            JOIN mpa m ON f.mpa_id = m.mpa_id
            WHERE f.film_id IN (%s)
            ORDER BY f.film_id
            """.formatted(placeholders);

        List<Film> films = jdbcTemplate.query(
                sql,
                filmRowMapper,
                ids.toArray()
        );

        fillFilmDetails(films);

        return films;
    }
}
