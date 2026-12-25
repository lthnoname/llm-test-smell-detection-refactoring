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

        givenDailyFocus( List.of( day( TODAY, 3000L, 2L ) ) );
        givenCounts( 2, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, 7 );

        assertThat( response.getDaily() ).as( "Number of daily totals" ).hasSize( 7 );
        assertThat( response.getDaily() )
                .as( "Daily dates in order" )
                .extracting( DailyTotal::getDate )
                .containsExactly(
                        TODAY.minusDays( 6 ), TODAY.minusDays( 5 ), TODAY.minusDays( 4 ),
                        TODAY.minusDays( 3 ), TODAY.minusDays( 2 ), TODAY.minusDays( 1 ),
                        TODAY );

        assertThat( response.getDaily().get( 0 ).getFocusSeconds() ).as( "First quiet day focus seconds" ).isZero();
        assertThat( response.getDaily().get( 6 ).getFocusSeconds() ).as( "Today focus seconds" ).isEqualTo( 3000L );
    }


    @Test
    @DisplayName( "today and the current ISO week are summed from the same window" )
    void sumsTodayAndTheWeek() {

        // Monday the 7th and Tuesday the 8th are this week; Sunday the 6th is last week.
        givenDailyFocus( List.of(
                day( TODAY.minusDays( 2 ), 600L, 1L ),
                day( TODAY.minusDays( 1 ), 1200L, 1L ),
                day( TODAY, 1800L, 2L ) ) );
        givenCounts( 4, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, 14 );

        assertThat( response.getTodayFocusSeconds() ).as( "Today focus seconds" ).isEqualTo( 1800L );
        assertThat( response.getWeekFocusSeconds() ).as( "Current week focus seconds" ).isEqualTo( 3000L );
        assertThat( response.getTotalFocusSeconds() ).as( "Window total focus seconds" ).isEqualTo( 3600L );
    }


    @Test
    @DisplayName( "weekly totals are keyed by the Monday of each ISO week" )
    void rollsUpIntoWeeks() {

        givenDailyFocus( List.of(
                day( TODAY.minusDays( 2 ), 600L, 1L ),
                day( TODAY, 1800L, 2L ) ) );
        givenCounts( 3, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, 14 );

        assertThat( response.getWeekly() )
                .as( "Weekly totals" )
                .allSatisfy( week -> assertThat( week.getWeekStart().getDayOfWeek() )
                        .as( "Week start day of week" )
                        .isEqualTo( java.time.DayOfWeek.MONDAY ) );

        assertThat( response.getWeekly() )
                .as( "Weekly total for September 7" )
                .filteredOn( week -> week.getWeekStart().equals( LocalDate.of( 2026, 9, 7 ) ) )
                .singleElement()
                .satisfies( week -> assertThat( week.getFocusSeconds() ).as( "Week focus seconds" ).isEqualTo( 1800L ) );
    }


    @Test
    @DisplayName( "completion rate is completed over completed plus abandoned" )
    void computesCompletionRate() {

        givenDailyFocus( List.of() );
        givenCounts( 3, 1 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, 7 );

        assertThat( response.getCompletionRate() ).as( "Completion rate" ).isEqualTo( 0.75 );
        assertThat( response.getCompletedSessions() ).as( "Completed sessions" ).isEqualTo( 3L );
        assertThat( response.getAbandonedSessions() ).as( "Abandoned sessions" ).isEqualTo( 1L );
    }


    @Test
    @DisplayName( "completion rate is null, not zero, when nothing has finished yet" )
    void completionRateIsNullWithNoHistory() {

        givenDailyFocus( List.of() );
        givenCounts( 0, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, 7 );

        assertThat( response.getCompletionRate() ).as( "Completion rate without history" ).isNull();
        assertThat( response.getCurrentStreakDays() ).as( "Current streak without history" ).isZero();
        assertThat( response.getLongestStreakDays() ).as( "Longest streak without history" ).isZero();
    }


    @Test
    @DisplayName( "streaks come from the days that actually had focus time" )
    void reportsStreaks() {

        givenDailyFocus( List.of(
                day( TODAY.minusDays( 1 ), 1500L, 1L ),
                day( TODAY, 1500L, 1L ) ) );
        givenCounts( 2, 0 );

        AnalyticsResponse response = analyticsService.summarise( user, UTC, 14 );

        assertThat( response.getCurrentStreakDays() ).as( "Current streak days" ).isEqualTo( 2 );
        assertThat( response.getLongestStreakDays() ).as( "Longest streak days" ).isEqualTo( 2 );
    }


    @Test
    @DisplayName( "the zone the caller asked for is passed to the query and echoed back" )
    void bucketsInTheCallersZone() {

        givenDailyFocus( List.of() );
        givenCounts( 0, 0 );

        ZoneId nairobi = ZoneId.of( "Africa/Nairobi" );

        AnalyticsResponse response = analyticsService.summarise( user, nairobi, 7 );

        assertThat( response.getZoneId() ).as( "Returned zone ID" ).isEqualTo( "Africa/Nairobi" );

        org.mockito.Mockito.verify( sessionRepository )
                .findDailyFocus( eq( 1L ), eq( "Africa/Nairobi" ), any() );
    }
}
