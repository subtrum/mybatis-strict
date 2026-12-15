package io.github.subtrum.mybatisstrict.tests.startup;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadataResolver;
import io.github.subtrum.mybatisstrict.mapper.EntityMapper;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import io.github.subtrum.mybatisstrict.spring.transaction.SpringTransactionGuard;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.Serializable;
import java.io.StringReader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class StartupValidationTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    @ParameterizedTest
    @MethodSource("databases")
    void wrapperUsesPropertiesAndSqlUsesConfiguredColumns(Backend b) throws Exception {
        String quote = "\"";
        if (b.getName().equals("mysql")) {
            quote = "`";
        }
        String explicitColumn = quote + "displayName" + quote;
        try (var setup = b.source().getConnection();
                var sql = setup.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_column_naming");
            sql.execute("CREATE TABLE strict_column_naming (id BIGINT PRIMARY KEY, display_name VARCHAR(20) NOT NULL, "
                    + explicitColumn
                    + " VARCHAR(20) NOT NULL)");
        }
        try {
            var config = b.configuration();
            config.setMapUnderscoreToCamelCase(true);
            StrictMybatis.register(config, ColumnNamingMapper.class);
            StrictMybatis.validate(config);
            try (var session = new SqlSessionFactoryBuilder().build(config).openSession(false)) {
                try (var sql = session.getConnection().createStatement()) {
                    sql.execute("INSERT INTO strict_column_naming VALUES (1, 'inferred', 'explicit')");
                }
                var mapper = session.getMapper(ColumnNamingMapper.class);
                var row = mapper.selectRequiredOneBy(Wrapper.ofSelect(ColumnNamingDO.class)
                        .eq(ColumnNamingDO::getAlias, "explicit")
                        .one());
                assertEquals("inferred", row.getDisplayName());
                assertEquals(
                        "explicit",
                        mapper.selectRequiredOneBy(Wrapper.ofSelect(ColumnNamingDO.class, ColumnNamingView.class)
                                        .eq(ColumnNamingDO::getAlias, "explicit")
                                        .one())
                                .getAlias());
                mapper.updateBy(Wrapper.ofUpdate(ColumnNamingDO.class)
                        .set(ColumnNamingDO::getDisplayName, "updated")
                        .eq(ColumnNamingDO::getAlias, "explicit")
                        .expectOne());
                assertEquals("updated", mapper.selectRequiredById(1L).getDisplayName());
                session.rollback();
            }
            var conflicting = b.configuration();
            conflicting.setMapUnderscoreToCamelCase(false);
            var error = assertThrows(
                    IllegalArgumentException.class,
                    () -> StrictMybatis.register(conflicting, ColumnNamingMapper.class));
            assertTrue(error.getMessage().contains("Duplicate column"), error.getMessage());
        } finally {
            try (var cleanup = b.source().getConnection();
                    var sql = cleanup.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_column_naming");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void xmlValidationUsesMyBatisParameterNamesAndSkipsSpecialArguments(Backend b) {
        var config = b.configuration();
        config.setUseActualParamName(false);
        xml(
                config,
                SpecialParameters.class,
                "<select id='find' resultType='long'>SELECT #{param2}</select>"
                        + "<select id='stream' resultType='long'>SELECT #{limit}</select>"
                        + "<select id='first' resultType='long'>SELECT #{list[0]}</select>");
        StrictMybatis.register(config, SpecialParameters.class);
        StrictMybatis.validate(config);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession()) {
            var mapper = session.getMapper(SpecialParameters.class);
            assertEquals(9L, mapper.find(RowBounds.DEFAULT, 7L, 9L));
            var error = failure(IllegalArgumentException.class, () -> mapper.find(RowBounds.DEFAULT, 7L, null));
            assertTrue(error.getMessage().contains("limit must not be null"), error.getMessage());
            mapper.stream(RowBounds.DEFAULT, context -> assertEquals(9L, context.getResultObject()), 9L);
            failure(IllegalArgumentException.class, () -> mapper.stream(RowBounds.DEFAULT, context -> {}, null));
            assertEquals(9L, mapper.first(List.of(9L)));
            failure(IllegalArgumentException.class, () -> mapper.first(List.of()));
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void xmlValidationAcceptsIntersectionBoundsInAnyOrderAndEnforcesSizeAtRuntime(Backend b) {
        var config = b.configuration();
        xml(
                config,
                IntersectionBoundMapper.class,
                "<select id='charSeqFirst' resultType='long'>SELECT LENGTH(#{v})</select>"
                        + "<select id='markerFirst' resultType='long'>SELECT LENGTH(#{v})</select>");
        xml(
                config,
                InheritedIntersectionMapper.class,
                "<select id='readInherited' resultType='long'>SELECT LENGTH(#{v})</select>");
        StrictMybatis.register(config, IntersectionBoundMapper.class, InheritedIntersectionMapper.class);
        StrictMybatis.validate(config);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession()) {
            var direct = session.getMapper(IntersectionBoundMapper.class);
            assertEquals(2L, direct.charSeqFirst("AB"));
            assertEquals(2L, direct.markerFirst("AB"));
            var shortDirect = failure(IllegalArgumentException.class, () -> direct.markerFirst("A"));
            assertTrue(shortDirect.getMessage().contains("MS-Q-0008"), shortDirect.getMessage());

            var inherited = session.getMapper(InheritedIntersectionMapper.class);
            assertEquals(3L, inherited.readInherited("ABC"));
            var shortInherited = failure(IllegalArgumentException.class, () -> inherited.readInherited("A"));
            assertTrue(shortInherited.getMessage().contains("MS-Q-0008"), shortInherited.getMessage());
        }

        var rejected = assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), SerializableOnlyBoundMapper.class));
        assertTrue(rejected.getMessage().contains("MS-B-0010"), rejected.getMessage());
    }

    public interface IntersectionBoundMapper {
        <T extends CharSequence & Serializable> Long charSeqFirst(@Param("v") @Size(min = 2) T value);

        <T extends Serializable & CharSequence> Long markerFirst(@Param("v") @Size(min = 2) T value);
    }

    public interface InheritedIntersectionBaseMapper {
        <T extends Serializable & CharSequence> Long readInherited(@Param("v") @Size(min = 2) T value);
    }

    public interface InheritedIntersectionMapper extends InheritedIntersectionBaseMapper {}

    public interface SerializableOnlyBoundMapper {
        <T extends Serializable> Long bad(@Param("v") @Size(min = 2) T value);
    }

    public interface SpecialParameters {
        Long find(RowBounds bounds, Long id, @NotNull Long limit);

        void stream(RowBounds bounds, ResultHandler<Long> handler, @Param("limit") @NotNull Long limit);

        Long first(@NotEmpty List<Long> values);
    }

    @DbTable("strict_column_naming")
    public static class ColumnNamingDO {
        @DbId
        private Long id;

        @DbString(20)
        private String displayName;

        @DbString(value = 20, column = "displayName")
        private String alias;

        public String getDisplayName() {
            return displayName;
        }

        public String getAlias() {
            return alias;
        }
    }

    public static class ColumnNamingView {
        private String alias;

        public String getAlias() {
            return alias;
        }
    }

    public interface ColumnNamingMapper extends IdMapper<ColumnNamingDO> {}

    @ParameterizedTest
    @MethodSource("databases")
    void modelAndMapperDefinitionsAreCheckedAtRegistration(Backend b) {
        for (Class<?> mapper : List.of(
                PartitionAsSimple.class,
                SimpleAsPartition.class,
                WrongPartitionType.class,
                RawMapper.class,
                UnboundMapper.class,
                EntityOnly.class,
                DefaultMethod.class,
                StaticMethod.class,
                Overloaded.class,
                OverrideFramework.class,
                DuplicateParameters.class,
                EmptyParameter.class,
                InvalidGetterMapper.class,
                InvalidSetterMapper.class,
                NoConstructorMapper.class,
                AbstractModelMapper.class,
                FinalFieldMapper.class,
                TransientFieldMapper.class,
                ShadowedMapper.class,
                DuplicateIdMapper.class,
                DuplicatePartitionMapper.class,
                SameKeyMapper.class,
                StaticIdMapper.class,
                StaticColumnMapper.class,
                StaticPartitionMapper.class,
                InvalidColumnMapper.class,
                UnknownHandlerMapper.class,
                MismatchedSizeParamMapper.class,
                MismatchedMinParamMapper.class)) {
            var error = assertThrows(
                    IllegalArgumentException.class,
                    () -> StrictMybatis.register(b.configuration(), mapper),
                    mapper.getName());
            assertTrue(error.getMessage().contains(mapper.getName()), error.getMessage());
        }
        var error = assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), PartitionAsSimple.class));
        assertTrue(error.getMessage().contains("PartitionMapper"));
        assertTrue(error.getMessage().contains(OrderEntity.class.getName()));
    }

    @ParameterizedTest
    @MethodSource("databases")
    void independentMapperFailuresAreReportedTogether(Backend b) {
        var error = assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), PartitionAsSimple.class, SimpleAsPartition.class));
        assertTrue(error.getMessage().contains(PartitionAsSimple.class.getName()));
        assertTrue(error.getMessage().contains(SimpleAsPartition.class.getName()));
        assertEquals(2, error.getSuppressed().length);
    }

    @ParameterizedTest
    @MethodSource("databases")
    void finalValidationFindsMissingStatementsAndLateMappers(Backend b) {
        var configuration = b.configuration();
        StrictMybatis.register(configuration);
        configuration.addMapper(MissingXml.class);
        var error = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(configuration));
        assertTrue(error.getMessage().contains("MissingXml.find"), error.getMessage());
        assertTrue(error.getMessage().contains("MissingXml.count"), error.getMessage());
        assertTrue(error.getMessage().contains("Missing XML statement"), error.getMessage());
        assertFalse(error.getMessage().contains("Final validation"), error.getMessage());
        var late = b.configuration();
        StrictMybatis.register(late);
        late.addMapper(PartitionAsSimple.class);
        assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(late));
    }

    @ParameterizedTest
    @MethodSource("databases")
    void xmlForwardReferencesAreResolvedOnlyAtFinalValidation(Backend b) {
        var configuration = b.configuration();
        xml(configuration, XmlRead.class, "<select id='find' resultMap='later'>SELECT 1 AS id</select>");
        StrictMybatis.register(configuration, XmlRead.class);
        assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(configuration));
        xml(
                configuration,
                XmlRead.class,
                "<resultMap id='later' type='io.github.subtrum.mybatisstrict.tests.support.UserEntity'><id property='id' column='id'/></resultMap>");
        assertDoesNotThrow(() -> StrictMybatis.validate(configuration));
    }

    @ParameterizedTest
    @MethodSource("databases")
    void configurationAndRegistrationAreStrictButIdempotent(Backend b) throws Exception {
        b.reset();
        assertThrows(IllegalArgumentException.class, () -> StrictMybatis.register(new Configuration()));
        var batch = b.configuration();
        batch.setDefaultExecutorType(ExecutorType.BATCH);
        assertThrows(IllegalArgumentException.class, () -> StrictMybatis.register(batch));
        var configuration = b.configuration();
        StrictMybatis.register(configuration, UserMapper.class);
        StrictMybatis.register(configuration, UserMapper.class);
        StrictMybatis.validate(configuration);
        StrictMybatis.validate(configuration);
        assertEquals(1, configuration.getInterceptors().size());
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(
                        configuration, new SnowflakeIdGenerator(1), new SpringTransactionGuard(), UserMapper.class));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(65536));
    }

    @ParameterizedTest
    @MethodSource("databases")
    void typeHandlersAndColumnMetadataDoNotLeakBetweenConfigurations(Backend b) throws Exception {
        String quote = "\"";
        if (b.getName().equals("mysql")) {
            quote = "`";
        }
        try (var setup = b.source().getConnection();
                var sql = setup.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_naming_handler_test");
            sql.execute("CREATE TABLE strict_naming_handler_test ("
                    + "id BIGINT PRIMARY KEY, "
                    + "display_name VARCHAR(32) NOT NULL DEFAULT '', "
                    + quote
                    + "displayName"
                    + quote
                    + " VARCHAR(32) NOT NULL DEFAULT '', "
                    + "explicit_name VARCHAR(32) NOT NULL DEFAULT '', "
                    + quote
                    + "value"
                    + quote
                    + " SMALLINT NOT NULL DEFAULT 0)");
        }
        try {
            var supported = b.configuration();
            supported.getTypeHandlerRegistry().register(Value.class, new ValueHandler());
            StrictMybatis.register(supported, UnknownHandlerMapper.class);
            StrictMybatis.validate(supported);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> StrictMybatis.register(b.configuration(), UnknownHandlerMapper.class));
            for (boolean underscore : List.of(true, false)) {
                var configuration = b.configuration();
                configuration.setMapUnderscoreToCamelCase(underscore);
                StrictMybatis.register(configuration, NamingMapper.class);
                StrictMybatis.validate(configuration);
                var metadata = new EntityMetadataResolver(underscore).resolve(NamingDO.class);
                String expectedColumn = "displayName";
                if (underscore) {
                    expectedColumn = "display_name";
                }
                assertEquals(expectedColumn, metadata.getField("displayName").getColumn());
                assertEquals("explicit_name", metadata.getField("otherName").getColumn());
            }
        } finally {
            try (var cleanup = b.source().getConnection();
                    var sql = cleanup.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_naming_handler_test");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void unresolvedSqlFragmentsAndCacheReferencesFailStartup(Backend b) {
        for (String body : List.of(
                "<select id='find' resultType='io.github.subtrum.mybatisstrict.tests.support.UserEntity'><include refid='missing'/></select>",
                "<cache-ref namespace='missing.namespace'/><select id='find' resultType='io.github.subtrum.mybatisstrict.tests.support.UserEntity'>SELECT 1</select>")) {
            var configuration = b.configuration();
            xml(configuration, XmlRead.class, body);
            StrictMybatis.register(configuration, XmlRead.class);
            assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(configuration));
        }
    }

    @Test
    void unsupportedDatabaseIsRejectedAtRegistration() {
        ClassLoader loader = getClass().getClassLoader();
        InvocationHandler metadataCalls = (proxy, method, args) -> {
            if (method.getName().equals("getDatabaseProductName")) {
                return "unsupported-db";
            }
            throw new AssertionError("Unexpected database metadata access: " + method.getName());
        };
        DatabaseMetaData metadata = (DatabaseMetaData)
                Proxy.newProxyInstance(loader, new Class<?>[] {DatabaseMetaData.class}, metadataCalls);

        InvocationHandler connectionCalls = (proxy, method, args) -> {
            if (method.getName().equals("getMetaData")) {
                return metadata;
            }
            if (method.getName().equals("close")) {
                return null;
            }
            throw new AssertionError("Unexpected connection access: " + method.getName());
        };
        Connection connection =
                (Connection) Proxy.newProxyInstance(loader, new Class<?>[] {Connection.class}, connectionCalls);
        var source = new UnpooledDataSource() {
            @Override
            public Connection getConnection() {
                return connection;
            }
        };
        var configuration = new Configuration(new Environment("unsupported", new JdbcTransactionFactory(), source));
        var error = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.register(configuration));
        assertTrue(error.getMessage().contains("Only MySQL, PostgreSQL and H2"));
    }

    private static int resourceId;

    static void xml(Configuration configuration, Class<?> mapper, String body) {
        String source =
                "<?xml version='1.0' encoding='UTF-8'?><!DOCTYPE mapper PUBLIC '-//mybatis.org//DTD Mapper 3.0//EN' 'https://mybatis.org/dtd/mybatis-3-mapper.dtd'><mapper namespace='"
                        + mapper.getName()
                        + "'>"
                        + body
                        + "</mapper>";
        new XMLMapperBuilder(
                        new StringReader(source),
                        configuration,
                        "startup-" + resourceId++,
                        configuration.getSqlFragments())
                .parse();
    }

    public interface PartitionAsSimple extends IdMapper<OrderEntity> {}

    public interface SimpleAsPartition extends PartitionMapper<UserEntity, String> {}

    public interface WrongPartitionType extends PartitionMapper<OrderEntity, Long> {}

    @SuppressWarnings("rawtypes")
    public interface RawMapper extends IdMapper {}

    public interface UnboundMapper<T> extends IdMapper<T> {}

    public interface EntityOnly extends EntityMapper<UserEntity> {}

    public interface DefaultMethod {
        default int find() {
            return 1;
        }
    }

    public interface StaticMethod {
        static int find() {
            return 1;
        }
    }

    public interface Overloaded {
        long find(Long id);

        long find(String name);
    }

    public interface OverrideFramework extends IdMapper<UserEntity> {
        UserEntity selectById(Long id);
    }

    public interface DuplicateParameters {
        long find(@Param("id") Long id, @Param("id") Long other);
    }

    public interface EmptyParameter {
        long find(@Param("") Long id);
    }

    public interface MismatchedSizeParamMapper {
        long find(@Param("id") @Size(min = 1) Long id);
    }

    public interface MismatchedMinParamMapper {
        long find(@Param("active") @Min(1) Boolean active);
    }

    public interface MissingXml {
        List<UserEntity> find();

        long count();
    }

    public interface XmlRead {
        UserEntity find();
    }

    @DbTable("bad")
    public static class InvalidGetter {
        @DbId
        private Long id;

        public String getId() {
            return "wrong";
        }
    }

    public interface InvalidGetterMapper extends IdMapper<InvalidGetter> {}

    @DbTable("bad")
    public static class InvalidSetter {
        @DbId
        private Long id;

        public void setId(String id) {}
    }

    public interface InvalidSetterMapper extends IdMapper<InvalidSetter> {}

    @DbTable("bad")
    public static class NoConstructor {
        @DbId
        private Long id;

        public NoConstructor(Long id) {
            this.id = id;
        }
    }

    public interface NoConstructorMapper extends IdMapper<NoConstructor> {}

    @DbTable("bad")
    public abstract static class AbstractModel {
        @DbId
        private Long id;
    }

    public interface AbstractModelMapper extends IdMapper<AbstractModel> {}

    @DbTable("bad")
    public static class FinalField {
        @DbId
        private Long id;

        @DbString(32)
        private final String name = "fixed";
    }

    public interface FinalFieldMapper extends IdMapper<FinalField> {}

    @DbTable("bad")
    public static class TransientField {
        @DbId
        private Long id;

        @DbString(32)
        private transient String name;
    }

    public interface TransientFieldMapper extends IdMapper<TransientField> {}

    public static class ParentField {
        @DbString(32)
        private String name;
    }

    @DbTable("bad")
    public static class Shadowed extends ParentField {
        @DbId
        private Long id;

        @DbString(32)
        private String name;
    }

    public interface ShadowedMapper extends IdMapper<Shadowed> {}

    @DbTable("bad")
    public static class DuplicateId {
        @DbId
        private Long id;

        @DbId
        private Long other;
    }

    public interface DuplicateIdMapper extends IdMapper<DuplicateId> {}

    @DbTable("bad")
    public static class DuplicatePartition {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(32)
        private String one;

        @DbPartitionKey
        @DbString(32)
        private String two;
    }

    public interface DuplicatePartitionMapper extends PartitionMapper<DuplicatePartition, String> {}

    @DbTable("bad")
    public static class SameKey {
        @DbId
        @DbPartitionKey
        private Long id;
    }

    public interface SameKeyMapper extends PartitionMapper<SameKey, Long> {}

    @DbTable("bad")
    public static class StaticId {
        @DbId
        private Long id;

        @DbId
        private static Long extra;
    }

    public interface StaticIdMapper extends IdMapper<StaticId> {}

    @DbTable("bad")
    public static class StaticColumn {
        @DbId
        private Long id;

        @DbString(32)
        private static String name;
    }

    public interface StaticColumnMapper extends IdMapper<StaticColumn> {}

    @DbTable("bad")
    public static class StaticPartition {
        @DbId
        private Long id;

        @DbPartitionKey
        private static String bucket;
    }

    public interface StaticPartitionMapper extends IdMapper<StaticPartition> {}

    @DbTable("bad")
    public static class InvalidColumn {
        @DbId
        private Long id;

        @DbString(value = 32, column = "not legal")
        private String name;
    }

    public interface InvalidColumnMapper extends IdMapper<InvalidColumn> {}

    public enum Value {
        ONE
    }

    @DbTable("strict_naming_handler_test")
    public static class UnknownHandler {
        @DbId
        private Long id;

        @DbInt(IntSize.SMALL)
        private Value value;
    }

    public interface UnknownHandlerMapper extends IdMapper<UnknownHandler> {}

    @DbTable("strict_naming_handler_test")
    public static class NamingDO {
        @DbId
        private Long id;

        @DbString(32)
        private String displayName;

        @DbString(value = 32, column = "explicit_name")
        private String otherName;
    }

    public interface NamingMapper extends IdMapper<NamingDO> {}

    public static class ValueHandler extends BaseTypeHandler<Value> {
        public void setNonNullParameter(PreparedStatement s, int i, Value value, JdbcType type) throws SQLException {
            s.setInt(i, 1);
        }

        public Value getNullableResult(ResultSet r, String name) {
            return null;
        }

        public Value getNullableResult(ResultSet r, int i) {
            return null;
        }

        public Value getNullableResult(CallableStatement s, int i) {
            return null;
        }
    }
}
