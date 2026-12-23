package eu.toldi.infinityforlemmy.fragments;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DividerItemDecoration;

import org.greenrobot.eventbus.EventBus;
import org.json.JSONObject;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.adapters.ListingAdapter;
import eu.toldi.infinityforlemmy.adapters.MessageRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.ListingViewModel;
import eu.toldi.infinityforlemmy.comment.ParseComment;
import eu.toldi.infinityforlemmy.events.ChangeInboxCountEvent;
import eu.toldi.infinityforlemmy.message.CommentInteraction;
import eu.toldi.infinityforlemmy.message.ReadMessage;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The replies to the user, or the comments that mention them. */
public class InboxFragment extends ListingFragment<CommentInteraction> {
    /** Whether to show the mentions instead of the replies. */
    public static final String EXTRA_MENTIONS = "EM";

    @Inject
    @Named("default")
    SharedPreferences preferences;
    private MessageRecyclerViewAdapter adapter;

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    private boolean areMentions() {
        return getArguments().getBoolean(EXTRA_MENTIONS);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding.recyclerViewListingFragment.addItemDecoration(new DividerItemDecoration(activity, DividerItemDecoration.VERTICAL));
        return view;
    }

    @Override
    ListingViewModel<CommentInteraction> createModel(SortType sortType) {
        LemmyAPI api = retrofit.getRetrofit().create(LemmyAPI.class);
        SharedPreferences settings = preferences;
        String token = accessToken;
        boolean mentions = areMentions();
        return ListingViewModel.of(this, (sort, page) -> {
            boolean unreadOnly = settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false);
            return mentions ? api.userMentions(sort, page, 25, unreadOnly, token) : api.userReplies(sort, page, 25, unreadOnly, token);
        }, mentions ? "mentions" : "replies", view -> {
            JSONObject interaction = view.getJSONObject(mentions ? "person_mention" : "comment_reply");
            return new CommentInteraction(interaction.getInt("id"), ParseComment.parseSingleComment(view), interaction.getBoolean("read"));
        }, sortType);
    }

    @Override
    ListingAdapter<CommentInteraction, ?> createAdapter(Runnable retryLoadingMore) {
        adapter = new MessageRecyclerViewAdapter(activity, theme, preferences, this::markAsRead, retryLoadingMore);
        return adapter;
    }

    private void markAsRead(CommentInteraction interaction) {
        interaction.markAsRead();
        adapter.update(interaction);
        ReadMessage.readInteraction(retrofit.getRetrofit(), accessToken, interaction.getId(), areMentions(),
                new ReadMessage.ReadMessageListener() {
                    @Override
                    public void readSuccess() {
                        SharedPreferencesUtils.changeInboxCount(currentAccount, -1);
                        EventBus.getDefault().post(new ChangeInboxCountEvent(-1));
                    }

                    @Override
                    public void readFailed() {
                        interaction.markAsUnRead();
                        adapter.update(interaction);
                    }
                });
    }

    @Override
    int getEmptyText() {
        return R.string.no_messages;
    }

    @Override
    int getFailureText() {
        return R.string.load_messages_failed;
    }
}
