package com.codeb.filer.models;

import lombok.Data;

@Data
public class InitRequest {
    private String fileName;
    private long fileSize;
}
