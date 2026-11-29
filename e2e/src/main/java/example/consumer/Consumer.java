package example.consumer;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.quartz.*;
import org.quartz.annotation.QuartzTask;
import org.quartz.annotation.QuartzTask.Property;
import org.quartz.builder.QuartzTriggerBuilder;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Consumer {
    private static final String GROUP = "contract";
    private static final Set<String> JOBS = Set.of("simple", "cron", "calendar", "daily", "extension");
    private static final LinkedBlockingQueue<Firing> firings = new LinkedBlockingQueue<>();
    private record Firing(String name, int priorCount, String sender) {}

    public abstract static class ReportingJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
            var data = context.getJobDetail().getJobDataMap();
            int count = data.containsKey("count") ? Integer.parseInt(data.getString("count")) : 0;
            data.put("count", Integer.toString(count + 1));
            firings.add(new Firing(context.getJobDetail().getKey().getName(), count,
                    context.getTrigger().getJobDataMap().getString("sender")));
        }
    }

    @PersistJobDataAfterExecution
    @DisallowConcurrentExecution
    @QuartzTask(jobName = "simple", jobGroup = GROUP, typeTrigger = "simple", description = "stateful job",
            jobProperties = @Property(key = "region", value = "eu"),
            triggerProperties = @Property(key = "interval_ms", value = "1000"))
    public static class Simple extends ReportingJob {}

    @QuartzTask(jobName = "cron", jobGroup = GROUP, typeTrigger = "CRON",
            triggerProperties = @Property(key = "EXPRESSION", value = "0/1 * * * * ?"))
    public static class Cron extends ReportingJob {}

    @QuartzTask(jobName = "calendar", jobGroup = GROUP, typeTrigger = "CALENDAR")
    public static class CalendarJob extends ReportingJob {}

    @QuartzTask(jobName = "daily", jobGroup = GROUP, typeTrigger = "DAILY",
            triggerProperties = @Property(key = "INTERVAL_UNIT", value = "SECOND"))
    public static class Daily extends ReportingJob {}

    @QuartzTask(jobName = "extension", jobGroup = GROUP, typeTrigger = "cron",
            triggerProperties = @Property(key = "EverySeconds", value = "2"))
    public static class Extension extends ReportingJob {}

    @Bean
    QuartzTriggerBuilder<SimpleTrigger> customBuilder() {
        return new QuartzTriggerBuilder<>() {
            public String getSupportedType() { return "cron"; }
            public Set<String> getValidKeys() { return Set.of("EverySeconds"); }
            public void configure(TriggerBuilder<SimpleTrigger> builder, Map<String, String> properties) {
                builder.withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withIntervalInSeconds(Integer.parseInt(properties.get("EverySeconds"))).repeatForever());
            }
        };
    }

    public static void main(String[] args) throws Exception {
        try (var app = SpringApplication.run(Consumer.class, args)) {
            var scheduler = app.getBean(Scheduler.class);
            String phase = app.getEnvironment().getRequiredProperty("probe.phase");
            boolean persistent = !phase.equals("ram");
            require(scheduler.getMetaData().isJobStoreSupportsPersistence() == persistent, "wrong store");
            require(scheduler.getMetaData().isJobStoreClustered() == persistent, "wrong cluster mode");
            var detail = scheduler.getJobDetail(JobKey.jobKey("simple", GROUP));
            require(detail.getJobClass() == Simple.class && detail.isDurable(), "job identity or durability");
            require("stateful job".equals(detail.getDescription()), "description");
            require("eu".equals(detail.getJobDataMap().getString("region")), "job properties");
            for (String name : JOBS) {
                var trigger = scheduler.getTrigger(TriggerKey.triggerKey(name + "_Trigger", GROUP));
                require(trigger != null && trigger.getJobKey().equals(JobKey.jobKey(name, GROUP)), name);
            }

            if (phase.equals("sender")) {
                sendToPeer(scheduler);
                return;
            }
            scheduler.start();
            if (phase.equals("receiver")) {
                awaitHandoff(scheduler.getSchedulerInstanceId());
                return;
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
            Map<String, Integer> observed = new HashMap<>();
            while (!observed.keySet().containsAll(JOBS)) {
                var firing = firings.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                require(firing != null, "jobs that actually fired: " + observed.keySet());
                observed.putIfAbsent(firing.name(), firing.priorCount());
            }
            scheduler.standby();
            if (phase.equals("first")) {
                require(scheduler.unscheduleJob(TriggerKey.triggerKey("daily_Trigger", GROUP)), "remove trigger");
            }
            if (phase.equals("restart")) {
                require(observed.get("simple") > 0, "persisted job data lost across restart");
            }
        }
    }

    private static void sendToPeer(Scheduler scheduler) throws Exception {
        scheduler.start();
        scheduler.standby();
        var trigger = TriggerBuilder.newTrigger().withIdentity("handoff", GROUP)
                .forJob(JobKey.jobKey("extension", GROUP))
                .usingJobData("sender", scheduler.getSchedulerInstanceId()).startNow().build();
        scheduler.scheduleJob(trigger);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (scheduler.checkExists(trigger.getKey())) {
            require(System.nanoTime() < deadline, "peer did not consume the one-shot trigger");
            Thread.sleep(100);
        }
    }

    private static void awaitHandoff(String receiver) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
        while (true) {
            var firing = firings.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            require(firing != null, "missing cross-node firing");
            if (firing.sender() != null) {
                require(!receiver.equals(firing.sender()) && firing.name().equals("extension"), "wrong handoff");
                return;
            }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
