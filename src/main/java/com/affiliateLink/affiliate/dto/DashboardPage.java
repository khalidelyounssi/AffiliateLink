package com.affiliateLink.affiliate.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record DashboardPage<T>(
        List<T> content, int number, int size, long totalElements, int totalPages) {
    public static <T> DashboardPage<T> from(Page<T> page) {
        return new DashboardPage<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
