package io.github.subtrum.mybatisstrict.tests.support;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Assumptions;

public final class Backend {
    private final String name;
    private final String driver;
    private final String url;
    private final String user;
    private final String password;

    public Backend(String name, String driver, String url, String user, String password) {
        this.name = name;
        this.driver = driver;
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public String getName() {
        return name;
    }

    public String getDriver() {
        return driver;
    }

    public String getUrl() {
        return url;
    }

    public String getUser() {
        return user;
    }

    public String getPassword() {
        return password;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Backend that = (Backend) other;
        return Objects.equals(name, that.getName())
                && Objects.equals(driver, that.getDriver())
                && Objects.equals(url, that.getUrl())
                && Objects.equals(user, that.getUser())
                && Objects.equals(password, that.getPassword());
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, driver, url, user, password);
    }

    public static Stream<Backend> databases() {
        Set<String> enabled = enabledBackends();
        return allBackends().stream().filter(b -> enabled.contains(b.getName()));
    }

    /**
     * Returns the PostgreSQL test backend. When a developer or AI sandbox explicitly restricts
     * {@code -Dstrict.test.backends} without {@code postgres}, the test is cleanly assumed skipped;
     * in default full verification runs, PostgreSQL is mandatory.
     */
    public static Backend postgres() {
        return requireBackend("postgres");
    }

    public static Backend mysql() {
        return requireBackend("mysql");
    }

    public Backend withQueryParam(String param) {
        String separator = "?";
        if (url.contains("?")) {
            separator = "&";
        }
        return new Backend(name, driver, url + separator + param, user, password);
    }

    private static Backend requireBackend(String target) {
        if (hasExplicitBackendFilter() && !enabledBackends().contains(target)) {
            Assumptions.assumeTrue(false, target + " backend excluded via strict.test.backends");
        }
        return allBackends().stream()
                .filter(b -> b.getName().equals(target))
                .findFirst()
                .orElseThrow();
    }

    private static List<Backend> allBackends() {
        return List.of(
                new Backend(
                        "mysql",
                        "com.mysql.cj.jdbc.Driver",
                        "jdbc:mysql://127.0.0.1:13306/keel_test?useSSL=false&allowPublicKeyRetrieval=true",
                        "keel_test",
                        System.getenv().getOrDefault("KEEL_MYSQL_PASSWORD", "")),
                new Backend(
                        "postgres",
                        "org.postgresql.Driver",
                        "jdbc:postgresql://127.0.0.1:15432/keel_test",
                        "keel_test",
                        System.getenv().getOrDefault("KEEL_POSTGRES_PASSWORD", "")),
                new Backend(
                        "h2",
                        "org.h2.Driver",
                        "jdbc:h2:mem:strict_test;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                        "sa",
                        ""));
    }

    private static boolean hasExplicitBackendFilter() {
        String configured = configuredBackendProperty();
        return configured != null && !configured.isBlank();
    }

    private static Set<String> enabledBackends() {
        String configured = configuredBackendProperty();
        if (configured == null || configured.isBlank()) {
            return Set.of("mysql", "postgres", "h2");
        }
        Set<String> selected = new LinkedHashSet<>();
        for (String token : configured.split(",")) {
            String trimmed = token.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) {
                selected.add(trimmed);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("strict.test.backends must not be empty");
        }
        Set<String> valid = Set.of("mysql", "postgres", "h2");
        for (String name : selected) {
            if (!valid.contains(name)) {
                throw new IllegalArgumentException("Unknown test backend in strict.test.backends: " + name);
            }
        }
        return selected;
    }

    private static String configuredBackendProperty() {
        String sysProp = System.getProperty("strict.test.backends");
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp;
        }
        return System.getenv("STRICT_TEST_BACKENDS");
    }

    public UnpooledDataSource source() {
        return new UnpooledDataSource(driver, url, user, password);
    }

    public Configuration configuration() {
        var c = new Configuration(new Environment("strict-test", new JdbcTransactionFactory(), source()));
        c.setMapUnderscoreToCamelCase(true);
        return c;
    }

    public SqlSessionFactory factory() {
        var c = configuration();
        StrictMybatis.register(c, UserMapper.class, SnowMapper.class, OrderMapper.class, ReportMapper.class);
        StrictMybatis.validate(c);
        return new SqlSessionFactoryBuilder().build(c);
    }

    public void reset() throws SQLException {
        try (var connection = source().getConnection();
                var s = connection.createStatement()) {
            String dropOrder = "DROP TABLE IF EXISTS strict_order";
            if (name.equals("postgres")) {
                dropOrder += " CASCADE";
            }
            s.execute(dropOrder);
            s.execute("DROP TABLE IF EXISTS strict_user");
            s.execute("DROP TABLE IF EXISTS strict_snow_user");
            String identity = "BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY";
            if (name.equals("mysql")) {
                identity = "BIGINT AUTO_INCREMENT PRIMARY KEY";
            }
            s.execute("CREATE TABLE strict_user (id "
                    + identity
                    + ",display_name VARCHAR(200) NOT NULL,status INTEGER DEFAULT 1,remark VARCHAR(200))");
            s.execute(
                    "CREATE TABLE strict_snow_user (id BIGINT PRIMARY KEY,display_name VARCHAR(200) NOT NULL,status INTEGER DEFAULT 1,remark VARCHAR(200))");
            String partition = "";
            if (name.equals("mysql")) {
                partition = " PARTITION BY KEY(bucket) PARTITIONS 2";
            } else if (name.equals("postgres")) {
                partition = " PARTITION BY LIST(bucket)";
            }
            s.execute(
                    "CREATE TABLE strict_order (id BIGINT NOT NULL,bucket VARCHAR(20) NOT NULL,note VARCHAR(200),PRIMARY KEY(id,bucket))"
                            + partition);
            if (name.equals("postgres")) {
                s.execute("CREATE TABLE strict_order_b0 PARTITION OF strict_order FOR VALUES IN ('b0')");
                s.execute("CREATE TABLE strict_order_b1 PARTITION OF strict_order FOR VALUES IN ('b1')");
            }
        }
    }

    @Override
    public String toString() {
        return name;
    }
}
