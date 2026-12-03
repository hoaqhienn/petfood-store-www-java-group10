package vn.edu.dhktpm19att.group10.petfood.common;

import java.util.List;
import java.util.function.Function;

/** One page of a list response; totalPages is 0 for an empty result. */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements, long totalPages) {

    public static <T> PageResponse<T> of(List<T> items, int page, int size, long totalElements) {
        return new PageResponse<>(items, page, size, totalElements,
                totalElements / size + (totalElements % size == 0 ? 0 : 1));
    }

    /** Builds a page of DTOs from repository rows. */
    public static <R, T> PageResponse<T> of(List<R> rows, Function<R, T> toDto, int page, int size,
            long totalElements) {
        return of(rows.stream().map(toDto).toList(), page, size, totalElements);
    }
}
