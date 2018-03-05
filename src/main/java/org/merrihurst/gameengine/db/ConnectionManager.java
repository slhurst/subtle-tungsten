package org.merrihurst.gameengine.db;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.JDBC;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class ConnectionManager {
    private static Connection conn;
    private static final Logger logger = LoggerFactory.getLogger(ConnectionManager.class);

    static {
        try {
            DriverManager.registerDriver(new JDBC());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static DSLContext getContext() {
        //TODO: connection pools?
        if (conn == null) {
            initialiseConnection();
        }
        return DSL.using(conn, SQLDialect.SQLITE);
    }

    private static synchronized void initialiseConnection() {
        String dbUrl = System.getProperty("db.url");
        try {
            conn = DriverManager.getConnection(dbUrl);
        } catch (SQLException e) {
            logger.error("Failed to get DB connection", e);
        }
    }

}
