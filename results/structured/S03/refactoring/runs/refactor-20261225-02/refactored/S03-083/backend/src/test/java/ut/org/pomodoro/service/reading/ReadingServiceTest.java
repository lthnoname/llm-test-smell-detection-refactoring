package ut.org.pomodoro.service.reading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.pomodoro.domain.blog.BlogPost;
import org.pomodoro.domain.blog.ReadingSession;
import org.pomodoro.domain.user.User;
import org.pomodoro.repository.blog.BlogPostRepository;
import org.pomodoro.repository.blog.ReadingSessionRepository;
import org.pomodoro.service.reading.EngagementRequest;
import org.pomodoro.service.reading.HeartbeatRequest;
import org.pomodoro.service.reading.ReadingResponse;
import org.pomodoro.service.reading.ReadingRules;
import org.pomodoro.service.reading.ReadingServiceImpl;
import org.pomodoro.service.reading.ReadingTimeTrackerImpl;
import org.pomodoro.service.shared.exception.ConflictException;
import org.pomodoro.service.shared.exception.NotFoundException;

/**
 * The service around the rules: ownership, missing rows, and the clock it stamps with. The tracker
 * is the real one - its rules are what the responses report - and only the repositories are mocked.
 *
 * @author EN - Sep 10, 2026
 */
@ExtendWith( MockitoExtension.class )
class ReadingServiceTest {

    private static final Instant NOW = Instant.parse( "2026-09-10T09:00:00Z" );
    private static final int READING_POST_WORD_COUNT = 400;
    private static final long TIME_AWAY_SECONDS = 3_600;
    private static final long HEARTBEAT_GAP_SECONDS = 12;
    private static final long REQUIRED_READING_SECONDS = 60L;
    private static final int HEARTBEAT_INTERVAL_SECONDS = 15;
    private static final int SCROLL_PERCENT = 40;
    private static final long CHECK_TIME_REMAINING_SECONDS = 18L;

    private static final ReadingRules RULES = new ReadingRules( 200, 0.5, 90, 10, 15, 10, 90, 30 );

    @Mock
    private BlogPostRepository blogPostRepository;

    @Mock
    private ReadingSessionRepository readingSessionRepository;

    private ReadingServiceImpl readingService;
    private User reader;
    private User somebodyElse;

    @BeforeEach
    void setUp() {

        readingService = new ReadingServiceImpl(
                blogPostRepository,
                readingSessionRepository,
                new ReadingTimeTrackerImpl( RULES ),
                RULES,
                Clock.fixed( NOW, ZoneOffset.UTC ) );

        reader = User.builder().id( 1L ).email( "a@b.com" ).displayName( "A" ).build();
        somebodyElse = User.builder().id( 2L ).email( "c@d.com" ).displayName( "C" ).build();
    }


    private ReadingSession sessionOf( User owner, Instant lastHeartbeatAt ) {

        return ReadingSession.builder()
                .id( 10L )
                .reader( owner )
                .post( BlogPost.builder().id( 5L ).wordCount( READING_POST_WORD_COUNT ).build() )
                .lastHeartbeatAt( lastHeartbeatAt )
                .build();
    }


    @Test
    @DisplayName( "opening an unknown post is a 404, and no session is created" )
    void openingAnUnknownPost() {

        when( blogPostRepository.existsById( 99L ) ).thenReturn( false );

        assertThatThrownBy( () -> readingService.open( reader, 99L ) )
                .isInstanceOf( NotFoundException.class );

        verify( readingSessionRepository, never() ).insertIfAbsent( anyLong(), anyLong(), any() );
    }


    @Test
    @DisplayName( "opening resumes the clock from the server's now, crediting nothing" )
    void openingResumesFromNow() {

        ReadingSession existing = sessionOf( reader, NOW.minusSeconds( TIME_AWAY_SECONDS ) );

        when( blogPostRepository.existsById( 5L ) ).thenReturn( true );
        when( readingSessionRepository.findByReaderAndPostForUpdate( 1L, 5L ) )
                .thenReturn( Optional.of( existing ) );
        when( readingSessionRepository.save( any( ReadingSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        ReadingResponse response = readingService.open( reader, 5L );

        verify( readingSessionRepository ).insertIfAbsent( 1L, 5L, NOW );
        assertThat( existing.getLastHeartbeatAt() ).isEqualTo( NOW );
        assertThat( response.getActiveSeconds() ).isZero();
        assertThat( response.getSecondsRequiredToComplete() ).isEqualTo( REQUIRED_READING_SECONDS );
        assertThat( response.getHeartbeatIntervalSeconds() ).isEqualTo( HEARTBEAT_INTERVAL_SECONDS );
    }


    @Test
    @DisplayName( "a heartbeat is credited against the server clock" )
    void heartbeatUsesTheServerClock() {

        ReadingSession session = sessionOf( reader, NOW.minusSeconds( HEARTBEAT_GAP_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( 10L ) ).thenReturn( Optional.of( session ) );
        when( readingSessionRepository.save( any( ReadingSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        ReadingResponse response =
                readingService.heartbeat( reader, 10L, HeartbeatRequest.builder().scrollPercent( SCROLL_PERCENT ).build() );

        assertThat( response.getActiveSeconds() ).isEqualTo( HEARTBEAT_GAP_SECONDS );
        assertThat( response.getMaxScrollPercent() ).isEqualTo( SCROLL_PERCENT );
    }


    @Test
    @DisplayName( "another reader's session is reported missing, and is not touched" )
    void somebodyElsesSession() {

        ReadingSession theirs = sessionOf( somebodyElse, NOW.minusSeconds( HEARTBEAT_GAP_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( 10L ) ).thenReturn( Optional.of( theirs ) );

        assertThatThrownBy( () -> readingService.heartbeat(
                reader, 10L, HeartbeatRequest.builder().scrollPercent( 100 ).build() ) )
                .isInstanceOf( NotFoundException.class );

        assertThat( theirs.getActiveMillis() ).isZero();
        verify( readingSessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "answering a check that is not waiting is a 409, and nothing is saved" )
    void answeringAStaleCheck() {

        ReadingSession session = sessionOf( reader, NOW.minusSeconds( 5 ) );

        when( readingSessionRepository.findByIdForUpdate( 10L ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> readingService.confirmEngagement(
                reader, 10L, EngagementRequest.builder().token( "stale" ).build() ) )
                .isInstanceOf( ConflictException.class );

        verify( readingSessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "a pending check is returned with the time left to answer it" )
    void reportsThePendingCheck() {

        ReadingSession session = sessionOf( reader, NOW.minusSeconds( 5 ) );
        session.setEngagementCheckToken( "token" );
        session.setEngagementCheckIssuedAt( NOW.minusSeconds( HEARTBEAT_GAP_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( 10L ) ).thenReturn( Optional.of( session ) );
        when( readingSessionRepository.save( any( ReadingSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        ReadingResponse response =
                readingService.heartbeat( reader, 10L, HeartbeatRequest.builder().build() );

        assertThat( response.getEngagementCheck().getToken() ).isEqualTo( "token" );
        assertThat( response.getEngagementCheck().getSecondsRemaining() ).isEqualTo( CHECK_TIME_REMAINING_SECONDS );
        assertThat( response.getTimerPaused() ).isFalse();
    }
}
