package com.fitness.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.sql.Connection;

/**
 * QA 环境数据库守卫：启动时校验实际连接的数据库名称。
 * 仅在 qa profile 下生效，防止测试写操作误连正式库。
 */
@Component
@Profile("qa")
@Slf4j
public class QaDatabaseGuard implements ApplicationRunner {

    private static final String EXPECTED_DATABASE = "fitness_management_qa";

    @Resource
    private DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            String catalog = connection.getCatalog();
            if (!EXPECTED_DATABASE.equalsIgnoreCase(catalog)) {
                throw new IllegalStateException(
                        "QA 环境数据库校验失败：期望 " + EXPECTED_DATABASE + "，实际 " + catalog
                                + "。已阻止启动，避免测试写入正式库。");
            }
            log.warn("QA 环境数据库校验通过：{}", catalog);
        }
    }
}
