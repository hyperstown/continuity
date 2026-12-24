package eu.toldi.infinityforlemmy.customviews;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.HorizontalScrollView;

import androidx.annotation.Nullable;
import eu.toldi.infinityforlemmy.activities.BaseActivity;

public class TableHorizontalScrollView extends HorizontalScrollView {
    @Nullable
    private CustomToroContainer toroContainer;
    private float lastX = 0.0f;
    private float lastY = 0.0f;
    private boolean allowScroll;
    private int touchSlop;

    public TableHorizontalScrollView(Context context) {
        super(context);
        init(context);
    }

    public TableHorizontalScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public TableHorizontalScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    public TableHorizontalScrollView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        init(context);
    }

    private void init(Context context) {
        new Handler(Looper.getMainLooper()).post(() -> {
            ViewParent parent = getParent();
            while (parent != null) {
                if (parent instanceof CustomToroContainer) {
                    toroContainer = (CustomToroContainer) parent;
                }

                parent = parent.getParent();
            }

            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        });
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        processMotionEvent(ev);
        return allowScroll || super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        processMotionEvent(ev);
        return super.onTouchEvent(ev);
    }

    private void processMotionEvent(MotionEvent ev) {
        BaseActivity activity = BaseActivity.of(getContext());
        if (activity != null) {
            activity.holdStillDuring(ev);
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = ev.getX();
                lastY = ev.getY();

                if (toroContainer != null) {
                    toroContainer.requestDisallowInterceptTouchEvent(true);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                allowScroll = false;

                if (toroContainer != null) {
                    toroContainer.requestDisallowInterceptTouchEvent(false);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                float currentX = ev.getX();
                float currentY = ev.getY();
                float dx = Math.abs(currentX - lastX);
                float dy = Math.abs(currentY - lastY);

                allowScroll = dy < dx && dy > touchSlop && dx > touchSlop;

                if (toroContainer != null) {
                    toroContainer.requestDisallowInterceptTouchEvent(allowScroll);
                }
                break;
        }
    }
}
