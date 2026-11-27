package net.lop223.helpdesksystem.reporting;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReportFontValidator implements InitializingBean {

    private static final String UKRAINIAN_SAMPLE =
            "АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя№";

    private final ReportingProperties properties;
    private final ResourceLoader resourceLoader;

    @Override
    public void afterPropertiesSet() {
        validateFont(properties.regularFontPath(), "regular");
        validateFont(properties.boldFontPath(), "bold");
        log.info("Validated PDF reporting fonts: regular='{}', bold='{}'",
                properties.regularFontPath(), properties.boldFontPath());
    }

    public void validateFont(String fontLocation, String role) {
        Resource resource = resourceLoader.getResource(fontLocation);
        if (!resource.exists() || !resource.isReadable()) {
            throw new IllegalStateException(
                    "Configured %s PDF font does not exist or is not readable: %s"
                            .formatted(role, fontLocation)
            );
        }

        byte[] fontBytes;
        try (InputStream in = resource.getInputStream()) {
            fontBytes = in.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Failed to read %s PDF font from '%s'".formatted(role, fontLocation),
                    ex
            );
        }

        if (fontBytes.length == 0) {
            throw new IllegalStateException(
                    "Configured %s PDF font file is empty: %s".formatted(role, fontLocation)
            );
        }

        try (TrueTypeFont ttf = new TTFParser().parse(new RandomAccessReadBuffer(fontBytes))) {
            CmapLookup cmap = ttf.getUnicodeCmapLookup(false);
            if (cmap == null) {
                throw new IllegalStateException(
                        "Font '%s' does not contain a Unicode cmap table".formatted(fontLocation)
                );
            }

            for (int i = 0; i < UKRAINIAN_SAMPLE.length(); i++) {
                char ch = UKRAINIAN_SAMPLE.charAt(i);
                if (cmap.getGlyphId(ch) == 0) {
                    throw new IllegalStateException(
                            "Font '%s' is missing glyph for Ukrainian character '%s' (U+%04X)"
                                    .formatted(fontLocation, ch, (int) ch)
                    );
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Configured %s PDF font '%s' is not a valid TrueType font".formatted(role, fontLocation),
                    ex
            );
        }
    }
}