package fixture;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ARPositive01Test {
    private static final int FIRST = 2;
    private static final int SECOND = 3;
    private static final int EXPECTED_SUM = 5;
    private static final int ZERO = 0;

    @Test
    public void testAdditionHasTwoUndocumentedAssertions() {
        int result = new Calculator().add(FIRST, SECOND);

        assertEquals(EXPECTED_SUM, result);
        assertTrue(result > ZERO);
    }
}
