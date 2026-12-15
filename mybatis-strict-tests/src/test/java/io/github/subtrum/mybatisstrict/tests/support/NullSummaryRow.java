package io.github.subtrum.mybatisstrict.tests.support;

import java.util.Objects;

public final class NullSummaryRow {
    private String remark;

    public NullSummaryRow() {}

    public NullSummaryRow(String remark) {
        this.remark = remark;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String value) {
        this.remark = value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        NullSummaryRow that = (NullSummaryRow) other;
        return Objects.equals(remark, that.getRemark());
    }

    @Override
    public int hashCode() {
        return Objects.hash(remark);
    }

    @Override
    public String toString() {
        return "NullSummaryRow[" + "remark=" + remark + "]";
    }
}
