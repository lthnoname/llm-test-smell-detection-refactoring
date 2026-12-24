package fixture;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CTLPositive03Test {
    private static final int SECOND = 3;
    private static final int ZERO = 0;

    @Test
    public void testWhileLoopInTestMethod() {
        int remaining = SECOND;

        while (remaining > ZERO) {
            remaining--;
        }

        assertEquals(ZERO, remaining);
    }
}
