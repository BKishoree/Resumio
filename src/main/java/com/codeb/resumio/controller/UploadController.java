package com.codeb.resumio.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.codeb.resumio.models.InitRequest;
import com.codeb.resumio.models.UploadSession;
import com.codeb.resumio.models.UploadStatus;
import com.codeb.resumio.services.UploadService;

import lombok.RequiredArgsConstructor;




@RestController
@RequestMapping("/upload")
@RequiredArgsConstructor
public class UploadController {
    
    private final UploadService uploadService;

    @PostMapping("/init")
    public UploadSession init(@RequestBody InitRequest initRequest) {
        return uploadService.initUpload(initRequest);
    }

    @PutMapping("/chunks")
    public ResponseEntity<?> uploadChunk(
        @RequestHeader String uploadId, 
        @RequestHeader String chunkHash, 
        @RequestHeader int chunkIndex, 
        @RequestBody byte[] chunkData
    ) {
       uploadService.saveChunk(uploadId, chunkIndex, chunkHash, chunkData);
       return ResponseEntity.ok().build();
    }

    @GetMapping("/status/{uploadId}")
    public UploadStatus status(@PathVariable String uploadId) {
        return uploadService.getStatus(uploadId);
    }

    @PostMapping("/complete")
    public ResponseEntity<String> complete(
        @RequestParam String uploadId, 
        @RequestParam String fileHash) {
        uploadService.completeUpload(uploadId, fileHash);
        return ResponseEntity.ok("Upload Completed");
    }

    @GetMapping("/download/{uploadId}")
    public ResponseEntity<String> downloadUrl(@PathVariable String uploadId) {
        return ResponseEntity.ok(uploadService.getDownloadUrl(uploadId));
    }
    
    
    
}
