package com.backend.config;

import java.util.List;

import javax.sql.DataSource;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

/**
 * 起動時に、既存DBへ追加が必要なテーブル・カラムを反映する。
 * ここに登録するSQLは何度実行しても結果が変わらない（IF NOT EXISTS 等）ものに限る。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnProperty(name = "app.db.initialization-enabled", havingValue = "true", matchIfMissing = true)
public class DatabaseSchemaInitializer implements ApplicationRunner {

    private static final List<String> MIGRATION_SCRIPTS = List.of(
        "db/migration/20261030_add_admin_user.sql",
        "db/migration/20261203_add_individual_image_thumbnail.sql"
    );

    private final DataSource dataSource;

    public DatabaseSchemaInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.setSqlScriptEncoding("UTF-8");
        MIGRATION_SCRIPTS.forEach(script -> populator.addScript(new ClassPathResource(script)));
        populator.execute(dataSource);
    }
}
