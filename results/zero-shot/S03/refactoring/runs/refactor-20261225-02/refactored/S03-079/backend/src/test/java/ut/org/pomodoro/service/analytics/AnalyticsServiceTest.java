package ut.org.pomodoro.service.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.pomodoro.domain.session.SessionStatus;
import org.pomodoro.domain.session.SessionType;
import org.pomodoro.domain.user.User;
import org.pomodoro.helper.streak.StreakCalculatorImpl;
import org.pomodoro.repository.session.DailyFocusProjection;
import org.pomodoro.repository.session.SessionRepository;
import org.pomodoro.service.analytics.AnalyticsResponse;
import org.pomodoro.service.analytics.AnalyticsServiceImpl;
import org.pomodoro.service.analytics.DailyTotal;

/**
 * The aggregation on top of the repository: gap filling, the week rollup and the completion rate.
 *
 * The real StreakCalculator is used rather than a mock - it is pure, it is already tested on its
 * own, and stubbing it here would only assert that the service calls something.
 *
 * @author EN - Sep 8, 2026
 */
@ExtendWith( MockitoExtension.class )
@MockitoSettings( strictness = Strictness.LENIENT )
class AnalyticsServiceTest {

    /** A Tuesday, so the ISO week starts on the 7th. */
    private static final Instant NOW = Instant.parse( "2026-09-08T09:00:00Z" );
    private static final LocalDate TODAY = LocalDate.of( 2026, 9, 8 );
    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final int WEEK_DAYS = 7;
    private static final int FORTNIGHT_DAYS = 14;
    private static final long TWO_DAYS_AGO = 2;
    private static final long THREE_DAYS_AGO = 3;
    private static final long FOUR_DAYS_AGO = 4;
    private static final long FIVE_DAYS_AGO = 5;
    private static final long SIX_DAYS_AGO = 6;
    private static final long TEN_MINUTES_SECONDS = 600L;
    private static final long TWENTY_MINUTES_SECONDS = 1200L;
    private static final long TWENTY_FIVE_MINUTES_SECONDS = 1500L;
    private static final long THIRTY_MINUTES_SECONDS = 1800L;
    private static final long FIFTY_MINUTES_SECONDS = 3000L;
    private static final long SIXTY_MINUTES_SECONDS = 3600L;
    private static final long TWO_SESSIONS = 2L;
    private static final long THREE_SESSIONS = 3L;
    private static final long FOUR_SESSIONS = 4L;
    private static final double THREE_OF_FOUR_COMPLETION_RATE = 0.75;
    private static final int TWO_STREAK_DAYS = 2;

    @Mock
    private SessionRepository sessionRepository;

    private AnalyticsServiceImpl analyticsService;
    private User user;

    @BeforeEach
    void setUp() {

        analyticsService = new AnalyticsServiceImpl(
                sessionRepository,
                new StreakCalculatorImpl(),
                Clock.fixed( NOW, UTC ) );

        user = User.builder().id( 1L ).email( "a@b.com" ).displayName( "A" ).build();
    }


    private DailyFocusProjection day( LocalDate date, long focusSeconds, long sessions ) {

        return new DailyFocusProjection() {

            @Override
            public LocalDate getDay() {

                return date;
            }


            @Override
            public Long getFocusSeconds() {

                return focusSeconds;
            }


            @Override
            public Long getCompletedSessions() {

                return sessions;
            }
        };
    }


    private void givenDailyFocus( List<DailyFocusProjection> rows ) {

        when( sessionRepository.findDailyFocus( eq( 1L ), any(), any() ) ).thenReturn( rows );
    }


    private void givenCounts( long completed, long abandoned ) {

        when( sessionRepository.countByUserIdAndTypeAndStatus(
                1L, SessionType.WORK, SessionStatus.COMPLETED ) ).thenReturn( completed );
        when( sessionRepository.countByUserIdAndTypeAndStatus(
                1L, SessionType.WORK, SessionStatus.ABANDONED ) ).thenReturn( abandoned );
    }


    @Test
    @DisplayName( "quiet days are filled in with zeroes so the chart has no gaps" )
    void fillsInDaysWithNoSessions() {

        givenDailyFocus( List.of( day( TODAY, FIFTY_MINUTES_SECONDS, TWO_SESSIONS ) ) );
        givenCounts( TWO_SESSIONS, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, WEEK_DAYS );

        assertThat( response.getDaily() ).hasSize( WEEK_DAYS );
        assertThat( response.getDaily() )
                .extracting( DailyTotal::getDate )
                .containsExactly(
                        TODAY.minusDays( SIX_DAYS_AGO ), TODAY.minusDays( FIVE_DAYS_AGO ), TODAY.minusDays( FOUR_DAYS_AGO ),
                        TODAY.minusDays( THREE_DAYS_AGO ), TODAY.minusDays( TWO_DAYS_AGO ), TODAY.minusDays( 1 ),
                        TODAY );

        assertThat( response.getDaily().get( 0 ).getFocusSeconds() ).isZero();
        assertThat( response.getDaily().get( 6 ).getFocusSeconds() ).isEqualTo( FIFTY_MINUTES_SECONDS );
    }


