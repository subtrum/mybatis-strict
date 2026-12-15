package io.github.subtrum.mybatisstrict.page;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Objects;

/** Validated pagination coordinates with 1-based pageNo and pageSize in 1..200. */
public final class Paging {
    private final @Min(1) int pageNo;
    private final @Min(1) @Max(200) int pageSize;

    /**
     * Creates validated pagination coordinates.
     *
     * @param pageNo 1-based page number ({@code >= 1})
     * @param pageSize page size ({@code 1..200})
     */
    public Paging(@Min(1) int pageNo, @Min(1) @Max(200) int pageSize) {
        validate(pageNo, pageSize);
        this.pageNo = pageNo;
        this.pageSize = pageSize;
    }

    /**
     * Creates validated pagination coordinates.
     *
     * @param pageNo 1-based page number ({@code >= 1})
     * @param pageSize page size ({@code 1..200})
     * @return validated {@link Paging} instance
     */
    public static @NotNull Paging of(@Min(1) int pageNo, @Min(1) @Max(200) int pageSize) {
        return new Paging(pageNo, pageSize);
    }

    static void validate(int pageNo, int pageSize) {
        if (pageNo < 1) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("pageNo must be >= 1");
        }
        if (pageSize < 1 || pageSize > 200) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("pageSize must be 1..200");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Paging that = (Paging) other;
        return Objects.equals(pageNo, that.getPageNo()) && Objects.equals(pageSize, that.getPageSize());
    }

    @Override
    public int hashCode() {
        return Objects.hash(pageNo, pageSize);
    }

    @Override
    public String toString() {
        return "Paging[pageNo=" + pageNo + ", pageSize=" + pageSize + "]";
    }

    /**
     * Returns the 1-based page number.
     *
     * @return page number ({@code >= 1})
     */
    public int getPageNo() {
        return pageNo;
    }

    /**
     * Returns the page size.
     *
     * @return page size ({@code 1..200})
     */
    public int getPageSize() {
        return pageSize;
    }

    /**
     * Returns the 0-based row offset computed as {@code (pageNo - 1) * pageSize}.
     *
     * @return non-negative row offset
     */
    public long getOffset() {
        return ((long) pageNo - 1) * pageSize;
    }
}
