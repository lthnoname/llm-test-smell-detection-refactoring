package fixture;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;

public class DAPositive03Test {
    private final Calculator calculator = new Calculator();

    @Test
    public void testRepeatsNonNullAssertion() {
        assertNotNull("calculator should exist", calculator);
        assertNotNull("calculator should exist", calculator);
    }
}
