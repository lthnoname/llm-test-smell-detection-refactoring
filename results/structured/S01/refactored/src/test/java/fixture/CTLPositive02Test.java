package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CTLPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;
    @Test
    public void testForLoopInTestMethod() {
        assertEquals("operand sum should match", EXPECTED_SUM, FIRST + SECOND);
    }
}
