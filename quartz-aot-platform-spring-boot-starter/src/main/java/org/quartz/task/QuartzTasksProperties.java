package org.quartz.task;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

@Data
@ConfigurationProperties(prefix = "app.quartz")
public class QuartzTasksProperties {

    private List<TaskConfig> tasks;

    @Data
    public static class TaskConfig {
        private String jobName;
        private String jobGroup;
        private String triggerType;
        private String description;
        private String className;
        private Map<String, String> properties;
        private Map<String, String> jobData;
    }
}
