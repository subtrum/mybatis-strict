package io.github.subtrum.mybatisstrict.tests.support;

public class UserRow {
    private String userName;
    private Integer status = 99;

    public String getUserName() {
        return userName;
    }

    public void setUserName(String value) {
        userName = value;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer value) {
        status = value;
    }
}
