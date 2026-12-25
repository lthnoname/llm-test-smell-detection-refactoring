package org.springframework.validation;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.samples.petclinic.rest.validation.PetAgeValidator;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PetAgeValidatorTest {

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
        final int tooOldAgeYears = 51;
        LocalDate tooOldDate = LocalDate.now().minusYears(tooOldAgeYears);

        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class);
        when(context.buildConstraintViolationWithTemplate(anyString()))
                .thenReturn(mock(ConstraintValidatorContext.ConstraintViolationBuilder.class));

        boolean result = validator.isValid(tooOldDate, context);

        assertFalse(result);
    }

    @Test
    void shouldReturnTrueWhenBirthDateIsValid() {
        final int validAgeYears = 10;
        LocalDate validDate = LocalDate.now().minusYears(validAgeYears);

        boolean result = validator.isValid(validDate, null);

        assertTrue(result);
    }

    @Test
    void shouldReturnTrueWhenBirthDateIsNull() {
        boolean result = validator.isValid(null, null);

        assertTrue(result);
    }
}