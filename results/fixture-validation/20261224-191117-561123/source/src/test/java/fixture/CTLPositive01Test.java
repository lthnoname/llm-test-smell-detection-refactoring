package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

public class CTLPositive01Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;
    private static final int ZERO = 0;

    @Test
    public void testIfStatementInTestMethod() {
        int result = new Calculator().add(FIRST, SECOND);

        if (result > ZERO) {
            assertEquals("positive result should match", EXPECTED_SUM, result);
        } else {
            assertNotEquals("non-positive result should differ", EXPECTED_SUM, result);
        }
    }
}
