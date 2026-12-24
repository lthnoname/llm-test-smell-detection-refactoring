package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
