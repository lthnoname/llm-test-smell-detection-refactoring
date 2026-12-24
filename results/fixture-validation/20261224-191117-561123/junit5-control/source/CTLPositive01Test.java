package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

public class CTLPositive01Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;
    private static final int ZERO = 0;

    @Test
    public void testIfStatementInTestMethod() {
        int result = new Calculator().add(FIRST, SECOND);

        if (result > ZERO) {
            assertEquals(EXPECTED_SUM, result, "positive result should match");
        } else {
            assertNotEquals(EXPECTED_SUM, result, "non-positive result should differ");
        }
    }
}
