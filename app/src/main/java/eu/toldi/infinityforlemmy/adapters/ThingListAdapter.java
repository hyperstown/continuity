package eu.toldi.infinityforlemmy.adapters;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.TooltipCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemFavoriteThingDividerBinding;
import eu.toldi.infinityforlemmy.databinding.ItemThingBinding;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.Utils;
import me.zhanghai.android.fastscroll.PopupTextProvider;

/**
 * Subscriptions, groups, blocks or people: each with a picture, a name and a button. Favorites are listed first, and once
 * more among the others.
 */
public final class ThingListAdapter<T> extends ListAdapter<ThingListAdapter.Row<T>, RecyclerView.ViewHolder> implements PopupTextProvider {

    /** What the list shows of a thing, and what can be done with it. */
    public abstract static class Content<T> {
        /** Stays the same when the thing changes. */
        public abstract Object getId(T thing);

        public abstract String getName(T thing);

        /** The second line; null for none. */
        @Nullable
        public String getDetail(T thing) {
            return null;
        }

        @Nullable
        public String getIconUrl(T thing) {
            return null;
        }

        /** Whether the rows have room for pictures. */
        public boolean hasIcons() {
            return true;
        }

        public boolean isFavorite(T thing) {
            return false;
        }

        /** The picture of the button; 0 for no button. */
        @DrawableRes
        public int getButtonIcon(T thing) {
            return isFavorite(thing) ? R.drawable.ic_favorite_24dp : R.drawable.ic_favorite_border_24dp;
        }

        /** What the button does. */
        @StringRes
        public int getButtonText(T thing) {
            return isFavorite(thing) ? R.string.remove_from_favorites : R.string.add_to_favorites;
        }

        /** The color of the button; 0 for the picture's own. */
        @ColorInt
        public int getButtonColor() {
            return 0;
        }

        public void onButton(T thing) {
        }

        /** @param thing null for the row above the list */
        public abstract void onOpen(@Nullable T thing);

        public void onLongPress(T thing) {
        }
    }

    static final class Row<T> {
        private static final int TOP = 0;
        private static final int HEADING = 1;
        private static final int FAVORITE = 2;
        private static final int THING = 3;

        private final int kind;
        @Nullable
        private final T thing;
        private final Object id;
        private final String name;
        @Nullable
        private final String detail;
        @Nullable
        private final String iconUrl;
        private final int buttonIcon;
        private final int buttonText;

        /** A row without a thing. */
        private Row(int kind, String name) {
            this.kind = kind;
            this.name = name;
            thing = null;
            id = name;
            detail = null;
            iconUrl = null;
            buttonIcon = 0;
            buttonText = 0;
        }

        private Row(int kind, T thing, Content<T> content) {
            this.kind = kind;
            this.thing = thing;
            id = content.getId(thing);
            name = content.getName(thing);
            detail = content.getDetail(thing);
            iconUrl = content.getIconUrl(thing);
            buttonIcon = content.getButtonIcon(thing);
            buttonText = buttonIcon == 0 ? 0 : content.getButtonText(thing);
        }

        private boolean isSame(Row<T> other) {
            return kind == other.kind && id.equals(other.id);
        }

        private boolean looksLike(Row<T> other) {
            return Objects.equals(name, other.name) && Objects.equals(detail, other.detail)
                    && Objects.equals(iconUrl, other.iconUrl) && buttonIcon == other.buttonIcon;
        }
    }

    private static final class HeadingHolder extends RecyclerView.ViewHolder {
        private final ItemFavoriteThingDividerBinding binding;

