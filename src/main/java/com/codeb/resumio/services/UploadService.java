package com.codeb.resumio.services;

import com.codeb.resumio.models.InitRequest;
import com.codeb.resumio.models.UploadSession;
import com.codeb.resumio.models.UploadStatus;

public interface UploadService {

    UploadSession initUpload(InitRequest initRequest);

    void saveChunk(String uploadId, int chunkIndex, String chunkHash, byte[] chunkData);

    UploadStatus getStatus(String uploadId);

    void completeUpload(String uploadId, String fileHash);

    String getDownloadUrl(String uploadId);

}
