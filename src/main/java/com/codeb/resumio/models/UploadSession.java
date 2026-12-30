package com.codeb.resumio.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Getter
@Setter
public class UploadSession {
    private String uploadId;
    private String fileName;
    private int totalChunks;
    private long chunkSize;
    private String status;
}
