package eu.toldi.infinityforlemmy.customviews;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.HorizontalScrollView;

import eu.toldi.infinityforlemmy.activities.BaseActivity;

/** A table that may be wider than the screen. Whoever moves it sideways moves nothing else, neither the list around it nor the whole screen. */
public class TableHorizontalScrollView extends HorizontalScrollView {
    private final int touchSlop;
    private float startX;
    private float startY;
    private boolean isMovedSideways;

    public TableHorizontalScrollView(Context context, AttributeSet attributes) {
        super(context, attributes);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        shareWithParents(event);
        return super.onInterceptTouchEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        shareWithParents(event);
        return super.onTouchEvent(event);
    }

    private void shareWithParents(MotionEvent event) {
        BaseActivity activity = BaseActivity.of(getContext());
        if (activity == null || !canScrollHorizontally(1) && !canScrollHorizontally(-1)) {
            return;
        }
        activity.holdStillDuring(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                isMovedSideways = false;
                // The list would take every movement that also goes up or down a little.
                getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_MOVE:
                float x = Math.abs(event.getX() - startX);
                float y = Math.abs(event.getY() - startY);
                if (x > touchSlop && x > y) {
                    isMovedSideways = true;
                } else if (y > touchSlop && !isMovedSideways) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                break;
        }
    }
}
