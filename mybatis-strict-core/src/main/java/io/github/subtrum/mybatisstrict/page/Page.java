package io.github.subtrum.mybatisstrict.page;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Immutable page result containing records, total row count, and page coordinates.
 *
 * @param <R> the element type of each returned record
 */
public final class Page<R> {
    private final @NotNull List<@NotNull R> records;
    private final @Min(0) long total;
    private final @Min(1) int pageNo;
    private final @Min(1) @Max(200) int pageSize;

    /**
     * Creates an immutable page result.
     *
     * @param records non-null list of non-null page records
     * @param total total number of matching rows before pagination ({@code >= 0})
     * @param pageNo 1-based page number ({@code >= 1})
     * @param pageSize page size ({@code 1..200})
     */
    public Page(
            @NotNull List<@NotNull R> records, @Min(0) long total, @Min(1) int pageNo, @Min(1) @Max(200) int pageSize) {
        if (records == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("records must not be null");
        }
        for (R record : records) {
            if (record == null) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument("records must not contain null elements");
            }
        }
        records = List.copyOf(records);
        Paging.validate(pageNo, pageSize);
        if (total < 0) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("total must be nonnegative");
        }

        this.records = records;
        this.total = total;
        this.pageNo = pageNo;
        this.pageSize = pageSize;
    }

    /**
     * Creates an empty page result with {@code total = 0} for the given coordinates.
     *
     * @param <R> record element type
     * @param pageNo 1-based page number ({@code >= 1})
     * @param pageSize page size ({@code 1..200})
     * @return immutable empty page
     */
    public static <R> @NotNull Page<R> empty(@Min(1) int pageNo, @Min(1) @Max(200) int pageSize) {
        return new Page<>(List.of(), 0L, pageNo, pageSize);
    }

    /**
     * Creates an empty page result with {@code total = 0} matching {@code paging}.
     *
     * @param <R> record element type
     * @param paging non-null pagination coordinates
     * @return immutable empty page
     */
    public static <R> @NotNull Page<R> empty(@NotNull Paging paging) {
        if (paging == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("paging must not be null");
        }
        return new Page<>(List.of(), 0L, paging.getPageNo(), paging.getPageSize());
    }

    /**
     * Returns the immutable list of records for this page.
     *
     * @return non-null immutable list of records
     */
    @NotNull
    public List<@NotNull R> getRecords() {
        return records;
    }

    /**
     * Returns the total number of matching rows before pagination.
     *
     * @return non-negative total row count
     */
    public long getTotal() {
        return total;
    }

    /**
     * Returns the 1-based page number.
     *
     * @return 1-based page number
     */
    public int getPageNo() {
        return pageNo;
    }

    /**
     * Returns the requested maximum number of rows per page.
     *
     * @return page size in {@code 1..200}
     */
    public int getPageSize() {
        return pageSize;
    }

    /**
     * Returns the total number of pages computed from {@link #getTotal()} and {@link #getPageSize()}.
     *
     * @return total pages ({@code 0} when {@code total == 0})
     */
    public long getTotalPages() {
        if (total == 0L) {
            return 0L;
        }
        return (total - 1L) / pageSize + 1L;
    }

    /**
     * Returns whether this page contains no records.
     *
     * @return {@code true} if {@link #getRecords()} is empty
     */
    public boolean isEmpty() {
        return records.isEmpty();
    }

    /**
     * Returns whether another page exists after {@link #getPageNo()}.
     *
     * @return {@code true} if {@code pageNo < getTotalPages()}
     */
    public boolean hasNext() {
        return (long) pageNo < getTotalPages();
    }

    /**
     * Transforms each record in this page while preserving pagination metadata.
     *
     * @param <T> target record type
     * @param mapper non-null conversion function returning non-null elements
     * @return a new {@link Page} containing mapped records
     */
    @NotNull
    public <T> Page<T> map(@NotNull Function<? super R, ? extends T> mapper) {
        if (mapper == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("mapper must not be null");
        }
        List<T> mapped = new ArrayList<>(records.size());
        for (R record : records) {
            T item = mapper.apply(record);
            if (item == null) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument("mapper must not return null");
            }
            mapped.add(item);
        }
        return new Page<>(mapped, total, pageNo, pageSize);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Page<?> that = (Page<?>) other;
        return total == that.total
                && pageNo == that.pageNo
                && pageSize == that.pageSize
                && Objects.equals(records, that.records);
    }

    @Override
    public int hashCode() {
        return Objects.hash(records, total, pageNo, pageSize);
    }

    @Override
    public String toString() {
        return "Page[records=" + records + ", total=" + total + ", pageNo=" + pageNo + ", pageSize=" + pageSize + "]";
    }
}
