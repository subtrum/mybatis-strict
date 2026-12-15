package io.github.subtrum.mybatisstrict.tests.support;

import java.util.Objects;

public final class UserSummaryRow {
    private String userName;
    private Integer status;

    public UserSummaryRow() {}

    public UserSummaryRow(String userName, Integer status) {
        this.userName = userName;
        this.status = status;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String value) {
        this.userName = value;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer value) {
        this.status = value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        UserSummaryRow that = (UserSummaryRow) other;
        return Objects.equals(userName, that.getUserName()) && Objects.equals(status, that.getStatus());
    }

    @Override
    public int hashCode() {
        return Objects.hash(userName, status);
    }

    @Override
    public String toString() {
        return "UserSummaryRow[" + "userName=" + userName + ", status=" + status + "]";
    }
}
