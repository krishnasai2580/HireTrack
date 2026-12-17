package com.hiretrack.repository;

import java.util.List;

import com.hiretrack.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findAllByUser_IdOrderByCreatedAtDesc(Long userId);
    List<Notification> findAllByUser_IdAndReadFalseOrderByCreatedAtDesc(Long userId);
}