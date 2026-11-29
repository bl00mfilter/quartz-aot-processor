package org.quartz.task;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SimpleTrigger;
import org.quartz.TriggerKey;
import org.quartz.annotation.QuartzTask;
import org.quartz.factory.TaskOrchestratorFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

public class QuartzRegistrationTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class Application {}

    @QuartzTask(jobGroup = "tests", jobName = "nested", typeTrigger = "simple",
            triggerProperties = @QuartzTask.Property(key = "interval_ms", value = "4321"),
            jobProperties = @QuartzTask.Property(key = "region", value = "eu"))
    public static class NestedJob implements Job {
        public void execute(JobExecutionContext context) {}
    }

    @Test
    void registersGeneratedJobAndRestoresMissingTrigger() throws Exception {
        SpringApplication app = new SpringApplication(Application.class);
        app.setDefaultProperties(Map.of("spring.quartz.auto-startup", "false"));
        try (var context = app.run()) {
            Scheduler scheduler = context.getBean(Scheduler.class);
            var jobKey = JobKey.jobKey("nested", "tests");
            var triggerKey = TriggerKey.triggerKey("nested_Trigger", "tests");
            assertThat(scheduler.getJobDetail(jobKey).getJobClass()).isEqualTo(NestedJob.class);
            assertThat(scheduler.getJobDetail(jobKey).getJobDataMap().getString("region")).isEqualTo("eu");
            assertThat(((SimpleTrigger) scheduler.getTrigger(triggerKey)).getRepeatInterval()).isEqualTo(4321);
            scheduler.unscheduleJob(triggerKey);
            context.getBean(TaskOrchestratorFactory.class).init();
            assertThat(scheduler.checkExists(triggerKey)).isTrue();
        }
    }
}
