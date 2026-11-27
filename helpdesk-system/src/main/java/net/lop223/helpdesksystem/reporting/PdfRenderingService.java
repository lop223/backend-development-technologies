package net.lop223.helpdesksystem.reporting;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import net.lop223.helpdesksystem.utils.exception.ReportGenerationException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.util.Map;

@Service
public class PdfRenderingService {

    private static final String FONT_FAMILY = "Noto Sans";

    private final Configuration freemarkerConfig;
    private final byte[] regularFontBytes;
    private final byte[] boldFontBytes;

    public PdfRenderingService(
            @Qualifier("reportFreemarkerConfig") Configuration freemarkerConfig,
            ReportingProperties properties,
            ResourceLoader resourceLoader
    ) {
        this.freemarkerConfig = freemarkerConfig;
        this.regularFontBytes = loadFontBytes(resourceLoader, properties.regularFontPath());
        this.boldFontBytes = loadFontBytes(resourceLoader, properties.boldFontPath());
    }

    public byte[] renderPdf(String templateName, Object reportDto) {
        String html = renderHtml(templateName, reportDto);
        return convertHtmlToPdf(html, templateName);
    }

    public String renderHtml(String templateName, Object reportDto) {
        try {
            Template template = freemarkerConfig.getTemplate(templateName);
            StringWriter writer = new StringWriter();
            template.process(Map.of("report", reportDto), writer);
            String html = writer.toString();
            if (html.isBlank()) {
                throw new ReportGenerationException(
                        "Rendered HTML for template '%s' is empty".formatted(templateName)
                );
            }
            return html;
        } catch (IOException | TemplateException ex) {
            throw new ReportGenerationException(
                    "Failed to process report template '%s': %s".formatted(templateName, ex.getMessage()),
                    ex
            );
        }
    }

    private byte[] convertHtmlToPdf(String html, String templateName) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.useFont(
                    () -> new ByteArrayInputStream(regularFontBytes),
                    FONT_FAMILY,
                    400,
                    BaseRendererBuilder.FontStyle.NORMAL,
                    true
            );
            builder.useFont(
                    () -> new ByteArrayInputStream(boldFontBytes),
                    FONT_FAMILY,
                    700,
                    BaseRendererBuilder.FontStyle.NORMAL,
                    true
            );
            builder.withHtmlContent(html, null);
            builder.toStream(outputStream);
            builder.run();

            byte[] pdfBytes = outputStream.toByteArray();
            if (pdfBytes.length == 0) {
                throw new ReportGenerationException(
                        "Generated PDF is empty for template '%s'".formatted(templateName)
                );
            }
            return pdfBytes;
        } catch (ReportGenerationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ReportGenerationException(
                    "Failed to render PDF for template '%s': %s".formatted(templateName, ex.getMessage()),
                    ex
            );
        }
    }

    private static byte[] loadFontBytes(ResourceLoader resourceLoader, String fontLocation) {
        Resource resource = resourceLoader.getResource(fontLocation);
        try (InputStream in = resource.getInputStream()) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot load PDF font resource: " + fontLocation, ex);
        }
    }
}