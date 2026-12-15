package io.github.subtrum.mybatisstrict.spring.boot.autoconfigure;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import io.github.subtrum.mybatisstrict.spring.configuration.StrictSpring;
import io.github.subtrum.mybatisstrict.spring.transaction.SpringTransactionGuard;
import java.util.Map;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Spring Boot auto-configuration that wires {@code mybatis-strict} into every {@link SqlSessionFactory}
 * bean with {@link SpringTransactionGuard}, a default {@link SnowflakeIdGenerator}, and startup
 * validation.
 */
@AutoConfiguration(after = MybatisAutoConfiguration.class)
@ConditionalOnClass(SqlSessionFactory.class)
@ConditionalOnBean(SqlSessionFactory.class)
public class StrictAutoConfiguration {
    private static final Log LOG = LogFactory.getLog(StrictAutoConfiguration.class);
    private static final SpringTransactionGuard TRANSACTION_GUARD = new SpringTransactionGuard();

    /** Creates the auto-configuration instance. */
    public StrictAutoConfiguration() {}

    @Bean
    @ConditionalOnMissingBean(IdGenerator.class)
    IdGenerator strictIdGenerator() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator();
        LOG.info("Initialized default SnowflakeIdGenerator (41+16+6 layout, nodeId="
                + generator.getNodeId()
                + "); register a custom IdGenerator bean for strict multi-instance coordination");
        return generator;
    }

    // Phase 1 (eager per-mapper registration): registers each Mapper as soon as its MapperFactoryBean
    // initializes, so beans that inject and invoke a Mapper during context startup (before
    // SmartInitializingSingleton runs) already have the interceptor and framework statements wired.
    @Bean
    static BeanPostProcessor strictMapperInitialization(ObjectProvider<IdGenerator> generators) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (!(bean instanceof MapperFactoryBean<?> mapper)) {
                    return bean;
                }
                var configuration = mapper.getSqlSessionFactory().getConfiguration();
                StrictMybatis.register(
                        configuration, generators.getObject(), TRANSACTION_GUARD, mapper.getMapperInterface());
                return bean;
            }
        };
    }

    // Phase 2 (global final validation): runs once all singletons, mappers, and XML resources are
    // loaded, catching any Mapper registered outside MapperFactoryBean and running final XML binding
    // plus live database schema validation for every SqlSessionFactory.
    @Bean
    SmartInitializingSingleton strictMapperRegistration(
            Map<String, SqlSessionFactory> factories, IdGenerator generator) {
        return () -> {
            for (SqlSessionFactory factory : factories.values()) {
                StrictSpring.register(factory, generator);
            }
        };
    }
}
