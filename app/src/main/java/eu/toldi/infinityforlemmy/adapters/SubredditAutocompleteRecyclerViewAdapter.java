package eu.toldi.infinityforlemmy.adapters;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;

/** The communities suggested while the user is typing a name. */
public class SubredditAutocompleteRecyclerViewAdapter extends RecyclerView.Adapter<CommunityViewHolder> {
    private final BaseActivity activity;
    private final CustomThemeWrapper theme;
    private final ItemOnClickListener listener;
    private List<SubredditData> communities;

    public SubredditAutocompleteRecyclerViewAdapter(BaseActivity activity, CustomThemeWrapper theme, ItemOnClickListener listener) {
        this.activity = activity;
        this.theme = theme;
        this.listener = listener;
    }

    @NonNull
    @Override
    public CommunityViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        CommunityViewHolder holder = new CommunityViewHolder(LayoutInflater.from(parent.getContext()), parent, activity, theme);
        holder.itemView.setOnClickListener(view -> {
            int position = holder.getBindingAdapterPosition();
            if (position >= 0) {
                listener.onClick(communities.get(position));
            }
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull CommunityViewHolder holder, int position) {
        holder.show(communities.get(position));
    }

    @Override
    public int getItemCount() {
        return communities == null ? 0 : communities.size();
    }

    public void setSubreddits(List<SubredditData> communities) {
        this.communities = communities;
        notifyDataSetChanged();
    }

    public interface ItemOnClickListener {
        void onClick(SubredditData subredditData);
    }
}