    @Test
    @DisplayName( "today and the current ISO week are summed from the same window" )
    void sumsTodayAndTheWeek() {

        // Monday the 7th and Tuesday the 8th are this week; Sunday the 6th is last week.
        givenDailyFocus( List.of(
                day( TODAY.minusDays( TWO_DAYS_AGO ), TEN_MINUTES_SECONDS, 1L ),
                day( TODAY.minusDays( 1 ), TWENTY_MINUTES_SECONDS, 1L ),
                day( TODAY, THIRTY_MINUTES_SECONDS, TWO_SESSIONS ) ) );
        givenCounts( FOUR_SESSIONS, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, FORTNIGHT_DAYS );

        assertThat( response.getTodayFocusSeconds() ).isEqualTo( THIRTY_MINUTES_SECONDS );
        assertThat( response.getWeekFocusSeconds() ).isEqualTo( FIFTY_MINUTES_SECONDS );
        assertThat( response.getTotalFocusSeconds() ).isEqualTo( SIXTY_MINUTES_SECONDS );
    }


    @Test
    @DisplayName( "weekly totals are keyed by the Monday of each ISO week" )
    void rollsUpIntoWeeks() {

        givenDailyFocus( List.of(
                day( TODAY.minusDays( TWO_DAYS_AGO ), TEN_MINUTES_SECONDS, 1L ),
                day( TODAY, THIRTY_MINUTES_SECONDS, TWO_SESSIONS ) ) );
        givenCounts( THREE_SESSIONS, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, FORTNIGHT_DAYS );

        assertThat( response.getWeekly() )
                .allSatisfy( week -> assertThat( week.getWeekStart().getDayOfWeek() )
                        .isEqualTo( java.time.DayOfWeek.MONDAY ) );

        assertThat( response.getWeekly() )
                .filteredOn( week -> week.getWeekStart().equals( TODAY.minusDays( 1 ) ) )
                .singleElement()
                .satisfies( week -> assertThat( week.getFocusSeconds() ).isEqualTo( THIRTY_MINUTES_SECONDS ) );
    }


    @Test
    @DisplayName( "completion rate is completed over completed plus abandoned" )
    void computesCompletionRate() {

        givenDailyFocus( List.of() );
        givenCounts( THREE_SESSIONS, 1 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, WEEK_DAYS );

        assertThat( response.getCompletionRate() ).isEqualTo( THREE_OF_FOUR_COMPLETION_RATE );
        assertThat( response.getCompletedSessions() ).isEqualTo( THREE_SESSIONS );
        assertThat( response.getAbandonedSessions() ).isEqualTo( 1L );
    }


    @Test
    @DisplayName( "completion rate is null, not zero, when nothing has finished yet" )
    void completionRateIsNullWithNoHistory() {

        givenDailyFocus( List.of() );
        givenCounts( 0, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, WEEK_DAYS );

        assertThat( response.getCompletionRate() ).isNull();
        assertThat( response.getCurrentStreakDays() ).isZero();
        assertThat( response.getLongestStreakDays() ).isZero();
    }


    @Test
    @DisplayName( "streaks come from the days that actually had focus time" )
    void reportsStreaks() {

        givenDailyFocus( List.of(
                day( TODAY.minusDays( 1 ), TWENTY_FIVE_MINUTES_SECONDS, 1L ),
                day( TODAY, TWENTY_FIVE_MINUTES_SECONDS, 1L ) ) );
        givenCounts( TWO_SESSIONS, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, FORTNIGHT_DAYS );

        assertThat( response.getCurrentStreakDays() ).isEqualTo( TWO_STREAK_DAYS );
        assertThat( response.getLongestStreakDays() ).isEqualTo( TWO_STREAK_DAYS );
    }


    @Test
    @DisplayName( "the zone the caller asked for is passed to the query and echoed back" )
    void bucketsInTheCallersZone() {

        givenDailyFocus( List.of() );
        givenCounts( 0, 0 );

        ZoneId nairobi = ZoneId.of( "Africa/Nairobi" );

        AnalyticsResponse response = analyticsService.summarise( user, nairobi, WEEK_DAYS );

        assertThat( response.getZoneId() ).isEqualTo( "Africa/Nairobi" );

        org.mockito.Mockito.verify( sessionRepository )
                .findDailyFocus( eq( 1L ), eq( "Africa/Nairobi" ), any() );
    }
}
