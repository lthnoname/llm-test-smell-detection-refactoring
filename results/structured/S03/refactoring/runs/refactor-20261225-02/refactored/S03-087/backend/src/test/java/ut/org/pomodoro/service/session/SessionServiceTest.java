package ut.org.pomodoro.service.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.pomodoro.domain.session.PomodoroSession;
import org.pomodoro.domain.session.SessionStatus;
import org.pomodoro.domain.session.SessionType;
import org.pomodoro.domain.user.User;
import org.pomodoro.repository.session.SessionRepository;
import org.pomodoro.service.session.SessionResponse;
import org.pomodoro.service.session.SessionServiceImpl;
import org.pomodoro.service.session.StartSessionRequest;
import org.pomodoro.service.session.StartSessionRequestValidator;
import org.pomodoro.service.shared.exception.ConflictException;
import org.pomodoro.service.shared.exception.NotFoundException;

/**
 * The service in isolation, with a frozen clock.
 *
 * A fixed Clock is the whole point of injecting one: it turns "the server sets the timestamps"
 * from an intention into an assertion, because the expected startedAt is a value the test knows.
 *
 * @author EN - Sep 8, 2026
 */
@ExtendWith( MockitoExtension.class )
class SessionServiceTest {

    private static final Instant NOW = Instant.parse( "2026-09-08T09:00:00Z" );
    private static final long OTHER_USER_ID = 2L;
    private static final long SESSION_ID = SESSION_ID;
    private static final long UNKNOWN_SESSION_ID = UNKNOWN_SESSION_ID;
    private static final int WORK_DURATION_SECONDS = 1500;
    private static final int SHORT_BREAK_SECONDS = 300;
    private static final long FULL_WORK_SECONDS = 1500L;
    private static final long WORK_AFTER_FIVE_MINUTE_PAUSE_SECONDS = 1200L;
    private static final int TEN_MINUTE_PAUSE_SECONDS = 600;
    private static final long WORK_AFTER_TEN_MINUTE_PAUSE_SECONDS = 900L;
    private static final Duration WORK_DURATION = Duration.ofMinutes( 25 );
    private static final Duration FIVE_MINUTES = FIVE_MINUTES;
    private static final Duration TEN_MINUTES = TEN_MINUTES;
    private static final Duration THREE_MINUTES = THREE_MINUTES;
    private static final Duration FIRST_PAUSE_START_OFFSET = FIRST_PAUSE_START_OFFSET;
    private static final Duration FIRST_PAUSE_END_OFFSET = FIRST_PAUSE_END_OFFSET;
    private static final Duration SECOND_PAUSE_START_OFFSET = SECOND_PAUSE_START_OFFSET;
    private static final Duration SECOND_PAUSE_END_OFFSET = SECOND_PAUSE_END_OFFSET;
    private static final int FIVE_MINUTE_PAUSE_SECONDS = 300;

    @Mock
    private SessionRepository sessionRepository;

    @Mock
    private StartSessionRequestValidator startSessionRequestValidator;

    private SessionServiceImpl sessionService;
    private User user;
    private User otherUser;

    @BeforeEach
    void setUp() {

        sessionService = new SessionServiceImpl(
                sessionRepository,
                startSessionRequestValidator,
                Clock.fixed( NOW, ZoneOffset.UTC ) );

        user = User.builder().id( 1L ).email( "a@b.com" ).displayName( "A" ).build();
        otherUser = User.builder().id( OTHER_USER_ID ).email( "c@d.com" ).displayName( "C" ).build();
    }


    private PomodoroSession runningSession( User owner, Long id ) {

        return PomodoroSession.builder()
                .id( id )
                .user( owner )
                .type( SessionType.WORK )
                .status( SessionStatus.ACTIVE )
                .plannedDurationSeconds( WORK_DURATION_SECONDS )
                .startedAt( NOW.minus( WORK_DURATION ) )
                .build();
    }


