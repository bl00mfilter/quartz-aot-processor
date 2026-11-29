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
