package ut.org.pomodoro.service.reading;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.domain.blog.BlogPost;
import org.pomodoro.domain.blog.ReadingSession;
import org.pomodoro.service.reading.ReadingRules;
import org.pomodoro.service.reading.ReadingTimeTracker;
import org.pomodoro.service.reading.ReadingTimeTrackerImpl;

/**
 * Every reading rule, driven with exact instants.
 *
 * The rules take `now` as an argument rather than reading a clock, so each case here is a sequence
 * of instants and an expected number - no sleeping, no tolerance, no flakiness.
 *
 * @author EN - Sep 10, 2026
 */
class ReadingTimeTrackerTest {

    private static final Instant T0 = Instant.parse( "2026-09-10T09:00:00Z" );
    private static final int WORDS_PER_MINUTE = 200;
    private static final double COMPLETION_FRACTION = 0.5;
    private static final int MIN_SCROLL_PERCENT = 90;
    private static final int MIN_READING_SECONDS = 10;
    private static final int HEARTBEAT_INTERVAL_SECONDS = 15;
    private static final int HEARTBEAT_GRACE_SECONDS = 10;
    private static final int ENGAGEMENT_INTERVAL_SECONDS = 90;
    private static final int ENGAGEMENT_RESPONSE_SECONDS = 30;
    private static final int POST_WORD_COUNT = 400;
    private static final int SHORT_POST_WORD_COUNT = 10;
    private static final long FIRST_HEARTBEAT_MILLIS = 10_000L;
    private static final long MAX_GAP_CREDIT_MILLIS = 25_000L;
    private static final long FAST_HEARTBEAT_CREDIT_MILLIS = 5_000L;
    private static final long RESUMED_CREDIT_MILLIS = 20_000L;
    private static final long TIME_ONLY_CREDIT_MILLIS = 75_000L;
    private static final long CONFIRMED_CREDIT_MILLIS = 100_000L;
    private static final long ENGAGEMENT_ISSUED_MILLIS = 90_000L;
    private static final long ENGAGEMENT_DEADLINE_MILLIS = 120_000L;
    private static final long LATE_RESUMED_CREDIT_MILLIS = 130_000L;

    /**
     * 200 words a minute, so a 400 word post is estimated at 120 seconds and counts as read after
     * half of that: 60 seconds. One heartbeat gap is worth at most 15 + 10 = 25 seconds. A check is
     * issued after 90 seconds of reading and must be answered within 30.
     */
    private static final ReadingRules RULES = new ReadingRules( WORDS_PER_MINUTE, COMPLETION_FRACTION, MIN_SCROLL_PERCENT,
            MIN_READING_SECONDS, HEARTBEAT_INTERVAL_SECONDS, HEARTBEAT_GRACE_SECONDS,
            ENGAGEMENT_INTERVAL_SECONDS, ENGAGEMENT_RESPONSE_SECONDS );

    private ReadingTimeTracker tracker;
    private ReadingSession session;

    @BeforeEach
    void setUp() {

        tracker = new ReadingTimeTrackerImpl( RULES );

        session = ReadingSession.builder()
                .post( BlogPost.builder().id( 1L ).wordCount( POST_WORD_COUNT ).build() )
                .lastHeartbeatAt( T0 )
                .build();
    }


    private Instant at( long seconds ) {

        return T0.plusSeconds( seconds );
    }


    /** Heartbeats every 15 seconds from `fromSecond` up to and including `toSecond`. */
    private void readSteadily( long fromSecond, long toSecond, int scrollPercent ) {

        for ( long second = fromSecond; second <= toSecond; second += HEARTBEAT_INTERVAL_SECONDS ) {

            tracker.recordHeartbeat( session, scrollPercent, at( second ) );
        }
    }


