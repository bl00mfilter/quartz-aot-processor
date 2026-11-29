# Quartz AOT Processor

A Java 17 annotation processor and a Spring Boot 3 starter for Quartz. During compilation, the core module collects classes annotated with `@QuartzTask` and generates `quartz-tasks.yaml` and GraalVM reflection metadata in the application's class output. At application startup, the starter loads the YAML and registers the jobs and triggers with the configured Quartz scheduler.

## Installation

Run `mvn clean install` from this repository. Add the starter to the consuming application:

```xml
<dependency>
    <groupId>org.quartz</groupId>
    <artifactId>quartz-aot-platform-spring-boot-starter</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

Add the core module to the Maven compiler plugin's annotation processor path alongside any other processors used by the application:

```xml
<annotationProcessorPaths>
    <path>
        <groupId>org.quartz</groupId>
        <artifactId>quartz-aot-platform-core</artifactId>
        <version>1.0-SNAPSHOT</version>
    </path>
</annotationProcessorPaths>
```

## Example

```java
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.annotation.QuartzTask;

@QuartzTask(jobName = "refresh", jobGroup = "maintenance", typeTrigger = "CRON",
        triggerProperties = @QuartzTask.Property(key = "EXPRESSION", value = "0 0 * * * ?"))
public class RefreshJob implements Job {
    @Override
    public void execute(JobExecutionContext context) {
        // Refresh the application data.
    }
}
```

The starter provides CRON, SIMPLE, CALENDAR and DAILY trigger builders. Applications can register additional `QuartzTriggerBuilder` beans.

## Storage and compatibility

The starter uses the application's Quartz `Scheduler`. Spring Boot defaults to a RAM job store. PostgreSQL requires a JDBC datasource, the PostgreSQL driver, the Quartz tables, and `spring.quartz.job-store-type=jdbc`. The E2E consumer demonstrates the PostgreSQL delegate and clustering settings.

The processor retains the `@QuartzTask` fields, the `app.quartz.tasks` YAML structure and the reflection configuration path. Runtime registration uses the configured job name/group and the trigger key `<jobName>_Trigger` in the same group. Custom `QuartzTriggerBuilder` implementations keep their declared names. An exact type name wins and a case-insensitive lookup must identify one builder.

For a previously registered job of the same class with `@PersistJobDataAfterExecution`, Quartz owns the stored job detail. Restart refreshes or restores its trigger and preserves its state. The annotation supplies the initial job data on first registration. A duplicate annotated job identity or an abstract annotated job is a compiler error.

## End-to-end tests

From the repository root, run `mvn -Pe2e clean verify`. The profile builds a separate executable Spring Boot application using the packaged processor and starter. It checks metadata inside the JAR, executes all four built-in schedules and a custom builder, and starts a temporary PostgreSQL server on loopback. Separate application processes verify persisted job data, trigger recovery after restart, and delivery of a one-shot trigger from one cluster member to another.

The PostgreSQL fixture downloads platform binaries through Maven and runs as a non-root user. It creates and removes its own database. Docker and an existing database are unnecessary.

With GraalVM for JDK 21 and a native C toolchain, run `mvn -Pe2e,native-e2e clean verify`. This also builds a Spring AOT native executable. The PostgreSQL scenarios launch that executable for initial registration, restart and cross-node delivery.
