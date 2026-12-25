package org.pomodoro.blog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.pomodoro.BaseIT;
import org.pomodoro.service.auth.register.AuthResponse;

import io.restassured.path.json.JsonPath;

/**
 * The blog and reading time over real HTTP, against the real schema and the posts V4 seeds.
 *
 * This is where the three query styles are proven rather than asserted: the Criteria search's
 * EXISTS subqueries, the HQL aggregate with its FILTER clause and the native engagement report all
 * run against PostgreSQL here, which no mock could stand in for.
 *
 * The integration test profile shrinks the reading rules - 6000 words a minute, a check after one
 * second - so a post can be read, and a check issued, in a little over a second of real time.
 *
 * @author EN - Sep 10, 2026
 */
class BlogIT extends BaseIT {

    private static final String POSTS_URL = API + "/blog/posts";
    private static final String READING_URL = API + "/reading";
    private static final String SUMMARY_URL = READING_URL + "/summary";

    private static final String NEWEST_POST = "how-reading-time-is-measured";
    private static final String BREAKS_POST = "taking-breaks-seriously";

    private static final int SEEDED_POST_COUNT = 4;
    private static final int MINIMUM_BREAKS_POST_WORD_COUNT = 100;
    private static final int FULL_SCROLL_PERCENT = 100;
    private static final int PARTIAL_SCROLL_PERCENT = 10;
    private static final int ENGAGEMENT_SCROLL_PERCENT = 30;
    private static final int UNREAD_POST_COUNT_AFTER_READING = 2;

    /** Past the one second the integration test profile needs for a check and a finished read. */
    private static final long ONE_SECOND_AND_A_BIT = 1_200;

    private long postIdOf( String token, String slug ) {

        return api( token ).when().get( POSTS_URL + "/" + slug )
                .then().statusCode( 200 ).extract().jsonPath().getLong( "id" );
    }


    private JsonPath open( String token, long postId ) {

        return api( token )
                .body( "{ \"postId\": %d }".formatted( postId ) )
                .when().post( READING_URL )
                .then().statusCode( 200 ).extract().jsonPath();
    }


    private JsonPath heartbeat( String token, long readingId, int scrollPercent ) {

        return api( token )
                .body( "{ \"scrollPercent\": %d }".formatted( scrollPercent ) )
                .when().post( READING_URL + "/" + readingId + "/heartbeat" )
                .then().statusCode( 200 ).extract().jsonPath();
    }


    /** Opens a post, stays on it for a little over a second, and reports in scrolled this far. */
    private JsonPath readFor( String token, String slug, int scrollPercent ) throws Exception {

        long readingId = open( token, postIdOf( token, slug ) ).getLong( "id" );

        Thread.sleep( ONE_SECOND_AND_A_BIT );

        return heartbeat( token, readingId, scrollPercent );
    }


    private List<String> slugsFor( String token, String query ) {

        return api( token ).when().get( POSTS_URL + query )
                .then().statusCode( 200 ).extract().jsonPath().getList( "content.slug" );
    }


    @Test
    @DisplayName( "lists the seeded posts newest first, without their bodies" )
    void listsThePosts() {

        AuthResponse user = registerAndLogIn( "bloglist" );

        api( user.getToken() )
                .when().get( POSTS_URL )
                .then()
                .statusCode( 200 )
                .body( "totalElements", equalTo( SEEDED_POST_COUNT ) )
                .body( "content[0].slug", equalTo( NEWEST_POST ) )
                .body( "content[0].body", nullValue() )
                .body( "content[0].estimatedReadingMinutes", equalTo( 1 ) )
                .body( "content.myProgress", everyItem( equalTo( "UNREAD" ) ) );
    }


    @Test
    @DisplayName( "the keyword filter matches title, summary or body, and treats % literally" )
    void filtersByKeyword() {

        AuthResponse user = registerAndLogIn( "blogkeyword" );

        assertThat( slugsFor( user.getToken(), "?keyword=BREAKS" ) ).containsExactly( BREAKS_POST );
        assertThat( slugsFor( user.getToken(), "?keyword=100%25" ) ).isEmpty();
    }


