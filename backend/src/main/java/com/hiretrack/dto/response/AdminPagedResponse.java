package com.hiretrack.dto.response;

import java.util.List;

/** Stable page metadata around safe response DTOs. */
public record AdminPagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {
}
