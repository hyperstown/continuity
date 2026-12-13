package eu.toldi.infinityforlemmy.comment;

import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.dto.CommentDTO;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;

public class SendComment {
    public static void sendComment(Executor executor, Handler handler, String commentMarkdown,
                                   int postId, @Nullable Integer parentId, @Nullable String targetPermalink,
                                   Retrofit client, @Nullable String legacyAuth, SendCommentListener listener) {
        LemmyAPI api = client.create(LemmyAPI.class);
        if (targetPermalink == null) {
            publish(executor, handler, api, new CommentDTO(commentMarkdown, postId, parentId, null, null, legacyAuth), listener);
            return;
        }
        api.resolveObject(targetPermalink, legacyAuth).enqueue(new Callback<String>() {
            @Override
            public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    listener.targetUnavailable();
                    return;
                }
                try {
                    String kind = parentId == null ? "post" : "comment";
                    JSONObject target = new JSONObject(response.body()).getJSONObject(kind).getJSONObject(kind);
                    int id = target.getInt("id");
                    int localPostId = parentId == null ? id : target.getInt("post_id");
                    if (id <= 0 || localPostId <= 0) {
                        listener.targetUnavailable();
                        return;
                    }
                    publish(executor, handler, api, new CommentDTO(commentMarkdown, localPostId,
                            parentId == null ? null : id, null, null, legacyAuth), listener);
                } catch (JSONException e) {
                    listener.targetUnavailable();
                }
            }

            @Override
            public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                listener.targetUnavailable();
            }
        });
    }

    private static void publish(Executor executor, Handler handler, LemmyAPI api, CommentDTO form,
                                SendCommentListener sendCommentListener) {
        api.postComment(form).enqueue(new Callback<String>() {
            @Override
            public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                if (response.isSuccessful() && response.body() != null) {
                    ParseComment.parseSentComment(executor, handler, response.body(), new ParseComment.ParseSentCommentListener() {
                        @Override
                        public void onParseSentCommentSuccess(Comment comment) {
                            sendCommentListener.sendCommentSuccess(comment);
                        }

                        @Override
                        public void onParseSentCommentFailed(@Nullable String errorMessage) {
                            sendCommentListener.sendCommentFailed(errorMessage);
                        }
                    });
                } else {
                    sendCommentListener.sendCommentFailed(response.message());
                }
            }

            @Override
            public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                sendCommentListener.sendCommentFailed(t.getMessage());
            }
        });
    }

    public interface SendCommentListener {
        void sendCommentSuccess(Comment comment);

        void targetUnavailable();

        void sendCommentFailed(String errorMessage);
    }
}
