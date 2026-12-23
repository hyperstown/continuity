package eu.toldi.infinityforlemmy.activities;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.fragments.BlockListFragment;

/** The communities, people and instances that the current account has blocked. */
public class BlockedThingListingActivity extends ThingListActivity {
    private static final Block.Kind[] KINDS = {Block.Kind.COMMUNITY, Block.Kind.USER, Block.Kind.INSTANCE};

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.communities, R.string.users, R.string.instances};
    }

    @Override
    BlockListFragment createList(int position) {
        return BlockListFragment.of(KINDS[position]);
    }
}
