package com.se113.movie_ticket_ms.modules.catalog;

import com.se113.movie_ticket_ms.modules.catalog.application.AdminMovies;
import com.se113.movie_ticket_ms.modules.catalog.infrastructure.AdminMovieRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminMoviesTests {
    private static final int MOVIE_DURATION_MINUTES = 120;
    private static final int PAGE_SIZE = 25;
    private static final long MATCHING_MOVIE_COUNT = 30L;
    private static final int EXCESSIVE_PAGE_SIZE = 101;
    final AdminMovieRepository repository = mock(AdminMovieRepository.class);
    final com.se113.movie_ticket_ms.modules.scheduling.application.MovieSchedules schedules = mock(com.se113.movie_ticket_ms.modules.scheduling.application.MovieSchedules.class);
    final AdminMovies movies = new AdminMovies(repository, schedules);
    AdminMovies.Create input(String slug, String duration, String poster, List<String> genres) {
        return new AdminMovies.Create(" Movie ", slug, " Description ", new BigDecimal(duration), " T13 ", poster, null, genres);
    }
    @Test void createsMovieUsingNormalizedFieldsAndOneLinkPerGenre() {
        UUID id = UUID.randomUUID();
        var stored = new AdminMovies.Movie(id, "Movie", "movie", "Description", MOVIE_DURATION_MINUTES, "T13", "https://cinema.example.test/poster.jpg", null, "ACTIVE", Instant.EPOCH, List.of("Drama"));
        when(repository.insert(anyString(), anyString(), anyString(), anyInt(), anyString(), anyString(), any())).thenReturn(id);
        when(repository.find(id)).thenReturn(Optional.of(stored));
        assertEquals(stored, movies.create(input("movie", "120", stored.posterUrl(), List.of(" Drama ", "drama", "Drama"))));
        verify(repository).insert("Movie", "movie", "Description", MOVIE_DURATION_MINUTES, "T13", stored.posterUrl(), null);
        verify(repository).attachGenre(id, new AdminMovies.Genre("Drama", "drama"));
    }
    @ParameterizedTest @ValueSource(strings = {"0", "-1", "1.5", "2147483648"})
    void invalidDurationDoesNotWrite(String duration) {
        assertThrows(AdminMovies.InvalidMovie.class, () -> movies.create(input("movie", duration, "https://example.test/poster.jpg", List.of("Drama"))));
        verifyNoInteractions(repository);
    }
    @ParameterizedTest @ValueSource(strings = {"javascript:alert(1)", "file:///tmp/poster.jpg", "https://name:secret@example.test/poster.jpg", "not-a-url"})
    void invalidPosterDoesNotWrite(String poster) {
        assertThrows(AdminMovies.InvalidMovie.class, () -> movies.create(input("movie", "120", poster, List.of("Drama"))));
        verifyNoInteractions(repository);
    }
    @Test void missingGenresOrInvalidSlugDoesNotWrite() {
        assertThrows(AdminMovies.InvalidMovie.class, () -> movies.create(input("movie", "120", "https://example.test/poster.jpg", List.of())));
        assertThrows(AdminMovies.InvalidMovie.class, () -> movies.create(input("Bad Slug", "120", "https://example.test/poster.jpg", List.of("Drama"))));
        verifyNoInteractions(repository);
    }
    @Test void listsAllStatusesWithBoundedServerSearch() {
        when(repository.list("movie", PAGE_SIZE, PAGE_SIZE)).thenReturn(List.of());
        when(repository.count("movie")).thenReturn(MATCHING_MOVIE_COUNT);
        assertEquals(MATCHING_MOVIE_COUNT, movies.list(1, PAGE_SIZE, " Movie ").total());
        verify(repository).list("movie", PAGE_SIZE, PAGE_SIZE);
        assertThrows(AdminMovies.InvalidMovie.class, () -> movies.list(-1, PAGE_SIZE, ""));
        assertThrows(AdminMovies.InvalidMovie.class, () -> movies.list(0, EXCESSIVE_PAGE_SIZE, ""));
    }
}
