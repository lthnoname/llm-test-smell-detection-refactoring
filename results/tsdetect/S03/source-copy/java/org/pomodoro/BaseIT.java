package org.pomodoro;

import static io.restassured.RestAssured.given;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.pomodoro.service.auth.login.LoginRequest;
import org.pomodoro.service.auth.register.AuthResponse;
import org.pomodoro.service.auth.register.RegisterRequest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/**
 * Shared plumbing for every integration test.
 *
 * The application is booted once on a random port against a real Postgres in a container and
 * driven over HTTP by REST Assured, so the tests exercise the whole stack: the security filter
 * chain, the controllers, the services, the validators, Flyway's schema and the SQL that the
 * analytics queries actually run. Nothing is mocked - which matters most for the analytics, whose
 * day bucketing is a native query that no amount of mocking would prove correct.
 *
 * The container is a static field on this base class, so all the IT classes share one database and
 * one Spring context and the suite pays the startup cost once.
 *
 * Setting TEST_DB_URL points the suite at a Postgres that is already running instead of starting a
 * container. That is the escape hatch for a CI runner with no Docker-in-Docker, and for a machine
 * where the Docker daemon works but publishing container ports to the host does not - see the
 * troubleshooting note in the README.
 *
 * @author EN - Sep 8, 2026
 */
@SpringBootTest( webEnvironment = WebEnvironment.RANDOM_PORT )
@ActiveProfiles( "integrationtest" )
public abstract class BaseIT {

    protected static final String API = "/api/v1";

    protected static final String REGISTER_URL = API + "/auth/register";
    protected static final String LOGIN_URL = API + "/auth/login";
    protected static final String SESSIONS_URL = API + "/sessions";
    protected static final String ACTIVE_SESSION_URL = SESSIONS_URL + "/active";
    protected static final String ANALYTICS_URL = API + "/analytics";

    /** Long enough for the configured minimum, and not a real person's password. */
    protected static final String VALID_PASSWORD = "a-valid-test-password";

    /** Null when TEST_DB_URL named a database to use instead of starting one. */
    private static final PostgreSQLContainer<?> POSTGRES = startContainerUnlessToldOtherwise();

    @LocalServerPort
    private int port;

    private static PostgreSQLContainer<?> startContainerUnlessToldOtherwise() {

        if ( environment( "TEST_DB_URL", null ) != null ) {

            return null;
        }

        PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>( "postgres:16-alpine" );

        // Started here rather than by the @Testcontainers extension because the decision above is
        // made at class initialisation. Ryuk removes it when the JVM exits.
        postgres.start();

        return postgres;
    }


    /**
     * Flyway then builds the schema from the same migrations production runs, in whichever
     * database was chosen.
     */
    @DynamicPropertySource
    static void datasourceProperties( DynamicPropertyRegistry registry ) {

        if ( POSTGRES == null ) {

            registry.add( "spring.datasource.url", () -> environment( "TEST_DB_URL", null ) );
            registry.add( "spring.datasource.username",
                    () -> environment( "TEST_DB_USERNAME", "postgres" ) );
            registry.add( "spring.datasource.password",
                    () -> environment( "TEST_DB_PASSWORD", "postgres" ) );
        }
        else {

            registry.add( "spring.datasource.url", POSTGRES::getJdbcUrl );
            registry.add( "spring.datasource.username", POSTGRES::getUsername );
            registry.add( "spring.datasource.password", POSTGRES::getPassword );
        }
    }


    private static String environment( String name, String fallback ) {

        String value = System.getenv( name );
        return value == null || value.isBlank() ? fallback : value;
    }

    private RequestSpecification requestSpecification;

    @BeforeEach
    void configureRestAssured() {

        requestSpecification =
                new RequestSpecBuilder()
                        .setBaseUri( "http://localhost" )
                        .setPort( port )
                        .setContentType( ContentType.JSON )
                        .setAccept( ContentType.JSON )
                        .build();
    }


    /**
     * An anonymous request against the running application.
     */
    protected RequestSpecification api() {

        return given().spec( requestSpecification );
    }


    /**
     * A request carrying the Authorization header JwtAuthenticationFilter expects.
     */
    protected RequestSpecification api( String token ) {

        return api().header( HttpHeaders.AUTHORIZATION, "Bearer " + token );
    }


    /**
     * Every test class shares one database, so identities have to be unique per test rather than
     * per run.
     */
    protected String uniqueEmail( String prefix ) {

        return prefix + "." + UUID.randomUUID().toString().substring( 0, 8 ) + "@pomodoro.test";
    }


    /**
     * Registers a brand new account and hands back the token its endpoints need. Registration logs
     * you straight in, so this is one call rather than a funnel.
     */
    protected AuthResponse registerAndLogIn( String prefix ) {

        return api()
                .body( RegisterRequest.builder()
                        .email( uniqueEmail( prefix ) )
                        .password( VALID_PASSWORD )
                        .displayName( "Test " + prefix )
                        .build() )
                .when()
                .post( REGISTER_URL )
                .then()
                .statusCode( 201 )
                .extract()
                .as( AuthResponse.class );
    }


    protected AuthResponse logIn( String email, String password ) {

        return api()
                .body( LoginRequest.builder().email( email ).password( password ).build() )
                .when()
                .post( LOGIN_URL )
                .then()
                .statusCode( 200 )
                .extract()
                .as( AuthResponse.class );
    }


    /**
     * Starts a session and returns its id.
     */
    protected long startSession( String token, String type, int plannedDurationSeconds ) {

        return api( token )
                .body( "                        { \"type\": \"%s\", \"plannedDurationSeconds\": %d }\n".formatted( type, plannedDurationSeconds ) )
                .when()
                .post( SESSIONS_URL )
                .then()
                .statusCode( 201 )
                .extract()
                .jsonPath()
                .getLong( "id" );
    }
}
