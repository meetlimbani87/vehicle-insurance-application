package com.insurance.vehicle.modules.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserListResponse {
    private String id;
    private String name;
    private String email;
    private String phone;
    private String role;
    private String status;
    private long policiesCount;
    private long claimsCount;
    private String joinedDate;
}
