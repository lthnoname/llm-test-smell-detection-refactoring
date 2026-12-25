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

    /**
     * 200 words a minute, so a 400 word post is estimated at 120 seconds and counts as read after
     * half of that: 60 seconds. One heartbeat gap is worth at most 15 + 10 = 25 seconds. A check is
     * issued after 90 seconds of reading and must be answered within 30.
     */
    private static final ReadingRules RULES = new ReadingRules( 200, 0.5, 90, 10, 15, 10, 90, 30 );

    private ReadingTimeTracker tracker;
    private ReadingSession session;

    @BeforeEach
    void setUp() {

        tracker = new ReadingTimeTrackerImpl( RULES );

        session = ReadingSession.builder()
                .post( BlogPost.builder().id( 1L ).wordCount( 400 ).build() )
                .lastHeartbeatAt( T0 )
                .build();
    }


    private Instant at( long seconds ) {

        return T0.plusSeconds( seconds );
    }


    /** Heartbeats every 15 seconds from `fromSecond` up to and including `toSecond`. */
    private void readSteadily( long fromSecond, long toSecond, int scrollPercent ) {

        for ( long second = fromSecond; second <= toSecond; second += 15 ) {

            tracker.recordHeartbeat( session, scrollPercent, at( second ) );
        }
    }


    @Test
    @DisplayName( "credits the wall clock time between two heartbeats - the browser sends no duration" )
    void creditsTheTimeBetweenHeartbeats() {

        tracker.recordHeartbeat( session, 0, at( 10 ) );

        assertThat( session.getActiveMillis() ).as( "Elapsed time credited" ).isEqualTo( 10_000L );
        assertThat( session.getLastHeartbeatAt() ).as( "Last heartbeat timestamp" ).isEqualTo( at( 10 ) );
    }


    @Test
    @DisplayName( "a gap longer than interval + grace is worth interval + grace, not the whole gap" )
    void capsALongGap() {

        // A laptop that slept for ten minutes between two heartbeats.
        tracker.recordHeartbeat( session, 0, at( 600 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( 25_000L );
    }


    @Test
    @DisplayName( "sending heartbeats faster earns nothing extra" )
    void fasterHeartbeatsEarnNothing() {

        tracker.recordHeartbeat( session, 0, at( 5 ) );
        tracker.recordHeartbeat( session, 0, at( 5 ) );
        tracker.recordHeartbeat( session, 0, at( 5 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( 5_000L );
    }


    @Test
    @DisplayName( "resuming never credits the time spent away" )
    void resumingDoesNotCreditTimeAway() {

        tracker.recordHeartbeat( session, 0, at( 10 ) );

        // Back an hour later, in a different tab.
        tracker.resume( session, at( 3_600 ) );
        tracker.recordHeartbeat( session, 0, at( 3_610 ) );

        assertThat( session.getActiveMillis() ).isEqualTo( 20_000L );
    }


    @Test
    @DisplayName( "keeps the furthest scroll, clamped to a percentage" )
    void keepsTheFurthestScroll() {

        tracker.recordHeartbeat( session, 60, at( 1 ) );
        tracker.recordHeartbeat( session, 20, at( 2 ) );

        assertThat( session.getMaxScrollPercent() ).as( "Earlier furthest scroll is retained" ).isEqualTo( 60 );

        tracker.recordHeartbeat( session, 250, at( 3 ) );

        assertThat( session.getMaxScrollPercent() ).as( "Scroll is capped at 100 percent" ).isEqualTo( 100 );
    }


    @Test
    @DisplayName( "enough time without scrolling to the end is not a finished read" )
    void timeAloneIsNotEnough() {

        readSteadily( 15, 75, 50 );

        assertThat( session.getActiveMillis() ).as( "Steady reading time credited" ).isEqualTo( 75_000L );
        assertThat( session.getCompleted() ).as( "Read is not yet complete" ).isFalse();
    }


    @Test
    @DisplayName( "scrolling to the end without spending the time is not a finished read" )
    void scrollingAloneIsNotEnough() {

        tracker.recordHeartbeat( session, 100, at( 15 ) );

        assertThat( session.getCompleted() ).as( "Read is not yet complete" ).isFalse();
    }


    @Test
    @DisplayName( "time and scroll together finish the post, stamped with when it happened" )
    void timeAndScrollFinishThePost() {

        readSteadily( 15, 45, 95 );
        assertThat( session.getCompleted() ).as( "Read is not yet complete" ).isFalse();

        tracker.recordHeartbeat( session, 95, at( 60 ) );

        assertThat( session.getCompleted() ).as( "Read is complete" ).isTrue();
        assertThat( session.getCompletedAt() ).as( "Completion timestamp" ).isEqualTo( at( 60 ) );
    }


    @Test
    @DisplayName( "a finished post stays finished, with its original completion time" )
    void finishedStaysFinished() {

        readSteadily( 15, 60, 100 );
        Instant finishedAt = session.getCompletedAt();

        tracker.recordHeartbeat( session, 0, at( 75 ) );

        assertThat( session.getCompleted() ).as( "Read is complete" ).isTrue();
        assertThat( session.getCompletedAt() ).as( "Original completion timestamp is retained" ).isEqualTo( finishedAt );
    }


    @Test
    @DisplayName( "an engagement check is issued once 90 seconds of reading have been credited" )
    void issuesAnEngagementCheck() {

        readSteadily( 15, 75, 0 );
        assertThat( session.hasPendingEngagementCheck() ).as( "No engagement check is pending" ).isFalse();

        tracker.recordHeartbeat( session, 0, at( 90 ) );

        assertThat( session.hasPendingEngagementCheck() ).as( "Engagement check is pending" ).isTrue();
        assertThat( session.getEngagementCheckIssuedAt() ).as( "Engagement check issue time" ).isEqualTo( at( 90 ) );
        assertThat( tracker.engagementCheckSecondsRemaining( session, at( 90 ) ) ).as( "Initial check countdown" ).isEqualTo( 30 );
    }


    @Test
    @DisplayName( "answering in time counts as passed, keeps the clock running and resets the interval" )
    void answeringInTime() {

        readSteadily( 15, 90, 0 );
        String token = session.getEngagementCheckToken();

        boolean accepted = tracker.confirmEngagement( session, token, at( 100 ) );

        assertThat( accepted ).as( "Timely answer is accepted" ).isTrue();
        assertThat( session.getEngagementChecksPassed() ).as( "Timely answer counts as passed" ).isEqualTo( 1 );
        assertThat( session.getEngagementChecksMissed() ).as( "No check is missed" ).isZero();
        assertThat( session.hasPendingEngagementCheck() ).as( "No engagement check is pending" ).isFalse();
        assertThat( session.getMillisSinceEngagementCheck() ).as( "Engagement interval resets" ).isZero();
        // The ten seconds spent reading the prompt are reading too.
        assertThat( session.getActiveMillis() ).as( "Time answering the prompt is credited" ).isEqualTo( 100_000L );
    }


    @Test
    @DisplayName( "a wrong token changes nothing" )
    void wrongTokenIsRefused() {

        readSteadily( 15, 90, 0 );
        String token = session.getEngagementCheckToken();

        assertThat( tracker.confirmEngagement( session, "not-the-token", at( 95 ) ) ).isFalse();

        assertThat( session.getEngagementCheckToken() ).as( "Original check token is retained" ).isEqualTo( token );
        assertThat( session.getEngagementChecksPassed() ).as( "No engagement check passes" ).isZero();
        assertThat( session.getActiveMillis() ).as( "Wrong token earns no additional time" ).isEqualTo( 90_000L );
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

        readSteadily( 15, 90, 0 );

        // Heartbeats keep arriving - the page is open - but nobody presses the button.
        readSteadily( 105, 300, 0 );

        // Credited up to the deadline at 120 seconds, and not a millisecond after.
        assertThat( session.getActiveMillis() ).as( "Reading credit stops at the check deadline" ).isEqualTo( 120_000L );
        assertThat( session.getEngagementChecksMissed() ).as( "Expired check counts as missed once" ).isEqualTo( 1 );
        assertThat( tracker.isPaused( session, at( 300 ) ) ).as( "Unanswered check pauses the timer" ).isTrue();
        assertThat( tracker.engagementCheckSecondsRemaining( session, at( 300 ) ) ).as( "Expired check has no time remaining" ).isZero();
    }


    @Test
    @DisplayName( "answering late starts the clock again without crediting the pause" )
    void answeringLate() {

        // The check is issued at 90 seconds; one more heartbeat lands at 105, then the reader
        // walks away and the deadline passes at 120.
        readSteadily( 15, 105, 0 );
        String token = session.getEngagementCheckToken();

        // Back at the desk five minutes later.
        assertThat( tracker.confirmEngagement( session, token, at( 390 ) ) ).as( "Late answer resumes reading" ).isTrue();

        assertThat( session.getActiveMillis() ).as( "Reading credit stops at the check deadline" ).isEqualTo( 120_000L );
        assertThat( session.getEngagementChecksPassed() ).as( "No engagement check passes" ).isZero();
        assertThat( session.getEngagementChecksMissed() ).as( "Expired check counts as missed once" ).isEqualTo( 1 );
        assertThat( tracker.isPaused( session, at( 390 ) ) ).as( "Timer is running after the late answer" ).isFalse();

        tracker.recordHeartbeat( session, 0, at( 400 ) );

        assertThat( session.getActiveMillis() ).as( "Only post-resumption time is added" ).isEqualTo( 130_000L );
    }


    @Test
    @DisplayName( "the countdown rounds up, so it never shows 0 while there is still time" )
    void countdownRoundsUp() {

        readSteadily( 15, 90, 0 );

        Instant justBeforeTheDeadline = at( 119 ).plusMillis( 1 );

        assertThat( tracker.engagementCheckSecondsRemaining( session, justBeforeTheDeadline ) )
                .isEqualTo( 1 );
    }


    @Test
    @DisplayName( "the reading estimates follow the configured speed" )
    void estimates() {

        assertThat( RULES.estimatedReadingMinutes( 400 ) ).as( "Estimate for 400 words" ).isEqualTo( 2 );
        assertThat( RULES.estimatedReadingMinutes( 401 ) ).as( "Estimate rounds up for 401 words" ).isEqualTo( 3 );
        assertThat( RULES.estimatedReadingMinutes( 1 ) ).as( "One-word estimate" ).isEqualTo( 1 );
        assertThat( RULES.secondsRequiredToComplete( 400 ) ).as( "Completion time for 400 words" ).isEqualTo( 60 );
        // A very short post still needs the configured minimum.
        assertThat( RULES.secondsRequiredToComplete( 10 ) ).as( "Minimum completion time for a short post" ).isEqualTo( 10 );
        assertThat( RULES.maximumWordCountFor( 3 ) ).as( "Maximum word count for three minutes" ).isEqualTo( 600 );
    }
}
