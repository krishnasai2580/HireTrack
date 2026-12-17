package com.hiretrack.controller;

import java.util.List;
import com.hiretrack.dto.response.NotificationResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.NotificationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('STUDENT', 'RECRUITER', 'ADMIN')")
    public List<NotificationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return notifications.findForUser(JwtUserId.fromVerifiedToken(jwt));
    }

    @GetMapping("/me/unread")
    @PreAuthorize("hasAnyRole('STUDENT', 'RECRUITER', 'ADMIN')")
    public List<NotificationResponse> unread(@AuthenticationPrincipal Jwt jwt) {
        return notifications.findUnreadForUser(JwtUserId.fromVerifiedToken(jwt));
    }

    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("hasAnyRole('STUDENT', 'RECRUITER', 'ADMIN')")
    public NotificationResponse markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable Long notificationId) {
        return notifications.markReadForUser(JwtUserId.fromVerifiedToken(jwt), notificationId);
    }
}