package org.springframework.validation;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.samples.petclinic.rest.validation.PetAgeValidator;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PetAgeValidatorTest {

    private static final int OUT_OF_RANGE_AGE_YEARS = 51;
    private static final int VALID_AGE_YEARS = 10;

    private final PetAgeValidator validator = new PetAgeValidator();

    @Test
    void shouldReturnFalseWhenBirthDateIsInFuture() {
        LocalDate futureDate = LocalDate.now().plusDays(1);

        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class);
        when(context.buildConstraintViolationWithTemplate(anyString()))
                .thenReturn(mock(ConstraintValidatorContext.ConstraintViolationBuilder.class));

        boolean result = validator.isValid(futureDate, context);

        assertFalse(result);
    }

    @Test
    void shouldReturnFalseWhenBirthDateIsOlderThan50Years() {
        LocalDate tooOldDate = LocalDate.now().minusYears(OUT_OF_RANGE_AGE_YEARS);

        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class);
        when(context.buildConstraintViolationWithTemplate(anyString()))
                .thenReturn(mock(ConstraintValidatorContext.ConstraintViolationBuilder.class));

        boolean result = validator.isValid(tooOldDate, context);

        assertFalse(result);
    }

    @Test
    void shouldReturnTrueWhenBirthDateIsValid() {
        LocalDate validDate = LocalDate.now().minusYears(VALID_AGE_YEARS);

        boolean result = validator.isValid(validDate, null);

        assertTrue(result);
    }

    @Test
    void shouldReturnTrueWhenBirthDateIsNull() {
        boolean result = validator.isValid(null, null);

        assertTrue(result);
    }
}