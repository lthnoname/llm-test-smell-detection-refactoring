package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ARPositive03Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_PRODUCT = 6;

    @Test
    public void testMultiplicationHasTwoUndocumentedAssertions() {
        int result = new Calculator().multiply(FIRST, SECOND);

        assertEquals(EXPECTED_PRODUCT, result);
        assertTrue(result > SECOND);
    }
}
