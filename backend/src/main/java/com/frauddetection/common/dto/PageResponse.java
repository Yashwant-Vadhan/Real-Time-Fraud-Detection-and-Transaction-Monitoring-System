package com.frauddetection.common.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Standard paginated API response matching DESIGN §10.1.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    /**
     * Converts a Spring Data {@link Page} into a {@link PageResponse}.
     */
    public static <T> PageResponse<T> from(Page<T> springPage) {
        return new PageResponse<>(
                springPage.getContent(),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages()
        );
    }
}
