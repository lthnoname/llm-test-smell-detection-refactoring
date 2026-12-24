package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ARPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_DIFFERENCE = -1;
    private static final int ZERO = 0;

    @Test
    public void testSubtractionHasTwoUndocumentedAssertions() {
        int result = new Calculator().subtract(FIRST, SECOND);

        assertEquals(EXPECTED_DIFFERENCE, result);
        assertTrue(result < ZERO);
    }
}