    @Test
    @DisplayName( "a reading time filter under a minute is a 422 naming the field" )
    void rejectsANonsenseReadingTime() {

        AuthResponse user = registerAndLogIn( "blogminutes" );

        api( user.getToken() )
                .when().get( POSTS_URL + "?maxReadingMinutes=0" )
                .then()
                .statusCode( 422 )
                .body( "fieldErrors[0].field", equalTo( "maxReadingMinutes" ) );
    }


    @Test
    @DisplayName( "an unknown progress value is a 400, not a 500" )
    void rejectsAnUnknownProgress() {

        AuthResponse user = registerAndLogIn( "blogprogress" );

        api( user.getToken() ).when().get( POSTS_URL + "?progress=SKIMMED" )
                .then().statusCode( 400 );
    }


    @Test
    @DisplayName( "one post comes with its body; an unknown slug is a 404" )
    void findsOnePost() {

        AuthResponse user = registerAndLogIn( "blogone" );

        api( user.getToken() )
                .when().get( POSTS_URL + "/" + BREAKS_POST )
                .then()
                .statusCode( 200 )
                .body( "title", equalTo( "Taking breaks seriously" ) )
                .body( "body", notNullValue() )
                .body( "wordCount", greaterThanOrEqualTo( MINIMUM_BREAKS_POST_WORD_COUNT ) );

        api( user.getToken() ).when().get( POSTS_URL + "/no-such-post" ).then().statusCode( 404 );
    }


    /**
     * The Criteria search's progress filter is a correlated EXISTS subquery against the caller's
     * reading sessions. This drives all three branches of it.
     */
    @Test
    @DisplayName( "the progress filter follows what the caller has actually read" )
    void filtersByProgress() throws Exception {

        AuthResponse user = registerAndLogIn( "blogfilter" );
        String token = user.getToken();

        JsonPath finished = readFor( token, BREAKS_POST, FULL_SCROLL_PERCENT );
        assertThat( finished.getBoolean( "completed" ) ).isTrue();

        // Opened and credited, but scrolled only a little way down.
        long started = open( token, postIdOf( token, NEWEST_POST ) ).getLong( "id" );
        Thread.sleep( ONE_SECOND_AND_A_BIT );
        heartbeat( token, started, PARTIAL_SCROLL_PERCENT );

        assertThat( slugsFor( token, "?progress=FINISHED" ) ).containsExactly( BREAKS_POST );
        assertThat( slugsFor( token, "?progress=IN_PROGRESS" ) ).containsExactly( NEWEST_POST );
        assertThat( slugsFor( token, "?progress=UNREAD" ) )
                .hasSize( UNREAD_POST_COUNT_AFTER_READING )
                .doesNotContain( BREAKS_POST, NEWEST_POST );

        // And somebody else's reading does not leak into a new reader's filter.
        AuthResponse newcomer = registerAndLogIn( "blogfilternew" );
        assertThat( slugsFor( newcomer.getToken(), "?progress=UNREAD" ) ).hasSize( SEEDED_POST_COUNT );
    }


    @Test
    @DisplayName( "opening a post twice resumes the one session rather than starting a second" )
    void openingIsIdempotent() {

        AuthResponse user = registerAndLogIn( "blogidempotent" );
        long postId = postIdOf( user.getToken(), BREAKS_POST );

        long first = open( user.getToken(), postId ).getLong( "id" );
        long second = open( user.getToken(), postId ).getLong( "id" );

        assertThat( second ).isEqualTo( first );
    }


    @Test
    @DisplayName( "a duration sent by the browser is ignored - the server credits the time" )
    void ignoresAClientSuppliedDuration() {

        AuthResponse user = registerAndLogIn( "blogclientclock" );
        long readingId = open( user.getToken(), postIdOf( user.getToken(), BREAKS_POST ) )
                .getLong( "id" );

        api( user.getToken() )
                .body( """
                        { "scrollPercent": 100, "activeSeconds": 9999, "completed": true }
                        """ )
                .when().post( READING_URL + "/" + readingId + "/heartbeat" )
                .then()
                .statusCode( 200 )
                .body( "activeSeconds", equalTo( 0 ) )
                .body( "completed", equalTo( false ) );
    }


