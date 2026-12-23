package eu.toldi.infinityforlemmy.customviews;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.SwipeActionDrawables;
import eu.toldi.infinityforlemmy.utils.Utils;

/**
 * Runs the actions chosen in the settings when a post or comment is swiped to a side. The item follows the finger up
 * to the threshold and always slides back; the action runs if the item is released beyond the threshold.
 */
public final class SwipeActions extends AdjustableTouchSlopItemTouchHelper.Callback {

    public interface Target {
        boolean canSwipe(RecyclerView.ViewHolder holder);

        /** Runs one of the actions in {@link SharedPreferencesUtils}, such as SWIPE_ACITON_UPVOTE. */
        void run(RecyclerView.ViewHolder holder, int action);
    }

    private final RecyclerView recyclerView;
    private final CustomThemeWrapper theme;
    private final boolean posts;
    private final Target target;
    private final AdjustableTouchSlopItemTouchHelper helper = new AdjustableTouchSlopItemTouchHelper(this);
    private final int iconMargin;
    private int leftAction;
    private int rightAction;
    private float threshold;
    private boolean vibrate;
    private ColorDrawable leftBackground;
    private ColorDrawable rightBackground;
    private Drawable leftIcon;
    private Drawable rightIcon;
    /** The item that is held beyond the threshold, and what happens to it when it is released. */
    @Nullable
    private RecyclerView.ViewHolder held;
    private int heldAction;

    /** @param posts whether the items are posts in a feed, rather than comments */
    public SwipeActions(RecyclerView recyclerView, SharedPreferences preferences, CustomThemeWrapper theme, boolean posts,
                        Target target) {
        this.recyclerView = recyclerView;
        this.theme = theme;
        this.posts = posts;
        this.target = target;
        iconMargin = (int) Utils.convertDpToPixel(16, recyclerView.getContext());
        threshold = Float.parseFloat(preferences.getString(SharedPreferencesUtils.SWIPE_ACTION_THRESHOLD, "0.3"));
        vibrate = preferences.getBoolean(SharedPreferencesUtils.VIBRATE_WHEN_ACTION_TRIGGERED, true);
        setActions(Integer.parseInt(preferences.getString(SharedPreferencesUtils.SWIPE_LEFT_ACTION, "0")),
                Integer.parseInt(preferences.getString(SharedPreferencesUtils.SWIPE_RIGHT_ACTION, "1")));
    }

    public void setEnabled(boolean enabled) {
        // Comments need a longer pull, as they are often in a screen that is swiped to the next post or tab.
        helper.attachToRecyclerView(enabled ? recyclerView : null, posts ? 1 : 5);
    }

    public void setThreshold(float threshold) {
        this.threshold = threshold;
    }

    public void setVibrate(boolean vibrate) {
        this.vibrate = vibrate;
    }

    /** Changes the actions; a negative one stands for no change. */
    public void setActions(int leftAction, int rightAction) {
        if (leftAction >= 0) {
            this.leftAction = leftAction;
            leftBackground = SwipeActionDrawables.background(theme, leftAction);
            leftIcon = SwipeActionDrawables.icon(recyclerView.getResources(), leftAction, posts);
        }
        if (rightAction >= 0) {
            this.rightAction = rightAction;
            rightBackground = SwipeActionDrawables.background(theme, rightAction);
            rightIcon = SwipeActionDrawables.icon(recyclerView.getResources(), rightAction, posts);
        }
    }

    @Override
    public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
        return makeMovementFlags(0, target.canSwipe(holder) ? ItemTouchHelper.START | ItemTouchHelper.END : 0);
    }

    @Override
    public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder,
                          @NonNull RecyclerView.ViewHolder other) {
        return false;
    }

    // An item is never swiped away: neither a long nor a fast swipe is enough.

    @Override
    public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder holder) {
        return Float.MAX_VALUE;
    }

    @Override
    public float getSwipeEscapeVelocity(float defaultValue) {
        return Float.MAX_VALUE;
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
    }

    @Override
    public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder,
                            float dX, float dY, int actionState, boolean isHeld) {
        View item = holder.itemView;
        boolean toRight = dX > 0;
        float furthest = item.getWidth() * threshold;
        boolean isBeyond = Math.abs(dX) > furthest;
        if (isBeyond) {
            dX = toRight ? furthest : -furthest;
            ColorDrawable background = toRight ? rightBackground : leftBackground;
            background.setBounds(0, item.getTop(), item.getRight(), item.getBottom());
            background.draw(canvas);
        }
        if (dX != 0) {
            Drawable icon = toRight ? rightIcon : leftIcon;
            int start = toRight ? item.getLeft() + (int) dX - iconMargin - icon.getIntrinsicWidth()
                    : item.getRight() + (int) dX + iconMargin;
            int top = (item.getTop() + item.getBottom() - icon.getIntrinsicHeight()) / 2;
            icon.setBounds(start, top, start + icon.getIntrinsicWidth(), top + icon.getIntrinsicHeight());
            icon.draw(canvas);
        }

        if (isHeld) {
            if (isBeyond && held != holder && vibrate) {
                item.setHapticFeedbackEnabled(true);
                item.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
            held = isBeyond ? holder : null;
            heldAction = toRight ? rightAction : leftAction;
        } else if (held == holder) {
            // Released: with the system's animations turned off, the item may already be back in its place.
            held = null;
            target.run(holder, heldAction);
        }
        super.onChildDraw(canvas, recyclerView, holder, dX, dY, actionState, isHeld);
    }
}
