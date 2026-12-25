package ut.org.pomodoro.helper.streak;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.helper.streak.StreakCalculator;
import org.pomodoro.helper.streak.StreakCalculatorImpl;
import org.pomodoro.helper.streak.Streaks;

/**
 * The streak rules, exhaustively. No Spring, no database - the calculator takes dates and returns
 * two numbers, which is exactly why it was pulled out of the analytics service.
 *
 * @author EN - Sep 8, 2026
 */
class StreakCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of( 2026, 9, 8 );

    private final StreakCalculator calculator = new StreakCalculatorImpl();

    @Test
    @DisplayName( "no active days is a zero streak, not an exception" )
    void noActiveDays() {

        assertThat( calculator.calculate( Set.of(), TODAY ) ).as( "empty input" ).isEqualTo( Streaks.none() );
        assertThat( calculator.calculate( null, TODAY ) ).as( "null input" ).isEqualTo( Streaks.none() );
    }


    @Test
    @DisplayName( "a single day today is a streak of one" )
    void singleDayToday() {

        Streaks streaks = calculator.calculate( Set.of( TODAY ), TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 1 );
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 1 );
    }


    @Test
    @DisplayName( "consecutive days ending today all count" )
    void consecutiveDaysEndingToday() {

        Streaks streaks = calculator.calculate(
                Set.of( TODAY.minusDays( 2 ), TODAY.minusDays( 1 ), TODAY ), TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 3 );
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 3 );
    }


    @Test
    @DisplayName( "a streak that ended yesterday is still current - the day is not over" )
    void yesterdayKeepsTheStreakAlive() {

        Streaks streaks = calculator.calculate(
                Set.of( TODAY.minusDays( 2 ), TODAY.minusDays( 1 ) ), TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 2 );
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 2 );
    }


    @Test
    @DisplayName( "a gap of two days breaks the current streak but not the longest" )
    void aGapBreaksTheCurrentStreak() {

        Streaks streaks = calculator.calculate(
                Set.of( TODAY.minusDays( 3 ), TODAY.minusDays( 2 ) ), TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isZero();
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 2 );
    }


    @Test
    @DisplayName( "the longest streak is remembered even when a later run is shorter" )
    void longestIsNotTheMostRecent() {

        List<LocalDate> days = List.of(
                TODAY.minusDays( 10 ),
                TODAY.minusDays( 9 ),
                TODAY.minusDays( 8 ),
                TODAY.minusDays( 7 ),
                // gap
                TODAY.minusDays( 1 ),
                TODAY );

        Streaks streaks = calculator.calculate( days, TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 2 );
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 4 );
    }


    @Test
    @DisplayName( "two sessions on one day are one day of streak" )
    void duplicateDaysCountOnce() {

        Streaks streaks = calculator.calculate(
                List.of( TODAY, TODAY, TODAY.minusDays( 1 ) ), TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 2 );
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 2 );
    }


    @Test
    @DisplayName( "unsorted input gives the same answer" )
    void orderDoesNotMatter() {

        List<LocalDate> shuffled = List.of(
                TODAY, TODAY.minusDays( 2 ), TODAY.minusDays( 1 ) );

        assertThat( calculator.calculate( shuffled, TODAY ).currentDays() ).isEqualTo( 3 );
    }


    @Test
    @DisplayName( "a day ahead of today - clock skew - is treated as current, not as a break" )
    void aDayInTheFutureIsStillCurrent() {

        Streaks streaks = calculator.calculate( Set.of( TODAY.plusDays( 1 ) ), TODAY );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 1 );
    }


    @Test
    @DisplayName( "a run that crosses a month boundary is still consecutive" )
    void crossesAMonthBoundary() {

        LocalDate firstOfSeptember = LocalDate.of( 2026, 9, 1 );

        Streaks streaks = calculator.calculate(
                Set.of( firstOfSeptember.minusDays( 1 ), firstOfSeptember ),
                firstOfSeptember );

        assertThat( streaks.currentDays() ).as( "current streak length" ).isEqualTo( 2 );
        assertThat( streaks.longestDays() ).as( "longest streak length" ).isEqualTo( 2 );
    }
}
