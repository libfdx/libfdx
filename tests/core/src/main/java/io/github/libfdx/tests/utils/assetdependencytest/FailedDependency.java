package io.github.libfdx.tests.utils.assetdependencytest;

import io.github.libfdx.assets.AssetBatch;
import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.AssetScope;
import io.github.libfdx.collections.map.ObjectMap;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.tests.utils.assetdemo.Card;
import io.github.libfdx.tests.utils.assetdemo.Cargo;

/** A bad font must keep this extra card out of the upload queue without affecting other cards. */
public final class FailedDependency {
    private boolean reported;

    public FailedDependency(AssetScope scene) {
        ObjectMap<String, Object> options = new ObjectMap<>();
        options.put("font", "unsupported.invalid");
        AssetBatch faulty = scene.createBatch();
        var card = faulty.load(AssetDescriptor.of(Integer.toString(Cargo.COUNT), Card.class, options));
        faulty.whenReady(() -> {
            throw new FdxException("A card with a failed font dependency was published");
        }, reason -> {
            if (reported || !card.future().isFailed() || card.asset() != null) {
                throw new FdxException("Invalid card failure", reason);
            }
            reported = true;
        });
    }

    public boolean reported() {
        return reported;
    }

}
