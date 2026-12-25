package ut.org.pomodoro.service.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.pomodoro.service.session.StartSessionRequestValidator;
import org.pomodoro.service.session.StartSessionRequestValidatorImpl;
import org.pomodoro.service.shared.exception.ValidationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The duration bounds come from application.yml via @Value, so the fields are set directly here
 * rather than booting a context to inject them.
 *
 * @author EN - Sep 8, 2026
 */
class StartSessionRequestValidatorTest {

    private static final int MINIMUM = 60;
    private static final int MAXIMUM = 14400;

    private StartSessionRequestValidator validator;

    @BeforeEach
    void setUp() {

        validator = new StartSessionRequestValidatorImpl();
        ReflectionTestUtils.setField( validator, "minimumDurationSeconds", MINIMUM );
        ReflectionTestUtils.setField( validator, "maximumDurationSeconds", MAXIMUM );
    }


    @ParameterizedTest
    @ValueSource( ints = { MINIMUM, 1500, MAXIMUM } )
    @DisplayName( "accepts durations inside the bounds, boundaries included" )
    void acceptsDurationsWithinBounds( int seconds ) {

        assertThatCode( () -> validator.validate( seconds ) ).doesNotThrowAnyException();
    }


    @ParameterizedTest
    @ValueSource( ints = { MINIMUM - 1, 0, -1 } )
    @DisplayName( "rejects anything under the minimum" )
    void rejectsDurationsUnderTheMinimum( int seconds ) {

        assertThatThrownBy( () -> validator.validate( seconds ) )
                .as( "Under-minimum duration must fail validation" )
                .isInstanceOf( ValidationException.class )
                .as( "Validation message must identify the minimum" )
                .hasMessageContaining( "at least 60 seconds" );
    }


    @Test
    @DisplayName( "rejects anything over the maximum" )
    void rejectsDurationsOverTheMaximum() {

        assertThatThrownBy( () -> validator.validate( MAXIMUM + 1 ) )
                .as( "Over-maximum duration must fail validation" )
                .isInstanceOf( ValidationException.class )
                .as( "Validation message must identify the maximum" )
                .hasMessageContaining( "at most 14400 seconds" );
    }


    @Test
    @DisplayName( "reports the rejected field so the form can highlight it" )
    void namesTheField() {

        assertThatThrownBy( () -> validator.validate( 1 ) )
                .as( "Invalid duration must produce a validation exception" )
                .isInstanceOfSatisfying( ValidationException.class, exception ->
                        assertThat( exception.getFieldErrors() )
                                .as( "Validation must report exactly one field error" )
                                .singleElement()
                                .satisfies( error -> assertThat( error.getField() )
                                        .as( "Field error must identify the duration" )
                                        .isEqualTo( "plannedDurationSeconds" ) ) );
    }


    @Test
    @DisplayName( "a null duration is a validation failure, not a NullPointerException" )
    void rejectsNull() {

        assertThatThrownBy( () -> validator.validate( null ) )
                .isInstanceOf( ValidationException.class );
    }
}
