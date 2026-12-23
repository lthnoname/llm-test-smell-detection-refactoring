package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MNPositive01Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;

    @Test
    public void testLiteralExpectedSum() {
        assertEquals("sum should match", EXPECTED_SUM, new Calculator().add(FIRST, SECOND));
    }
}
