package com.insurance.vehicle.modules.notification.service;

import com.insurance.vehicle.modules.notification.dto.NotificationResponse;
import com.insurance.vehicle.modules.user.entity.User;

import java.util.List;
import java.util.UUID;

public interface NotificationService {
    List<NotificationResponse> getNotifications(User currentUser);

    void markAsRead(UUID id, User currentUser);

    void markAllAsRead(User currentUser);

    void notify(User recipient, String type, String title, String message, String icon);
}
