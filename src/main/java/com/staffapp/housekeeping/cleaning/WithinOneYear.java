package com.staffapp.housekeeping.cleaning;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

/**
 * A day at most one year from today. A task planned further would block its room for nothing, and an absurd date
 * cannot even be stored by PostgreSQL. Like {@code @FutureOrPresent}, "today" is the day of the server.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = WithinOneYear.Validator.class)
public @interface WithinOneYear {

    String message() default "must be within one year from today";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<WithinOneYear, LocalDate> {

        @Override
        public boolean isValid(LocalDate date, ConstraintValidatorContext context) {
            return date == null || !date.isAfter(LocalDate.now().plusYears(1));
        }
    }
}
