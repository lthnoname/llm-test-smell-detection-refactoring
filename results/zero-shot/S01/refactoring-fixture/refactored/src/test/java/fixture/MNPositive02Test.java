package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MNPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_PRODUCT = 6;

    @Test
    public void testLiteralExpectedProduct() {
        assertEquals(EXPECTED_PRODUCT, new Calculator().multiply(FIRST, SECOND));
    }
}
