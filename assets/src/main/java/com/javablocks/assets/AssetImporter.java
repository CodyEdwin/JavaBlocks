package com.javablocks.assets;

import java.util.Set;

/** Converts raw asset bytes into engine resources. Implementations live in the registry pipeline. */
public interface AssetImporter {
    String id();

    Set<String> extensions();

    ImportedAsset importAsset(String resourcePath, byte[] bytes);
}
