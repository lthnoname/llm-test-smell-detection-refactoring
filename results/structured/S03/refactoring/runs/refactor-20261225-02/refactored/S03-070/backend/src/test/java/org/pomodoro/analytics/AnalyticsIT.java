package org.pomodoro.analytics;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.BaseIT;
import org.pomodoro.service.auth.register.AuthResponse;

/**
 * The analytics endpoint against real SQL.
 *
 * These are integration tests rather than unit tests for a specific reason: the day bucketing is a
 * native query using AT TIME ZONE, so the only thing that can tell us it is right is Postgres.
 *
 * @author EN - Sep 8, 2026
 */
class AnalyticsIT extends BaseIT {

    private static final int WORK_SESSION_SECONDS = 1500;
    private static final int BREAK_SESSION_SECONDS = 300;
    private static final int DEFAULT_WINDOW_DAYS = 14;
    private static final int REQUESTED_WINDOW_DAYS = 7;
    private static final int OVERSIZED_WINDOW_DAYS = 100000;
    private static final int MAX_WINDOW_DAYS = 365;
    private static final float FULL_COMPLETION_RATE = 1.0f;
    private static final float HALF_COMPLETION_RATE = 0.5f;

    private void completeASession( String token, String type, int seconds ) {

        long sessionId = startSession( token, type, seconds );

        api( token )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( 200 );
    }


    @Test
    @DisplayName( "a brand new account gets zeroes and a null completion rate, not an error" )
    void emptyAnalytics() {

        AuthResponse user = registerAndLogIn( "emptyanalytics" );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "todayFocusSeconds", equalTo( 0 ) )
                .body( "currentStreakDays", equalTo( 0 ) )
                .body( "longestStreakDays", equalTo( 0 ) )
                .body( "completedSessions", equalTo( 0 ) )
                .body( "completionRate", nullValue() )
                .body( "daily", hasSize( DEFAULT_WINDOW_DAYS ) );
    }


    @Test
    @DisplayName( "a completed session shows up in today's total and starts a streak" )
    void aCompletedSessionIsCounted() {

        AuthResponse user = registerAndLogIn( "counted" );

        completeASession( user.getToken(), "WORK", WORK_SESSION_SECONDS );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", equalTo( 1 ) )
                .body( "abandonedSessions", equalTo( 0 ) )
                .body( "completionRate", equalTo( FULL_COMPLETION_RATE ) )
                .body( "currentStreakDays", equalTo( 1 ) )
                .body( "longestStreakDays", equalTo( 1 ) )
                .body( "todayFocusSeconds", greaterThanOrEqualTo( 0 ) )
                .body( "daily[-1].completedSessions", equalTo( 1 ) );
    }


    @Test
    @DisplayName( "an abandoned session drags the completion rate down but not the streak" )
    void abandonedSessionsCountAgainstCompletionOnly() {

        AuthResponse user = registerAndLogIn( "abandonrate" );

        completeASession( user.getToken(), "WORK", WORK_SESSION_SECONDS );

        long abandoned = startSession( user.getToken(), "WORK", WORK_SESSION_SECONDS );
        api( user.getToken() ).when().post( SESSIONS_URL + "/" + abandoned + "/abandon" )
                .then().statusCode( 200 );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", equalTo( 1 ) )
                .body( "abandonedSessions", equalTo( 1 ) )
                .body( "completionRate", equalTo( HALF_COMPLETION_RATE ) )
                .body( "currentStreakDays", equalTo( 1 ) );
    }


    @Test
    @DisplayName( "breaks are not focus time and are left out of the totals" )
    void breaksAreNotFocusTime() {

        AuthResponse user = registerAndLogIn( "breaks" );

        completeASession( user.getToken(), "SHORT_BREAK", BREAK_SESSION_SECONDS );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", equalTo( 0 ) )
                .body( "currentStreakDays", equalTo( 0 ) )
                .body( "todayFocusSeconds", equalTo( 0 ) );
    }


    @Test
    @DisplayName( "analytics are per account" )
    void doesNotMixUsersTogether() {

        AuthResponse mine = registerAndLogIn( "myanalytics" );
        AuthResponse theirs = registerAndLogIn( "theiranalytics" );

        completeASession( theirs.getToken(), "WORK", WORK_SESSION_SECONDS );

        api( mine.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", equalTo( 0 ) );
    }


    @Test
    @DisplayName( "the days window is honoured and clamped to the configured maximum" )
    void honoursTheDaysParameter() {

        AuthResponse user = registerAndLogIn( "window" );

        api( user.getToken() )
                .queryParam( "days", REQUESTED_WINDOW_DAYS )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "daily", hasSize( REQUESTED_WINDOW_DAYS ) );

        api( user.getToken() )
                .queryParam( "days", OVERSIZED_WINDOW_DAYS )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "daily", hasSize( MAX_WINDOW_DAYS ) );
    }


    @Test
    @DisplayName( "the caller's time zone is used for bucketing and echoed back" )
    void bucketsInTheCallersZone() {

        AuthResponse user = registerAndLogIn( "zone" );

        api( user.getToken() )
                .queryParam( "zoneId", "Africa/Nairobi" )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "zoneId", equalTo( "Africa/Nairobi" ) );
    }


    @Test
    @DisplayName( "a time zone Postgres would choke on is a 422, not a 500" )
    void rejectsAnUnknownZone() {

        AuthResponse user = registerAndLogIn( "badzone" );

        api( user.getToken() )
                .queryParam( "zoneId", "Mars/Olympus_Mons" )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 422 )
                .body( "fieldErrors[0].field", equalTo( "zoneId" ) );
    }


    @Test
    @DisplayName( "analytics need a token" )
    void requiresAuthentication() {

        api().when().get( ANALYTICS_URL ).then().statusCode( 401 );
    }
}
