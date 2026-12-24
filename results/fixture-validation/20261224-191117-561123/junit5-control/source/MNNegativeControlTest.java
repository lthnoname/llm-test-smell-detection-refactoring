package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MNNegativeControlTest {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;

    @Test
    public void testNamedExpectedValueIsNotMagicNumber() {
        assertEquals(EXPECTED_SUM, new Calculator().add(FIRST, SECOND));
    }
}
