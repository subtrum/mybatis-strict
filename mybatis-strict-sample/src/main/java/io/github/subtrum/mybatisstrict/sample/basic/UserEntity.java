package io.github.subtrum.mybatisstrict.sample.basic;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@DbTable("strict_user")
public class UserEntity {
    @DbId(IdStrategy.AUTO)
    private Long id;

    @DbString(value = 64, column = "display_name")
    private String userName;

    @DbInt(nullable = true, dbDefault = true)
    private Integer status;

    @DbString(value = 200, nullable = true)
    private String remark;

    public static UserEntity named(String name) {
        var entity = new UserEntity();
        entity.setUserName(name);
        return entity;
    }
}
