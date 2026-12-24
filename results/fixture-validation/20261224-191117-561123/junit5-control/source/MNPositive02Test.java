package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MNPositive02Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;

    @Test
    public void testLiteralExpectedProduct() {
        assertEquals(6, new Calculator().multiply(FIRST, SECOND));
    }
}
