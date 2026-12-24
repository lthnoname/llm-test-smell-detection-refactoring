package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class DAPositive03Test {
    private final Calculator calculator = new Calculator();

    @Test
    public void testRepeatsNonNullAssertion() {
        assertNotNull(calculator, "calculator should exist");
        assertNotNull(calculator, "calculator should exist");
    }
}
