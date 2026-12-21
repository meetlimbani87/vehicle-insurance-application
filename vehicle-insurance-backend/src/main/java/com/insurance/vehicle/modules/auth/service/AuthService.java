package com.insurance.vehicle.modules.auth.service;

import com.insurance.vehicle.modules.auth.dto.AuthResponse;
import com.insurance.vehicle.modules.auth.dto.LoginRequest;
import com.insurance.vehicle.modules.auth.dto.RegisterRequest;

public interface AuthService {
    AuthResponse login(LoginRequest request);
    void register(RegisterRequest request);
}
