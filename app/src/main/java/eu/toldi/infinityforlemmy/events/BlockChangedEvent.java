package eu.toldi.infinityforlemmy.events;

import eu.toldi.infinityforlemmy.blocks.Block;

/** The user blocked a community, a person or an instance, or allowed it again. */
public class BlockChangedEvent {
    public final Block block;
    public final boolean isBlocked;

    public BlockChangedEvent(Block block, boolean isBlocked) {
        this.block = block;
        this.isBlocked = isBlocked;
    }
}