    @Test
    @DisplayName( "credits the wall clock time between two heartbeats - the browser sends no duration" )
    void creditsTheTimeBetweenHeartbeats() {

        tracker.recordHeartbeat( session, 0, at( 10 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( FIRST_HEARTBEAT_MILLIS );
        assertThat( session.getLastHeartbeatAt() ).isEqualTo( at( 10 ) );
    }


    @Test
    @DisplayName( "a gap longer than interval + grace is worth interval + grace, not the whole gap" )
    void capsALongGap() {

        // A laptop that slept for ten minutes between two heartbeats.
        tracker.recordHeartbeat( session, 0, at( 600 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( MAX_GAP_CREDIT_MILLIS );
    }


    @Test
    @DisplayName( "sending heartbeats faster earns nothing extra" )
    void fasterHeartbeatsEarnNothing() {

        tracker.recordHeartbeat( session, 0, at( 5 ) );
        tracker.recordHeartbeat( session, 0, at( 5 ) );
        tracker.recordHeartbeat( session, 0, at( 5 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( FAST_HEARTBEAT_CREDIT_MILLIS );
    }


    @Test
    @DisplayName( "resuming never credits the time spent away" )
    void resumingDoesNotCreditTimeAway() {

        tracker.recordHeartbeat( session, 0, at( 10 ) );

        // Back an hour later, in a different tab.
        tracker.resume( session, at( 3_600 ) );
        tracker.recordHeartbeat( session, 0, at( 3_610 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( RESUMED_CREDIT_MILLIS );
    }


    @Test
    @DisplayName( "keeps the furthest scroll, clamped to a percentage" )
    void keepsTheFurthestScroll() {

        tracker.recordHeartbeat( session, 60, at( 1 ) );
        tracker.recordHeartbeat( session, 20, at( 2 ) );

        assertThat( session.getMaxScrollPercent() ).isEqualTo( 60 );

        tracker.recordHeartbeat( session, 250, at( 3 ) );

        assertThat( session.getMaxScrollPercent() ).isEqualTo( 100 );
    }


    @Test
    @DisplayName( "enough time without scrolling to the end is not a finished read" )
    void timeAloneIsNotEnough() {

        readSteadily( 15, 75, 50 );

        assertThat( session.getActiveMillis() ).isEqualTo( TIME_ONLY_CREDIT_MILLIS );
        assertThat( session.getCompleted() ).isFalse();
    }


    @Test
    @DisplayName( "scrolling to the end without spending the time is not a finished read" )
    void scrollingAloneIsNotEnough() {

        tracker.recordHeartbeat( session, 100, at( 15 ) );

        assertThat( session.getCompleted() ).isFalse();
    }


    @Test
    @DisplayName( "time and scroll together finish the post, stamped with when it happened" )
    void timeAndScrollFinishThePost() {

        readSteadily( 15, 45, 95 );
        assertThat( session.getCompleted() ).isFalse();

        tracker.recordHeartbeat( session, 95, at( 60 ) );

        assertThat( session.getCompleted() ).isTrue();
        assertThat( session.getCompletedAt() ).isEqualTo( at( 60 ) );
    }


    @Test
    @DisplayName( "a finished post stays finished, with its original completion time" )
    void finishedStaysFinished() {

        readSteadily( 15, 60, 100 );
        Instant finishedAt = session.getCompletedAt();

        tracker.recordHeartbeat( session, 0, at( 75 ) );

        assertThat( session.getCompleted() ).isTrue();
        assertThat( session.getCompletedAt() ).isEqualTo( finishedAt );
    }


    @Test
    @DisplayName( "an engagement check is issued once 90 seconds of reading have been credited" )
    void issuesAnEngagementCheck() {

        readSteadily( 15, 75, 0 );
        assertThat( session.hasPendingEngagementCheck() ).isFalse();

        tracker.recordHeartbeat( session, 0, at( ENGAGEMENT_INTERVAL_SECONDS ) );

        assertThat( session.hasPendingEngagementCheck() ).isTrue();
        assertThat( session.getEngagementCheckIssuedAt() ).isEqualTo( at( ENGAGEMENT_INTERVAL_SECONDS ) );
        assertThat( tracker.engagementCheckSecondsRemaining( session, at( ENGAGEMENT_INTERVAL_SECONDS ) ) ).isEqualTo( ENGAGEMENT_RESPONSE_SECONDS );
    }


    @Test
    @DisplayName( "answering in time counts as passed, keeps the clock running and resets the interval" )
    void answeringInTime() {

        readSteadily( HEARTBEAT_INTERVAL_SECONDS, ENGAGEMENT_INTERVAL_SECONDS, 0 );
        String token = session.getEngagementCheckToken();

        boolean accepted = tracker.confirmEngagement( session, token, at( 100 ) );

        assertThat( accepted ).isTrue();
        assertThat( session.getEngagementChecksPassed() ).isEqualTo( 1 );
        assertThat( session.getEngagementChecksMissed() ).isZero();
        assertThat( session.hasPendingEngagementCheck() ).isFalse();
        assertThat( session.getMillisSinceEngagementCheck() ).isZero();
        // The ten seconds spent reading the prompt are reading too.
        assertThat( session.getActiveMillis() ).isEqualTo( CONFIRMED_CREDIT_MILLIS );
    }


    @Test
    @DisplayName( "a wrong token changes nothing" )
    void wrongTokenIsRefused() {

        readSteadily( HEARTBEAT_INTERVAL_SECONDS, ENGAGEMENT_INTERVAL_SECONDS, 0 );
        String token = session.getEngagementCheckToken();

        assertThat( tracker.confirmEngagement( session, "not-the-token", at( 95 ) ) ).isFalse();

        assertThat( session.getEngagementCheckToken() ).isEqualTo( token );
        assertThat( session.getEngagementChecksPassed() ).isZero();
        assertThat( session.getActiveMillis() ).isEqualTo( ENGAGEMENT_ISSUED_MILLIS );
    }


    @Test
    @DisplayName( "confirming when no check is waiting is refused" )
    void nothingToConfirm() {

        assertThat( tracker.confirmEngagement( session, "anything", at( 5 ) ) ).isFalse();
    }


    /**
     * The point of the check. A tab left open keeps sending heartbeats, and without the check each
     * of them would be credited.
     */
    @Test
    @DisplayName( "an unanswered check stops the clock at its deadline and counts as missed, once" )
    void missedCheckStopsTheClock() {

        readSteadily( HEARTBEAT_INTERVAL_SECONDS, ENGAGEMENT_INTERVAL_SECONDS, 0 );

        // Heartbeats keep arriving - the page is open - but nobody presses the button.
        readSteadily( 105, 300, 0 );

        // Credited up to the deadline at 120 seconds, and not a millisecond after.
        assertThat( session.getActiveMillis() ).isEqualTo( ENGAGEMENT_DEADLINE_MILLIS );
        assertThat( session.getEngagementChecksMissed() ).isEqualTo( 1 );
        assertThat( tracker.isPaused( session, at( 300 ) ) ).isTrue();
        assertThat( tracker.engagementCheckSecondsRemaining( session, at( 300 ) ) ).isZero();
    }


    @Test
    @DisplayName( "answering late starts the clock again without crediting the pause" )
    void answeringLate() {

        // The check is issued at 90 seconds; one more heartbeat lands at 105, then the reader
        // walks away and the deadline passes at 120.
        readSteadily( 15, 105, 0 );
        String token = session.getEngagementCheckToken();

        // Back at the desk five minutes later.
        assertThat( tracker.confirmEngagement( session, token, at( 390 ) ) ).isTrue();

        assertThat( session.getActiveMillis() ).isEqualTo( ENGAGEMENT_DEADLINE_MILLIS );
        assertThat( session.getEngagementChecksPassed() ).isZero();
        assertThat( session.getEngagementChecksMissed() ).isEqualTo( 1 );
        assertThat( tracker.isPaused( session, at( 390 ) ) ).isFalse();

        tracker.recordHeartbeat( session, 0, at( 400 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( LATE_RESUMED_CREDIT_MILLIS );
    }


    @Test
    @DisplayName( "the countdown rounds up, so it never shows 0 while there is still time" )
    void countdownRoundsUp() {

        readSteadily( HEARTBEAT_INTERVAL_SECONDS, ENGAGEMENT_INTERVAL_SECONDS, 0 );

        Instant justBeforeTheDeadline = at( 119 ).plusMillis( 1 );

        assertThat( tracker.engagementCheckSecondsRemaining( session, justBeforeTheDeadline ) )
                .isEqualTo( 1 );
    }


    @Test
    @DisplayName( "the reading estimates follow the configured speed" )
    void estimates() {

        assertThat( RULES.estimatedReadingMinutes( POST_WORD_COUNT ) ).isEqualTo( 2 );
        assertThat( RULES.estimatedReadingMinutes( POST_WORD_COUNT + 1 ) ).isEqualTo( 3 );
        assertThat( RULES.estimatedReadingMinutes( 1 ) ).isEqualTo( 1 );
        assertThat( RULES.secondsRequiredToComplete( POST_WORD_COUNT ) ).isEqualTo( 60 );
        // A very short post still needs the configured minimum.
        assertThat( RULES.secondsRequiredToComplete( SHORT_POST_WORD_COUNT ) ).isEqualTo( 10 );
        assertThat( RULES.maximumWordCountFor( 3 ) ).isEqualTo( 600 );
    }
}
