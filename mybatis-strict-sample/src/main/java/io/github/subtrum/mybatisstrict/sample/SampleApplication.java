package io.github.subtrum.mybatisstrict.sample;

import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.sample.basic.UserEntity;
import io.github.subtrum.mybatisstrict.sample.basic.UserMapper;
import io.github.subtrum.mybatisstrict.sample.pagination.UserQueries;
import io.github.subtrum.mybatisstrict.sample.xml.ReportMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootApplication
public class SampleApplication {
    public static void main(String[] args) {
        SpringApplication.run(SampleApplication.class, args);
    }

    @Bean
    CommandLineRunner demonstrate(
            UserMapper users, UserQueries queries, ReportMapper reports, PlatformTransactionManager manager) {
        return args -> {
            var transaction = new TransactionTemplate(manager);
            transaction.executeWithoutResult(tx -> {
                var user = UserEntity.named("mybatis-strict sample");
                users.insert(user);

                var nameQuery = Wrapper.ofPartSelect(UserEntity.class)
                        .select(UserEntity::getUserName)
                        .eq(UserEntity::getId, user.getId())
                        .one();
                var part = users.selectRequiredOneBy(nameQuery);
                System.out.println("Part name: " + part.getRequired(UserEntity::getUserName));

                System.out.println("Wrapper page: " + queries.active(1, 20));
                var report = reports.selectReport(new Paging(1, 20), 1);
                System.out.println("XML page: " + report);

                var update = Wrapper.ofUpdate(UserEntity.class)
                        .set(UserEntity::getStatus, 2)
                        .eq(UserEntity::getId, user.getId())
                        .expectOne();
                users.updateBy(update);
                var deleteGuard = Wrapper.ofDelete(UserEntity.class)
                        .eq(UserEntity::getStatus, 2)
                        .build();
                users.deleteById(user.getId(), deleteGuard);
                tx.setRollbackOnly();
            });
        };
    }
}
