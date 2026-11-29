package org.quartz.task;


import org.junit.jupiter.api.Test;
import org.quartz.factory.YamlPropertySourceFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.support.EncodedResource;

import static org.assertj.core.api.Assertions.assertThat;

class OptionalYamlTest {
    @Configuration(proxyBeanMethods = false)
    @PropertySource(value = "classpath:missing-quartz-tasks.yaml", ignoreResourceNotFound = true,
            factory = YamlPropertySourceFactory.class)
    static class OptionalConfiguration {}

    @Test
    void missingOptionalYamlAllowsStartup() {
        try (var context = new AnnotationConfigApplicationContext(OptionalConfiguration.class)) {
            assertThat(context.getEnvironment().getPropertySources().contains("missing-quartz-tasks.yaml")).isFalse();
        }
    }

    @Test
    void concreteFactoryCanBeCalledWithoutCheckedException() {
        var yaml = new ByteArrayResource("app: {region: eu}".getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            @Override public String getFilename() { return "probe.yaml"; }
        };
        var source = new YamlPropertySourceFactory().createPropertySource(null, new EncodedResource(yaml));
        assertThat(source.getProperty("app.region")).isEqualTo("eu");
    }
}
