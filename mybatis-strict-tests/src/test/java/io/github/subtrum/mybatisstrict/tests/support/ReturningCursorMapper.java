package io.github.subtrum.mybatisstrict.tests.support;

import jakarta.validation.constraints.NotEmpty;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.cursor.Cursor;

public interface ReturningCursorMapper extends CursorMapper {
    Cursor<Long> insertReturning(@Param("name") @NotEmpty String name);
}
