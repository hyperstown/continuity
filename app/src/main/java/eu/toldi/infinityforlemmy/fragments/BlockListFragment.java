package eu.toldi.infinityforlemmy.fragments;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.InstanceInfoActivity;
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.blocks.Blocks;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The communities, the people or the instances that the current account has blocked. */
public class BlockListFragment extends ThingListFragment<Block> {
    private static final String KIND = "BLFK";

    public static BlockListFragment of(Block.Kind kind) {
        BlockListFragment fragment = new BlockListFragment();
        Bundle arguments = new Bundle();
        arguments.putString(KIND, kind.name());
        fragment.setArguments(arguments);
        return fragment;
    }

    private Block.Kind getKind() {
        return Block.Kind.valueOf(requireArguments().getString(KIND));
    }

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    LiveData<List<Block>> find(String query) {
        return database.blockDao().find(currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "-"),
                getKind(), query);
    }

    @Override
    int getEmptyText() {
        switch (getKind()) {
            case COMMUNITY:
                return R.string.no_blocked_communities;
            case USER:
                return R.string.no_blocked_users;
            default:
                return R.string.no_blocked_instances;
        }
    }

    @Nullable
    @Override
    String getSyncedAccount() {
        return currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
    }

    @Override
    ThingListAdapter<Block> createAdapter() {
        return new ThingListAdapter<>(activity, theme, theme.getPrimaryTextColor(), null, new ThingListAdapter.Content<>() {
            @Override
            public Object getId(Block block) {
                return block.id;
            }

            @Override
            public String getName(Block block) {
                return block.name == null ? block.fullName : block.name;
            }

            @Override
            public String getDetail(Block block) {
                return block.name == null ? null : block.fullName;
            }

            @Override
            public String getIconUrl(Block block) {
                return block.icon;
            }

            @Override
            public int getButtonIcon(Block block) {
                return R.drawable.ic_close_24dp;
            }

            @Override
            public int getButtonText(Block block) {
                switch (block.kind) {
                    case COMMUNITY:
                        return R.string.unblock_community;
                    case USER:
                        return R.string.action_unblock_user;
                    default:
                        return R.string.action_unblock_instance;
                }
            }

            @Override
            public int getButtonColor() {
                return theme.getPrimaryIconColor();
            }

            @Override
            public void onButton(Block block) {
                setBlocked(block, false);
            }

            @Override
            public void onOpen(@Nullable Block block) {
                if (block != null) {
                    open(block);
                }
            }
        });
    }

    private void open(Block block) {
        switch (block.kind) {
            case COMMUNITY:
                startActivity(ViewSubredditDetailActivity.intent(activity, block.fullName));
                break;
            case USER:
                startActivity(ViewUserDetailActivity.intent(activity, block.fullName));
                break;
            default:
                startActivity(InstanceInfoActivity.intent(activity, block.fullName, block.id));
        }
    }

    private void setBlocked(Block block, boolean blocked) {
        String accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        Blocks.change(database, retrofit.getRetrofit(), accessToken, block, blocked, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Boolean isBlocked) {
                if (getView() != null) {
                    Snackbar message = Snackbar.make(getView(), Blocks.describe(activity, block.kind, isBlocked, null), Snackbar.LENGTH_LONG);
                    if (!isBlocked) {
                        message.setAction(R.string.undo, view -> setBlocked(block, true));
                    }
                    message.show();
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (getView() != null) {
                    Snackbar.make(getView(), Blocks.describe(activity, block.kind, blocked, failure), Snackbar.LENGTH_LONG).show();
                }
            }
        });
    }
}
