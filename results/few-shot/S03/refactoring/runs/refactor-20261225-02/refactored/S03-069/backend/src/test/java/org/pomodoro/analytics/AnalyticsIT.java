package org.pomodoro.analytics;

import static org.hamcrest.Matchers.describedAs;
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
                .body( "todayFocusSeconds", describedAs( "Focus seconds should be zero", equalTo( 0 ) ) )
                .body( "currentStreakDays", describedAs( "Current streak should be zero", equalTo( 0 ) ) )
                .body( "longestStreakDays", describedAs( "Longest streak should be zero", equalTo( 0 ) ) )
                .body( "completedSessions", describedAs( "Completed sessions should be zero", equalTo( 0 ) ) )
                .body( "completionRate", describedAs( "Completion rate should be null without sessions", nullValue() ) )
                .body( "daily", describedAs( "Default daily window should contain 14 days", hasSize( 14 ) ) );
    }


    @Test
    @DisplayName( "a completed session shows up in today's total and starts a streak" )
    void aCompletedSessionIsCounted() {

        AuthResponse user = registerAndLogIn( "counted" );

        completeASession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", describedAs( "One session should be completed", equalTo( 1 ) ) )
                .body( "abandonedSessions", describedAs( "No sessions should be abandoned", equalTo( 0 ) ) )
                .body( "completionRate", describedAs( "Completion rate should be 1", equalTo( 1.0f ) ) )
                .body( "currentStreakDays", describedAs( "Current streak should be one day", equalTo( 1 ) ) )
                .body( "longestStreakDays", describedAs( "Longest streak should be one day", equalTo( 1 ) ) )
                .body( "todayFocusSeconds", describedAs( "Focus seconds should be nonnegative", greaterThanOrEqualTo( 0 ) ) )
                .body( "daily[-1].completedSessions", describedAs( "Today's bucket should contain one completed session", equalTo( 1 ) ) );
    }


    @Test
    @DisplayName( "an abandoned session drags the completion rate down but not the streak" )
    void abandonedSessionsCountAgainstCompletionOnly() {

        AuthResponse user = registerAndLogIn( "abandonrate" );

        completeASession( user.getToken(), "WORK", 1500 );

        long abandoned = startSession( user.getToken(), "WORK", 1500 );
        api( user.getToken() ).when().post( SESSIONS_URL + "/" + abandoned + "/abandon" )
                .then().statusCode( 200 );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", describedAs( "One session should be completed", equalTo( 1 ) ) )
                .body( "abandonedSessions", describedAs( "One session should be abandoned", equalTo( 1 ) ) )
                .body( "completionRate", describedAs( "Completion rate should be one half", equalTo( 0.5f ) ) )
                .body( "currentStreakDays", describedAs( "Current streak should be one day", equalTo( 1 ) ) );
    }


    @Test
    @DisplayName( "breaks are not focus time and are left out of the totals" )
    void breaksAreNotFocusTime() {

        AuthResponse user = registerAndLogIn( "breaks" );

        completeASession( user.getToken(), "SHORT_BREAK", 300 );

        api( user.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", describedAs( "Completed sessions should be zero", equalTo( 0 ) ) )
                .body( "currentStreakDays", describedAs( "Current streak should be zero", equalTo( 0 ) ) )
                .body( "todayFocusSeconds", describedAs( "Focus seconds should be zero", equalTo( 0 ) ) );
    }


    @Test
    @DisplayName( "analytics are per account" )
    void doesNotMixUsersTogether() {

        AuthResponse mine = registerAndLogIn( "myanalytics" );
        AuthResponse theirs = registerAndLogIn( "theiranalytics" );

        completeASession( theirs.getToken(), "WORK", 1500 );

        api( mine.getToken() )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "completedSessions", describedAs( "Completed sessions should be zero", equalTo( 0 ) ) );
    }


    @Test
    @DisplayName( "the days window is honoured and clamped to the configured maximum" )
    void honoursTheDaysParameter() {

        AuthResponse user = registerAndLogIn( "window" );

        api( user.getToken() )
                .queryParam( "days", 7 )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "daily", describedAs( "Requested window should contain 7 days", hasSize( 7 ) ) );

        api( user.getToken() )
                .queryParam( "days", 100000 )
                .when()
                .get( ANALYTICS_URL )
                .then()
                .statusCode( 200 )
                .body( "daily", describedAs( "Daily window should be clamped to 365 days", hasSize( 365 ) ) );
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
                .body( "zoneId", describedAs( "Response should echo the caller's zone", equalTo( "Africa/Nairobi" ) ) );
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
                .body( "fieldErrors[0].field", describedAs( "Invalid zone error should identify zoneId", equalTo( "zoneId" ) ) );
    }


    @Test
    @DisplayName( "analytics need a token" )
    void requiresAuthentication() {

        api().when().get( ANALYTICS_URL ).then().statusCode( 401 );
    }
}
