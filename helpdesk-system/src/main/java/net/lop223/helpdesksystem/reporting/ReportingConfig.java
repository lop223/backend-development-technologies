package net.lop223.helpdesksystem.reporting;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.nio.charset.StandardCharsets;

@org.springframework.context.annotation.Configuration
@EnableConfigurationProperties(ReportingProperties.class)
public class ReportingConfig {

    @Bean(name = "reportFreemarkerConfig")
    public Configuration reportFreemarkerConfig() {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_35);
        cfg.setClassLoaderForTemplateLoading(
                ReportingConfig.class.getClassLoader(),
                "templates/reports"
        );
        cfg.setDefaultEncoding(StandardCharsets.UTF_8.name());
        // Помилка в шаблоні має одразу кидати виняток, а не рендерити напівпорожній документ
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        cfg.setLogTemplateExceptions(false);
        cfg.setWrapUncheckedExceptions(true);
        cfg.setFallbackOnNullLoopVariable(false);
        cfg.setRecognizeStandardFileExtensions(true);
        return cfg;
    }
}