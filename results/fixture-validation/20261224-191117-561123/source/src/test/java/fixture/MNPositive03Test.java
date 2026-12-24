package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MNPositive03Test {
    private static final int SECOND = 3;

    @Test
    public void testAnotherLiteralExpectedValue() {
        assertEquals(9, new Calculator().multiply(SECOND, SECOND));
    }
}
