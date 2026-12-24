package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ARNegativeControlTest {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;
    private static final int ZERO = 0;

    @Test
    public void testDocumentedAssertionsAreNotAssertionRoulette() {
        int result = new Calculator().add(FIRST, SECOND);

        assertEquals(EXPECTED_SUM, result, "sum should match");
        assertTrue(result > ZERO, "sum should be positive");
    }
}
