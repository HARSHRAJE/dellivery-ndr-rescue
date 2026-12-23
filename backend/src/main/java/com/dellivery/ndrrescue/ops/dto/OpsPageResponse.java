package com.dellivery.ndrrescue.ops.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record OpsPageResponse<T>(
        List<T> content,
        long totalElements,
        int totalPages,
        int page,
        int size
) {

    public static <T> OpsPageResponse<T> from(Page<T> result) {
        return new OpsPageResponse<>(
                result.getContent(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.getNumber(),
                result.getSize()
        );
    }
}
