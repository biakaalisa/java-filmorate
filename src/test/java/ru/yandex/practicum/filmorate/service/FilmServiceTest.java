package ru.yandex.practicum.filmorate.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.yandex.practicum.filmorate.model.*;
import ru.yandex.practicum.filmorate.storage.EventStorage;
import ru.yandex.practicum.filmorate.storage.FilmStorage;
import ru.yandex.practicum.filmorate.storage.UserStorage;
import ru.yandex.practicum.filmorate.storage.director.DirectorDbStorage;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FilmServiceTest {

    private FilmStorage filmStorage;
    private UserStorage userStorage;
    private EventStorage eventStorage;
    private FilmService filmService;

    private static final Long FILM_ID = 1L;
    private static final Long USER_ID = 2L;

    @BeforeEach
    void setUp() {
        filmStorage = mock(FilmStorage.class);
        userStorage = mock(UserStorage.class);
        eventStorage = mock(EventStorage.class);

        filmService = new FilmService(
                eventStorage,
                filmStorage,
                userStorage,
                mock(DirectorService.class),
                mock(DirectorDbStorage.class),
                mock(GenreService.class),
                mock(MpaService.class)
        );

        Film film = new Film();
        film.setId(FILM_ID);

        User user = new User();
        user.setId(USER_ID);

        when(filmStorage.findById(FILM_ID))
                .thenReturn(Optional.of(film));

        when(userStorage.findById(USER_ID))
                .thenReturn(Optional.of(user));
    }

    @Test
    void shouldCreateEventWhenAddingLike() {
        when(filmStorage.hasLike(FILM_ID, USER_ID))
                .thenReturn(false);

        filmService.addLike(FILM_ID, USER_ID);

        verify(filmStorage).addLike(FILM_ID, USER_ID);

        ArgumentCaptor<Event> captor =
                ArgumentCaptor.forClass(Event.class);

        verify(eventStorage).addEvent(captor.capture());

        Event event = captor.getValue();

        assertEquals(USER_ID, event.getUserId());
        assertEquals(FILM_ID, event.getEntityId());
        assertEquals(EventType.LIKE, event.getEventType());
        assertEquals(Operation.ADD, event.getOperation());
    }

    @Test
    void shouldNotCreateDuplicateLikeEvent() {
        when(filmStorage.hasLike(FILM_ID, USER_ID))
                .thenReturn(false, true);

        filmService.addLike(FILM_ID, USER_ID);
        filmService.addLike(FILM_ID, USER_ID);

        verify(filmStorage, times(1))
                .addLike(FILM_ID, USER_ID);

        verify(eventStorage, times(1))
                .addEvent(any(Event.class));
    }

    @Test
    void shouldCreateEventWhenRemovingLike() {
        when(filmStorage.hasLike(FILM_ID, USER_ID))
                .thenReturn(true);

        filmService.removeLike(FILM_ID, USER_ID);

        verify(filmStorage).removeLike(FILM_ID, USER_ID);

        ArgumentCaptor<Event> captor =
                ArgumentCaptor.forClass(Event.class);

        verify(eventStorage).addEvent(captor.capture());

        Event event = captor.getValue();

        assertEquals(USER_ID, event.getUserId());
        assertEquals(FILM_ID, event.getEntityId());
        assertEquals(EventType.LIKE, event.getEventType());
        assertEquals(Operation.REMOVE, event.getOperation());
    }

    @Test
    void shouldNotCreateEventWhenRemovingNonexistentLike() {
        when(filmStorage.hasLike(FILM_ID, USER_ID))
                .thenReturn(false);

        filmService.removeLike(FILM_ID, USER_ID);

        verify(filmStorage, never())
                .removeLike(FILM_ID, USER_ID);

        verify(eventStorage, never())
                .addEvent(any(Event.class));
    }
}