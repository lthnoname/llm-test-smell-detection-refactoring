package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CTLNegativeControlTest {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;

    @Test
    public void testStraightLineCodeHasNoConditionalLogic() {
        int result = new Calculator().add(FIRST, SECOND);

        assertEquals(EXPECTED_SUM, result);
    }
}
