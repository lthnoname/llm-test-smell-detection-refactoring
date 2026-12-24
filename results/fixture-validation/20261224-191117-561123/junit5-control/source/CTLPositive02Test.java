package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CTLPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;
    private static final int ZERO = 0;

    @Test
    public void testForLoopInTestMethod() {
        int total = ZERO;
        int[] operands = {FIRST, SECOND};

        for (int operand : operands) {
            total += operand;
        }

        assertEquals(EXPECTED_SUM, total);
    }
}
