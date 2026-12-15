package io.github.subtrum.mybatisstrict.sample.xml;

import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.sample.projection.UserSummaryRow;
import jakarta.validation.constraints.NotNull;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ReportMapper {
    Page<UserSummaryRow> selectReport(@Param("_page") @NotNull Paging page, @Param("status") @NotNull Integer status);
}
