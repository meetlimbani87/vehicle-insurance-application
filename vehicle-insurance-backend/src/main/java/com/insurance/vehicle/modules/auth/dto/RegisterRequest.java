package com.insurance.vehicle.modules.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank(message = "Name is required")
    @Size(min = 2, message = "Name is required")
    @Size(max = 50, message = "Name can be at most 50 characters")
    @Pattern(regexp = "^\\p{L}[\\p{L}\\p{M}\\s.'-]*$", message = "Name can only contain letters, spaces, . ' and -")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Enter a valid email")
    @Size(max = 100, message = "Email can be at most 100 characters")
    private String email;

    @NotBlank(message = "Phone is required")
    @Pattern(regexp = "^\\d{10}$", message = "Enter a valid 10-digit phone number")
    private String phone;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    @Size(max = 72, message = "Password can be at most 72 characters")
    private String password;

    @NotBlank(message = "Please confirm your password")
    private String confirmPassword;
}
