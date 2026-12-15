package io.github.subtrum.mybatisstrict.tests.projection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow;
import io.github.subtrum.mybatisstrict.wrapper.Sort;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** End-to-end verification of all Wrapper comparison/nullability predicates and ascending sorts (T-02). */
public class QueryOperatorContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void allComparisonNullAndAscendingSortOperatorsWorkAcrossBackends(Backend b) throws Exception {
        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var u1 = UserEntity.named("alpha");
            u1.setStatus(10);
            u1.setRemark(null);
            var u2 = UserEntity.named("beta");
            u2.setStatus(20);
            u2.setRemark("note-20");
            var u3 = UserEntity.named("gamma");
            u3.setStatus(30);
            u3.setRemark("note-30");
            var u4 = UserEntity.named("delta");
            u4.setStatus(40);
            u4.setRemark(null);
            mapper.insertListMax200(List.of(u1, u2, u3, u4));

            // between (inclusive boundaries + single-point boundary)
            var between = mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                    .between(UserEntity::getStatus, 20, 30)
                    .list(10, Sort.asc(UserEntity::getStatus)));
            assertEquals(
                    List.of("beta", "gamma"),
                    between.stream().map(UserEntity::getUserName).collect(Collectors.toList()));
            var singlePoint = mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                    .between(UserEntity::getStatus, 20, 20)
                    .list(10));
            assertEquals(1, singlePoint.size());
            assertEquals("beta", singlePoint.get(0).getUserName());

            // gt / ge / lt / le / ne / notIn
            assertEquals(
                    List.of("gamma", "delta"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .gt(UserEntity::getStatus, 20)
                                    .list(10, Sort.asc(UserEntity::getStatus)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));
            assertEquals(
                    List.of("alpha", "beta"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .lt(UserEntity::getStatus, 30)
                                    .list(10, Sort.asc(UserEntity::getStatus)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));
            assertEquals(
                    List.of("alpha", "beta", "gamma"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .le(UserEntity::getStatus, 30)
                                    .list(10, Sort.asc(UserEntity::getStatus)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));
            assertEquals(
                    3L,
                    mapper.countBy(Wrapper.ofSelect(UserEntity.class)
                            .ne(UserEntity::getStatus, 20)
                            .count()));
            assertEquals(
                    List.of("alpha", "delta"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .notIn(UserEntity::getStatus, List.of(20, 30))
                                    .list(10, Sort.asc(UserEntity::getStatus)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));

            // isNull / isNotNull + Sort.asc
            assertEquals(
                    List.of("alpha", "delta"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .isNull(UserEntity::getRemark)
                                    .list(10, Sort.asc(UserEntity::getUserName)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));
            assertEquals(
                    List.of("beta", "gamma"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .isNotNull(UserEntity::getRemark)
                                    .list(10, Sort.asc(UserEntity::getUserName)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));
            session.rollback();
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void noWhereSupportsEntityRowAndPartListAndPageAcrossBackends(Backend b) throws Exception {
        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var u1 = UserEntity.named("alpha");
            u1.setStatus(10);
            var u2 = UserEntity.named("beta");
            u2.setStatus(20);
            var u3 = UserEntity.named("gamma");
            u3.setStatus(30);
            var u4 = UserEntity.named("delta");
            u4.setStatus(40);
            mapper.insertListMax200(List.of(u1, u2, u3, u4));

            // Entity noWhere().list() with and without Sort
            assertEquals(
                    4,
                    mapper.selectListBy(
                                    Wrapper.ofSelect(UserEntity.class).noWhere().list(10))
                            .size());
            assertEquals(
                    List.of("alpha", "beta"),
                    mapper
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .noWhere()
                                    .list(2, Sort.asc(UserEntity::getStatus)))
                            .stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));

            // Entity noWhere().page(Paging) and conditional page(Paging)
            var page1 = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class)
                    .noWhere()
                    .page(new Paging(1, 2), Sort.asc(UserEntity::getStatus)));
            assertEquals(4L, page1.getTotal());
            assertEquals(2L, page1.getTotalPages());
            assertTrue(page1.hasNext());
            assertEquals(
                    List.of("alpha", "beta"),
                    page1.getRecords().stream().map(UserEntity::getUserName).collect(Collectors.toList()));

            var condPaging = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class)
                    .ge(UserEntity::getStatus, 20)
                    .page(new Paging(1, 2), Sort.asc(UserEntity::getStatus)));
            assertEquals(3L, condPaging.getTotal());
            assertEquals(
                    List.of("beta", "gamma"),
                    condPaging.getRecords().stream()
                            .map(UserEntity::getUserName)
                            .collect(Collectors.toList()));

            var page2 = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class)
                    .noWhere()
                    .page(Paging.of(2, 2), Sort.asc(UserEntity::getStatus)));
            assertFalse(page2.hasNext());
            assertEquals(
                    List.of("gamma", "delta"),
                    page2.getRecords().stream().map(UserEntity::getUserName).collect(Collectors.toList()));

            // Row projection noWhere().list() & page()
            var rowList = mapper.selectListBy(Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
                    .noWhere()
                    .list(3, Sort.desc(UserEntity::getStatus)));
            assertEquals(
                    List.of("delta", "gamma", "beta"),
                    rowList.stream().map(UserSummaryRow::getUserName).collect(Collectors.toList()));
            var rowPage = mapper.selectPageBy(Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
                    .noWhere()
                    .page(Paging.of(1, 2), Sort.asc(UserEntity::getStatus)));
            assertEquals(4L, rowPage.getTotal());
            assertEquals(
                    List.of("alpha", "beta"),
                    rowPage.getRecords().stream()
                            .map(UserSummaryRow::getUserName)
                            .collect(Collectors.toList()));

            // Part projection noWhere().list() & page()
            var partList = mapper.selectListBy(Wrapper.ofPartSelect(UserEntity.class)
                    .select(UserEntity::getUserName, UserEntity::getStatus)
                    .noWhere()
                    .list(2, Sort.asc(UserEntity::getStatus)));
            assertEquals(
                    List.of("alpha", "beta"),
                    partList.stream()
                            .map(p -> p.getRequired(UserEntity::getUserName))
                            .collect(Collectors.toList()));
            var partPage = mapper.selectPageBy(Wrapper.ofPartSelect(UserEntity.class)
                    .select(UserEntity::getUserName)
                    .noWhere()
                    .page(Paging.of(2, 2), Sort.asc(UserEntity::getStatus)));
            assertEquals(4L, partPage.getTotal());
            assertEquals(
                    List.of("gamma", "delta"),
                    partPage.getRecords().stream()
                            .map(p -> p.getRequired(UserEntity::getUserName))
                            .collect(Collectors.toList()));

            // Partitioned entity rejects noWhere() immediately with MS-Q-0006
            var ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> Wrapper.ofSelect(OrderEntity.class).noWhere());
            assertTrue(ex.getMessage().contains("MS-Q-0006"));
            session.rollback();
        }
    }
}
