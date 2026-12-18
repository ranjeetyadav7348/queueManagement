package com.queueflow.config;

import com.queueflow.tenant.TenantContext;
import org.springframework.jdbc.datasource.DelegatingDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Stamps every JDBC connection checkout with the current request's tenant id (and the
 * narrow auth-bypass flag) as Postgres session GUCs - {@code app.tenant_id} and
 * {@code app.bypass_tenant_check} - which the row-level security policies in
 * V2__multi_tenant.sql read directly. This is the actual enforcement point: application
 * queries stay unchanged, Postgres silently filters every SELECT/UPDATE/DELETE and rejects
 * any INSERT/UPDATE whose tenant_id doesn't match.
 *
 * Spring acquires one JDBC Connection per transaction (or per repository call with no
 * surrounding transaction) and holds it for that transaction's duration, so stamping once
 * on checkout is enough - it isn't re-stamped mid-transaction.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

    public TenantAwareDataSource(DataSource delegate) {
        super(delegate);
    }

    @Override
    public Connection getConnection() throws SQLException {
        Connection connection = super.getConnection();
        applyTenantContext(connection);
        return connection;
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        Connection connection = super.getConnection(username, password);
        applyTenantContext(connection);
        return connection;
    }

    private void applyTenantContext(Connection connection) throws SQLException {
        Long tenantId = TenantContext.getTenantId();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT set_config('app.tenant_id', ?, false), set_config('app.bypass_tenant_check', ?, false)")) {
            ps.setString(1, tenantId != null ? tenantId.toString() : "0");
            ps.setString(2, TenantContext.isBypass() ? "on" : "off");
            ps.execute();
        }
    }
}
