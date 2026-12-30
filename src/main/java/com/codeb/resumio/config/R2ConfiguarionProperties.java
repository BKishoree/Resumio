package com.codeb.resumio.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

@ConfigurationProperties(prefix = "r2")
@Data
public class R2ConfiguarionProperties {
    private String endpoint;
    private String accessKey;
    private String secretKey;
    private String bucket;
}
