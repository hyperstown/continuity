package eu.toldi.infinityforlemmy.customviews;

import android.app.Activity;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;

/** Asks before it deletes a group of communities. */
public final class DeleteGroupDialog {
    private DeleteGroupDialog() {
    }

    public static void show(Activity activity, Executor executor, RedditDataRoomDatabase database, CommunityGroup group) {
        new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.delete)
                .setMessage(R.string.delete_multi_reddit_dialog_message)
                .setPositiveButton(R.string.delete, (dialog, which) -> executor.execute(() -> {
                    database.communityGroupDao().delete(group.owner, group.id);
                    activity.runOnUiThread(() ->
                            Toast.makeText(activity, R.string.delete_multi_reddit_success, Toast.LENGTH_SHORT).show());
                }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
