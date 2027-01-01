package com.codeb.filer.services;

import com.codeb.filer.models.InitRequest;
import com.codeb.filer.models.UploadSession;
import com.codeb.filer.models.UploadStatus;

public interface UploadService {

    UploadSession initUpload(InitRequest initRequest);

    void saveChunk(String uploadId, int chunkIndex, String chunkHash, byte[] chunkData);

    UploadStatus getStatus(String uploadId);

    void completeUpload(String uploadId, String fileHash);

    String getDownloadUrl(String uploadId);

}
