package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DAPositive01Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;

    @Test
    public void testRepeatsEqualsAssertion() {
        int result = new Calculator().add(FIRST, SECOND);

        assertEquals("sum should match", EXPECTED_SUM, result);
        assertEquals("sum should match", EXPECTED_SUM, result);
    }
}
