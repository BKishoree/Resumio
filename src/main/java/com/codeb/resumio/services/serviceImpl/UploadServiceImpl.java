package com.codeb.resumio.services.serviceImpl;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import com.codeb.resumio.config.R2ConfiguarionProperties;
import com.codeb.resumio.models.InitRequest;
import com.codeb.resumio.models.UploadSession;
import com.codeb.resumio.models.UploadStatus;
import com.codeb.resumio.services.UploadService;
import com.codeb.resumio.utils.HashUtil;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class UploadServiceImpl implements UploadService {

    private static final long CHUNK_SIZE = 5 * 1024 * 1024;
    private static final long MAX_FILE_SIZE = 100L * 1024 * 1024; // 100 MB
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "png", "jpg", "jpeg", "txt", "csv", "zip", "doc", "docx", "mp4");
    private static final String SESSION_KEY_PREFIX = "session:";
    private static final Duration SESSION_TTL = Duration.ofHours(24);
    private static final Duration PRESIGNED_URL_TTL = Duration.ofMinutes(5);

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final R2ConfiguarionProperties r2Properties;

    private void saveSession(UploadSession session) {
        redisTemplate.opsForValue().set(SESSION_KEY_PREFIX + session.getUploadId(), session, SESSION_TTL);
    }

    private UploadSession getSession(String uploadId) {
        Object raw = redisTemplate.opsForValue().get(SESSION_KEY_PREFIX + uploadId);
        if (raw == null) {
            return null;
        }
        if (raw instanceof UploadSession session) {
            return session;
        }
        return objectMapper.convertValue(raw, UploadSession.class);
    }

    private String sanitizeFileName(String rawFileName) {
        if (rawFileName == null || rawFileName.isBlank()) {
            throw new IllegalArgumentException("File name is required");
        }
        // Normalize Windows/Unix separators and strip any "../" traversal segments
        String normalized = rawFileName.replace("\\", "/");
        String baseName = Paths.get(normalized).getFileName().toString().trim();
        if (baseName.isEmpty() || ".".equals(baseName) || "..".equals(baseName)) {
            throw new IllegalArgumentException("Invalid file name");
        }
        return baseName;
    }

    private void validateFileType(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            throw new IllegalArgumentException("File must have an extension");
        }
        String ext = fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("File type not allowed: ." + ext);
        }
    }

    private String buildObjectKey(String uploadId, String fileName) {
        return uploadId + "/" + fileName;
    }

    @Override
    public UploadSession initUpload(InitRequest initRequest) {
        if (initRequest.getFileSize() <= 0 || initRequest.getFileSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File size must be between 1 byte and 100 MB");
        }

        String safeFileName = sanitizeFileName(initRequest.getFileName());
        validateFileType(safeFileName);

        String uploadId = UUID.randomUUID().toString();
        int totalChunks = (int) Math.ceil((double) initRequest.getFileSize() / CHUNK_SIZE);

        UploadSession uploadSession = new UploadSession(
                uploadId,
                safeFileName,
                totalChunks,
                CHUNK_SIZE,
                "INIT");

        saveSession(uploadSession);
        return uploadSession;
    }

    @Override
    public void saveChunk(String uploadId, int chunkIndex, String chunkHash, byte[] data) {
        String redisKey = "upload:" + uploadId;
        if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(redisKey, chunkIndex))) {
            return;
        }

        String calculatedHash = HashUtil.sha256(data);
        if (!calculatedHash.equals(chunkHash)) {
            throw new RuntimeException("Chunk hash mismatched - possible corruption");
        }

        Path path = Paths.get("uploads", uploadId, String.valueOf(chunkIndex));
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, data);
        } catch (IOException ioException) {
            throw new RuntimeException(ioException);
        }

        redisTemplate.opsForSet().add(redisKey, chunkIndex);

        String chunkHashkey = "chunk:" + uploadId + ":" + chunkIndex;
        redisTemplate.opsForValue().set(chunkHashkey, chunkHash);
    }

    @Override
    public UploadStatus getStatus(String uploadId) {
        UploadSession session = getSession(uploadId);
        if (session == null) {
            throw new RuntimeException("Invalid uploadId");
        }

        Set<Object> uploaded = redisTemplate.opsForSet().members("upload:" + uploadId);
        Set<Integer> uploadedSet = uploaded == null ? new HashSet<>()
                : uploaded.stream().map(o -> Integer.parseInt(o.toString())).collect(Collectors.toSet());

        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < session.getTotalChunks(); i++) {
            if (!uploadedSet.contains(i)) {
                missing.add(i);
            }
        }

        return new UploadStatus(uploadedSet, missing);
    }

    @Override
    public void completeUpload(String uploadId, String fileHash) {
        UploadSession uploadSession = getSession(uploadId);
        if (uploadSession == null) {
            throw new RuntimeException("Invalid uploadId");
        }

        String redisKey = "upload:" + uploadId;
        Set<Object> uploaded = redisTemplate.opsForSet().members(redisKey);

        if (uploaded == null || uploaded.size() != uploadSession.getTotalChunks()) {
            throw new RuntimeException("Upload incomplete");
        }

        String safeFileName = sanitizeFileName(uploadSession.getFileName());
        Path finalFilePath = Paths.get("uploads", uploadId, safeFileName);

        try {
            Files.createDirectories(finalFilePath.getParent());
            try (OutputStream outputStream = Files.newOutputStream(finalFilePath,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE)) {
                for (int i = 0; i < uploadSession.getTotalChunks(); i++) {
                    Path chunkPath = Paths.get("uploads", uploadId, String.valueOf(i));

                    if (!Files.exists(chunkPath)) {
                        throw new RuntimeException("Missing chunk: " + i);
                    }

                    Files.copy(chunkPath, outputStream);
                }
            }
        } catch (IOException ioException) {
            throw new RuntimeException("Failed to assemble file", ioException);
        }

        String calculatedFileHash = HashUtil.sha256File(finalFilePath);

        if (!calculatedFileHash.equals(fileHash)) {
            try {
                Files.deleteIfExists(finalFilePath);
            } catch (IOException ignored) {
            }
            throw new RuntimeException("Final file corrupted");
        }

        // Upload verified file to Cloudflare R2 and remove local copy
        String objectKey = buildObjectKey(uploadId, safeFileName);
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(r2Properties.getBucket())
                        .key(objectKey)
                        .build(),
                finalFilePath);

        try {
            Files.deleteIfExists(finalFilePath);
        } catch (IOException ignored) {
        }

        uploadSession.setStatus("COMPLETED");
        saveSession(uploadSession);

        cleanUp(uploadId, uploadSession);
    }

    @Override
    public String getDownloadUrl(String uploadId) {
        UploadSession uploadSession = getSession(uploadId);
        if (uploadSession == null || !"COMPLETED".equals(uploadSession.getStatus())) {
            throw new RuntimeException("File not ready or invalid uploadId");
        }

        String objectKey = buildObjectKey(uploadId, sanitizeFileName(uploadSession.getFileName()));
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(r2Properties.getBucket())
                .key(objectKey)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(PRESIGNED_URL_TTL)
                .getObjectRequest(getObjectRequest)
                .build();

        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }

    private void cleanUp(String uploadId, UploadSession uploadSession) {
        for (int i = 0; i < uploadSession.getTotalChunks(); i++) {
            Path currentPath = Paths.get("uploads", uploadId, String.valueOf(i));
            try {
                Files.deleteIfExists(currentPath);
            } catch (IOException ioException) {
                throw new RuntimeException("Failed to delete chunk " + i, ioException);
            }
        }

        redisTemplate.delete("upload:" + uploadId);

        for (int i = 0; i < uploadSession.getTotalChunks(); i++) {
            redisTemplate.delete("chunk:" + uploadId + ":" + i);
        }

        try {
            Files.deleteIfExists(Paths.get("uploads", uploadId));
        } catch (IOException ignored) {
        }
    }

}
