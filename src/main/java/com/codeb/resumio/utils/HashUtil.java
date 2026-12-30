package com.codeb.resumio.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

public class HashUtil {
    private static final String SHA_256 = "SHA-256";
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private HashUtil() {}

    public static String sha256(byte[] data) {
        try {
            return hash(data);
        } catch(Exception ex) {
            throw new RuntimeException("Error calculating hash", ex);
        }
    }

    public static String sha256File(Path path) {
        try {
            return hash(Files.readAllBytes(path));
        } catch(IOException ioException) {
            throw new RuntimeException("Error reading file for hash calculation", ioException);
        } catch(Exception exception) {
            throw new RuntimeException("Error calculating file hash", exception);
        }
    }

    private static String hash(byte[] data) throws Exception {
        // messagedigest used to hash the information
        MessageDigest messageDigest = MessageDigest.getInstance(SHA_256);
        return HEX_FORMAT.formatHex(messageDigest.digest(data));
    }
}
