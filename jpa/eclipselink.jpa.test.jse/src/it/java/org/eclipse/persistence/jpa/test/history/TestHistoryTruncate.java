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
package org.eclipse.persistence.jpa.test.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.SecondaryTable;
import jakarta.persistence.Table;

import org.eclipse.persistence.annotations.ReadOnly;
import org.eclipse.persistence.config.PersistenceUnitProperties;
import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.history.HistoryPolicy;
import org.eclipse.persistence.internal.databaseaccess.DatabasePlatform;
import org.eclipse.persistence.internal.jpa.EntityManagerFactoryImpl;
import org.eclipse.persistence.internal.sessions.AbstractSession;
import org.eclipse.persistence.jpa.test.framework.DDLGen;
import org.eclipse.persistence.jpa.test.framework.Emf;
import org.eclipse.persistence.jpa.test.framework.EmfRunner;
import org.eclipse.persistence.jpa.test.framework.PUPropertiesProvider;
import org.eclipse.persistence.mappings.DirectCollectionMapping;
import org.eclipse.persistence.mappings.ManyToManyMapping;
import org.eclipse.persistence.sessions.SessionCustomizer;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * {@link jakarta.persistence.SchemaManager#truncate()} empties the history tables of the persistence unit's
 * {@link HistoryPolicy history policies} along with the tables they mirror, since their versions describe rows that
 * are gone: an AS OF read must not find them, and a row inserted again must start a new history.
 * (eclipse-ee4j/eclipselink#3497)
 * <p>
 * Covered: the history tables of an entity's primary and secondary tables, of a JOINED subclass table, of a
 * many-to-many join table and of element collection tables (a list and a map); a history table that does not
 * exist; a history table that an entity also maps; a history table with a foreign key to the table it mirrors; a
 * table that only looks like a history table; and history tables named with a schema or delimited, which must
 * be emptied by that name and not as a table of the same name in the connection's default schema.
 * <p>
 * Oracle schemas are users and are not created by CREATE SCHEMA, so on Oracle the schema test names the login's
 * own schema. On MySQL, MariaDB (eclipse-ee4j/eclipselink#3104) and Oracle the table existence check does not find
 * a schema-qualified or delimited table, so truncate() leaves it alone, as it does such mapped tables; there the
 * schema test only checks that the history policy writes to those tables and that no other table is emptied.
 */
@RunWith(EmfRunner.class)
public class TestHistoryTruncate implements PUPropertiesProvider {

    private static final String SUFFIX = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    private static final String SCHEMA = "HTR3497_" + SUFFIX;
    // Mixed case, so that the delimited name differs from upper and lower case folding
    private static final String DELIMITED_TABLE = "Htr_SProj_Hist";

    @Emf(name = "historyTruncate", createTables = DDLGen.NONE,
            classes = {TEmployee.class, TDepartment.class, TProject.class, TPerson.class, TManager.class, TEmployeeVersion.class})
    private EntityManagerFactory emf;

    @Emf(name = "historyTruncateNames", createTables = DDLGen.NONE, classes = {TSDepartment.class, TSProject.class})
    private EntityManagerFactory namesEmf;

    // Children before parents: truncate() creates the foreign keys that the persistence unit maps.
    private static final String[] TABLES = {"HTR_EMP_PHONE_HIST", "HTR_EMP_PHONE", "HTR_EMP_NICK_HIST", "HTR_EMP_NICK",
            "HTR_EMP_PROJ_HIST", "HTR_EMP_PROJ", "HTR_EMP_X_HIST", "HTR_EMP_X", "HTR_EMP_HIST", "HTR_EMP", "HTR_PROJ",
            "HTR_DEPT_HIST", "HTR_DEPT_X", "HTR_DEPT", "HTR_MANAGER_HIST", "HTR_MANAGER", "HTR_PERSON_HIST", "HTR_PERSON",
            "HTR_OTHER_HIST"};

    private final List<Runnable> cleanUp = new ArrayList<>();

    @Override
    public Map<String, Object> getAdditionalPersistenceProperties(String puName) {
        Map<String, Object> properties = new HashMap<>();
        properties.put("eclipselink.cache.shared.default", "false");
        if ("historyTruncate".equals(puName)) {
            properties.put(PersistenceUnitProperties.SESSION_CUSTOMIZER, (SessionCustomizer) session -> {
                customize(session.getDescriptor(TEmployee.class), "HTR_EMP", "HTR_EMP_HIST", "HTR_EMP_X", "HTR_EMP_X_HIST");
                customize(session.getDescriptor(TDepartment.class), "HTR_DEPT", "HTR_DEPT_HIST");
                customize(session.getDescriptor(TPerson.class), "HTR_PERSON", "HTR_PERSON_HIST", "HTR_MANAGER", "HTR_MANAGER_HIST");
                ClassDescriptor employee = session.getDescriptor(TEmployee.class);
                HistoryPolicy projects = policy();
                projects.addHistoryTableName("HTR_EMP_PROJ_HIST");
                ((ManyToManyMapping) employee.getMappingForAttributeName("projects")).setHistoryPolicy(projects);
                HistoryPolicy nicknames = policy();
                nicknames.addHistoryTableName("HTR_EMP_NICK_HIST");
                ((DirectCollectionMapping) employee.getMappingForAttributeName("nicknames")).setHistoryPolicy(nicknames);
                HistoryPolicy phones = policy();
                phones.addHistoryTableName("HTR_EMP_PHONE_HIST");
                ((DirectCollectionMapping) employee.getMappingForAttributeName("phones")).setHistoryPolicy(phones);
            });
        } else {
            properties.put(PersistenceUnitProperties.SESSION_CUSTOMIZER, (SessionCustomizer) session -> {
                // The platform is not known yet: it is detected at login, after the customizer.
                String driver = String.valueOf(session.getLogin().getDriverClassName());
                String schema = driver.startsWith("oracle.") ? session.getLogin().getUserName().toUpperCase(Locale.ROOT) : SCHEMA;
                customize(session.getDescriptor(TSDepartment.class), "HTR_SDEPT", schema + ".HTR_SDEPT_HIST");
                // HistoryPolicy takes a name delimited with double quotes as delimited, and uses any other name as
                // it is given: MySQL and MariaDB delimit with back quotes.
                boolean backQuotes = driver.startsWith("com.mysql.") || driver.startsWith("org.mariadb.");
                customize(session.getDescriptor(TSProject.class), "HTR_SPROJ",
                        backQuotes ? "`" + DELIMITED_TABLE + "`" : "\"" + DELIMITED_TABLE + "\"");
            });
        }
        return properties;
    }

    private static void customize(ClassDescriptor descriptor, String... tables) {
        HistoryPolicy policy = policy();
        for (int i = 0; i < tables.length; i += 2) {
            policy.addHistoryTableName(tables[i], tables[i + 1]);
        }
        descriptor.setHistoryPolicy(policy);
    }

    private static HistoryPolicy policy() {
        HistoryPolicy policy = new HistoryPolicy();
        policy.addStartFieldName("ROW_START");
        policy.addEndFieldName("ROW_END");
        return policy;
    }

    private void createTables() {
        String period = ", ROW_START " + timestampType(emf) + " NOT NULL, ROW_END " + timestampType(emf);
        for (String table : TABLES) {
            drop(emf, table);
        }
        cleanUp.add(() -> {
            for (String table : TABLES) {
                drop(emf, table);
            }
        });
        execute(emf, "CREATE TABLE HTR_DEPT (ID BIGINT NOT NULL, NAME VARCHAR(40), PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_DEPT_HIST (ID BIGINT NOT NULL, NAME VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
        // A secondary table without history: emptied as a mapped table, with no history table to look for
        execute(emf, "CREATE TABLE HTR_DEPT_X (ID BIGINT NOT NULL, CODE VARCHAR(10), PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_PROJ (ID BIGINT NOT NULL, NAME VARCHAR(40), PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_EMP (ID BIGINT NOT NULL, NAME VARCHAR(40), SALARY INTEGER, PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_EMP_HIST (ID BIGINT NOT NULL, NAME VARCHAR(40), SALARY INTEGER" + period + ", PRIMARY KEY (ID, ROW_START))");
        execute(emf, "CREATE TABLE HTR_EMP_X (ID BIGINT NOT NULL, NOTE VARCHAR(40), PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_EMP_X_HIST (ID BIGINT NOT NULL, NOTE VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
        execute(emf, "CREATE TABLE HTR_EMP_PROJ (EMP_ID BIGINT NOT NULL, PROJ_ID BIGINT NOT NULL, PRIMARY KEY (EMP_ID, PROJ_ID))");
        execute(emf, "CREATE TABLE HTR_EMP_PROJ_HIST (EMP_ID BIGINT NOT NULL, PROJ_ID BIGINT NOT NULL" + period + ", PRIMARY KEY (EMP_ID, PROJ_ID, ROW_START))");
        execute(emf, "CREATE TABLE HTR_EMP_NICK (EMP_ID BIGINT NOT NULL, NICK VARCHAR(40) NOT NULL)");
        execute(emf, "CREATE TABLE HTR_EMP_NICK_HIST (EMP_ID BIGINT NOT NULL, NICK VARCHAR(40) NOT NULL" + period + ", PRIMARY KEY (EMP_ID, NICK, ROW_START))");
        execute(emf, "CREATE TABLE HTR_EMP_PHONE (EMP_ID BIGINT NOT NULL, KIND VARCHAR(20) NOT NULL, NUM VARCHAR(20), PRIMARY KEY (EMP_ID, KIND))");
        execute(emf, "CREATE TABLE HTR_EMP_PHONE_HIST (EMP_ID BIGINT NOT NULL, KIND VARCHAR(20) NOT NULL, NUM VARCHAR(20)" + period + ", PRIMARY KEY (EMP_ID, KIND, ROW_START))");
        execute(emf, "CREATE TABLE HTR_PERSON (ID BIGINT NOT NULL, DTYPE VARCHAR(31), NAME VARCHAR(40), PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_PERSON_HIST (ID BIGINT NOT NULL, DTYPE VARCHAR(31), NAME VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
        execute(emf, "CREATE TABLE HTR_MANAGER (ID BIGINT NOT NULL, GRADE INTEGER, PRIMARY KEY (ID))");
        execute(emf, "CREATE TABLE HTR_MANAGER_HIST (ID BIGINT NOT NULL, GRADE INTEGER" + period + ", PRIMARY KEY (ID, ROW_START))");
        // Looks like a history table, but no history policy of the persistence unit names it
        execute(emf, "CREATE TABLE HTR_OTHER_HIST (ID BIGINT NOT NULL" + period + ", PRIMARY KEY (ID, ROW_START))");
        execute(emf, "INSERT INTO HTR_OTHER_HIST (ID, ROW_START) VALUES (1, CURRENT_TIMESTAMP)");
    }

    @After
    public void cleanUp() {
        RuntimeException failure = null;
        for (int i = cleanUp.size() - 1; i >= 0; i--) {
            try {
                cleanUp.get(i).run();
            } catch (RuntimeException e) {
                failure = e;
            }
        }
        cleanUp.clear();
        if (failure != null) {
            throw failure;
        }
    }

    /** Some current data, with history: closed and open versions in every history table. */
    private Timestamp populate() {
        inTransaction(emf, em -> {
            TDepartment dept = new TDepartment(1, "Sales");
            dept.code = "S";
            em.persist(dept);
            em.persist(new TProject(5, "P5"));
            em.persist(new TProject(6, "P6"));
            TEmployee emp = new TEmployee(10, "Ann", 100);
            emp.setNote("first");
            emp.getProjects().add(em.find(TProject.class, 5L));
            emp.getNicknames().add("A");
            emp.getPhones().put("work", "555-0100");
            em.persist(emp);
            em.persist(new TManager(20, "Bob", 1));
        });
        pause();
        inTransaction(emf, em -> {
            TEmployee emp = em.find(TEmployee.class, 10L);
            emp.setSalary(200);
            emp.setNote("second");
            emp.getProjects().clear();
            emp.getProjects().add(em.find(TProject.class, 6L));
            emp.getNicknames().clear();
            emp.getNicknames().add("Annie");
            emp.getPhones().put("work", "555-0199");
            em.find(TDepartment.class, 1L).setName("Sales and Marketing");
            TManager manager = em.find(TManager.class, 20L);
            manager.setName("Robert");
            manager.setGrade(2);
        });
        assertEquals(1, count(emf, "HTR_DEPT_X"));
        for (String table : new String[] {"HTR_DEPT_HIST", "HTR_EMP_HIST", "HTR_EMP_X_HIST", "HTR_EMP_PROJ_HIST",
                "HTR_EMP_NICK_HIST", "HTR_PERSON_HIST", "HTR_MANAGER_HIST"}) {
            assertEquals(table + " has a closed and an open version", 2, count(emf, table));
        }
        assertEquals(1, count(emf, "HTR_EMP_PHONE_HIST WHERE ROW_END IS NULL"));
        return toTimestamp(single(emf, "SELECT ROW_START FROM HTR_EMP_HIST WHERE ROW_END IS NULL"));
    }

    /**
     * Every history table is emptied: of the primary, secondary and JOINED subclass tables, the join table and
     * the element collection tables. A secondary table without history is emptied as usual. AS OF then finds
     * nothing, a row inserted again starts a new history, and a second truncate of the empty tables works too.
     */
    @Test
    public void testTruncateEmptiesEveryHistoryTable() {
        createTables();
        Timestamp before = populate();

        emf.getSchemaManager().truncate();

        for (String table : TABLES) {
            if (!table.equals("HTR_OTHER_HIST")) {
                assertEquals(table, 0, count(emf, table));
            }
        }
        assertEquals("a table no history policy names keeps its rows", 1, count(emf, "HTR_OTHER_HIST"));
        assertEquals("no version as of before the truncate", 0, countAsOf("SELECT COUNT(e) FROM TEmployee e", before));
        assertEquals(0, countAsOf("SELECT COUNT(p) FROM TPerson p", before));

        pause();
        inTransaction(emf, em -> {
            TEmployee emp = new TEmployee(10, "Ann", 300);
            emp.getNicknames().add("A");
            em.persist(emp);
            em.persist(new TManager(20, "Bob", 3));
        });
        List<Object[]> versions = rows(emf, "SELECT SALARY, ROW_END FROM HTR_EMP_HIST");
        assertEquals("one new history", 1, versions.size());
        assertEquals(300, ((Number) versions.get(0)[0]).intValue());
        assertNull(versions.get(0)[1]);
        assertEquals(1, count(emf, "HTR_EMP_NICK_HIST WHERE ROW_END IS NULL"));
        assertEquals(1, count(emf, "HTR_MANAGER_HIST WHERE ROW_END IS NULL AND GRADE = 3"));

        emf.getSchemaManager().truncate();
        emf.getSchemaManager().truncate();
        assertEquals(0, count(emf, "HTR_EMP_HIST"));
        assertEquals(0, count(emf, "HTR_EMP"));
    }

    /** A history table that does not exist is skipped; the others, and the mapped tables, are still emptied. */
    @Test
    public void testMissingHistoryTableIsSkipped() {
        createTables();
        populate();
        execute(emf, "DROP TABLE HTR_EMP_NICK_HIST");
        execute(emf, "DROP TABLE HTR_MANAGER_HIST");

        emf.getSchemaManager().truncate();

        for (String table : TABLES) {
            if (!table.equals("HTR_OTHER_HIST") && !table.equals("HTR_EMP_NICK_HIST") && !table.equals("HTR_MANAGER_HIST")) {
                assertEquals(table, 0, count(emf, table));
            }
        }
    }

    /**
     * A history table with a foreign key to the table it mirrors, which the persistence unit does not map. The
     * history table is emptied first, so that the mirrored table can be emptied too: most databases refuse
     * TRUNCATE on a referenced table, and DELETE, which truncate() then uses, would fail while history rows
     * still refer to its rows.
     */
    @Test
    public void testHistoryTableWithForeignKeyToMirroredTable() {
        createTables();
        populate();
        execute(emf, "ALTER TABLE HTR_DEPT_HIST ADD CONSTRAINT HTR_DEPT_HIST_FK FOREIGN KEY (ID) REFERENCES HTR_DEPT (ID)");

        emf.getSchemaManager().truncate();

        assertEquals(0, count(emf, "HTR_DEPT_HIST"));
        assertEquals("the mirrored table is emptied too", 0, count(emf, "HTR_DEPT"));
    }

    /** A history table that an entity also maps, to read the versions, is emptied like the other tables. */
    @Test
    public void testHistoryTableMappedByEntity() {
        createTables();
        populate();
        try (EntityManager em = emf.createEntityManager()) {
            assertEquals(2, em.createQuery("SELECT v FROM TEmployeeVersion v WHERE v.id = 10", TEmployeeVersion.class)
                    .getResultList().size());
        }

        emf.getSchemaManager().truncate();

        assertEquals(0, count(emf, "HTR_EMP_HIST"));
        try (EntityManager em = emf.createEntityManager()) {
            assertEquals(0, em.createQuery("SELECT v FROM TEmployeeVersion v", TEmployeeVersion.class).getResultList().size());
        }
    }

    /**
     * A history table named with a schema, and one with a delimited mixed-case name, are emptied by those names.
     * Tables of the same unqualified name in the connection's default schema, and in other case, are not touched.
     */
    @Test
    public void testSchemaQualifiedAndDelimitedHistoryTables() {
        DatabasePlatform platform = platform(namesEmf);
        String period = ", ROW_START " + timestampType(namesEmf) + " NOT NULL, ROW_END " + timestampType(namesEmf);
        boolean ownSchema = platform.isOracle();
        String schema = ownSchema ? session(namesEmf).getLogin().getUserName().toUpperCase(Locale.ROOT) : SCHEMA;
        String qualified = schema + ".HTR_SDEPT_HIST";
        String delimited = quote(platform, DELIMITED_TABLE);
        for (String table : new String[] {"HTR_SDEPT", "HTR_SPROJ", delimited, "HTR_SDEPT_HIST", "HTR_SPROJ_HIST"}) {
            drop(namesEmf, table);
        }
        if (!ownSchema) {
            dropSchema(schema);
            createSchema(schema);
            cleanUp.add(() -> dropSchema(schema));
        }
        cleanUp.add(() -> {
            for (String table : new String[] {"HTR_SDEPT", "HTR_SPROJ", delimited, "HTR_SDEPT_HIST", "HTR_SPROJ_HIST"}) {
                drop(namesEmf, table);
            }
        });
        execute(namesEmf, "CREATE TABLE HTR_SDEPT (ID BIGINT NOT NULL, NAME VARCHAR(40), PRIMARY KEY (ID))");
        execute(namesEmf, "CREATE TABLE HTR_SPROJ (ID BIGINT NOT NULL, NAME VARCHAR(40), PRIMARY KEY (ID))");
        execute(namesEmf, "CREATE TABLE " + qualified + " (ID BIGINT NOT NULL, NAME VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
        execute(namesEmf, "CREATE TABLE " + delimited + " (ID BIGINT NOT NULL, NAME VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
        // Decoys: the qualified table's name in the default schema, and the delimited table's name folded to upper
        // case. SQL Server and MySQL on some systems compare names without regard to case: there the delimited
        // table and its upper case decoy would be one table.
        boolean decoys = !ownSchema;
        boolean caseDecoy = !platform.isSQLServer() && !schemasAreCatalogs(platform);
        if (decoys) {
            execute(namesEmf, "CREATE TABLE HTR_SDEPT_HIST (ID BIGINT NOT NULL, NAME VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
            execute(namesEmf, "INSERT INTO HTR_SDEPT_HIST (ID, NAME, ROW_START) VALUES (99, 'decoy', CURRENT_TIMESTAMP)");
        }
        if (caseDecoy) {
            execute(namesEmf, "CREATE TABLE HTR_SPROJ_HIST (ID BIGINT NOT NULL, NAME VARCHAR(40)" + period + ", PRIMARY KEY (ID, ROW_START))");
            execute(namesEmf, "INSERT INTO HTR_SPROJ_HIST (ID, NAME, ROW_START) VALUES (99, 'decoy', CURRENT_TIMESTAMP)");
        }
        inTransaction(namesEmf, em -> {
            em.persist(new TSDepartment(1, "Sales"));
            em.persist(new TSProject(5, "P5"));
        });
        pause();
        inTransaction(namesEmf, em -> {
            em.find(TSDepartment.class, 1L).setName("Sales and Marketing");
            em.find(TSProject.class, 5L).setName("P5 renamed");
        });
        assertEquals("the history policy writes to the qualified table", 2, count(namesEmf, qualified));
        assertEquals("the history policy writes to the delimited table", 2, count(namesEmf, delimited));

        namesEmf.getSchemaManager().truncate();

        assertEquals(0, count(namesEmf, "HTR_SDEPT"));
        assertEquals(0, count(namesEmf, "HTR_SPROJ"));
        if (decoys) {
            assertEquals("the default schema's table of that name is not touched", 1, count(namesEmf, "HTR_SDEPT_HIST"));
        }
        if (caseDecoy) {
            assertEquals("the upper case table is not touched", 1, count(namesEmf, "HTR_SPROJ_HIST"));
        }
        if (!existenceCheckMissesQualifiedNames(platform)) {
            assertEquals(delimited + " is emptied", 0, count(namesEmf, delimited));
            assertEquals(qualified + " is emptied", 0, count(namesEmf, qualified));
        }
    }

    private long countAsOf(String jpql, Timestamp time) {
        try (EntityManager em = emf.createEntityManager()) {
            return ((Number) em.createQuery(jpql + " AS OF TIMESTAMP :time").setParameter("time", time)
                    .getSingleResult()).longValue();
        }
    }

    private void createSchema(String schema) {
        DatabasePlatform platform = platform(namesEmf);
        execute(namesEmf, (schemasAreCatalogs(platform) ? "CREATE DATABASE " : "CREATE SCHEMA ") + schema);
    }

    private void dropSchema(String schema) {
        DatabasePlatform platform = platform(namesEmf);
        if (schemasAreCatalogs(platform)) {
            tryExecute(namesEmf, "DROP DATABASE " + schema);
            return;
        }
        tryExecute(namesEmf, "DROP TABLE " + schema + ".HTR_SDEPT_HIST");
        tryExecute(namesEmf, "DROP SCHEMA " + schema + (platform.isSQLServer() ? "" : " RESTRICT"));
    }

    /**
     * The table existence check of MySQL and MariaDB (eclipse-ee4j/eclipselink#3104) and of Oracle looks the
     * table up by its full name as one identifier, so it does not find a schema-qualified or delimited table, and
     * truncate() skips it. That holds for mapped tables as well.
     */
    private static boolean existenceCheckMissesQualifiedNames(DatabasePlatform platform) {
        return schemasAreCatalogs(platform) || platform.isOracle();
    }

    private static boolean schemasAreCatalogs(DatabasePlatform platform) {
        return platform.isMySQL() || platform.isMariaDB();
    }

    private static String quote(DatabasePlatform platform, String name) {
        return platform.getStartDelimiter() + name + platform.getEndDelimiter();
    }

    private static DatabasePlatform platform(EntityManagerFactory factory) {
        return session(factory).getPlatform();
    }

    private static AbstractSession session(EntityManagerFactory factory) {
        return factory.unwrap(EntityManagerFactoryImpl.class).getDatabaseSession();
    }

    private static String timestampType(EntityManagerFactory factory) {
        DatabasePlatform platform = platform(factory);
        return platform.isMySQL() || platform.isMariaDB() ? "DATETIME(6)" : platform.isSQLServer() ? "DATETIME2" : "TIMESTAMP";
    }

    private static Timestamp toTimestamp(Object value) {
        if (value instanceof java.time.LocalDateTime dateTime) {
            return Timestamp.valueOf(dateTime);
        }
        return (Timestamp) value;
    }

    private static Object single(EntityManagerFactory factory, String sql) {
        List<Object[]> rows = rows(factory, sql);
        assertEquals(sql, 1, rows.size());
        return rows.get(0)[0];
    }

    private static int count(EntityManagerFactory factory, String table) {
        return ((Number) single(factory, "SELECT COUNT(*) FROM " + table)).intValue();
    }

    @SuppressWarnings("unchecked")
    private static List<Object[]> rows(EntityManagerFactory factory, String sql) {
        try (EntityManager em = factory.createEntityManager()) {
            List<Object[]> result = new ArrayList<>();
            for (Object row : em.createNativeQuery(sql).getResultList()) {
                result.add(row instanceof Object[] array ? array : new Object[] {row});
            }
            return result;
        }
    }

    private static void execute(EntityManagerFactory factory, String sql) {
        // Oracle has no BIGINT
        String ddl = platform(factory).isOracle() ? sql.replace(" BIGINT", " NUMBER(19)") : sql;
        inTransaction(factory, em -> em.createNativeQuery(ddl).executeUpdate());
    }

    private static void tryExecute(EntityManagerFactory factory, String sql) {
        try {
            execute(factory, sql);
        } catch (RuntimeException notThere) {
            // nothing to drop
        }
    }

    private static void drop(EntityManagerFactory factory, String table) {
        tryExecute(factory, "DROP TABLE " + table);
    }

    /** Lets the clock move on, so that the next transaction gets a later time. */
    private static void pause() {
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void inTransaction(EntityManagerFactory factory, Consumer<EntityManager> work) {
        try (EntityManager em = factory.createEntityManager()) {
            em.getTransaction().begin();
            try {
                work.accept(em);
                em.getTransaction().commit();
            } finally {
                if (em.getTransaction().isActive()) {
                    em.getTransaction().rollback();
                }
            }
        }
    }

    @Entity(name = "TDepartment")
    @Table(name = "HTR_DEPT")
    @SecondaryTable(name = "HTR_DEPT_X")
    public static class TDepartment {
        @Id
        Long id;
        String name;
        @Column(table = "HTR_DEPT_X")
        String code;

        public TDepartment() {
        }

        TDepartment(long id, String name) {
            this.id = id;
            this.name = name;
        }

        void setName(String name) {
            this.name = name;
        }
    }

    @Entity(name = "TProject")
    @Table(name = "HTR_PROJ")
    public static class TProject {
        @Id
        Long id;
        String name;

        public TProject() {
        }

        TProject(long id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    @Entity(name = "TEmployee")
    @Table(name = "HTR_EMP")
    @SecondaryTable(name = "HTR_EMP_X")
    public static class TEmployee {
        @Id
        Long id;
        String name;
        Integer salary;
        @Column(table = "HTR_EMP_X")
        String note;
        @ManyToMany
        @JoinTable(name = "HTR_EMP_PROJ", joinColumns = @JoinColumn(name = "EMP_ID"), inverseJoinColumns = @JoinColumn(name = "PROJ_ID"))
        List<TProject> projects = new ArrayList<>();
        @ElementCollection
        @CollectionTable(name = "HTR_EMP_NICK", joinColumns = @JoinColumn(name = "EMP_ID"))
        @Column(name = "NICK")
        List<String> nicknames = new ArrayList<>();
        @ElementCollection
        @CollectionTable(name = "HTR_EMP_PHONE", joinColumns = @JoinColumn(name = "EMP_ID"))
        @MapKeyColumn(name = "KIND")
        @Column(name = "NUM")
        Map<String, String> phones = new HashMap<>();

        public TEmployee() {
        }

        TEmployee(long id, String name, int salary) {
            this.id = id;
            this.name = name;
            this.salary = salary;
        }

        void setSalary(Integer salary) {
            this.salary = salary;
        }

        void setNote(String note) {
            this.note = note;
        }

        List<TProject> getProjects() {
            return projects;
        }

        List<String> getNicknames() {
            return nicknames;
        }

        Map<String, String> getPhones() {
            return phones;
        }
    }

    /** Reads the versions in the employee history table. */
    @Entity(name = "TEmployeeVersion")
    @Table(name = "HTR_EMP_HIST")
    @ReadOnly
    public static class TEmployeeVersion {
        @Id
        Long id;
        @Id
        @Column(name = "ROW_START")
        Timestamp start;
        @Column(name = "ROW_END")
        Timestamp end;
        Integer salary;

        public TEmployeeVersion() {
        }
    }

    @Entity(name = "TPerson")
    @Table(name = "HTR_PERSON")
    @Inheritance(strategy = InheritanceType.JOINED)
    @DiscriminatorColumn(name = "DTYPE")
    public static class TPerson {
        @Id
        Long id;
        String name;

        public TPerson() {
        }

        TPerson(long id, String name) {
            this.id = id;
            this.name = name;
        }

        void setName(String name) {
            this.name = name;
        }
    }

    @Entity(name = "TManager")
    @Table(name = "HTR_MANAGER")
    public static class TManager extends TPerson {
        Integer grade;

        public TManager() {
        }

        TManager(long id, String name, int grade) {
            super(id, name);
            this.grade = grade;
        }

        void setGrade(Integer grade) {
            this.grade = grade;
        }
    }

    @Entity(name = "TSDepartment")
    @Table(name = "HTR_SDEPT")
    public static class TSDepartment {
        @Id
        Long id;
        String name;

        public TSDepartment() {
        }

        TSDepartment(long id, String name) {
            this.id = id;
            this.name = name;
        }

        void setName(String name) {
            this.name = name;
        }
    }

    @Entity(name = "TSProject")
    @Table(name = "HTR_SPROJ")
    public static class TSProject {
        @Id
        Long id;
        String name;

        public TSProject() {
        }

        TSProject(long id, String name) {
            this.id = id;
            this.name = name;
        }

        void setName(String name) {
            this.name = name;
        }
    }
}
