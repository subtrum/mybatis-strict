package io.github.subtrum.mybatisstrict.tests.pagination;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderEntity;
import io.github.subtrum.mybatisstrict.tests.support.OrderMapper;
import io.github.subtrum.mybatisstrict.tests.support.ReportMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow;
import io.github.subtrum.mybatisstrict.wrapper.Sort;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class PaginationContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void pagingAndXmlCountPreserveResultSemantics(Backend b) throws Exception {
        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var rows = new ArrayList<UserEntity>();
            for (int i = 0; i < 5; i++) {
                rows.add(UserEntity.named("same"));
            }
            mapper.insertListMax200(rows);
            Page<UserEntity> page = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getStatus, 1)
                    .page(Paging.of(1, 2)));
            assertEquals(5, page.getTotal());
            assertEquals(2, page.getRecords().size());
            assertEquals(
                    rows.get(rows.size() - 1).getId(), page.getRecords().get(0).getId());
            var second = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getStatus, 1)
                    .page(Paging.of(2, 3)));
            assertEquals(5, second.getTotal());
            assertEquals(
                    List.of(rows.get(1).getId(), rows.get(0).getId()),
                    second.getRecords().stream().map(UserEntity::getId).collect(Collectors.toList()));
            var beyond = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getStatus, 1)
                    .page(Paging.of(99, 2)));
            assertTrue(beyond.getRecords().isEmpty());
            assertEquals(5, beyond.getTotal());
            assertEquals(99, beyond.getPageNo());
            var projected = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
                    .eq(UserEntity::getStatus, 1)
                    .page(Paging.of(1, 2), Sort.desc(UserEntity::getStatus)));
            assertEquals(2, projected.getRecords().size());
            assertEquals(5, projected.getTotal());
            var parts = mapper.selectPageBy(Wrapper.ofPartSelect(UserEntity.class)
                    .select(UserEntity::getUserName)
                    .eq(UserEntity::getStatus, 1)
                    .page(Paging.of(1, 2)));
            assertEquals("same", parts.getRecords().get(0).get(UserEntity::getUserName));
            var xml = mapper.xmlPage(new Paging(1, 2), 1);
            assertEquals(5, xml.getTotal());
            assertEquals(2, xml.getRecords().size());
            assertEquals(List.of(new UserSummaryRow("same", 1), new UserSummaryRow("same", 1)), xml.getRecords());
            var xmlSecond = mapper.xmlPage(new Paging(2, 3), 1);
            assertEquals(5, xmlSecond.getTotal());
            assertEquals(2, xmlSecond.getRecords().size());
            assertEquals(List.of(new UserSummaryRow("same", 1), new UserSummaryRow("same", 1)), xmlSecond.getRecords());
            var groups = mapper.grouped(new Paging(1, 2));
            assertEquals(1, groups.getTotal());
            assertEquals(5L, groups.getRecords().get(0).getN());
            var distinct = mapper.distinctPage(new Paging(1, 2));
            assertEquals(1, distinct.getTotal());
            assertEquals(List.of(new UserSummaryRow("same", 1)), distinct.getRecords());
            var manual = mapper.manualPage(new Paging(1, 2), 1);
            assertEquals(2, manual.size());
            assertEquals(List.of(new UserSummaryRow("same", 1), new UserSummaryRow("same", 1)), manual);
            assertEquals(5, mapper.xmlCount(1));
            assertEquals(
                    5,
                    session.getMapper(ReportMapper.class)
                            .selectReport(new Paging(1, 2))
                            .getTotal());

            assertEquals(
                    5,
                    mapper.dynamicPage(new Paging(1, 2), List.of("same", "absent"))
                            .getTotal());
            var orders = session.getMapper(OrderMapper.class);
            for (String bucket : List.of("b0", "b1")) {
                var order = new OrderEntity();
                order.setBucket(bucket);
                order.setNote("same");
                orders.insert(order);
            }
            var joined = mapper.joined(new Paging(2, 3));
            assertEquals(10, joined.getTotal());
            assertEquals(3, joined.getRecords().size());
            session.rollback();
        }
    }
}
