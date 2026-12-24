package fixture;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class DAPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int ZERO = 0;

    @Test
    public void testRepeatsBooleanAssertion() {
        int result = new Calculator().add(FIRST, SECOND);

        assertTrue("sum should be positive", result > ZERO);
        assertTrue("sum should be positive", result > ZERO);
    }
}
