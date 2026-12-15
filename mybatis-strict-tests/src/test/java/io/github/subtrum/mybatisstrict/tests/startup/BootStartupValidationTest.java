package io.github.subtrum.mybatisstrict.tests.startup;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import io.github.subtrum.mybatisstrict.spring.boot.autoconfigure.StrictAutoConfiguration;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.TransactionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

public class BootStartupValidationTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    private ApplicationContextRunner runner(Backend b) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StrictAutoConfiguration.class))
                .withBean(
                        "sqlSessionFactory",
                        SqlSessionFactory.class,
                        () -> new SqlSessionFactoryBuilder().build(b.configuration()));
    }

    @ParameterizedTest
    @MethodSource("databases")
    void bootRejectsInvalidMapperBeforeItCanBeInjected(Backend b) {
        runner(b)
                .withBean("invalidMapper", MapperFactoryBean.class, () -> {
                    var mapper = new MapperFactoryBean<>(StartupValidationTest.PartitionAsSimple.class);
                    mapper.setSqlSessionFactory(new SqlSessionFactoryBuilder().build(b.configuration()));
                    return mapper;
                })
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(messages(context.getStartupFailure()).contains("PartitionMapper"));
                });
    }

    @ParameterizedTest
    @MethodSource("databases")
    void bootSupportsMultipleFactoriesAndValidatesEachIndependently(Backend b) throws Exception {
        b.reset();
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StrictAutoConfiguration.class))
                .withBean("primaryDataSource", DataSource.class, b::source)
                .withBean("secondaryDataSource", DataSource.class, b::source)
                .withBean("first", SqlSessionFactory.class, () -> {
                    var configuration = b.configuration();
                    configuration.addMapper(OrderMapper.class);
                    return new SqlSessionFactoryBuilder().build(configuration);
                })
                .withBean("second", SqlSessionFactory.class, () -> {
                    var configuration = b.configuration();
                    configuration.addMapper(UserMapper.class);
                    return new SqlSessionFactoryBuilder().build(configuration);
                })
                .run(context -> {
                    assertNull(context.getStartupFailure(), () -> messages(context.getStartupFailure()));
                    SqlSessionFactory secondFactory = context.getBean("second", SqlSessionFactory.class);
                    UserMapper secondMapper = new SqlSessionTemplate(secondFactory).getMapper(UserMapper.class);
                    var txError =
                            failure(TransactionException.class, () -> secondMapper.insert(UserEntity.named("no-tx")));
                    assertTrue(txError.getMessage().contains("MS-R-0003"), txError.getMessage());
                });

        // Verify an invalid mapper on the second factory still fails startup validation.
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StrictAutoConfiguration.class))
                .withBean("first", SqlSessionFactory.class, () -> {
                    var configuration = b.configuration();
                    configuration.addMapper(UserMapper.class);
                    return new SqlSessionFactoryBuilder().build(configuration);
                })
                .withBean("second", SqlSessionFactory.class, () -> {
                    var configuration = b.configuration();
                    configuration.addMapper(StartupValidationTest.PartitionAsSimple.class);
                    return new SqlSessionFactoryBuilder().build(configuration);
                })
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(messages(context.getStartupFailure()).contains("PartitionMapper"));
                });
    }

    @ParameterizedTest
    @MethodSource("databases")
    void bootAllowsCustomIdGeneratorBean(Backend b) throws Exception {
        b.reset();
        runner(b).withBean(IdGenerator.class, () -> new SnowflakeIdGenerator(7)).run(context -> {
            assertNull(context.getStartupFailure(), () -> messages(context.getStartupFailure()));
            assertEquals(7, ((SnowflakeIdGenerator) context.getBean(IdGenerator.class)).getNodeId());
        });
    }

    private static String messages(Throwable failure) {
        StringBuilder result = new StringBuilder();
        for (Throwable current = failure; current != null; current = current.getCause()) {
            result.append(current.getMessage()).append('\n');
        }
        return result.toString();
    }
}
