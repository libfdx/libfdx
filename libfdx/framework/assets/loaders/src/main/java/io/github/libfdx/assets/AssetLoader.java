package io.github.libfdx.assets;

import io.github.libfdx.core.concurrent.FdxFuture;

/**
 * Defines the contract for asset loader implementations.
 *
 * @param <T> the value type
 *
 * @author xpenatan
 */
public interface AssetLoader<T> {
    /**
     * Returns the type.
     *
     * @return the type
     */
    Class<T> type();

    /**
     * Starts dependency discovery and returns a future for a non-null owned asset.
     * The default manager treats a successful null result as a load failure.
     * The default manager invokes this method on the application thread. Use
     * context.readBytes/async for queued acquisition and preparation, declare
     * dependencies through the context, and use completeOnUpdate for resource
     * creation. Arbitrary inline work in this method is outside update budgets.
     * A loader must release resources it creates before throwing or failing.
     *
     * @param context the context
     * @param descriptor the descriptor
     * @return the non-null future for the final asset
     */
    FdxFuture<T> load(AssetLoadContext context, AssetDescriptor<T> descriptor);
}
