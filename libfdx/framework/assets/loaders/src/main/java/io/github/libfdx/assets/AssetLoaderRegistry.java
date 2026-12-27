package io.github.libfdx.assets;

/**
 * Registration surface shared by loader groups. The application supplies its asset manager.
 * Register on the application thread before requesting assets of the corresponding type.
 */
@FunctionalInterface
public interface AssetLoaderRegistry {
    /**
     * Registers a borrowed loader for its declared, non-null Java type. A manager can
     * reject replacement while entries of that type are live.
     */
    void registerLoader(Class<?> type, AssetLoader<?> loader);

}
