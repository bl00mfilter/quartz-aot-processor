package org.quartz.factory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.*;
import org.quartz.task.QuartzTasksProperties;
import org.quartz.task.QuartzTriggerToolbox;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
@Slf4j
@RequiredArgsConstructor
public class TaskOrchestratorFactory {
    private final Scheduler scheduler;
    private final QuartzTasksProperties tasksProperties;
    private final QuartzTriggerToolbox toolbox;

    @EventListener(ApplicationReadyEvent.class)
    public void init() throws SchedulerException {
        if (tasksProperties.getTasks() == null) {
            return;
        }
        for (QuartzTasksProperties.TaskConfig config : tasksProperties.getTasks()) {
            try {
                ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
                Class<? extends Job> jobClass = Class.forName(
                        config.getClassName(),
                        false,
                        contextClassLoader != null ? contextClassLoader : TaskOrchestratorFactory.class.getClassLoader()
                ).asSubclass(Job.class);

                JobKey jobKey = JobKey.jobKey(config.getJobName(), config.getJobGroup());
                JobDataMap jobDataMap = new JobDataMap(config.getJobData() != null ? config.getJobData() : Map.of());

                JobDetail jobDetail = JobBuilder.newJob(jobClass)
                        .withIdentity(jobKey)
                        .withDescription(config.getDescription())
                        .usingJobData(jobDataMap)
                        .storeDurably()
                        .build();

                Trigger customTrigger = toolbox.build(config, jobDetail);

                register(jobDetail, customTrigger);

            } catch (ClassNotFoundException e) {
                log.error("[QUARTZ_CLUSTER_CRITICAL] Failed to resolve target compiled Java class: {}", config.getClassName(), e);
                throw new IllegalStateException("Cluster stabilization aborted due to missing infrastructure dependencies", e);
            }
        }
        log.info("[QUARTZ_CLUSTER] Active synchronization layer stabilized. Total active workers deployed: {}", tasksProperties.getTasks().size());
    }

    private void register(JobDetail job, Trigger trigger) throws SchedulerException {
        if (!job.isPersistJobDataAfterExecution()) {
            scheduler.scheduleJob(job, Set.of(trigger), true);
            return;
        }

        // A running job owns its persisted data. Replacing its JobDetail can lose a concurrent execution's write.
        try {
            scheduler.scheduleJob(job, trigger);
            return;
        } catch (ObjectAlreadyExistsException conflict) {
            JobDetail existing = scheduler.getJobDetail(job.getKey());
            if (existing == null || !existing.getJobClass().equals(job.getJobClass())) {
                throw conflict;
            }
        }
        if (scheduler.rescheduleJob(trigger.getKey(), trigger) == null) {
            try {
                scheduler.scheduleJob(trigger);
            } catch (ObjectAlreadyExistsException concurrentRegistration) {
                if (scheduler.rescheduleJob(trigger.getKey(), trigger) == null) {
                    throw concurrentRegistration;
                }
            }
        }
    }
}
