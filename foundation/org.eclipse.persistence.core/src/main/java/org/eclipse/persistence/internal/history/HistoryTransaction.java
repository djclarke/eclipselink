/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation. All rights reserved.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v. 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0,
 * or the Eclipse Distribution License v. 1.0 which is available at
 * http://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: EPL-2.0 OR BSD-3-Clause
 */

// Contributors:
//     12/29/2026-6.0 Doug Clarke
//       - #3454: one history time per transaction
//     12/30/2026-6.0 Doug Clarke
//       - #3454: closed join and collection rows tracked per owner
//       - bulk queries write history (#3596)
//     01/02/2027-6.0 Doug Clarke
//       - #3454: only rows this transaction ended are recorded as closed
// Generated with the assistance of Claude Code (Anthropic)
package org.eclipse.persistence.internal.history;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * INTERNAL:
 * The history state of one database transaction: the time used for every
 * history row the transaction writes, and the versions it started.
 * <p>
 * Held by the session that owns the transaction, and discarded when the
 * transaction begins, commits or rolls back.
 */
public class HistoryTransaction {

    /** The transaction's history time, or null until the first history write. */
    private Object time;

    /** True if {@link #time} was read from the database clock. */
    private boolean databaseTime;

    /** Versions (history table and primary key) that this transaction inserted. */
    private Set<VersionKey> startedVersions;

    /** Join and collection history tables that this transaction inserted rows into. */
    private Set<String> startedMappingTables;

    /** Join and collection table rows (history table and the row's values) that this transaction inserted. */
    private Set<MappingRowKey> startedMappingRows;

    /**
     * Rows of history tables whose open version this transaction ended, or whose missing version it inserted
     * ending at its time. A row another transaction had already ended is not one of them.
     */
    private Set<VersionKey> closedVersions;

    /**
     * Rows, and positions of ordered collections, of join and collection history tables whose open version
     * this transaction ended, or whose missing version it inserted ending at its time.
     */
    private Set<MappingRowKey> closedMappingRows;

    /** History tables whose source tables a bulk update of this transaction changed. */
    private Set<String> bulkUpdatedTables;

    public HistoryTransaction() {
    }

    /**
     * Return the transaction's history time, or null if no history row has been written yet.
     */
    public Object getTime() {
        return time;
    }

    /**
     * Set the transaction's history time, and which clock it was read from.
     */
    public void setTime(Object time, boolean databaseTime) {
        this.time = time;
        this.databaseTime = databaseTime;
    }

    /**
     * Return true if the time was read from the database clock.
     */
    public boolean isDatabaseTime() {
        return databaseTime;
    }

    /**
     * Record that this transaction inserted the version of the row with this primary key in this history table.
     */
    public void addStartedVersion(String historyTable, Object primaryKey) {
        if (startedVersions == null) {
            startedVersions = new HashSet<>();
        }
        startedVersions.add(new VersionKey(historyTable, primaryKey));
    }

    /**
     * Return true if this transaction inserted the open version of this row in this history table.
     */
    public boolean isStartedVersion(String historyTable, Object primaryKey) {
        return (startedVersions != null) && startedVersions.contains(new VersionKey(historyTable, primaryKey));
    }

    /**
     * Record that the version of this row in this history table is gone (it was removed).
     */
    public void removeStartedVersion(String historyTable, Object primaryKey) {
        if (startedVersions != null) {
            startedVersions.remove(new VersionKey(historyTable, primaryKey));
        }
    }

    /**
     * Record that this transaction inserted a row into this join or collection history table.
     */
    public void addStartedMappingTable(String historyTable) {
        if (startedMappingTables == null) {
            startedMappingTables = new HashSet<>();
        }
        startedMappingTables.add(historyTable);
    }

    /**
     * Return true if this transaction inserted a row into this join or collection history table.
     */
    public boolean hasStartedMappingTable(String historyTable) {
        return (startedMappingTables != null) && startedMappingTables.contains(historyTable);
    }

    /**
     * Record that this transaction inserted this row, given by the values that identify it,
     * into this join or collection history table.
     */
    public void addStartedMappingRow(String historyTable, List<Object> values) {
        addStartedMappingTable(historyTable);
        if (startedMappingRows == null) {
            startedMappingRows = new HashSet<>();
        }
        startedMappingRows.add(new MappingRowKey(historyTable, values));
    }

    /**
     * Forget that this transaction inserted this row, and return true if it did.
     */
    public boolean removeStartedMappingRow(String historyTable, List<Object> values) {
        return (startedMappingRows != null) && startedMappingRows.remove(new MappingRowKey(historyTable, values));
    }

    /**
     * Record that this transaction ended the open version of the row with this primary key in this history
     * table, or inserted the version the row was missing, ending at the transaction's time.
     */
    public void addClosedVersion(String historyTable, Object primaryKey) {
        if (closedVersions == null) {
            closedVersions = new HashSet<>();
        }
        closedVersions.add(new VersionKey(historyTable, primaryKey));
    }

    /**
     * Return true if this transaction ended the open version of this row in this history table.
     * A version of the row that ends after the transaction's time is then this transaction's own,
     * held by a column with less precision than the clock gives.
     */
    public boolean isClosedVersion(String historyTable, Object primaryKey) {
        return (closedVersions != null) && closedVersions.contains(new VersionKey(historyTable, primaryKey));
    }

    /**
     * Record that this transaction ended the open version of this row, or of this position of an ordered
     * collection, given by the values that identify it, in this join or collection history table.
     */
    public void addClosedMappingRow(String historyTable, List<Object> values) {
        if (closedMappingRows == null) {
            closedMappingRows = new HashSet<>();
        }
        closedMappingRows.add(new MappingRowKey(historyTable, normalize(values)));
    }

    /**
     * Return true if this transaction ended the open version of this row, or of this position of an ordered
     * collection, in this join or collection history table, given by the values that identify it.
     */
    public boolean isClosedMappingRow(String historyTable, List<Object> values) {
        return (closedMappingRows != null) && closedMappingRows.contains(new MappingRowKey(historyTable, normalize(values)));
    }

    /**
     * Return the values with each number as a BigDecimal without trailing zeros, so that a key the statement
     * arguments hold and the same key read from the database, which can give another number type, are equal.
     */
    private static List<Object> normalize(List<Object> values) {
        List<Object> normalized = new ArrayList<>(values.size());
        for (Object value : values) {
            if (value instanceof BigDecimal decimal) {
                normalized.add(decimal.stripTrailingZeros());
            } else if ((value instanceof Long) || (value instanceof Integer) || (value instanceof Short)
                    || (value instanceof Byte) || (value instanceof BigInteger)) {
                normalized.add(new BigDecimal(value.toString()).stripTrailingZeros());
            } else {
                normalized.add(value);
            }
        }
        return normalized;
    }

    /**
     * Record that a bulk update of this transaction changed rows of the source table of this history table.
     */
    public void addBulkUpdatedTable(String historyTable) {
        if (bulkUpdatedTables == null) {
            bulkUpdatedTables = new HashSet<>();
        }
        bulkUpdatedTables.add(historyTable);
    }

    /**
     * Return true if a bulk update of this transaction changed rows of the source table of this history table,
     * so an object's state may not be the row's.
     */
    public boolean isBulkUpdatedTable(String historyTable) {
        return (bulkUpdatedTables != null) && bulkUpdatedTables.contains(historyTable);
    }

    private record VersionKey(String historyTable, Object primaryKey) {
    }

    private record MappingRowKey(String historyTable, List<Object> values) {
    }
}
