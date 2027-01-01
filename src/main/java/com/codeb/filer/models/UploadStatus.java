package com.codeb.filer.models;

import java.util.List;
import java.util.Set;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class UploadStatus {
    private Set<Integer> uploadedChunks;
    private List<Integer> missingChunks;
}
