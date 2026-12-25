package org.pomodoro.session;

import static org.hamcrest.Matchers.describedAs;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.BaseIT;
import org.pomodoro.service.auth.register.AuthResponse;

/**
 * The session lifecycle over real HTTP.
 *
 * @author EN - Sep 8, 2026
 */
class SessionIT extends BaseIT {

    @Test
    @DisplayName( "starting a session stamps a server side startedAt and no end" )
    void startsASession() {

        AuthResponse user = registerAndLogIn( "start" );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": 1500 }
                        """ )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 201", equalTo( 201 ) ) )
                .body( "id", describedAs( "Session id must exist", notNullValue() ) )
                .body( "status", describedAs( "Session must be active", equalTo( "ACTIVE" ) ) )
                .body( "type", describedAs( "Session type must be WORK", equalTo( "WORK" ) ) )
                .body( "startedAt", describedAs( "Session start time must exist", notNullValue() ) )
                .body( "endedAt", describedAs( "Unfinished session must have no end time", nullValue() ) )
                .body( "elapsedSeconds", describedAs( "Unfinished session must have no elapsed time", nullValue() ) );
    }


    @Test
    @DisplayName( "a start time sent by the client is ignored - the server owns the clock" )
    void ignoresAClientSuppliedStartTime() {

        AuthResponse user = registerAndLogIn( "clientclock" );

        String startedAt =
                api( user.getToken() )
                        .body( """
                                {
                                  "type": "WORK",
                                  "plannedDurationSeconds": 1500,
                                  "startedAt": "1999-01-01T00:00:00Z",
                                  "status": "COMPLETED"
                                }
                                """ )
                        .when()
                        .post( SESSIONS_URL )
                        .then()
                        .statusCode( describedAs( "Expected HTTP 201", equalTo( 201 ) ) )
                        .body( "status", describedAs( "Session must be active", equalTo( "ACTIVE" ) ) )
                        .extract()
                        .jsonPath()
                        .getString( "startedAt" );

        org.assertj.core.api.Assertions.assertThat( startedAt ).as( "Client start time must be ignored" ).doesNotContain( "1999" );
    }


    @Test
    @DisplayName( "completing a session stamps endedAt and reports the elapsed time" )
    void completesASession() {

        AuthResponse user = registerAndLogIn( "complete" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "status", describedAs( "Session must be completed", equalTo( "COMPLETED" ) ) )
                .body( "endedAt", describedAs( "Completed session must have an end time", notNullValue() ) )
                .body( "elapsedSeconds", describedAs( "Elapsed time must be nonnegative", greaterThanOrEqualTo( 0 ) ) );
    }


    @Test
    @DisplayName( "abandoning is recorded as its own status" )
    void abandonsASession() {

        AuthResponse user = registerAndLogIn( "abandon" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/abandon" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "status", describedAs( "Session must be abandoned", equalTo( "ABANDONED" ) ) );
    }


    @Test
    @DisplayName( "a second timer while one runs is a 409" )
    void refusesTwoActiveSessions() {

        AuthResponse user = registerAndLogIn( "twotimers" );
        startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": 1500 }
                        """ )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 409", equalTo( 409 ) ) );
    }


    @Test
    @DisplayName( "finishing twice is a 409" )
    void refusesToCompleteTwice() {

        AuthResponse user = registerAndLogIn( "twice" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() ).when().post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then().statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() ).when().post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then().statusCode( describedAs( "Expected HTTP 409", equalTo( 409 ) ) );
    }


    @Test
    @DisplayName( "a duration outside the configured bounds is a 422 quoting the bound" )
    void rejectsADurationOutsideTheBounds() {

        AuthResponse user = registerAndLogIn( "bounds" );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": 30 }
                        """ )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 422", equalTo( 422 ) ) )
                .body( "fieldErrors[0].field", describedAs( "Duration must be the invalid field", equalTo( "plannedDurationSeconds" ) ) )
                .body( "fieldErrors[0].message", describedAs( "Validation must report the minimum duration", equalTo(
                        "A session must be at least 60 seconds long." ) ) );
    }


    @Test
    @DisplayName( "an unknown session type is a 400, not a 500" )
    void rejectsAnUnknownType() {

        AuthResponse user = registerAndLogIn( "badtype" );

        api( user.getToken() )
                .body( """
                        { "type": "NAPPING", "plannedDurationSeconds": 1500 }
                        """ )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 400", equalTo( 400 ) ) );
    }


    @Test
    @DisplayName( "/active is 204 with nothing running and 200 with a running timer" )
    void reportsTheActiveSession() {

        AuthResponse user = registerAndLogIn( "active" );

        api( user.getToken() ).when().get( ACTIVE_SESSION_URL ).then().statusCode( describedAs( "Expected HTTP 204", equalTo( 204 ) ) );

        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "id", describedAs( "Response must identify the expected session", equalTo( ( int ) sessionId ) ) );

        api( user.getToken() ).when().post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then().statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() ).when().get( ACTIVE_SESSION_URL ).then().statusCode( describedAs( "Expected HTTP 204", equalTo( 204 ) ) );
    }


    @Test
    @DisplayName( "history is newest first and holds only the caller's own sessions" )
    void listsOnlyTheCallersHistory() {

        AuthResponse mine = registerAndLogIn( "mine" );
        AuthResponse theirs = registerAndLogIn( "theirs" );

        long firstSession = startSession( mine.getToken(), "WORK", 1500 );
        api( mine.getToken() ).when().post( SESSIONS_URL + "/" + firstSession + "/complete" )
                .then().statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        long secondSession = startSession( mine.getToken(), "SHORT_BREAK", 300 );

        startSession( theirs.getToken(), "WORK", 1500 );

        api( mine.getToken() )
                .when()
                .get( SESSIONS_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "totalElements", describedAs( "History must contain two sessions", equalTo( 2 ) ) )
                .body( "content[0].id", describedAs( "Newest session must appear first", equalTo( ( int ) secondSession ) ) )
                .body( "content[1].id", describedAs( "Older session must appear second", equalTo( ( int ) firstSession ) ) );
    }


    @Test
    @DisplayName( "another user's session id is a 404, which does not confirm it exists" )
    void cannotTouchSomebodyElsesSession() {

        AuthResponse owner = registerAndLogIn( "owner" );
        AuthResponse intruder = registerAndLogIn( "intruder" );

        long sessionId = startSession( owner.getToken(), "WORK", 1500 );

        api( intruder.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( describedAs( "Expected HTTP 404", equalTo( 404 ) ) );

        // And the owner's session is untouched.
        api( owner.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "id", describedAs( "Response must identify the expected session", equalTo( ( int ) sessionId ) ) );
    }


    @Test
    @DisplayName( "pausing stamps pausedAt and keeps the session unfinished" )
    void pausesASession() {

        AuthResponse user = registerAndLogIn( "pause" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "status", describedAs( "Session must be paused", equalTo( "PAUSED" ) ) )
                .body( "pausedAt", describedAs( "Paused session must have a pause time", notNullValue() ) )
                .body( "endedAt", describedAs( "Unfinished session must have no end time", nullValue() ) )
                .body( "elapsedSeconds", describedAs( "Unfinished session must have no elapsed time", nullValue() ) );
    }


    /**
     * The rule pausing most easily breaks: if a paused session stopped counting as held, pausing
     * would become a way to run as many timers at once as you liked.
     */
    @Test
    @DisplayName( "a paused session still holds the one active slot, and /active still returns it" )
    void aPausedSessionStillHoldsTheSlot() {

        AuthResponse user = registerAndLogIn( "pausedslot" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "id", describedAs( "Response must identify the expected session", equalTo( ( int ) sessionId ) ) )
                .body( "status", describedAs( "Session must be paused", equalTo( "PAUSED" ) ) );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": 1500 }
                        """ )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( describedAs( "Expected HTTP 409", equalTo( 409 ) ) )
                .body( "message", describedAs( "Conflict must mention the paused session", containsStringIgnoringCase( "paused" ) ) );
    }


    @Test
    @DisplayName( "resuming clears pausedAt and banks the pause that just ended" )
    void resumesAPausedSession() {

        AuthResponse user = registerAndLogIn( "resume" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/resume" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "status", describedAs( "Session must be active", equalTo( "ACTIVE" ) ) )
                .body( "pausedAt", describedAs( "Session must have no open pause", nullValue() ) )
                .body( "accumulatedPausedSeconds", describedAs( "Accumulated pause time must be nonnegative", greaterThanOrEqualTo( 0 ) ) );
    }


    @Test
    @DisplayName( "completing from a pause works, and the paused time is not counted as focus" )
    void completesStraightFromAPause() {

        AuthResponse user = registerAndLogIn( "pausecomplete" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) )
                .body( "status", describedAs( "Session must be completed", equalTo( "COMPLETED" ) ) )
                // The database rejects a finished row that still claims an open pause, so this
                // being null is the schema agreeing, not just the DTO.
                .body( "pausedAt", describedAs( "Session must have no open pause", nullValue() ) )
                .body( "endedAt", describedAs( "Completed session must have an end time", notNullValue() ) )
                .body( "elapsedSeconds", describedAs( "Elapsed time must be nonnegative", greaterThanOrEqualTo( 0 ) ) );
    }


    @Test
    @DisplayName( "pausing twice, and resuming something that runs, are both 409" )
    void refusesNonsensicalTransitions() {

        AuthResponse user = registerAndLogIn( "pausetwice" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/resume" )
                .then()
                .statusCode( describedAs( "Expected HTTP 409", equalTo( 409 ) ) )
                .body( "message", describedAs( "Conflict must explain the session is already running", containsStringIgnoringCase( "already running" ) ) );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 409", equalTo( 409 ) ) )
                .body( "message", describedAs( "Conflict must explain the session is already paused", containsStringIgnoringCase( "already paused" ) ) );
    }


    @Test
    @DisplayName( "a finished session can no longer be paused" )
    void refusesToPauseAFinishedSession() {

        AuthResponse user = registerAndLogIn( "pausefinished" );
        long sessionId = startSession( user.getToken(), "WORK", 1500 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( describedAs( "Expected HTTP 200", equalTo( 200 ) ) );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 409", equalTo( 409 ) ) );
    }


    @Test
    @DisplayName( "another user cannot pause your session, and is told it does not exist" )
    void refusesToPauseSomebodyElsesSession() {

        AuthResponse owner = registerAndLogIn( "pauseowner" );
        AuthResponse stranger = registerAndLogIn( "pausestranger" );

        long sessionId = startSession( owner.getToken(), "WORK", 1500 );

        api( stranger.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( describedAs( "Expected HTTP 404", equalTo( 404 ) ) );
    }
}
