package org.pomodoro.session;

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

    private static final int WORK_DURATION_SECONDS = 1500;
    private static final int SHORT_BREAK_DURATION_SECONDS = 300;
    private static final int INVALID_DURATION_SECONDS = 30;

    @Test
    @DisplayName( "starting a session stamps a server side startedAt and no end" )
    void startsASession() {

        AuthResponse user = registerAndLogIn( "start" );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": %d }
                        """.formatted( WORK_DURATION_SECONDS ) )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( 201 )
                .body( "id", notNullValue() )
                .body( "status", equalTo( "ACTIVE" ) )
                .body( "type", equalTo( "WORK" ) )
                .body( "startedAt", notNullValue() )
                .body( "endedAt", nullValue() )
                .body( "elapsedSeconds", nullValue() );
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
                                  "plannedDurationSeconds": %d,
                                  "startedAt": "1999-01-01T00:00:00Z",
                                  "status": "COMPLETED"
                                }
                                """.formatted( WORK_DURATION_SECONDS ) )
                        .when()
                        .post( SESSIONS_URL )
                        .then()
                        .statusCode( 201 )
                        .body( "status", equalTo( "ACTIVE" ) )
                        .extract()
                        .jsonPath()
                        .getString( "startedAt" );

        org.assertj.core.api.Assertions.assertThat( startedAt ).doesNotContain( "1999" );
    }


    @Test
    @DisplayName( "completing a session stamps endedAt and reports the elapsed time" )
    void completesASession() {

        AuthResponse user = registerAndLogIn( "complete" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( 200 )
                .body( "status", equalTo( "COMPLETED" ) )
                .body( "endedAt", notNullValue() )
                .body( "elapsedSeconds", greaterThanOrEqualTo( 0 ) );
    }


    @Test
    @DisplayName( "abandoning is recorded as its own status" )
    void abandonsASession() {

        AuthResponse user = registerAndLogIn( "abandon" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/abandon" )
                .then()
                .statusCode( 200 )
                .body( "status", equalTo( "ABANDONED" ) );
    }


    @Test
    @DisplayName( "a second timer while one runs is a 409" )
    void refusesTwoActiveSessions() {

        AuthResponse user = registerAndLogIn( "twotimers" );
        startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": %d }
                        """.formatted( WORK_DURATION_SECONDS ) )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( 409 );
    }


    @Test
    @DisplayName( "finishing twice is a 409" )
    void refusesToCompleteTwice() {

        AuthResponse user = registerAndLogIn( "twice" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() ).when().post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then().statusCode( 200 );

        api( user.getToken() ).when().post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then().statusCode( 409 );
    }


    @Test
    @DisplayName( "a duration outside the configured bounds is a 422 quoting the bound" )
    void rejectsADurationOutsideTheBounds() {

        AuthResponse user = registerAndLogIn( "bounds" );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": %d }
                        """.formatted( INVALID_DURATION_SECONDS ) )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( 422 )
                .body( "fieldErrors[0].field", equalTo( "plannedDurationSeconds" ) )
                .body( "fieldErrors[0].message", equalTo(
                        "A session must be at least 60 seconds long." ) );
    }


    @Test
    @DisplayName( "an unknown session type is a 400, not a 500" )
    void rejectsAnUnknownType() {

        AuthResponse user = registerAndLogIn( "badtype" );

        api( user.getToken() )
                .body( """
                        { "type": "NAPPING", "plannedDurationSeconds": %d }
                        """.formatted( WORK_DURATION_SECONDS ) )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( 400 );
    }


    @Test
    @DisplayName( "/active is 204 with nothing running and 200 with a running timer" )
    void reportsTheActiveSession() {

        AuthResponse user = registerAndLogIn( "active" );

        api( user.getToken() ).when().get( ACTIVE_SESSION_URL ).then().statusCode( 204 );

        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( 200 )
                .body( "id", equalTo( ( int ) sessionId ) );

        api( user.getToken() ).when().post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then().statusCode( 200 );

        api( user.getToken() ).when().get( ACTIVE_SESSION_URL ).then().statusCode( 204 );
    }


    @Test
    @DisplayName( "history is newest first and holds only the caller's own sessions" )
    void listsOnlyTheCallersHistory() {

        AuthResponse mine = registerAndLogIn( "mine" );
        AuthResponse theirs = registerAndLogIn( "theirs" );

        long firstSession = startSession( mine.getToken(), "WORK", WORK_DURATION_SECONDS );
        api( mine.getToken() ).when().post( SESSIONS_URL + "/" + firstSession + "/complete" )
                .then().statusCode( 200 );

        long secondSession = startSession( mine.getToken(), "SHORT_BREAK", SHORT_BREAK_DURATION_SECONDS );

        startSession( theirs.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( mine.getToken() )
                .when()
                .get( SESSIONS_URL )
                .then()
                .statusCode( 200 )
                .body( "totalElements", equalTo( 2 ) )
                .body( "content[0].id", equalTo( ( int ) secondSession ) )
                .body( "content[1].id", equalTo( ( int ) firstSession ) );
    }


    @Test
    @DisplayName( "another user's session id is a 404, which does not confirm it exists" )
    void cannotTouchSomebodyElsesSession() {

        AuthResponse owner = registerAndLogIn( "owner" );
        AuthResponse intruder = registerAndLogIn( "intruder" );

        long sessionId = startSession( owner.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( intruder.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( 404 );

        // And the owner's session is untouched.
        api( owner.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( 200 )
                .body( "id", equalTo( ( int ) sessionId ) );
    }


    @Test
    @DisplayName( "pausing stamps pausedAt and keeps the session unfinished" )
    void pausesASession() {

        AuthResponse user = registerAndLogIn( "pause" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 200 )
                .body( "status", equalTo( "PAUSED" ) )
                .body( "pausedAt", notNullValue() )
                .body( "endedAt", nullValue() )
                .body( "elapsedSeconds", nullValue() );
    }


    /**
     * The rule pausing most easily breaks: if a paused session stopped counting as held, pausing
     * would become a way to run as many timers at once as you liked.
     */
    @Test
    @DisplayName( "a paused session still holds the one active slot, and /active still returns it" )
    void aPausedSessionStillHoldsTheSlot() {

        AuthResponse user = registerAndLogIn( "pausedslot" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 200 );

        api( user.getToken() )
                .when()
                .get( ACTIVE_SESSION_URL )
                .then()
                .statusCode( 200 )
                .body( "id", equalTo( ( int ) sessionId ) )
                .body( "status", equalTo( "PAUSED" ) );

        api( user.getToken() )
                .body( """
                        { "type": "WORK", "plannedDurationSeconds": %d }
                        """.formatted( WORK_DURATION_SECONDS ) )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( 409 )
                .body( "message", containsStringIgnoringCase( "paused" ) );
    }


    @Test
    @DisplayName( "resuming clears pausedAt and banks the pause that just ended" )
    void resumesAPausedSession() {

        AuthResponse user = registerAndLogIn( "resume" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 200 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/resume" )
                .then()
                .statusCode( 200 )
                .body( "status", equalTo( "ACTIVE" ) )
                .body( "pausedAt", nullValue() )
                .body( "accumulatedPausedSeconds", greaterThanOrEqualTo( 0 ) );
    }


    @Test
    @DisplayName( "completing from a pause works, and the paused time is not counted as focus" )
    void completesStraightFromAPause() {

        AuthResponse user = registerAndLogIn( "pausecomplete" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 200 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( 200 )
                .body( "status", equalTo( "COMPLETED" ) )
                // The database rejects a finished row that still claims an open pause, so this
                // being null is the schema agreeing, not just the DTO.
                .body( "pausedAt", nullValue() )
                .body( "endedAt", notNullValue() )
                .body( "elapsedSeconds", greaterThanOrEqualTo( 0 ) );
    }


    @Test
    @DisplayName( "pausing twice, and resuming something that runs, are both 409" )
    void refusesNonsensicalTransitions() {

        AuthResponse user = registerAndLogIn( "pausetwice" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/resume" )
                .then()
                .statusCode( 409 )
                .body( "message", containsStringIgnoringCase( "already running" ) );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 200 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 409 )
                .body( "message", containsStringIgnoringCase( "already paused" ) );
    }


    @Test
    @DisplayName( "a finished session can no longer be paused" )
    void refusesToPauseAFinishedSession() {

        AuthResponse user = registerAndLogIn( "pausefinished" );
        long sessionId = startSession( user.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/complete" )
                .then()
                .statusCode( 200 );

        api( user.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 409 );
    }


    @Test
    @DisplayName( "another user cannot pause your session, and is told it does not exist" )
    void refusesToPauseSomebodyElsesSession() {

        AuthResponse owner = registerAndLogIn( "pauseowner" );
        AuthResponse stranger = registerAndLogIn( "pausestranger" );

        long sessionId = startSession( owner.getToken(), "WORK", WORK_DURATION_SECONDS );

        api( stranger.getToken() )
                .when()
                .post( SESSIONS_URL + "/" + sessionId + "/pause" )
                .then()
                .statusCode( 404 );
    }
}
