package eu.toldi.infinityforlemmy.customviews;

import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

/**
 * Scrolls a list on by itself, row by row, so that it can be read without touching it. Whoever touches the list gets the
 * usual time to read before it goes on from there.
 */
public final class LazyMode {
    private final RecyclerView list;
    private final Window window;
    private final Runnable step = this::scrollOn;
    private boolean on;
    private long intervalMillis;
    /** The item at the top after the last step. It cannot always get there, for example near the end of the list. */
    private int position;

    public LazyMode(RecyclerView list, Window window) {
        this.list = list;
        this.window = window;
        list.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView view, @NonNull MotionEvent event) {
                startOver();
                return false;
            }
        });
    }

    public boolean isOn() {
        return on;
    }

    /** @param seconds how long each item stays */
    public void start(float seconds) {
        on = true;
        intervalMillis = (long) (seconds * 1000);
        resume();
    }

    public void stop() {
        pause();
        on = false;
    }

    /** To be called when the list goes out of sight. */
    public void pause() {
        if (on) {
            list.removeCallbacks(step);
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /** To be called when the list comes back into sight. */
    public void resume() {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            startOver();
        }
    }

    /** Goes on from the place where the list is now, once the usual time is over. */
    public void startOver() {
        if (on) {
            position = RecyclerView.NO_POSITION;
            list.removeCallbacks(step);
            list.postDelayed(step, intervalMillis);
        }
    }

    private void scrollOn() {
        RecyclerView.LayoutManager layoutManager = list.getLayoutManager();
        if (position == RecyclerView.NO_POSITION) {
            position = firstVisiblePosition(list);
        }
        if (position != RecyclerView.NO_POSITION && layoutManager != null && list.canScrollVertically(1)) {
            int next = position + (layoutManager instanceof StaggeredGridLayoutManager
                    ? ((StaggeredGridLayoutManager) layoutManager).getSpanCount() : 1);
            if (next < layoutManager.getItemCount()) {
                position = next;
                LinearSmoothScroller scroller = new LinearSmoothScroller(list.getContext()) {
                    @Override
                    protected int getVerticalSnapPreference() {
                        return SNAP_TO_START;
                    }
                };
                scroller.setTargetPosition(position);
                layoutManager.startSmoothScroll(scroller);
            }
        }
        list.postDelayed(step, intervalMillis);
    }

    /** The first item of which something can be seen, or NO_POSITION in an empty list. */
    public static int firstVisiblePosition(RecyclerView list) {
        int first = RecyclerView.NO_POSITION;
        for (int i = 0; i < list.getChildCount(); i++) {
            View item = list.getChildAt(i);
            int position = list.getChildAdapterPosition(item);
            if (item.getBottom() > list.getPaddingTop() && position != RecyclerView.NO_POSITION
                    && (first == RecyclerView.NO_POSITION || position < first)) {
                first = position;
            }
        }
        return first;
    }
}
