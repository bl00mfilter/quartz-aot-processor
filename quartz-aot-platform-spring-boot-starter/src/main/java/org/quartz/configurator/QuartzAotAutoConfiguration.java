package org.quartz.configurator;

import org.quartz.Scheduler;
import org.quartz.impl.jdbcjobstore.JobStoreSupport;
import org.quartz.impl.jdbcjobstore.PostgreSQLDelegate;
import org.quartz.impl.triggers.CalendarIntervalTriggerImpl;
import org.quartz.impl.triggers.DailyTimeIntervalTriggerImpl;
import org.quartz.simpl.SimpleInstanceIdGenerator;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.quartz.factory.YamlPropertySourceFactory;
import org.springframework.context.annotation.PropertySource;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.quartz.builder.CalendarIntervalBuilder;
import org.quartz.builder.CronTriggerBuilder;
import org.quartz.builder.DailyTimeIntervalBuilder;
import org.quartz.builder.SimpleTriggerBuilder;
import org.quartz.factory.TaskOrchestratorFactory;
import org.quartz.task.QuartzTasksProperties;
import org.quartz.task.QuartzTriggerToolbox;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;

@AutoConfiguration(after = QuartzAutoConfiguration.class)
@ConditionalOnBean(Scheduler.class)
@PropertySource(value = "classpath:quartz-tasks.yaml", ignoreResourceNotFound = true, factory = YamlPropertySourceFactory.class)
@ImportRuntimeHints(QuartzAotAutoConfiguration.TaskResourceHints.class)
@EnableConfigurationProperties(QuartzTasksProperties.class)
@Import({
        TaskOrchestratorFactory.class,
        QuartzTriggerToolbox.class,
        CronTriggerBuilder.class,
        SimpleTriggerBuilder.class,
        CalendarIntervalBuilder.class,
        DailyTimeIntervalBuilder.class
})
public class QuartzAotAutoConfiguration {
    static class TaskResourceHints implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            hints.resources().registerPattern("quartz-tasks.yaml");
            hints.resources().registerPattern("org/quartz/impl/jdbcjobstore/tables_postgres.sql");

            // Quartz creates the configured delegate and AUTO instance ID generator by class name.
            hints.reflection().registerType(PostgreSQLDelegate.class, MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
            hints.reflection().registerType(SimpleInstanceIdGenerator.class, MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
            // JDBC settings and persisted trigger state are applied through JavaBean setters.
            hints.reflection().registerType(JobStoreSupport.class, MemberCategory.INVOKE_PUBLIC_METHODS);
            hints.reflection().registerType(CalendarIntervalTriggerImpl.class, MemberCategory.INVOKE_PUBLIC_METHODS);
            hints.reflection().registerType(DailyTimeIntervalTriggerImpl.class, MemberCategory.INVOKE_PUBLIC_METHODS);
        }
    }
}
