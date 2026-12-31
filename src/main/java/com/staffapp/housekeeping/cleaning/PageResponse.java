package com.staffapp.housekeeping.cleaning;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * A page of results: a campsite has several hundred tasks a day in high season.
 */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages());
    }
}