    @Test
    @DisplayName( "start stamps startedAt from the server clock, not from the request" )
    void startStampsTheServerTime() {

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.empty() );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.WORK )
                        .plannedDurationSeconds( WORK_DURATION_SECONDS )
                        .build() );

        assertThat( response.getStartedAt() ).isEqualTo( NOW );
        assertThat( response.getStatus() ).isEqualTo( SessionStatus.ACTIVE );
        assertThat( response.getEndedAt() ).isNull();
        assertThat( response.getElapsedSeconds() ).isNull();
    }


    @Test
    @DisplayName( "start validates the duration before it touches the database" )
    void startValidatesFirst() {

        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.WORK )
                        .plannedDurationSeconds( WORK_DURATION_SECONDS )
                        .build() );

        verify( startSessionRequestValidator ).validate( WORK_DURATION_SECONDS );
    }


    @Test
    @DisplayName( "a second timer is a 409, and nothing is saved" )
    void refusesASecondActiveSession() {

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.of( runningSession( user, SESSION_ID ) ) );

        assertThatThrownBy( () -> sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.WORK )
                        .plannedDurationSeconds( WORK_DURATION_SECONDS )
                        .build() ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already running" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "complete stamps endedAt and elapsed is the difference the server measured" )
    void completeStampsTheEnd() {

        PomodoroSession session = runningSession( user, SESSION_ID );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.complete( user, SESSION_ID );

        assertThat( response.getStatus() ).isEqualTo( SessionStatus.COMPLETED );
        assertThat( response.getEndedAt() ).isEqualTo( NOW );
        assertThat( response.getElapsedSeconds() ).isEqualTo( FULL_WORK_SECONDS );
    }


    @Test
    @DisplayName( "abandon closes the session too, with the other status" )
    void abandonStampsTheEnd() {

        PomodoroSession session = runningSession( user, SESSION_ID );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.abandon( user, SESSION_ID );

        assertThat( response.getStatus() ).isEqualTo( SessionStatus.ABANDONED );
        assertThat( response.getEndedAt() ).isEqualTo( NOW );
    }


    @Test
    @DisplayName( "finishing an already finished session is a 409, and does not move endedAt" )
    void refusesToFinishTwice() {

        PomodoroSession session = runningSession( user, SESSION_ID );
        Instant firstEnd = NOW.minus( Duration.ofMinutes( 1 ) );
        session.finish( SessionStatus.COMPLETED, firstEnd );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> sessionService.complete( user, SESSION_ID ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already been completed" );

        assertThat( session.getEndedAt() ).isEqualTo( firstEnd );
        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "another user's session is reported missing, not forbidden" )
    void doesNotLeakSomebodyElsesSession() {

        when( sessionRepository.findById( SESSION_ID ) )
                .thenReturn( Optional.of( runningSession( otherUser, SESSION_ID ) ) );

        assertThatThrownBy( () -> sessionService.complete( user, SESSION_ID ) )
                .isInstanceOf( NotFoundException.class );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "an id that does not exist is a 404" )
    void unknownSessionIsNotFound() {

        when( sessionRepository.findById( UNKNOWN_SESSION_ID ) ).thenReturn( Optional.empty() );

        assertThatThrownBy( () -> sessionService.complete( user, UNKNOWN_SESSION_ID ) )
                .isInstanceOf( NotFoundException.class );
    }


    @Test
    @DisplayName( "the saved row carries the requested type and planned duration" )
    void persistsWhatWasAskedFor() {

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.empty() );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.SHORT_BREAK )
                        .plannedDurationSeconds( SHORT_BREAK_SECONDS )
                        .build() );

        ArgumentCaptor<PomodoroSession> captor =
                ArgumentCaptor.forClass( PomodoroSession.class );
        verify( sessionRepository ).save( captor.capture() );

        PomodoroSession saved = captor.getValue();
        assertThat( saved.getType() ).isEqualTo( SessionType.SHORT_BREAK );
        assertThat( saved.getPlannedDurationSeconds() ).isEqualTo( SHORT_BREAK_SECONDS );
        assertThat( saved.getUser() ).isEqualTo( user );
    }


    @Test
    @DisplayName( "pause stamps when the pause began and banks nothing yet" )
    void pauseStampsTheServerTime() {

        PomodoroSession session = runningSession( user, SESSION_ID );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.pause( user, SESSION_ID );

        assertThat( response.getStatus() ).isEqualTo( SessionStatus.PAUSED );
        assertThat( response.getPausedAt() ).isEqualTo( NOW );
        assertThat( response.getAccumulatedPausedSeconds() ).isZero();
        assertThat( response.getEndedAt() ).isNull();
    }


    /**
     * The point of the whole feature: a pause has to come off the focus total, and it has to do so
     * using two instants the server wrote.
     */
    @Test
    @DisplayName( "resume banks the pause, and the paused time is not counted as focus" )
    void resumeBanksThePause() {

        PomodoroSession session = runningSession( user, SESSION_ID );
        session.pause( NOW.minus( FIVE_MINUTES ) );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse resumed = sessionService.resume( user, SESSION_ID );

        assertThat( resumed.getStatus() ).isEqualTo( SessionStatus.ACTIVE );
        assertThat( resumed.getPausedAt() ).isNull();
        assertThat( resumed.getAccumulatedPausedSeconds() ).isEqualTo( FIVE_MINUTE_PAUSE_SECONDS );

        SessionResponse completed = sessionService.complete( user, SESSION_ID );

        // Started 25 minutes ago, 5 of them paused.
        assertThat( completed.getElapsedSeconds() ).isEqualTo( WORK_AFTER_FIVE_MINUTE_PAUSE_SECONDS );
    }


    @Test
    @DisplayName( "completing straight from a pause still banks that pause" )
    void completingFromAPauseBanksIt() {

        PomodoroSession session = runningSession( user, SESSION_ID );
        session.pause( NOW.minus( TEN_MINUTES ) );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.complete( user, SESSION_ID );

        assertThat( response.getStatus() ).isEqualTo( SessionStatus.COMPLETED );
        assertThat( response.getPausedAt() ).isNull();
        assertThat( response.getAccumulatedPausedSeconds() ).isEqualTo( TEN_MINUTE_PAUSE_SECONDS );
        assertThat( response.getElapsedSeconds() ).isEqualTo( WORK_AFTER_TEN_MINUTE_PAUSE_SECONDS );
    }


    @Test
    @DisplayName( "pauses accumulate across several stops" )
    void pausesAccumulate() {

        PomodoroSession session = runningSession( user, SESSION_ID );
        session.pause( NOW.minus( FIRST_PAUSE_START_OFFSET ) );
        session.resume( NOW.minus( FIRST_PAUSE_END_OFFSET ) );
        session.pause( NOW.minus( SECOND_PAUSE_START_OFFSET ) );
        session.resume( NOW.minus( SECOND_PAUSE_END_OFFSET ) );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.complete( user, SESSION_ID );

        // Two pauses, of 2 and 3 minutes, inside a 25 minute session.
        assertThat( response.getAccumulatedPausedSeconds() ).isEqualTo( FIVE_MINUTE_PAUSE_SECONDS );
        assertThat( response.getElapsedSeconds() ).isEqualTo( WORK_AFTER_FIVE_MINUTE_PAUSE_SECONDS );
    }


    @Test
    @DisplayName( "pausing twice is a 409, and does not move the pause start" )
    void refusesToPauseTwice() {

        PomodoroSession session = runningSession( user, SESSION_ID );
        Instant firstPause = NOW.minus( THREE_MINUTES );
        session.pause( firstPause );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> sessionService.pause( user, SESSION_ID ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already paused" );

        assertThat( session.getPausedAt() ).isEqualTo( firstPause );
        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "resuming a session that was never paused is a 409" )
    void refusesToResumeARunningSession() {

        when( sessionRepository.findById( SESSION_ID ) )
                .thenReturn( Optional.of( runningSession( user, SESSION_ID ) ) );

        assertThatThrownBy( () -> sessionService.resume( user, SESSION_ID ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already running" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "a finished session can no longer be paused" )
    void refusesToPauseAFinishedSession() {

        PomodoroSession session = runningSession( user, SESSION_ID );
        session.finish( SessionStatus.COMPLETED, NOW );

        when( sessionRepository.findById( SESSION_ID ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> sessionService.pause( user, SESSION_ID ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already been completed" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "a paused session still holds the one active slot" )
    void aPausedSessionBlocksASecondTimer() {

        PomodoroSession paused = runningSession( user, SESSION_ID );
        paused.pause( NOW.minus( Duration.ofMinutes( 1 ) ) );

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.of( paused ) );

        assertThatThrownBy( () -> sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.WORK )
                        .plannedDurationSeconds( WORK_DURATION_SECONDS )
                        .build() ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "paused" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "findActive returns a paused session too - it is still the one being held" )
    void findActiveIncludesAPausedSession() {

        PomodoroSession paused = runningSession( user, SESSION_ID );
        paused.pause( NOW.minus( Duration.ofMinutes( 1 ) ) );

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.of( paused ) );

        assertThat( sessionService.findActive( user ) )
                .get()
                .extracting( SessionResponse::getStatus )
                .isEqualTo( SessionStatus.PAUSED );
    }
}
