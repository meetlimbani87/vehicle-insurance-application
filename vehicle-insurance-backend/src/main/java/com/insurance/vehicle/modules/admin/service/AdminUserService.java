package com.insurance.vehicle.modules.admin.service;

import com.insurance.vehicle.modules.admin.dto.AdminUserListResponse;
import com.insurance.vehicle.modules.admin.dto.AdminUserUpdateRequest;
import com.insurance.vehicle.modules.user.entity.User;

import java.util.List;
import java.util.UUID;

public interface AdminUserService {
    List<AdminUserListResponse> getAllUsers();

    AdminUserListResponse updateUserStatus(UUID userId, AdminUserUpdateRequest request, User actor, String ipAddress);
}
