package com.javablocks.assets;

/** Checked failure raised by importers for malformed or unsupported assets. */
public class AssetImportException extends RuntimeException {
    public AssetImportException(String message) {
        super(message);
    }

    public AssetImportException(String message, Throwable cause) {
        super(message, cause);
    }
}
