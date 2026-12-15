package io.github.subtrum.mybatisstrict.tests.support;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;

@DbTable("strict_snow_user")
public class SnowUserEntity {
    @DbId
    private Long id;

    @DbString(value = 64, column = "display_name")
    private String userName;

    @DbInt(nullable = true, dbDefault = true)
    private Integer status;

    @DbString(value = 200, nullable = true)
    private String remark;

    public Long getId() {
        return id;
    }

    public void setId(Long value) {
        id = value;
    }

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

    public String getRemark() {
        return remark;
    }

    public void setRemark(String value) {
        remark = value;
    }

    public static SnowUserEntity named(String name) {
        var row = new SnowUserEntity();
        row.setUserName(name);
        return row;
    }
}
