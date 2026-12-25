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

    private static final long OTHER_READER_ID = 2L;
    private static final long SESSION_ID = SESSION_ID;
    private static final long POST_ID = POST_ID;
    private static final long UNKNOWN_POST_ID = UNKNOWN_POST_ID;
    private static final int POST_WORD_COUNT = 400;
    private static final long PRIOR_HEARTBEAT_AGE_SECONDS = 3_600;
    private static final long HEARTBEAT_GAP_SECONDS = 12;
    private static final long RECENT_HEARTBEAT_AGE_SECONDS = 5;
    private static final int HEARTBEAT_SCROLL_PERCENT = 40;
    private static final int FULL_SCROLL_PERCENT = 100;
    private static final long REQUIRED_READING_SECONDS = 60L;
    private static final int HEARTBEAT_INTERVAL_SECONDS = 15;
    private static final long PENDING_CHECK_SECONDS_REMAINING = 18L;

    private static final Instant NOW = Instant.parse( "2026-09-10T09:00:00Z" );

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
        somebodyElse = User.builder().id( OTHER_READER_ID ).email( "c@d.com" ).displayName( "C" ).build();
    }


    private ReadingSession sessionOf( User owner, Instant lastHeartbeatAt ) {

        return ReadingSession.builder()
                .id( SESSION_ID )
                .reader( owner )
                .post( BlogPost.builder().id( POST_ID ).wordCount( POST_WORD_COUNT ).build() )
                .lastHeartbeatAt( lastHeartbeatAt )
                .build();
    }


    @Test
    @DisplayName( "opening an unknown post is a 404, and no session is created" )
    void openingAnUnknownPost() {

        when( blogPostRepository.existsById( UNKNOWN_POST_ID ) ).thenReturn( false );

        assertThatThrownBy( () -> readingService.open( reader, UNKNOWN_POST_ID ) )
                .isInstanceOf( NotFoundException.class );

        verify( readingSessionRepository, never() ).insertIfAbsent( anyLong(), anyLong(), any() );
    }


    @Test
    @DisplayName( "opening resumes the clock from the server's now, crediting nothing" )
    void openingResumesFromNow() {

        ReadingSession existing = sessionOf( reader, NOW.minusSeconds( PRIOR_HEARTBEAT_AGE_SECONDS ) );

        when( blogPostRepository.existsById( POST_ID ) ).thenReturn( true );
        when( readingSessionRepository.findByReaderAndPostForUpdate( 1L, POST_ID ) )
                .thenReturn( Optional.of( existing ) );
        when( readingSessionRepository.save( any( ReadingSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        ReadingResponse response = readingService.open( reader, POST_ID );

        verify( readingSessionRepository ).insertIfAbsent( 1L, POST_ID, NOW );
        assertThat( existing.getLastHeartbeatAt() ).isEqualTo( NOW );
        assertThat( response.getActiveSeconds() ).isZero();
        assertThat( response.getSecondsRequiredToComplete() ).isEqualTo( REQUIRED_READING_SECONDS );
        assertThat( response.getHeartbeatIntervalSeconds() ).isEqualTo( HEARTBEAT_INTERVAL_SECONDS );
    }


    @Test
    @DisplayName( "a heartbeat is credited against the server clock" )
    void heartbeatUsesTheServerClock() {

        ReadingSession session = sessionOf( reader, NOW.minusSeconds( HEARTBEAT_GAP_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( readingSessionRepository.save( any( ReadingSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        ReadingResponse response =
                readingService.heartbeat( reader, SESSION_ID, HeartbeatRequest.builder().scrollPercent( HEARTBEAT_SCROLL_PERCENT ).build() );

        assertThat( response.getActiveSeconds() ).isEqualTo( HEARTBEAT_GAP_SECONDS );
        assertThat( response.getMaxScrollPercent() ).isEqualTo( HEARTBEAT_SCROLL_PERCENT );
    }


    @Test
    @DisplayName( "another reader's session is reported missing, and is not touched" )
    void somebodyElsesSession() {

        ReadingSession theirs = sessionOf( somebodyElse, NOW.minusSeconds( HEARTBEAT_GAP_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( SESSION_ID ) ).thenReturn( Optional.of( theirs ) );

        assertThatThrownBy( () -> readingService.heartbeat(
                reader, SESSION_ID, HeartbeatRequest.builder().scrollPercent( FULL_SCROLL_PERCENT ).build() ) )
                .isInstanceOf( NotFoundException.class );

        assertThat( theirs.getActiveMillis() ).isZero();
        verify( readingSessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "answering a check that is not waiting is a 409, and nothing is saved" )
    void answeringAStaleCheck() {

        ReadingSession session = sessionOf( reader, NOW.minusSeconds( RECENT_HEARTBEAT_AGE_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( SESSION_ID ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> readingService.confirmEngagement(
                reader, SESSION_ID, EngagementRequest.builder().token( "stale" ).build() ) )
                .isInstanceOf( ConflictException.class );

        verify( readingSessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "a pending check is returned with the time left to answer it" )
    void reportsThePendingCheck() {

        ReadingSession session = sessionOf( reader, NOW.minusSeconds( RECENT_HEARTBEAT_AGE_SECONDS ) );
        session.setEngagementCheckToken( "token" );
        session.setEngagementCheckIssuedAt( NOW.minusSeconds( HEARTBEAT_GAP_SECONDS ) );

        when( readingSessionRepository.findByIdForUpdate( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( readingSessionRepository.save( any( ReadingSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        ReadingResponse response =
                readingService.heartbeat( reader, SESSION_ID, HeartbeatRequest.builder().build() );

        assertThat( response.getEngagementCheck().getToken() ).isEqualTo( "token" );
        assertThat( response.getEngagementCheck().getSecondsRemaining() ).isEqualTo( PENDING_CHECK_SECONDS_REMAINING );
        assertThat( response.getTimerPaused() ).isFalse();
    }
}
