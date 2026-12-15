package io.github.subtrum.mybatisstrict.tests.support;

import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import jakarta.validation.constraints.NotNull;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ReportMapper {
    Page<UserSummaryRow> selectReport(@Param("_page") @NotNull Paging page);
}
