package io.github.subtrum.mybatisstrict.sample.pagination;

import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.sample.basic.UserEntity;
import io.github.subtrum.mybatisstrict.sample.basic.UserMapper;
import io.github.subtrum.mybatisstrict.sample.projection.UserSummaryRow;
import io.github.subtrum.mybatisstrict.wrapper.Sort;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import org.springframework.stereotype.Component;

@Component
public class UserQueries {
    private final UserMapper mapper;

    public UserQueries(UserMapper mapper) {
        this.mapper = mapper;
    }

    public Page<UserSummaryRow> active(int pageNo, int pageSize) {
        var request = Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
                .eq(UserEntity::getStatus, 1)
                .page(Paging.of(pageNo, pageSize), Sort.desc(UserEntity::getStatus));
        return mapper.selectPageBy(request);
    }
}
