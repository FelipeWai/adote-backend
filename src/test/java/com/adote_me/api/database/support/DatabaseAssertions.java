package com.adote_me.api.database.support;

import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

public final class DatabaseAssertions {

    private DatabaseAssertions() {
    }

    public static void assertConstraintViolation(String sqlState, String constraint, Runnable operation) {
        PSQLException exception = assertDatabaseViolation(sqlState, operation);
        assertThat(exception.getServerErrorMessage().getConstraint()).isEqualTo(constraint);
    }

    public static PSQLException assertDatabaseViolation(String sqlState, Runnable operation) {
        DataIntegrityViolationException exception =
                assertThrows(DataIntegrityViolationException.class, operation::run);
        PSQLException postgresException =
                assertInstanceOf(PSQLException.class, exception.getMostSpecificCause());
        assertThat(postgresException.getSQLState()).isEqualTo(sqlState);
        return postgresException;
    }

    public static void assertNotNullViolation(String column, Runnable operation) {
        PSQLException exception = assertDatabaseViolation("23502", operation);
        assertThat(exception.getServerErrorMessage().getColumn()).isEqualTo(column);
    }
}
