package net.lop223.helpdesksystem.batch;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.utils.exception.InvalidImportFileException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ImportFileStorageService {

    private static final Pattern SAFE_CSV_FILENAME =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,145}\\.[cC][sS][vV]$");

    private final CategoryImportProperties properties;

    public StoredImportFile storeAndHash(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidImportFileException("Uploaded CSV file must not be empty");
        }

        String sanitizedFilename = validateAndSanitizeFilename(file.getOriginalFilename());
        Path baseDir = Path.of(properties.storageDir()).toAbsolutePath().normalize();

        try {
            Files.createDirectories(baseDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize import storage directory", ex);
        }

        String uniqueFilename = UUID.randomUUID() + "_" + sanitizedFilename;
        Path targetPath = baseDir.resolve(uniqueFilename).normalize();
        if (!targetPath.startsWith(baseDir)) {
            throw new InvalidImportFileException("Path traversal detected in filename: " + sanitizedFilename);
        }

        String sha256 = copyAndComputeSha256(file, targetPath);
        return new StoredImportFile(sanitizedFilename, targetPath, sha256);
    }

    public String validateAndSanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new InvalidImportFileException("Filename must not be blank");
        }
        if (originalFilename.contains("\0")
                || originalFilename.contains("..")
                || originalFilename.contains("/")
                || originalFilename.contains("\\")
                || originalFilename.contains(":")) {
            throw new InvalidImportFileException(
                    "Invalid filename (path traversal or illegal path characters detected): " + originalFilename
            );
        }
        if (!SAFE_CSV_FILENAME.matcher(originalFilename).matches()) {
            throw new InvalidImportFileException(
                    "Filename must match '<name>.csv' using only [A-Za-z0-9._-]: " + originalFilename
            );
        }
        return originalFilename;
    }

    private String copyAndComputeSha256(MultipartFile file, Path targetPath) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(file.getInputStream(), digest);
                 OutputStream out = Files.newOutputStream(targetPath)) {
                in.transferTo(out);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        } catch (IOException ex) {
            throw new InvalidImportFileException("Failed to read uploaded CSV file", ex);
        }
    }

    public record StoredImportFile(
            String originalFilename,
            Path storedPath,
            String sha256
    ) {
    }
}