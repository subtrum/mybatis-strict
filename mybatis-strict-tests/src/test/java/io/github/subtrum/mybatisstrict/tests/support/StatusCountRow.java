package io.github.subtrum.mybatisstrict.tests.support;

import java.util.Objects;

public final class StatusCountRow {
    private Integer status;
    private Long n;

    public StatusCountRow() {}

    public StatusCountRow(Integer status, Long n) {
        this.status = status;
        this.n = n;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer value) {
        this.status = value;
    }

    public Long getN() {
        return n;
    }

    public void setN(Long value) {
        this.n = value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        StatusCountRow that = (StatusCountRow) other;
        return Objects.equals(status, that.getStatus()) && Objects.equals(n, that.getN());
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, n);
    }

    @Override
    public String toString() {
        return "StatusCountRow[" + "status=" + status + ", n=" + n + "]";
    }
}
