package example.consumer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ConsumerIT {
    private static final Path JAR = Path.of("target", "consumer.jar");
    @TempDir Path logs;

    @Test
    void packagedApplicationContainsCompilerOutputAndExecutesWithDefaultStore() throws Exception {
        try (var jar = new JarFile(JAR.toFile())) {
            assertNotNull(jar.getEntry("BOOT-INF/classes/quartz-tasks.yaml"));
            var hints = jar.getEntry("META-INF/native-image/org.quartz/quartz-aot/reflect-config.json");
            assertNotNull(hints);
            try (var stream = jar.getInputStream(hints)) {
                var entries = new com.fasterxml.jackson.databind.ObjectMapper().readTree(stream);
                var names = new java.util.HashSet<String>();
                for (var entry : entries) {
                    assertTrue(entry.required("allDeclaredConstructors").asBoolean());
                    names.add(entry.required("name").asText());
                }
                assertEquals(Set.of("example.consumer.Consumer$Simple", "example.consumer.Consumer$Cron",
                        "example.consumer.Consumer$CalendarJob", "example.consumer.Consumer$Daily",
                        "example.consumer.Consumer$Extension"), names);
            }
        }
        run("ram", "--spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration");
    }

    @Test
    void postgresSurvivesJvmRestartAndRestoresMissingTrigger() throws Exception {
        try (var pg = EmbeddedPostgres.builder().setServerConfig("listen_addresses", "127.0.0.1")
                .setServerConfig("unix_socket_directories", "''").start()) {
            var jdbc = List.of("--spring.quartz.job-store-type=jdbc",
                    "--spring.datasource.url=" + pg.getJdbcUrl("postgres", "postgres"),
                    "--spring.datasource.username=postgres",
                    "--spring.quartz.properties.org.quartz.jobStore.driverDelegateClass=org.quartz.impl.jdbcjobstore.PostgreSQLDelegate",
                    "--spring.quartz.properties.org.quartz.jobStore.isClustered=true",
                    "--spring.quartz.properties.org.quartz.scheduler.instanceId=AUTO");
            var first = new ArrayList<>(jdbc);
            first.add("--spring.quartz.jdbc.initialize-schema=always");
            run("first", first.toArray(String[]::new));
            assertEquals(5, count(pg, "qrtz_job_details"));
            assertEquals(4, count(pg, "qrtz_triggers"));
            var restart = new ArrayList<>(jdbc);
            restart.add("--spring.quartz.jdbc.initialize-schema=never");
            run("restart", restart.toArray(String[]::new));
            assertEquals(5, count(pg, "qrtz_job_details"));
            assertEquals(5, count(pg, "qrtz_triggers"));
            verifyHandoff(pg, restart.toArray(String[]::new));
        }
    }

    private void verifyHandoff(EmbeddedPostgres pg, String... jdbc) throws Exception {
        var sender = start("sender", jdbc);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            try (var connection = pg.getPostgresDatabase().getConnection();
                 var query = connection.prepareStatement(
                         "select 1 from qrtz_triggers where trigger_name='handoff' and trigger_group='contract'")) {
                while (true) {
                    try (var result = query.executeQuery()) {
                        if (result.next()) break;
                    }
                    assertTrue(sender.isAlive() && System.nanoTime() < deadline, () -> read(logs.resolve("sender.log")));
                    Thread.sleep(100);
                }
            }
            run("receiver", jdbc);
            assertFinished(sender, "sender");
        } finally {
            if (sender.isAlive()) sender.destroyForcibly().waitFor();
        }
    }

    private int count(EmbeddedPostgres pg, String table) throws SQLException {
        try (var connection = pg.getPostgresDatabase().getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery("select count(*) from " + table)) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private void run(String phase, String... args) throws Exception {
        var process = start(phase, args);
        try {
            assertFinished(process, phase);
        } finally {
            if (process.isAlive()) process.destroyForcibly().waitFor();
        }
    }

    private Process start(String phase, String... args) throws Exception {
        Path log = logs.resolve(phase + ".log");
        var command = new ArrayList<String>();
        String nativeExecutable = System.getProperty("probe.nativeExecutable");
        if (nativeExecutable != null && !phase.equals("ram")) {
            command.add(nativeExecutable);
        } else {
            command.addAll(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-jar", JAR.toString()));
        }
        command.add("--probe.phase=" + phase);
        command.add("--spring.quartz.auto-startup=false");
        command.add("--spring.quartz.wait-for-jobs-to-complete-on-shutdown=true");
        command.addAll(List.of(args));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    private void assertFinished(Process process, String phase) throws Exception {
        Path log = logs.resolve(phase + ".log");
        assertTrue(process.waitFor(75, TimeUnit.SECONDS), () -> "Timeout: " + read(log));
        assertEquals(0, process.exitValue(), () -> read(log));
    }

    private static String read(Path log) {
        try { return Files.readString(log); }
        catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
    }
}
