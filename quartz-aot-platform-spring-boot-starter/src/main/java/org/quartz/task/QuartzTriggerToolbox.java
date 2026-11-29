package org.quartz.task;

import org.quartz.JobDetail;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.builder.QuartzTriggerBuilder;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class QuartzTriggerToolbox {

    private final Map<String, QuartzTriggerBuilder<? extends Trigger>> registry;

    public QuartzTriggerToolbox(List<QuartzTriggerBuilder<? extends Trigger>> configurators) {
        this.registry = configurators.stream()
                .collect(Collectors.toMap(QuartzTriggerBuilder::getSupportedType, c -> c));
    }

    @SuppressWarnings("unchecked")
    public Trigger build(QuartzTasksProperties.TaskConfig config, JobDetail jobDetail) {

        QuartzTriggerBuilder<Trigger> configurator =
                (QuartzTriggerBuilder<Trigger>) findBuilder(config.getTriggerType());

        if (configurator == null) {
            throw new IllegalArgumentException("No trigger configurator found in toolbox registry for type: "
                    + config.getTriggerType());
        }

        Map<String, String> properties = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        if (config.getProperties() != null) {
            Set<String> validKeys = configurator.getValidKeys();

            for (var property : config.getProperties().entrySet()) {
                String yamlKey = property.getKey();
                String key = validKeys.stream().filter(yamlKey::equalsIgnoreCase).findFirst().orElse(null);
                if (key == null) {
                    throw new IllegalStateException(String.format(
                            "AOT validation failed! Unknown parameter [%s] provided for trigger type [%s]. Expected keys: %s",
                            yamlKey, config.getTriggerType(), validKeys
                    ));
                }
                if (properties.containsKey(key)) {
                    throw new IllegalArgumentException("Duplicate trigger property: " + yamlKey);
                }
                properties.put(key, property.getValue());
            }
        }

        TriggerBuilder<Trigger> baseBuilder = TriggerBuilder.newTrigger()
                .forJob(jobDetail)
                .withIdentity(config.getJobName() + "_Trigger", config.getJobGroup());

        if (!properties.isEmpty()) {
            String priorityVal = properties.get("PRIORITY");
            if (priorityVal != null && !priorityVal.isBlank()) {
                baseBuilder.withPriority(Integer.parseInt(priorityVal));
            }

            String startTimeVal = properties.get("START_TIME");
            if (startTimeVal != null && !startTimeVal.isBlank()) {
                baseBuilder.startAt(Date.from(ZonedDateTime.parse(startTimeVal).toInstant()));
            }

            String endTimeVal = properties.get("END_TIME");
            if (endTimeVal != null && !endTimeVal.isBlank()) {
                baseBuilder.endAt(Date.from(ZonedDateTime.parse(endTimeVal).toInstant()));
            }
        }

        configurator.configure(baseBuilder, properties);

        return baseBuilder.build();
    }

    private QuartzTriggerBuilder<? extends Trigger> findBuilder(String type) {
        var exact = registry.get(type);
        if (exact != null || type == null) {
            return exact;
        }
        QuartzTriggerBuilder<? extends Trigger> match = null;
        for (var entry : registry.entrySet()) {
            if (type.equalsIgnoreCase(entry.getKey())) {
                if (match != null) {
                    throw new IllegalArgumentException("Ambiguous trigger type, use the exact registered name: " + type);
                }
                match = entry.getValue();
            }
        }
        return match;
    }
}
