package com.insurance.vehicle.modules.user.service;

import com.insurance.vehicle.modules.user.dto.ChangePasswordRequest;
import com.insurance.vehicle.modules.user.dto.UpdateProfileRequest;
import com.insurance.vehicle.modules.user.dto.UserProfileResponse;
import com.insurance.vehicle.modules.user.entity.User;

public interface UserService {
    UserProfileResponse getProfile(User currentUser);

    UserProfileResponse updateProfile(User currentUser, UpdateProfileRequest request);

    void changePassword(User currentUser, ChangePasswordRequest request);
}
