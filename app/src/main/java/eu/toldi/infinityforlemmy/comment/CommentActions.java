package eu.toldi.infinityforlemmy.comment;

import android.app.Activity;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;
import org.json.JSONException;
import org.json.JSONObject;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.dto.CommentVoteDTO;
import eu.toldi.infinityforlemmy.dto.DeleteCommentDTO;
import eu.toldi.infinityforlemmy.dto.SaveCommentDTO;
import eu.toldi.infinityforlemmy.events.CommentChangedEvent;
import eu.toldi.infinityforlemmy.user.UserTags;
import eu.toldi.infinityforlemmy.user.UserVoteHistory;
import retrofit2.Call;
import retrofit2.Retrofit;

/**
 * Votes on, saves, deletes and restores comments. The change shows at once, see {@link CommentChangedEvent}, and is
 * taken back if the instance refuses it.
 */
public final class CommentActions {
    private final Activity activity;
    private final LemmyAPI api;
    @Nullable
    private final String accessToken;

    public CommentActions(Activity activity, Retrofit retrofit, @Nullable String accessToken) {
        this.activity = activity;
        this.api = retrofit.create(LemmyAPI.class);
        this.accessToken = accessToken;
    }

    /** Casts the vote, or takes it back if it was cast before. */
    public void vote(Comment comment, int vote) {
        if (!isSignedIn()) {
            return;
        }
        int previous = comment.getVoteType();
        int current = previous == vote ? Comment.VOTE_TYPE_NO_VOTE : vote;
        String owner = UserVoteHistory.enabled(activity) ? UserTags.owner(activity) : "";
        change(comment, api.commentLike(new CommentVoteDTO(comment.getId(), current, accessToken)), body -> {
            UserVoteHistory.record(activity, owner, "comment", comment.getId(), body);
            return readAnswer(body);
        }, () -> comment.setVoteType(current), () -> comment.setVoteType(previous), 0, R.string.vote_failed);
    }

    public void save(Comment comment, boolean save) {
        if (!isSignedIn()) {
            return;
        }
        change(comment, api.commentSave(new SaveCommentDTO(comment.getId(), save, accessToken)), CommentActions::readAnswer,
                () -> comment.setSaved(save), () -> comment.setSaved(!save),
                save ? R.string.comment_saved_success : R.string.comment_unsaved_success,
                save ? R.string.comment_saved_failed : R.string.comment_unsaved_failed);
    }

    /** Deletes the comment once the user has confirmed it. */
    public void delete(Comment comment) {
        new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.delete_this_comment)
                .setMessage(R.string.are_you_sure)
                .setPositiveButton(R.string.delete, (dialog, which) -> setDeleted(comment, true))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public void restore(Comment comment) {
        setDeleted(comment, false);
    }

    private void setDeleted(Comment comment, boolean deleted) {
        if (!isSignedIn()) {
            return;
        }
        change(comment, api.commentDelete(new DeleteCommentDTO(comment.getId(), deleted, accessToken)), CommentActions::readAnswer,
                () -> comment.setDeleted(deleted), () -> comment.setDeleted(!deleted),
                deleted ? R.string.delete_post_success : R.string.comment_restored,
                deleted ? R.string.delete_post_failed : R.string.comment_restore_failed);
    }

    private boolean isSignedIn() {
        if (accessToken == null) {
            Toast.makeText(activity, R.string.login_first, Toast.LENGTH_SHORT).show();
        }
        return accessToken != null;
    }

    /** Reads the comment from the answer to a change. */
    public static Comment readAnswer(String body) throws JSONException {
        return ParseComment.parseSingleComment(new JSONObject(body).getJSONObject("comment_view"));
    }

    private void change(Comment comment, Call<String> call, ApiCall.Reader<Comment> reader, Runnable show, Runnable takeBack,
                        int successText, int failureText) {
        show.run();
        EventBus.getDefault().post(new CommentChangedEvent(comment));
        ApiCall.start(call, reader, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Comment answer) {
                EventBus.getDefault().post(new CommentChangedEvent(answer));
                if (successText != 0) {
                    Toast.makeText(activity.getApplicationContext(), successText, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                takeBack.run();
                EventBus.getDefault().post(new CommentChangedEvent(comment));
                Toast.makeText(activity.getApplicationContext(),
                        activity.getString(failureText) + "\n" + failure.describe(activity), Toast.LENGTH_LONG).show();
            }
        });
    }
}
