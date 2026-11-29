package org.quartz.configurator;

import org.quartz.Scheduler;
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
        }
    }
}
