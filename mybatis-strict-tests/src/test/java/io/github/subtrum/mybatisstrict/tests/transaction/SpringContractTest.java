package io.github.subtrum.mybatisstrict.tests.transaction;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static io.github.subtrum.mybatisstrict.tests.support.Assertions.rowCountFailure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.exception.RecordNotFoundException;
import io.github.subtrum.mybatisstrict.exception.StrictExceptions;
import io.github.subtrum.mybatisstrict.exception.UnexpectedRowCountException;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import io.github.subtrum.mybatisstrict.spring.configuration.StrictSpring;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.ReportMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.TransactionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mybatis.spring.MyBatisSystemException;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

public class SpringContractTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    @ParameterizedTest
    @MethodSource("databases")
    void springRequiresRealTransactionForCurrentDataSource(Backend b) throws Exception {
        b.reset();
        var source = b.source();
        source.setAutoCommit(false);
        var configuration = b.configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        var factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(source);
        factoryBean.setConfiguration(configuration);
        SqlSessionFactory factory = factoryBean.getObject();
        configuration.addMapper(UserMapper.class);
        StrictSpring.register(factory, new SnowflakeIdGenerator(2));
        var mapper = new SqlSessionTemplate(factory).getMapper(UserMapper.class);
        var noTransaction = failure(TransactionException.class, () -> mapper.insert(UserEntity.named("no-tx")));
        assertTrue(noTransaction.getMessage().contains(UserMapper.class.getName() + ".insert:"));
        var wrong = new TransactionTemplate(new DataSourceTransactionManager(b.source()));
        var wrongSourceError = failure(
                TransactionException.class,
                () -> wrong.executeWithoutResult(tx -> mapper.insert(UserEntity.named("wrong-source"))));
        assertTrue(wrongSourceError.getMessage().contains("MS-R-0003"), wrongSourceError.getMessage());
        assertTrue(
                wrongSourceError.getMessage().contains(UserMapper.class.getName() + ".insert"),
                wrongSourceError.getMessage());
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        var row = UserEntity.named("spring");
        transaction.executeWithoutResult(tx -> mapper.insert(row));
        assertNotNull(mapper.selectById(row.getId()));
        var update = Wrapper.ofUpdate(UserEntity.class)
                .set(UserEntity::getStatus, 2)
                .eq(UserEntity::getId, row.getId())
                .expect(2);
        rowCountFailure(
                UserMapper.class,
                "updateBy",
                2,
                1,
                () -> transaction.executeWithoutResult(tx -> mapper.updateBy(update)));
        assertEquals(1, mapper.selectRequiredById(row.getId()).getStatus());

        // Consumer-visible Spring wrapping: SqlSessionTemplate throws MyBatisSystemException while
        // preserving semantic exceptions, error codes, row counts, and Mapper method names in cause.
        var springNotFoundOuter = assertThrows(MyBatisSystemException.class, () -> mapper.selectRequiredById(-1L));
        assertEquals(MyBatisSystemException.class, springNotFoundOuter.getClass());
        var springNotFound = StrictExceptions.find(springNotFoundOuter, RecordNotFoundException.class);
        assertNotNull(springNotFound);
        assertEquals("MS-R-0001", StrictExceptions.errorCode(springNotFoundOuter));
        assertEquals("MS-R-0001", springNotFound.getErrorCode());
        assertTrue(
                springNotFound.getMessage().contains(UserMapper.class.getName() + ".selectRequiredById"),
                springNotFound.getMessage());

        var springRowCountOuter = assertThrows(
                MyBatisSystemException.class, () -> transaction.executeWithoutResult(tx -> mapper.updateBy(update)));
        assertEquals(MyBatisSystemException.class, springRowCountOuter.getClass());
        var springRowCount = StrictExceptions.find(springRowCountOuter, UnexpectedRowCountException.class);
        assertNotNull(springRowCount);
        assertEquals("MS-R-0002", StrictExceptions.errorCode(springRowCountOuter));
        assertEquals("MS-R-0002", springRowCount.getErrorCode());
        assertEquals(2, springRowCount.getExpectedRows());
        assertEquals(1, springRowCount.getActualRows());

        var secondRow = UserEntity.named("spring-second");
        transaction.executeWithoutResult(tx -> mapper.insert(secondRow));
        var multiOne =
                Wrapper.ofSelect(UserEntity.class).ge(UserEntity::getId, 0L).one();
        var springTooManyOuter = assertThrows(MyBatisSystemException.class, () -> mapper.selectOneBy(multiOne));
        assertEquals(MyBatisSystemException.class, springTooManyOuter.getClass());
        var springTooMany = StrictExceptions.find(springTooManyOuter, TooManyResultsException.class);
        assertNotNull(springTooMany);
        assertEquals("MS-R-0005", StrictExceptions.errorCode(springTooManyOuter));
        assertTrue(springTooMany.getMessage().contains("[MS-R-0005]"), springTooMany.getMessage());
        assertTrue(
                springTooMany.getMessage().contains(UserMapper.class.getName() + ".selectOneBy"),
                springTooMany.getMessage());

        var springReqTooManyOuter =
                assertThrows(MyBatisSystemException.class, () -> mapper.selectRequiredOneBy(multiOne));
        assertEquals(MyBatisSystemException.class, springReqTooManyOuter.getClass());
        var springReqTooMany = StrictExceptions.find(springReqTooManyOuter, TooManyResultsException.class);
        assertNotNull(springReqTooMany);
        assertEquals("MS-R-0005", StrictExceptions.errorCode(springReqTooManyOuter));
        assertTrue(springReqTooMany.getMessage().contains("[MS-R-0005]"), springReqTooMany.getMessage());
        assertTrue(
                springReqTooMany.getMessage().contains(UserMapper.class.getName() + ".selectRequiredOneBy"),
                springReqTooMany.getMessage());
        List<UserEntity> rolledBack = IntStream.range(0, 201)
                .mapToObj(i -> UserEntity.named("spring-split-" + i))
                .collect(Collectors.toList());
        transaction.executeWithoutResult(tx -> {
            mapper.insertListSplit(rolledBack);
            Set<Long> ids = rolledBack.stream().map(UserEntity::getId).collect(Collectors.toSet());
            assertEquals(201, mapper.selectByIdsSplit(ids).size());
            tx.setRollbackOnly();
        });
        // Verify rollback discarded all 201 rows and reused entities still fail due to retained IDs (contract.md).
        Set<Long> rolledBackIds = rolledBack.stream().map(UserEntity::getId).collect(Collectors.toSet());
        assertTrue(mapper.selectByIdsSplit(rolledBackIds).isEmpty());
        var reuseError = failure(
                IllegalArgumentException.class,
                () -> transaction.executeWithoutResult(tx -> mapper.insert(rolledBack.get(0))));
        assertTrue(reuseError.getMessage().contains("MS-Q-0009"), reuseError.getMessage());
    }

    @ParameterizedTest
    @MethodSource("databases")
    void bootAutoConfigurationAndMapperScanning(Backend b) throws Exception {
        b.reset();
        new ApplicationContextRunner()
                .withUserConfiguration(Scan.class)
                .withBean(DataSource.class, b::source)
                .withPropertyValues("mybatis.configuration.map-underscore-to-camel-case=true")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    int nodeId = ((SnowflakeIdGenerator) context.getBean(IdGenerator.class)).getNodeId();
                    assertTrue(nodeId >= 0 && nodeId <= SnowflakeIdGenerator.MAX_NODE_ID);
                    var mapper = context.getBean(UserMapper.class);
                    failure(TransactionException.class, () -> mapper.insert(UserEntity.named("no-tx")));
                    var transaction = new TransactionTemplate(
                            new DataSourceTransactionManager(context.getBean(DataSource.class)));
                    var row = UserEntity.named("boot");
                    transaction.executeWithoutResult(tx -> mapper.insert(row));
                    assertEquals("boot", mapper.selectRequiredById(row.getId()).getUserName());
                });
    }

    @ParameterizedTest
    @MethodSource("databases")
    void plainSpringRegistersAndPaginatesPureXmlMappers(Backend b) throws Exception {
        b.reset();
        var configuration = b.configuration();
        configuration.addMapper(ReportMapper.class);
        var factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(configuration.getEnvironment().getDataSource());
        factoryBean.setConfiguration(configuration);
        var factory = factoryBean.getObject();
        StrictSpring.register(factory, new SnowflakeIdGenerator(3));
        var mapper = new SqlSessionTemplate(factory).getMapper(ReportMapper.class);
        var empty = mapper.selectReport(new Paging(1, 1));
        assertNotNull(empty);
        assertEquals(0, empty.getTotal());
        assertTrue(empty.getRecords().isEmpty());
        failure(IllegalArgumentException.class, () -> mapper.selectReport(null));
        try (var connection = configuration.getEnvironment().getDataSource().getConnection();
                var statement = connection.prepareStatement("INSERT INTO strict_user(display_name) VALUES (?),(?)")) {
            statement.setString(1, "first");
            statement.setString(2, "second");
            statement.executeUpdate();
        }
        var page = mapper.selectReport(new Paging(1, 1));
        assertEquals(2, page.getTotal());
        assertEquals(1, page.getRecords().size());
        assertEquals("second", page.getRecords().get(0).getUserName());
        var outside = mapper.selectReport(new Paging(3, 1));
        assertEquals(2, outside.getTotal());
        assertTrue(outside.getRecords().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("databases")
    void plainSpringValidatesPureXmlMapperAtRegistration(Backend b) throws Exception {
        var configuration = b.configuration();
        configuration.addMapper(InvalidXmlPage.class);
        var factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(configuration.getEnvironment().getDataSource());
        factoryBean.setConfiguration(configuration);
        var factory = factoryBean.getObject();
        failure(IllegalArgumentException.class, () -> StrictSpring.register(factory, new SnowflakeIdGenerator(3)));
    }

    public interface InvalidXmlPage {
        Page<UserSummaryRow> selectReport();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @MapperScan(basePackageClasses = UserMapper.class, annotationClass = Mapper.class)
    static class Scan {
        @Bean
        EarlyQuery earlyQuery(UserMapper mapper) {
            return new EarlyQuery(mapper);
        }
    }

    static class EarlyQuery {
        final int rows;

        EarlyQuery(UserMapper mapper) {
            rows = mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                            .isNotNull(UserEntity::getId)
                            .list(2000))
                    .size();
        }
    }
}
