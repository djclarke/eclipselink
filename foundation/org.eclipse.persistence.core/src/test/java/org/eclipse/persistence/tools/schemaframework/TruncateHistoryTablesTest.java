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
//     12/30/2026: Doug Clarke
//       - #3497: truncate also empties the history tables of the history policies
//         (with Claude Code (Anthropic) AI assistance)
// Generated with the assistance of Claude Code (Anthropic)
package org.eclipse.persistence.tools.schemaframework;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.persistence.descriptors.RelationalDescriptor;
import org.eclipse.persistence.history.HistoryPolicy;
import org.eclipse.persistence.internal.databaseaccess.DatabasePlatform;
import org.eclipse.persistence.mappings.DirectCollectionMapping;
import org.eclipse.persistence.mappings.DirectMapMapping;
import org.eclipse.persistence.mappings.ManyToManyMapping;
import org.eclipse.persistence.platform.database.MySQLPlatform;
import org.eclipse.persistence.platform.database.PostgreSQLPlatform;
import org.eclipse.persistence.platform.database.SQLServerPlatform;
import org.eclipse.persistence.sessions.DatabaseLogin;
import org.eclipse.persistence.sessions.DatabaseSession;
import org.eclipse.persistence.sessions.Project;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TableCreator#historyTableDefinitions} lists the history tables that {@code SchemaManager.truncate()}
 * empties: those of the descriptors' history policies and of their many-to-many, direct collection and direct
 * map mappings, each once, named by schema and table like a mapped table. (eclipse-ee4j/eclipselink#3497)
 */
public class TruncateHistoryTablesTest {

    @Test
    void descriptorAndMappingPolicies() {
        Project project = new Project();
        RelationalDescriptor employee = descriptor(project, Employee.class, "EMP", "EMP_X");
        employee.setHistoryPolicy(policy("EMP", "EMP_HIST", "EMP_X", "EMP_X_HIST"));
        ManyToManyMapping projects = new ManyToManyMapping();
        projects.setAttributeName("projects");
        projects.setRelationTableName("EMP_PROJ");
        projects.setHistoryPolicy(policy(null, "EMP_PROJ_HIST"));
        employee.addMapping(projects);
        DirectCollectionMapping nicknames = new DirectCollectionMapping();
        nicknames.setAttributeName("nicknames");
        nicknames.setReferenceTableName("EMP_NICK");
        nicknames.setHistoryPolicy(policy(null, "EMP_NICK_HIST"));
        employee.addMapping(nicknames);
        DirectMapMapping phones = new DirectMapMapping();
        phones.setAttributeName("phones");
        phones.setReferenceTableName("EMP_PHONE");
        phones.setHistoryPolicy(policy(null, "EMP_PHONE_HIST"));
        employee.addMapping(phones);
        // A collection mapping without a history policy, on a descriptor with one
        DirectCollectionMapping tags = new DirectCollectionMapping();
        tags.setAttributeName("tags");
        tags.setReferenceTableName("EMP_TAG");
        employee.addMapping(tags);

        assertEquals(List.of("EMP_HIST", "EMP_NICK_HIST", "EMP_PHONE_HIST", "EMP_PROJ_HIST", "EMP_X_HIST"),
                fullNames(session(project, new DatabasePlatform())));
    }

    @Test
    void mappingPolicyOnDescriptorWithoutHistory() {
        Project project = new Project();
        RelationalDescriptor department = descriptor(project, Department.class, "DEPT");
        DirectCollectionMapping codes = new DirectCollectionMapping();
        codes.setAttributeName("codes");
        codes.setReferenceTableName("DEPT_CODE");
        codes.setHistoryPolicy(policy(null, "DEPT_CODE_HIST"));
        department.addMapping(codes);

        assertEquals(List.of("DEPT_CODE_HIST"), fullNames(session(project, new DatabasePlatform())));
    }

    @Test
    void secondaryTableWithoutHistory() {
        Project project = new Project();
        // Only the primary table has a history table; the secondary table EMP_X has none
        descriptor(project, Employee.class, "EMP", "EMP_X").setHistoryPolicy(policy("EMP", "EMP_HIST"));

        assertEquals(List.of("EMP_HIST"), fullNames(session(project, new DatabasePlatform())));
    }

    @Test
    void noHistoryPolicies() {
        Project project = new Project();
        descriptor(project, Department.class, "DEPT");
        // A policy that names no history table
        descriptor(project, Employee.class, "EMP").setHistoryPolicy(new HistoryPolicy());

        assertTrue(TableCreator.historyTableDefinitions(session(project, new DatabasePlatform())).isEmpty());
    }

    @Test
    void sharedHistoryTableIsListedOnce() {
        // A subclass inherits its parent's policy and so its history table; two descriptors may also name one table.
        Project project = new Project();
        descriptor(project, Employee.class, "EMP").setHistoryPolicy(policy("EMP", "EMP_HIST"));
        descriptor(project, Manager.class, "EMP").setHistoryPolicy(policy("EMP", "EMP_HIST"));
        descriptor(project, Department.class, "DEPT").setHistoryPolicy(policy("DEPT", "DEPT_HIST"));
        // The same table name in another schema is another table
        descriptor(project, Assignment.class, "PROJ").setHistoryPolicy(policy("PROJ", "S.EMP_HIST"));

        assertEquals(List.of("DEPT_HIST", "EMP_HIST", "S.EMP_HIST"), fullNames(session(project, new DatabasePlatform())));
    }

    @Test
    void schemaQualifiedHistoryTable() {
        Project project = new Project();
        descriptor(project, Employee.class, "EMP").setHistoryPolicy(policy("EMP", "HR.EMP_HIST"));

        TableDefinition table = TableCreator.historyTableDefinitions(session(project, new DatabasePlatform())).get(0);
        assertEquals("HR", table.getQualifier());
        assertEquals("EMP_HIST", table.getName());
        assertEquals("HR.EMP_HIST", table.getFullName());
        assertEquals("HR.EMP_HIST", table.getTable().getQualifiedName());
    }

    @Test
    void delimitedHistoryTable() {
        // Named with the default delimiters, as HistoryPolicy.addHistoryTableName takes them, and written with the
        // platform's, as the history policy writes to it.
        for (DatabasePlatform platform : List.of(new DatabasePlatform(), new PostgreSQLPlatform(), new SQLServerPlatform())) {
            String start = platform.getStartDelimiter();
            String end = platform.getEndDelimiter();
            Project project = new Project();
            descriptor(project, Employee.class, "EMP").setHistoryPolicy(policy("EMP", "\"Emp_Hist\""));
            descriptor(project, Department.class, "DEPT").setHistoryPolicy(policy("DEPT", "\"Hr\".\"Dept_Hist\""));

            List<TableDefinition> tables = TableCreator.historyTableDefinitions(session(project, platform));
            tables.sort(java.util.Comparator.comparing(TableDefinition::getName));
            String name = platform.getClass().getSimpleName();
            assertEquals(start + "Hr" + end, tables.get(0).getQualifier(), name);
            assertEquals(start + "Dept_Hist" + end, tables.get(0).getName(), name);
            assertEquals(start + "Hr" + end + "." + start + "Dept_Hist" + end, tables.get(0).getFullName(), name);
            assertEquals(start + "Emp_Hist" + end, tables.get(1).getFullName(), name);
            assertEquals("", tables.get(1).getQualifier(), name);
        }
    }

    @Test
    void delimitedHistoryTableOnPlatformWithOtherDelimiters() {
        // MySQL delimits with back quotes. The history policy writes the name as it was given, so truncate uses it as given.
        Project project = new Project();
        descriptor(project, Employee.class, "EMP").setHistoryPolicy(policy("EMP", "\"Emp_Hist\""));

        assertEquals(List.of("\"Emp_Hist\""), fullNames(session(project, new MySQLPlatform())));
    }

    private static HistoryPolicy policy(String... sourceAndHistoryNames) {
        HistoryPolicy policy = new HistoryPolicy();
        for (int i = 0; i < sourceAndHistoryNames.length; i += 2) {
            policy.addHistoryTableName(sourceAndHistoryNames[i], sourceAndHistoryNames[i + 1]);
        }
        policy.addStartFieldName("ROW_START");
        policy.addEndFieldName("ROW_END");
        return policy;
    }

    private static RelationalDescriptor descriptor(Project project, Class<?> type, String... tables) {
        RelationalDescriptor descriptor = new RelationalDescriptor();
        descriptor.setJavaClass(type);
        for (String table : tables) {
            descriptor.addTableName(table);
        }
        descriptor.addPrimaryKeyFieldName(tables[0] + ".ID");
        project.addDescriptor(descriptor);
        return descriptor;
    }

    private static DatabaseSession session(Project project, DatabasePlatform platform) {
        DatabaseLogin login = new DatabaseLogin();
        login.setPlatform(platform);
        project.setLogin(login);
        return project.createDatabaseSession();
    }

    private static List<String> fullNames(DatabaseSession session) {
        List<String> names = new ArrayList<>();
        for (TableDefinition table : TableCreator.historyTableDefinitions(session)) {
            names.add(table.getFullName());
        }
        // The session's descriptors are in no particular order
        names.sort(null);
        return names;
    }

    static class Employee {
    }

    static class Manager extends Employee {
    }

    static class Department {
    }

    static class Assignment {
    }
}
