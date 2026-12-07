package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.model.Director;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.Genre;

import java.util.*;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class FilmRelationStorage {

    private static final String FILM_ID_COLUMN = "film_id";

    private final JdbcTemplate jdbcTemplate;

    public void saveRelations(Film film) {
        saveGenres(film);
        saveDirectors(film);
    }

    public void updateRelations(Film film) {
        jdbcTemplate.update(
                "DELETE FROM film_genres WHERE film_id = ?",
                film.getId()
        );

        jdbcTemplate.update(
                "DELETE FROM film_directors WHERE film_id = ?",
                film.getId()
        );

        saveRelations(film);
    }

    public void fillRelations(List<Film> films) {
        fillGenres(films);
        fillDirectors(films);
    }

    private void saveGenres(Film film) {
        if (film.getGenres() == null || film.getGenres().isEmpty()) {
            return;
        }

        String sql = """
                INSERT INTO film_genres (film_id, genre_id)
                VALUES (?, ?)
                """;

        List<Object[]> batchArgs = film.getGenres().stream()
                .filter(genre -> genre != null && genre.getId() != null)
                .map(Genre::getId)
                .distinct()
                .map(genreId -> new Object[]{
                        film.getId(),
                        genreId
                })
                .toList();

        if (!batchArgs.isEmpty()) {
            jdbcTemplate.batchUpdate(sql, batchArgs);
        }
    }

    private void saveDirectors(Film film) {
        if (film.getDirectors() == null || film.getDirectors().isEmpty()) {
            return;
        }

        String sql = """
                INSERT INTO film_directors (film_id, director_id)
                VALUES (?, ?)
                """;

        List<Object[]> batchArgs = film.getDirectors().stream()
                .filter(director ->
                        director != null && director.getId() != null)
                .map(Director::getId)
                .distinct()
                .map(directorId -> new Object[]{
                        film.getId(),
                        directorId
                })
                .toList();

        if (!batchArgs.isEmpty()) {
            jdbcTemplate.batchUpdate(sql, batchArgs);
        }
    }

    private void fillGenres(List<Film> films) {
        if (films.isEmpty()) {
            return;
        }

        List<Long> filmIds = films.stream()
                .map(Film::getId)
                .toList();

        Map<Long, List<Genre>> genresByFilmId =
                findGenresByFilmIds(filmIds);

        for (Film film : films) {
            film.setGenres(
                    genresByFilmId.getOrDefault(
                            film.getId(), List.of()
                    )
            );
        }
    }

    private void fillDirectors(List<Film> films) {
        if (films.isEmpty()) {
            return;
        }

        List<Long> filmIds = films.stream()
                .map(Film::getId)
                .toList();

        Map<Long, List<Director>> directorsByFilmId =
                findDirectorsByFilmIds(filmIds);

        for (Film film : films) {
            film.setDirectors(
                    directorsByFilmId.getOrDefault(
                            film.getId(), List.of()
                    )
            );
        }
    }

    private Map<Long, List<Genre>> findGenresByFilmIds(
            List<Long> filmIds
    ) {
        if (filmIds.isEmpty()) {
            return Map.of();
        }

        String placeholders = filmIds.stream()
                .map(id -> "?")
                .collect(Collectors.joining(", "));

        String sql = """
                SELECT fg.film_id,
                       g.genre_id,
                       g.name
                FROM film_genres fg
                JOIN genres g ON fg.genre_id = g.genre_id
                WHERE fg.film_id IN (%s)
                ORDER BY fg.film_id, g.genre_id
                """.formatted(placeholders);

        Map<Long, List<Genre>> result = new HashMap<>();

        jdbcTemplate.query(
                sql,
                rs -> {
                    Long filmId = rs.getLong(FILM_ID_COLUMN);

                    Genre genre = new Genre();
                    genre.setId(rs.getInt("genre_id"));
                    genre.setName(rs.getString("name"));

                    result.computeIfAbsent(
                            filmId,
                            key -> new ArrayList<>()
                    ).add(genre);
                },
                filmIds.toArray()
        );

        return result;
    }

    private Map<Long, List<Director>> findDirectorsByFilmIds(
            List<Long> filmIds
    ) {
        if (filmIds.isEmpty()) {
            return Map.of();
        }

        String placeholders = filmIds.stream()
                .map(id -> "?")
                .collect(Collectors.joining(", "));

        String sql = """
                SELECT fd.film_id,
                       d.director_id,
                       d.name
                FROM film_directors fd
                JOIN directors d ON fd.director_id = d.director_id
                WHERE fd.film_id IN (%s)
                ORDER BY fd.film_id, d.director_id
                """.formatted(placeholders);

        Map<Long, List<Director>> result = new HashMap<>();

        jdbcTemplate.query(
                sql,
                rs -> {
                    Long filmId = rs.getLong(FILM_ID_COLUMN);

                    Director director = new Director();
                    director.setId(rs.getInt("director_id"));
                    director.setName(rs.getString("name"));

                    result.computeIfAbsent(
                            filmId,
                            key -> new ArrayList<>()
                    ).add(director);
                },
                filmIds.toArray()
        );

        return result;
    }
}
