package com.insurance.vehicle.modules.auth;

import com.insurance.vehicle.modules.auth.dto.LoginRequest;
import com.insurance.vehicle.modules.auth.dto.RegisterRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegisterRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static RegisterRequest valid() {
        RegisterRequest r = new RegisterRequest();
        r.setName("Rahul Mehta");
        r.setEmail("rahul@example.com");
        r.setPhone("9876543210");
        r.setPassword("secret1");
        r.setConfirmPassword("secret1");
        return r;
    }

    private Set<String> problems(RegisterRequest r) {
        return validator.validate(r).stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.toSet());
    }

    @Test
    void aValidRequestPasses() {
        assertTrue(problems(valid()).isEmpty());
    }

    @Test
    void phoneMustBeExactlyTenDigits() {
        for (String phone : new String[]{"98765432101", "98765abcde", "987 654 3210", "+919876543210", "98765432"}) {
            RegisterRequest r = valid();
            r.setPhone(phone);
            assertTrue(problems(r).contains("phone: Enter a valid 10-digit phone number"), phone);
        }
    }

    @Test
    void nameAllowsLettersButNotDigitsOrSymbols_andHasAMaxLength() {
        for (String name : new String[]{"Anne-Marie O'Neil", "J. R. Patel", "राहुल मेहता"}) {
            RegisterRequest r = valid();
            r.setName(name);
            assertTrue(problems(r).isEmpty(), name);
        }
        for (String name : new String[]{"Rahul123", "R@hul", "a".repeat(51)}) {
            RegisterRequest r = valid();
            r.setName(name);
            assertEquals(false, problems(r).isEmpty(), name);
        }
    }

    @Test
    void emailAndPasswordHaveAnUpperLimit() {
        RegisterRequest r = valid();
        r.setEmail("a".repeat(95) + "@x.com");
        assertTrue(problems(r).contains("email: Email can be at most 100 characters"));

        r = valid();
        r.setPassword("p".repeat(73));
        assertTrue(problems(r).contains("password: Password can be at most 72 characters"));

        LoginRequest l = new LoginRequest();
        l.setEmail("a@b.com");
        l.setPassword("p".repeat(73));
        assertEquals(1, validator.validate(l).size());
    }
}
