package org.quartz.task;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.quartz.DailyTimeIntervalTrigger;
import org.quartz.JobBuilder;
import org.quartz.TestJob;
import org.quartz.TimeOfDay;
import org.quartz.Trigger;
import org.quartz.builder.CalendarIntervalBuilder;
import org.quartz.builder.CronTriggerBuilder;
import org.quartz.builder.DailyTimeIntervalBuilder;
import org.quartz.builder.SimpleTriggerBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BuiltInTriggerTest {
    private final QuartzTriggerToolbox toolbox = new QuartzTriggerToolbox(List.of(
            new SimpleTriggerBuilder(), new CalendarIntervalBuilder(), new CronTriggerBuilder(), new DailyTimeIntervalBuilder()));

    @Test
    void appliesDefaultsWhenOptionalPropertiesAreAbsent() {
        for (String type : List.of("simple", "calendar", "daily")) {
            assertThat(build(type, null).getKey().getName()).isEqualTo("test_Trigger");
        }
    }

    @Test
    void preservesSmartPolicyAndDailySeconds() {
        for (String type : List.of("daily", "calendar")) {
            assertThat(build(type, Map.of("misfire_strategy", "smart_policy")).getMisfireInstruction())
                    .isEqualTo(Trigger.MISFIRE_INSTRUCTION_SMART_POLICY);
        }
        assertThat(build("cron", Map.of("expression", "0 0 * * * ?", "misfire_strategy", "smart_policy"))
                .getMisfireInstruction()).isEqualTo(Trigger.MISFIRE_INSTRUCTION_SMART_POLICY);
        var daily = (DailyTimeIntervalTrigger) build("daily", Map.of("start_time_of_day", "8:15:30"));
        assertThat(daily.getStartTimeOfDay()).isEqualTo(TimeOfDay.hourMinuteAndSecondOfDay(8, 15, 30));
    }

    @Test
    void rejectsUnknownTimeZone() {
        assertThatThrownBy(() -> build("calendar", Map.of("time_zone", "Europe/Unknown")))
                .isInstanceOf(java.time.DateTimeException.class);
    }

    private Trigger build(String type, Map<String, String> properties) {
        var config = new QuartzTasksProperties.TaskConfig();
        config.setTriggerType(type);
        config.setJobName("test");
        config.setJobGroup("tests");
        config.setProperties(properties);
        return toolbox.build(config, JobBuilder.newJob(TestJob.class).build());
    }
}
