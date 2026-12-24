package eu.toldi.infinityforlemmy.blocks;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import org.greenrobot.eventbus.EventBus;
import org.json.JSONObject;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.dto.BlockCommunityDTO;
import eu.toldi.infinityforlemmy.dto.BlockInstanceDTO;
import eu.toldi.infinityforlemmy.dto.UserBlockDTO;
import eu.toldi.infinityforlemmy.events.BlockChangedEvent;
import retrofit2.Call;
import retrofit2.Retrofit;

/** Blocks and unblocks for an account, on its instance and in the list on this device. */
public final class Blocks {

    private Blocks() {
    }

    /** @param listener is told whether the thing is blocked now, after every screen, see {@link BlockChangedEvent} */
    public static void change(RedditDataRoomDatabase database, Retrofit retrofit, String accessToken, Block block,
                              boolean blocked, ApiCall.Listener<Boolean> listener) {
        ApiCall.start(createCall(retrofit.create(LemmyAPI.class), accessToken, block, blocked), body -> {
            boolean isBlocked = new JSONObject(body).getBoolean("blocked");
            store(database, block, isBlocked);
            return isBlocked;
        }, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Boolean isBlocked) {
                EventBus.getDefault().post(new BlockChangedEvent(block, isBlocked));
                listener.onSuccess(isBlocked);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                listener.onFailure(failure);
            }
        });
    }

    private static Call<String> createCall(LemmyAPI api, String accessToken, Block block, boolean blocked) {
        switch (block.kind) {
            case COMMUNITY:
                return api.communityBlock(new BlockCommunityDTO(block.id, blocked, accessToken));
            case USER:
                return api.userBlock(new UserBlockDTO(block.id, blocked, accessToken));
            default:
                return api.blockInstance(new BlockInstanceDTO(block.id, blocked));
        }
    }

    @WorkerThread
    private static void store(RedditDataRoomDatabase database, Block block, boolean blocked) {
        database.runInTransaction(() -> {
            if (!blocked) {
                database.blockDao().delete(block.accountName, block.kind, block.id);
            } else if (database.accountDao().getAccountData(block.accountName) != null) {
                database.blockDao().insert(block);
                if (block.kind == Block.Kind.COMMUNITY) {
                    // Lemmy also ends the subscription.
                    database.subscribedSubredditDao().deleteSubscribedSubreddit(block.fullName, block.accountName);
                }
            }
        });
    }

    /** What to tell the user after a change that worked, or failed for the given reason. */
    public static String describe(Context context, Block.Kind kind, boolean blocked, @Nullable LoadFailure failure) {
        int text;
        switch (kind) {
            case COMMUNITY:
                text = failure == null ? blocked ? R.string.block_community_success : R.string.unblock_community_success
                        : blocked ? R.string.block_community_failed : R.string.unblock_community_failed;
                break;
            case USER:
                text = failure == null ? blocked ? R.string.block_user_success : R.string.unblock_user_success
                        : blocked ? R.string.block_user_failed : R.string.unblock_user_failed;
                break;
            default:
                text = failure == null ? blocked ? R.string.block_instance_success : R.string.unblock_instance_success
                        : blocked ? R.string.block_instance_failed : R.string.unblock_instance_failed;
        }
        return context.getString(text) + (failure == null ? "" : "\n" + failure.describe(context));
    }
}
