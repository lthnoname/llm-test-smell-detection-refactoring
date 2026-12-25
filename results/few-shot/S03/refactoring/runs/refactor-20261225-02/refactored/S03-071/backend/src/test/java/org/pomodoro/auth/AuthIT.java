package org.pomodoro.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.describedAs;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.BaseIT;
import org.pomodoro.service.auth.register.AuthResponse;
import org.pomodoro.service.auth.register.RegisterRequest;

/**
 * @author EN - Sep 8, 2026
 */
class AuthIT extends BaseIT {

    @Test
    @DisplayName( "registering returns 201 and a usable token" )
    void registerReturnsAToken() {

        AuthResponse response = registerAndLogIn( "register" );

        assertThat( response.getToken() ).as( "Registration token" ).isNotBlank();
        assertThat( response.getUserId() ).as( "Registered user ID" ).isNotNull();
        assertThat( response.getExpiresInSeconds() ).as( "Token lifetime in seconds" ).isPositive();

        // The token works on a protected endpoint straight away - no activation step.
        api( response.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( 204 );
    }


    @Test
    @DisplayName( "the password hash never leaves the server" )
    void neverReturnsThePasswordHash() {

        api()
                .body( RegisterRequest.builder()
                        .email( uniqueEmail( "nohash" ) )
                        .password( VALID_PASSWORD )
                        .displayName( "No Hash" )
                        .build() )
                .when()
                .post( REGISTER_URL )
                .then()
                .statusCode( 201 )
                .body( "passwordHash", describedAs( "Password hash must not be returned", nullValue() ) )
                .body( "password", describedAs( "Password must not be returned", nullValue() ) );
    }


    @Test
    @DisplayName( "email is matched case insensitively, so registering twice is a 409" )
    void refusesADuplicateEmail() {

        String email = uniqueEmail( "duplicate" );

        api()
                .body( RegisterRequest.builder()
                        .email( email )
                        .password( VALID_PASSWORD )
                        .displayName( "First" )
                        .build() )
                .when()
                .post( REGISTER_URL )
                .then()
                .statusCode( 201 );

        api()
                .body( RegisterRequest.builder()
                        .email( email.toUpperCase() )
                        .password( VALID_PASSWORD )
                        .displayName( "Second" )
                        .build() )
                .when()
                .post( REGISTER_URL )
                .then()
                .statusCode( 409 )
                .body( "message", equalTo( "That email address is already registered." ) );
    }


    @Test
    @DisplayName( "a malformed body is a 400 that names the fields" )
    void rejectsAMalformedBody() {

        api()
                .body( """
                        { "email": "not-an-email", "password": "", "displayName": "" }
                        """ )
                .when()
                .post( REGISTER_URL )
                .then()
                .statusCode( 400 )
                .body( "fieldErrors.field", describedAs( "Malformed body should identify all invalid fields",
                        containsInAnyOrder( "email", "password", "displayName" ) ) );
    }


    @Test
    @DisplayName( "a configured bound is a 422, not a 400" )
    void rejectsAShortPasswordWith422() {

        api()
                .body( RegisterRequest.builder()
                        .email( uniqueEmail( "short" ) )
                        .password( "short" )
                        .displayName( "Short" )
                        .build() )
                .when()
                .post( REGISTER_URL )
                .then()
                .statusCode( 422 )
                .body( "fieldErrors[0].field", describedAs( "Short password error should identify password", equalTo( "password" ) ) );
    }


    @Test
    @DisplayName( "logging in with the right password returns a token" )
    void logsIn() {

        AuthResponse registered = registerAndLogIn( "login" );

        AuthResponse loggedIn = logIn( registered.getEmail(), VALID_PASSWORD );

        assertThat( loggedIn.getToken() ).as( "Login token" ).isNotBlank();
        assertThat( loggedIn.getUserId() ).as( "Login user ID should match registration" ).isEqualTo( registered.getUserId() );
    }


    @Test
    @DisplayName( "a wrong password and an unknown account give the same 401" )
    void doesNotRevealWhichAccountsExist() {

        AuthResponse registered = registerAndLogIn( "wrongpassword" );

        String wrongPassword =
                api()
                        .body( """
                                { "email": "%s", "password": "definitely-not-it" }
                                """.formatted( registered.getEmail() ) )
                        .when()
                        .post( LOGIN_URL )
                        .then()
                        .statusCode( 401 )
                        .extract()
                        .jsonPath()
                        .getString( "message" );

        String unknownAccount =
                api()
                        .body( """
                                { "email": "nobody@pomodoro.test", "password": "%s" }
                                """.formatted( VALID_PASSWORD ) )
                        .when()
                        .post( LOGIN_URL )
                        .then()
                        .statusCode( 401 )
                        .extract()
                        .jsonPath()
                        .getString( "message" );

        assertThat( wrongPassword ).as( "Login errors should not reveal account existence" ).isEqualTo( unknownAccount );
    }


    @Test
    @DisplayName( "a protected endpoint without a token is a 401 with the standard error body" )
    void protectsEndpointsWithoutAToken() {

        api()
                .when()
                .get( SESSIONS_URL )
                .then()
                .statusCode( 401 )
                .body( "message", describedAs( "Unauthorized response should include a message", notNullValue() ) )
                .body( "path", describedAs( "Unauthorized response should identify the requested path", equalTo( SESSIONS_URL ) ) );
    }


    @Test
    @DisplayName( "a forged or truncated token is rejected, not a 500" )
    void rejectsAGarbageToken() {

        api( "not.a.jwt" )
                .when()
                .get( SESSIONS_URL )
                .then()
                .statusCode( 401 );
    }
}
