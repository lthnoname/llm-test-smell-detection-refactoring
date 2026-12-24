package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class DAPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int ZERO = 0;

    @Test
    public void testRepeatsBooleanAssertion() {
        int result = new Calculator().add(FIRST, SECOND);

        assertTrue(result > ZERO, "sum should be positive");
        assertTrue(result > ZERO, "sum should be positive");
    }
}
