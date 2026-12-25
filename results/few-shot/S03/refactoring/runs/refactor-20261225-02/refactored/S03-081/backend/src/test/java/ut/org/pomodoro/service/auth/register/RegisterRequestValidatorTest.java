package ut.org.pomodoro.service.auth.register;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.service.auth.register.RegisterRequestValidator;
import org.pomodoro.service.auth.register.RegisterRequestValidatorImpl;
import org.pomodoro.service.shared.exception.ValidationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author EN - Sep 8, 2026
 */
class RegisterRequestValidatorTest {

    private static final String VALID_PASSWORD = "correct-horse";
    private static final String VALID_DISPLAY_NAME = "Elijah";
    private static final int PASSWORD_MINIMUM_LENGTH = 8;
    private static final int PASSWORD_MAXIMUM_LENGTH = 72;
    private static final int DISPLAY_NAME_MINIMUM_LENGTH = 2;
    private static final int DISPLAY_NAME_MAXIMUM_LENGTH = 64;

    private RegisterRequestValidator validator;

    @BeforeEach
    void setUp() {

        validator = new RegisterRequestValidatorImpl();
        ReflectionTestUtils.setField( validator, "passwordMinimumLength", PASSWORD_MINIMUM_LENGTH );
        ReflectionTestUtils.setField( validator, "passwordMaximumLength", PASSWORD_MAXIMUM_LENGTH );
        ReflectionTestUtils.setField( validator, "displayNameMinimumLength", DISPLAY_NAME_MINIMUM_LENGTH );
        ReflectionTestUtils.setField( validator, "displayNameMaximumLength", DISPLAY_NAME_MAXIMUM_LENGTH );
    }


    @Test
    @DisplayName( "accepts details inside the bounds" )
    void acceptsValidDetails() {

        assertThatCode( () -> validator.validate(
                "a@b.com", VALID_PASSWORD, VALID_DISPLAY_NAME ) ).doesNotThrowAnyException();
    }


    @Test
    @DisplayName( "rejects a password under the minimum length" )
    void rejectsShortPassword() {

        assertThatThrownBy( () -> validator.validate( "a@b.com", "short", VALID_DISPLAY_NAME ) )
                .isInstanceOf( ValidationException.class )
                .hasMessageContaining( "not valid" );
    }


    @Test
    @DisplayName( "rejects a password past 72 characters, which BCrypt would silently truncate" )
    void rejectsPasswordBCryptWouldTruncate() {

        assertThatThrownBy( () -> validator.validate(
                "a@b.com", "x".repeat( PASSWORD_MAXIMUM_LENGTH + 1 ), VALID_DISPLAY_NAME ) )
                .isInstanceOfSatisfying( ValidationException.class, exception ->
                        assertThat( exception.getFieldErrors() )
                                .singleElement()
                                .satisfies( error -> {

                                    assertThat( error.getField() ).isEqualTo( "password" );
                                    assertThat( error.getMessage() ).contains( "at most 72" );
                                } ) );
    }


    @Test
    @DisplayName( "reports every broken rule at once rather than one per round trip" )
    void reportsAllFailuresTogether() {

        assertThatThrownBy( () -> validator.validate( "a@b.com", "short", "E" ) )
                .isInstanceOfSatisfying( ValidationException.class, exception ->
                        assertThat( exception.getFieldErrors() )
                                .extracting( error -> error.getField() )
                                .containsExactlyInAnyOrder( "password", "displayName" ) );
    }


    @Test
    @DisplayName( "nulls are validation failures, not NullPointerExceptions" )
    void rejectsNulls() {

        assertThatThrownBy( () -> validator.validate( null, null, null ) )
                .isInstanceOf( ValidationException.class );
    }
}
