package com.codeb.resumio.services.serviceImpl;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import com.codeb.resumio.models.InitRequest;
import com.codeb.resumio.models.UploadSession;
import com.codeb.resumio.models.UploadStatus;
import com.codeb.resumio.services.UploadService;
import com.codeb.resumio.utils.HashUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UploadServiceImpl implements UploadService {

    private static final long CHUNK_SIZE = 5 * 1024 * 1024;

    private final RedisTemplate<String, Object> redisTemplate;

    // db store - use map
    private final Map<String, UploadSession> sessions = new HashMap<>();

    @Override
    public UploadSession initUpload(InitRequest initRequest) {
        String uploadId = UUID.randomUUID().toString();
        int totalChunks = (int) Math.ceil((double) initRequest.getFileSize() / CHUNK_SIZE);

        UploadSession uploadSession = new UploadSession(
                uploadId,
                initRequest.getFileName(),
                totalChunks,
                CHUNK_SIZE,
                "INIT");

        sessions.put(uploadId, uploadSession);
        return uploadSession;
    }

    @Override
    public void saveChunk(String uploadId, int chunkIndex, String chunkHash, byte[] data) {
        String redisKey = "upload:" + uploadId;
        if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(redisKey, chunkIndex))) {
            // avoid duplicate chunk index
            return;
        }

        // hash utils to compare data hash with chunk hash
        String calculatedHash = HashUtil.sha256(data);
        if (!calculatedHash.equals(chunkHash)) {
            throw new RuntimeException("Chunk hash mismatched - possible corruption");
        }

        // uploads directory and uploadId sub directory
        Path path = Paths.get("uploads", uploadId, String.valueOf(chunkIndex));
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, data);
        } catch (IOException ioException) {
            throw new RuntimeException(ioException);
        }

        // Why do we use a Redis central in memory? Because if n number of backends are
        // present, then it would be possible that
        // Redis will be issued as central for all the instances to avoid a duplicate
        // chunk index.
        redisTemplate.opsForSet().add(redisKey, chunkIndex);

        String chunkHashkey = "chunk:" + uploadId + ":" + chunkIndex;
        redisTemplate.opsForValue().set(chunkHashkey, chunkHash);
    }

    @Override
    public UploadStatus getStatus(String uploadId) {
        UploadSession session = sessions.get(uploadId);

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
        UploadSession uploadSession = sessions.get(uploadId);
        if(uploadSession == null) {
            throw new RuntimeException("Invalid uploadId");
        }

        String redisKey = "upload:"+uploadId;
        Set<Object> uploaded = redisTemplate.opsForSet().members(redisKey);

        if(uploaded == null || uploaded.size() != uploadSession.getTotalChunks()) {
            throw new RuntimeException("Upload incomplete");
        }

        Path finalFilePath = Paths.get("uploads", uploadId, uploadSession.getFileName());

        try {
            Files.createDirectories(finalFilePath.getParent());
            try(OutputStream outputStream = Files.newOutputStream(finalFilePath, 
                StandardOpenOption.CREATE, 
                StandardOpenOption.TRUNCATE_EXISTING, 
                StandardOpenOption.WRITE)) {
                    for(int i = 0; i<uploadSession.getTotalChunks(); i++) {
                        Path chunkPath = Paths.get("uploads", uploadId, String.valueOf(i));

                        if(!Files.exists(chunkPath)) {
                            throw new RuntimeException("Missing chunk: "+ i);
                        }

                        Files.copy(chunkPath, outputStream);
                    }
                }
        } catch(IOException ioException) {
            throw new RuntimeException("Failed to assemble file", ioException);
        }

        String calculatedFileHash = HashUtil.sha256File(finalFilePath);
        
        if(!calculatedFileHash.equals(fileHash)) {
            try {
                Files.deleteIfExists(finalFilePath);
            } catch(IOException ignored) { }
            throw new RuntimeException("Final file corrupted");
        }

        uploadSession.setStatus("COMPLETED");

        cleanUp(uploadId, uploadSession);
    }

    private void cleanUp(String uploadId, UploadSession uploadSession) {
        for(int i = 0; i < uploadSession.getTotalChunks(); i++) {
            Path currentPath = Paths.get("uploads", uploadId, String.valueOf(i));
            try {
                Files.deleteIfExists(currentPath);
            } catch(IOException ioException) {
                throw new RuntimeException("Failed to delete chunk "+ i, ioException);
            }
        }

        redisTemplate.delete("upload:"+uploadId);

        for(int i = 0; i<uploadSession.getTotalChunks(); i++) {
            redisTemplate.delete("chunk:"+uploadId+":"+i);
        }

        try {
            Files.deleteIfExists(Paths.get("uploads", uploadId));
        } catch(IOException ignored) { }
    }

}
