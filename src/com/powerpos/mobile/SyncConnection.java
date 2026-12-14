package com.powerpos.mobile;

import java.io.Closeable;

/**
 * The three operations the online sync needs from a database connection:
 * run one SQL statement, read one integer, and control a transaction.
 */
interface SyncConnection extends Closeable {
    String serverVersion();
    void execute(String sql) throws Exception;
    long queryLong(String sql) throws Exception;
    void begin() throws Exception;
    void commit() throws Exception;
    void rollback() throws Exception;
    @Override void close();
}
