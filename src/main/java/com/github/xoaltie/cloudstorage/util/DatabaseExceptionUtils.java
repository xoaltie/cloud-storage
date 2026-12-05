package com.github.xoaltie.cloudstorage.util;

import org.springframework.core.NestedExceptionUtils;

import java.sql.SQLException;

public final class DatabaseExceptionUtils {
    private static final String POSTGRES_UNIQUE_VIOLATION_SQL_STATE = "23505";

    private DatabaseExceptionUtils() {
    }

    public static boolean isUniqueViolation(Throwable e) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
        if (cause instanceof SQLException exception) {
            String sqlState = exception.getSQLState();
            return POSTGRES_UNIQUE_VIOLATION_SQL_STATE.equals(sqlState);
        }
        return false;
    }
}