        private HeadingHolder(ItemFavoriteThingDividerBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    private static final class ThingHolder extends RecyclerView.ViewHolder {
        private final ItemThingBinding binding;

        private ThingHolder(ItemThingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    private final BaseActivity activity;
    private final CustomThemeWrapper theme;
    private final int nameColor;
    @Nullable
    private final String topRow;
    private final Content<T> content;

    /** @param topRow a row above the list that stands for everything, or null */
    public ThingListAdapter(BaseActivity activity, CustomThemeWrapper theme, @ColorInt int nameColor, @Nullable String topRow,
                            Content<T> content) {
        super(new DiffUtil.ItemCallback<Row<T>>() {
            @Override
            public boolean areItemsTheSame(@NonNull Row<T> row, @NonNull Row<T> newer) {
                return row.isSame(newer);
            }

            @Override
            public boolean areContentsTheSame(@NonNull Row<T> row, @NonNull Row<T> newer) {
                return row.looksLike(newer);
            }
        });
        this.activity = activity;
        this.theme = theme;
        this.nameColor = nameColor;
        this.topRow = topRow;
        this.content = content;
    }

    /** A list of people, to open their profiles. */
    public static ThingListAdapter<BasicUserInfo> people(BaseActivity activity, CustomThemeWrapper theme, @ColorInt int nameColor) {
        return new ThingListAdapter<>(activity, theme, nameColor, null, new Content<>() {
            @Override
            public Object getId(BasicUserInfo person) {
                return person.getId();
            }

            @Override
            public String getName(BasicUserInfo person) {
                return person.getDisplayName();
            }

            @Override
            public String getDetail(BasicUserInfo person) {
                return person.getQualifiedName();
            }

            @Override
            public String getIconUrl(BasicUserInfo person) {
                return person.getAvatar();
            }

            @Override
            public int getButtonIcon(BasicUserInfo person) {
                return 0;
            }

            @Override
            public void onOpen(@Nullable BasicUserInfo person) {
                if (person != null) {
                    activity.startActivity(ViewUserDetailActivity.intent(activity, person.getQualifiedName()));
                }
            }
        });
    }

    public void show(List<T> things) {
        List<Row<T>> rows = new ArrayList<>();
        if (topRow != null) {
            rows.add(new Row<>(Row.TOP, topRow));
        }
        List<Row<T>> favorites = new ArrayList<>();
        for (T thing : things) {
            if (content.isFavorite(thing)) {
                favorites.add(new Row<>(Row.FAVORITE, thing, content));
            }
        }
        if (!favorites.isEmpty()) {
            rows.add(new Row<>(Row.HEADING, activity.getString(R.string.favorites)));
            rows.addAll(favorites);
            rows.add(new Row<>(Row.HEADING, activity.getString(R.string.all)));
        }
        for (T thing : things) {
            rows.add(new Row<>(Row.THING, thing, content));
        }
        submitList(rows);
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).kind == Row.HEADING ? Row.HEADING : Row.THING;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == Row.HEADING) {
            ItemFavoriteThingDividerBinding binding = ItemFavoriteThingDividerBinding.inflate(inflater, parent, false);
            binding.dividerTextViewItemFavoriteThingDivider.setTextColor(theme.getSecondaryTextColor());
            if (activity.typeface != null) {
                binding.dividerTextViewItemFavoriteThingDivider.setTypeface(activity.typeface);
            }
            return new HeadingHolder(binding);
        }

        ItemThingBinding binding = ItemThingBinding.inflate(inflater, parent, false);
        binding.nameTextViewItemThing.setTextColor(nameColor);
        binding.detailTextViewItemThing.setTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            binding.nameTextViewItemThing.setTypeface(activity.typeface);
            binding.detailTextViewItemThing.setTypeface(activity.typeface);
        }
        binding.iconImageViewItemThing.setVisibility(content.hasIcons() ? View.VISIBLE : View.GONE);
        if (content.getButtonColor() != 0) {
            binding.buttonItemThing.setImageTintList(ColorStateList.valueOf(content.getButtonColor()));
        }
        ThingHolder holder = new ThingHolder(binding);
        binding.getRoot().setOnClickListener(view -> {
            int position = holder.getBindingAdapterPosition();
            if (position != RecyclerView.NO_POSITION) {
                content.onOpen(getItem(position).thing);
            }
        });
        binding.getRoot().setOnLongClickListener(view -> {
            T thing = getThing(holder);
            if (thing != null) {
                content.onLongPress(thing);
            }
            return thing != null;
        });
        binding.buttonItemThing.setOnClickListener(view -> {
            T thing = getThing(holder);
            if (thing != null) {
                content.onButton(thing);
            }
        });
        return holder;
    }

    @Nullable
    private T getThing(ThingHolder holder) {
        int position = holder.getBindingAdapterPosition();
        return position == RecyclerView.NO_POSITION ? null : getItem(position).thing;
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row<T> row = getItem(position);
        if (holder instanceof HeadingHolder) {
            ((HeadingHolder) holder).binding.dividerTextViewItemFavoriteThingDivider.setText(row.name);
            return;
        }
        ItemThingBinding binding = ((ThingHolder) holder).binding;
        if (row.thing == null || !content.hasIcons()) {
            Glide.with(binding.iconImageViewItemThing).clear(binding.iconImageViewItemThing);
        } else {
            Utils.showIcon(binding.iconImageViewItemThing, row.iconUrl);
        }
        binding.nameTextViewItemThing.setText(row.name);
        binding.detailTextViewItemThing.setText(row.detail);
        binding.detailTextViewItemThing.setVisibility(row.detail == null || row.detail.isEmpty() ? View.GONE : View.VISIBLE);
        binding.buttonItemThing.setVisibility(row.buttonIcon == 0 ? View.GONE : View.VISIBLE);
        if (row.buttonIcon != 0) {
            CharSequence text = activity.getText(row.buttonText);
            binding.buttonItemThing.setImageResource(row.buttonIcon);
            binding.buttonItemThing.setContentDescription(text);
            TooltipCompat.setTooltipText(binding.buttonItemThing, text);
        }
    }

    @NonNull
    @Override
    public String getPopupText(int position) {
        Row<T> row = getItem(position);
        return row.thing == null || row.name.isEmpty() ? ""
                : new String(Character.toChars(row.name.codePointAt(0))).toUpperCase();
    }
}
