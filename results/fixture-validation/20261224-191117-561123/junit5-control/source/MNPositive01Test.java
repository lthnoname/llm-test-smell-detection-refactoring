package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MNPositive01Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;

    @Test
    public void testLiteralExpectedSum() {
        assertEquals(5, new Calculator().add(FIRST, SECOND));
    }
}
