package com.hiretrack.service;

import java.util.List;
import com.hiretrack.dto.request.NotificationRequest;
import com.hiretrack.dto.response.NotificationResponse;
import com.hiretrack.entity.Notification;
import com.hiretrack.entity.User;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.NotificationRepository;
import com.hiretrack.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final UserRepository users;

    public NotificationService(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    @Transactional
    public NotificationResponse create(NotificationRequest request) {
        User user = users.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.userId()));
        return toResponse(notifications.save(new Notification(user, request.title().trim(), request.message().trim())));
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> findForUser(Long authenticatedUserId) {
        if (!users.existsById(authenticatedUserId)) {
            throw new ResourceNotFoundException("User not found for the authenticated account.");
        }
        return notifications.findAllByUser_IdOrderByCreatedAtDesc(authenticatedUserId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> findUnreadForUser(Long authenticatedUserId) {
        if (!users.existsById(authenticatedUserId)) {
            throw new ResourceNotFoundException("User not found for the authenticated account.");
        }
        return notifications.findAllByUser_IdAndReadFalseOrderByCreatedAtDesc(authenticatedUserId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public NotificationResponse markReadForUser(Long authenticatedUserId, Long notificationId) {
        Notification notification = notifications.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        if (!notification.getUser().getId().equals(authenticatedUserId)) {
            throw new AccessDeniedException("You do not have permission to update this notification.");
        }
        notification.markRead();
        return toResponse(notifications.save(notification));
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(notification.getId(), notification.getUser().getId(), notification.getTitle(),
                notification.getMessage(), notification.isRead(), notification.getCreatedAt());
    }
}
