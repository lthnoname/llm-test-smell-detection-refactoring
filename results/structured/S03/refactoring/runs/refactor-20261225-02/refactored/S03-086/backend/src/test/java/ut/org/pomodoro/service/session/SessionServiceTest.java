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
        otherUser = User.builder().id( 2L ).email( "c@d.com" ).displayName( "C" ).build();
    }


    private PomodoroSession runningSession( User owner, Long id ) {

        return PomodoroSession.builder()
                .id( id )
                .user( owner )
                .type( SessionType.WORK )
                .status( SessionStatus.ACTIVE )
                .plannedDurationSeconds( 1500 )
                .startedAt( NOW.minus( Duration.ofMinutes( 25 ) ) )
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
                        .plannedDurationSeconds( 1500 )
                        .build() );

        assertThat( response.getStartedAt() ).as( "server start time" ).isEqualTo( NOW );
        assertThat( response.getStatus() ).as( "session status" ).isEqualTo( SessionStatus.ACTIVE );
        assertThat( response.getEndedAt() ).as( "session end time" ).isNull();
        assertThat( response.getElapsedSeconds() ).as( "elapsed focus seconds" ).isNull();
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
                        .plannedDurationSeconds( 1500 )
                        .build() );

        verify( startSessionRequestValidator ).validate( 1500 );
    }


    @Test
    @DisplayName( "a second timer is a 409, and nothing is saved" )
    void refusesASecondActiveSession() {

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.of( runningSession( user, 10L ) ) );

        assertThatThrownBy( () -> sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.WORK )
                        .plannedDurationSeconds( 1500 )
                        .build() ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already running" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "complete stamps endedAt and elapsed is the difference the server measured" )
    void completeStampsTheEnd() {

        PomodoroSession session = runningSession( user, 10L );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.complete( user, 10L );

        assertThat( response.getStatus() ).as( "session status" ).isEqualTo( SessionStatus.COMPLETED );
        assertThat( response.getEndedAt() ).as( "session end time" ).isEqualTo( NOW );
        assertThat( response.getElapsedSeconds() ).as( "elapsed focus seconds" ).isEqualTo( 1500L );
    }


    @Test
    @DisplayName( "abandon closes the session too, with the other status" )
    void abandonStampsTheEnd() {

        PomodoroSession session = runningSession( user, 10L );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.abandon( user, 10L );

        assertThat( response.getStatus() ).as( "session status" ).isEqualTo( SessionStatus.ABANDONED );
        assertThat( response.getEndedAt() ).as( "session end time" ).isEqualTo( NOW );
    }


    @Test
    @DisplayName( "finishing an already finished session is a 409, and does not move endedAt" )
    void refusesToFinishTwice() {

        PomodoroSession session = runningSession( user, 10L );
        Instant firstEnd = NOW.minus( Duration.ofMinutes( 1 ) );
        session.finish( SessionStatus.COMPLETED, firstEnd );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> sessionService.complete( user, 10L ) )
                .as( "finishing twice is a conflict" )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already been completed" );

        assertThat( session.getEndedAt() ).as( "original end time" ).isEqualTo( firstEnd );
        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "another user's session is reported missing, not forbidden" )
    void doesNotLeakSomebodyElsesSession() {

        when( sessionRepository.findById( 10L ) )
                .thenReturn( Optional.of( runningSession( otherUser, 10L ) ) );

        assertThatThrownBy( () -> sessionService.complete( user, 10L ) )
                .isInstanceOf( NotFoundException.class );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "an id that does not exist is a 404" )
    void unknownSessionIsNotFound() {

        when( sessionRepository.findById( 99L ) ).thenReturn( Optional.empty() );

        assertThatThrownBy( () -> sessionService.complete( user, 99L ) )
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
                        .plannedDurationSeconds( 300 )
                        .build() );

        ArgumentCaptor<PomodoroSession> captor =
                ArgumentCaptor.forClass( PomodoroSession.class );
        verify( sessionRepository ).save( captor.capture() );

        PomodoroSession saved = captor.getValue();
        assertThat( saved.getType() ).as( "requested session type" ).isEqualTo( SessionType.SHORT_BREAK );
        assertThat( saved.getPlannedDurationSeconds() ).as( "requested duration" ).isEqualTo( 300 );
        assertThat( saved.getUser() ).as( "session owner" ).isEqualTo( user );
    }


    @Test
    @DisplayName( "pause stamps when the pause began and banks nothing yet" )
    void pauseStampsTheServerTime() {

        PomodoroSession session = runningSession( user, 10L );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.pause( user, 10L );

        assertThat( response.getStatus() ).as( "session status" ).isEqualTo( SessionStatus.PAUSED );
        assertThat( response.getPausedAt() ).as( "pause start time" ).isEqualTo( NOW );
        assertThat( response.getAccumulatedPausedSeconds() ).as( "banked pause seconds" ).isZero();
        assertThat( response.getEndedAt() ).as( "session end time" ).isNull();
    }


    /**
     * The point of the whole feature: a pause has to come off the focus total, and it has to do so
     * using two instants the server wrote.
     */
    @Test
    @DisplayName( "resume banks the pause, and the paused time is not counted as focus" )
    void resumeBanksThePause() {

        PomodoroSession session = runningSession( user, 10L );
        session.pause( NOW.minus( Duration.ofMinutes( 5 ) ) );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse resumed = sessionService.resume( user, 10L );

        assertThat( resumed.getStatus() ).as( "resumed session status" ).isEqualTo( SessionStatus.ACTIVE );
        assertThat( resumed.getPausedAt() ).as( "pause start cleared on resume" ).isNull();
        assertThat( resumed.getAccumulatedPausedSeconds() ).as( "pause banked on resume" ).isEqualTo( 300 );

        SessionResponse completed = sessionService.complete( user, 10L );

        // Started 25 minutes ago, 5 of them paused.
        assertThat( completed.getElapsedSeconds() ).as( "focus seconds excluding pause" ).isEqualTo( 1200L );
    }


    @Test
    @DisplayName( "completing straight from a pause still banks that pause" )
    void completingFromAPauseBanksIt() {

        PomodoroSession session = runningSession( user, 10L );
        session.pause( NOW.minus( Duration.ofMinutes( 10 ) ) );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.complete( user, 10L );

        assertThat( response.getStatus() ).as( "session status" ).isEqualTo( SessionStatus.COMPLETED );
        assertThat( response.getPausedAt() ).as( "pause start time" ).isNull();
        assertThat( response.getAccumulatedPausedSeconds() ).as( "banked pause seconds" ).isEqualTo( 600 );
        assertThat( response.getElapsedSeconds() ).as( "elapsed focus seconds" ).isEqualTo( 900L );
    }


    @Test
    @DisplayName( "pauses accumulate across several stops" )
    void pausesAccumulate() {

        PomodoroSession session = runningSession( user, 10L );
        session.pause( NOW.minus( Duration.ofMinutes( 20 ) ) );
        session.resume( NOW.minus( Duration.ofMinutes( 18 ) ) );
        session.pause( NOW.minus( Duration.ofMinutes( 9 ) ) );
        session.resume( NOW.minus( Duration.ofMinutes( 6 ) ) );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );
        when( sessionRepository.save( any( PomodoroSession.class ) ) )
                .thenAnswer( invocation -> invocation.getArgument( 0 ) );

        SessionResponse response = sessionService.complete( user, 10L );

        // Two pauses, of 2 and 3 minutes, inside a 25 minute session.
        assertThat( response.getAccumulatedPausedSeconds() ).as( "banked pause seconds" ).isEqualTo( 300 );
        assertThat( response.getElapsedSeconds() ).as( "elapsed focus seconds" ).isEqualTo( 1200L );
    }


    @Test
    @DisplayName( "pausing twice is a 409, and does not move the pause start" )
    void refusesToPauseTwice() {

        PomodoroSession session = runningSession( user, 10L );
        Instant firstPause = NOW.minus( Duration.ofMinutes( 3 ) );
        session.pause( firstPause );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> sessionService.pause( user, 10L ) )
                .as( "pausing is a conflict" )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already paused" );

        assertThat( session.getPausedAt() ).as( "original pause start" ).isEqualTo( firstPause );
        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "resuming a session that was never paused is a 409" )
    void refusesToResumeARunningSession() {

        when( sessionRepository.findById( 10L ) )
                .thenReturn( Optional.of( runningSession( user, 10L ) ) );

        assertThatThrownBy( () -> sessionService.resume( user, 10L ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already running" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "a finished session can no longer be paused" )
    void refusesToPauseAFinishedSession() {

        PomodoroSession session = runningSession( user, 10L );
        session.finish( SessionStatus.COMPLETED, NOW );

        when( sessionRepository.findById( 10L ) ).thenReturn( Optional.of( session ) );

        assertThatThrownBy( () -> sessionService.pause( user, 10L ) )
                .as( "pausing is a conflict" )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "already been completed" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "a paused session still holds the one active slot" )
    void aPausedSessionBlocksASecondTimer() {

        PomodoroSession paused = runningSession( user, 10L );
        paused.pause( NOW.minus( Duration.ofMinutes( 1 ) ) );

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.of( paused ) );

        assertThatThrownBy( () -> sessionService.start(
                user,
                StartSessionRequest.builder()
                        .type( SessionType.WORK )
                        .plannedDurationSeconds( 1500 )
                        .build() ) )
                .isInstanceOf( ConflictException.class )
                .hasMessageContaining( "paused" );

        verify( sessionRepository, never() ).save( any() );
    }


    @Test
    @DisplayName( "findActive returns a paused session too - it is still the one being held" )
    void findActiveIncludesAPausedSession() {

        PomodoroSession paused = runningSession( user, 10L );
        paused.pause( NOW.minus( Duration.ofMinutes( 1 ) ) );

        when( sessionRepository.findByUserIdAndStatusIn( 1L, SessionStatus.UNFINISHED ) )
                .thenReturn( Optional.of( paused ) );

        assertThat( sessionService.findActive( user ) )
                .get()
                .extracting( SessionResponse::getStatus )
                .isEqualTo( SessionStatus.PAUSED );
    }
}