    @Test
    @DisplayName( "a scroll position outside 0 - 100 is a 400" )
    void rejectsAnImpossibleScroll() {

        AuthResponse user = registerAndLogIn( "blogscroll" );
        long readingId = open( user.getToken(), postIdOf( user.getToken(), BREAKS_POST ) )
                .getLong( "id" );

        api( user.getToken() )
                .body( "{ \"scrollPercent\": 150 }" )
                .when().post( READING_URL + "/" + readingId + "/heartbeat" )
                .then().statusCode( 400 );
    }


    @Test
    @DisplayName( "an engagement check is issued, refused with a wrong token and accepted with the right one" )
    void answersAnEngagementCheck() throws Exception {

        AuthResponse user = registerAndLogIn( "blogcheck" );

        JsonPath afterReading = readFor( user.getToken(), NEWEST_POST, ENGAGEMENT_SCROLL_PERCENT );

        long readingId = afterReading.getLong( "id" );
        String checkToken = afterReading.getString( "engagementCheck.token" );

        assertThat( checkToken ).isNotBlank();
        assertThat( afterReading.getInt( "engagementCheck.secondsRemaining" ) ).isPositive();

        api( user.getToken() )
                .body( "{ \"token\": \"not-the-token\" }" )
                .when().post( READING_URL + "/" + readingId + "/engagement" )
                .then().statusCode( 409 );

        api( user.getToken() )
                .body( "{ \"token\": \"%s\" }".formatted( checkToken ) )
                .when().post( READING_URL + "/" + readingId + "/engagement" )
                .then()
                .statusCode( 200 )
                .body( "engagementChecksPassed", equalTo( 1 ) )
                .body( "engagementCheck", nullValue() )
                .body( "timerPaused", equalTo( false ) );

        // Answering the same check twice - a second tab - is a conflict, not a second pass.
        api( user.getToken() )
                .body( "{ \"token\": \"%s\" }".formatted( checkToken ) )
                .when().post( READING_URL + "/" + readingId + "/engagement" )
                .then().statusCode( 409 );
    }


    @Test
    @DisplayName( "another reader's session id is a 404, and unknown posts cannot be opened" )
    void cannotTouchSomebodyElsesReading() {

        AuthResponse owner = registerAndLogIn( "blogowner" );
        AuthResponse intruder = registerAndLogIn( "blogintruder" );

        long readingId = open( owner.getToken(), postIdOf( owner.getToken(), BREAKS_POST ) )
                .getLong( "id" );

        api( intruder.getToken() )
                .body( "{ \"scrollPercent\": 100 }" )
                .when().post( READING_URL + "/" + readingId + "/heartbeat" )
                .then().statusCode( 404 );

        api( intruder.getToken() )
                .body( "{ \"postId\": 999999 }" )
                .when().post( READING_URL )
                .then().statusCode( 404 );
    }


    /**
     * The summary is one response built from an HQL aggregate, an HQL constructor expression and
     * the native engagement report.
     */
    @Test
    @DisplayName( "the summary totals the caller's reading and ranks posts across everybody" )
    void summarisesReading() throws Exception {

        AuthResponse user = registerAndLogIn( "blogsummary" );

        api( user.getToken() )
                .when().get( SUMMARY_URL )
                .then()
                .statusCode( 200 )
                .body( "postsStarted", equalTo( 0 ) )
                .body( "totalActiveSeconds", equalTo( 0 ) )
                .body( "engagementRate", nullValue() );

        readFor( user.getToken(), BREAKS_POST, FULL_SCROLL_PERCENT );

        api( user.getToken() )
                .when().get( SUMMARY_URL )
                .then()
                .statusCode( 200 )
                .body( "postsStarted", equalTo( 1 ) )
                .body( "postsFinished", equalTo( 1 ) )
                .body( "totalActiveSeconds", greaterThanOrEqualTo( 1 ) )
                .body( "recent[0].slug", equalTo( BREAKS_POST ) )
                .body( "recent[0].completed", equalTo( true ) )
                .body( "mostRead.slug", hasItem( BREAKS_POST ) )
                .body( "mostRead.find { it.slug == '%s' }.medianActiveSeconds".formatted(
                        BREAKS_POST ), greaterThanOrEqualTo( 1 ) );
    }
}
