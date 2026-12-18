package com.queueflow.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

/**
 * Overrides Spring Boot's auto-configured DataSource so every connection goes through
 * {@link TenantAwareDataSource}. Defining this bean makes Spring Boot's
 * DataSourceAutoConfiguration back off automatically - the spring.datasource.* properties
 * still apply via {@link DataSourceProperties}, nothing else changes.
 */
@Configuration
public class DataSourceConfig {

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource.hikari")
    public DataSource dataSource(DataSourceProperties properties) {
        HikariDataSource hikariDataSource = properties.initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
        return new TenantAwareDataSource(hikariDataSource);
    }
}
