package io.github.subtrum.mybatisstrict.tests.support;

import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserMapper extends IdMapper<UserEntity> {
    Page<UserSummaryRow> xmlPage(@Param("_page") @NotNull Paging page, @Param("status") @NotNull Integer status);

    Page<StatusCountRow> grouped(@Param("_page") @NotNull Paging page);

    Page<UserSummaryRow> distinctPage(@Param("_page") @NotNull Paging page);

    List<UserSummaryRow> manualPage(
            @Param("pageRequest") @NotNull Paging page, @Param("status") @NotNull Integer status);

    long xmlCount(@Param("status") @NotNull Integer status);

    Page<UserSummaryRow> dynamicPage(
            @Param("_page") @NotNull Paging page, @Param("names") @NotEmpty List<@NotNull String> names);

    Page<UserSummaryRow> joined(@Param("_page") @NotNull Paging page);

    void xmlUpdate(@Param("id") @NotNull Long id);
}
