package bd.readreason;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

/**
 * Pull down to refresh, like SwipeRefreshLayout (no support library needed).
 * The gesture is taken only when the list is already at its top and the finger moves mainly downwards.
 */
final class PullRefresh extends FrameLayout {
    interface Listener { void onRefresh(); }

    private final int slop, trigger, size;
    private final FrameLayout circle;
    private final Listener listener;
    private View target;                 // the view that scrolls
    private int pointer;
    private float startX, startY, pulled;
    private boolean dragging, refreshing;

    PullRefresh(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        trigger = Ui.dp(c, 80);           // density-independent, so it suits every screen size
        size = Ui.dp(c, 44);
        circle = new FrameLayout(c);
        circle.setBackground(Ui.shape(c, Ui.CARD, 22, Ui.LINE));
        circle.setElevation(Ui.dp(c, 6));
        ProgressBar spinner = new ProgressBar(c);
        spinner.getIndeterminateDrawable().setTint(Ui.GREEN);
        spinner.setPadding(Ui.dp(c, 9), Ui.dp(c, 9), Ui.dp(c, 9), Ui.dp(c, 9));
        circle.addView(spinner, new LayoutParams(-1, -1));
        circle.setVisibility(GONE);
    }

    /** Replaces the content, keeping the indicator on top. */
    void setContent(View content, View scrolling) {
        removeAllViews();
        target = scrolling;
        addView(content, new LayoutParams(-1, -1));
        addView(circle, new LayoutParams(size, size, android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL));
    }

    void setRefreshing(boolean on) {
        refreshing = on;
        dragging = false;
        circle.animate().cancel();
        circle.setAlpha(1);
        circle.setVisibility(on ? VISIBLE : GONE);
        circle.setTranslationY(Ui.dp(getContext(), 14));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (refreshing) return false;    // one refresh at a time; scrolling still works
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                start(e);
                break;
            case MotionEvent.ACTION_MOVE:
                check(e);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (refreshing) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:      // the touch began on something that ignores it
                start(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) check(e);
                int i = e.findPointerIndex(pointer);
                if (dragging && i >= 0) {
                    pulled = Math.max(0, (e.getY(i) - startY) / 2);
                    float part = Math.min(1, pulled / trigger);
                    circle.setVisibility(VISIBLE);
                    circle.setAlpha(part);
                    circle.setTranslationY(Math.min(pulled, trigger * 1.3f) - size);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging && pulled >= trigger) {
                    setRefreshing(true);
                    listener.onRefresh();
                } else {
                    cancel();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancel();
                return true;
            default:
                return true;
        }
    }

    private void start(MotionEvent e) {
        pointer = e.getPointerId(0);
        startX = e.getX();
        startY = e.getY();
        pulled = 0;
        dragging = false;
    }

    private void check(MotionEvent e) {
        int i = e.findPointerIndex(pointer);
        if (i < 0 || (target != null && target.canScrollVertically(-1))) return;
        float dx = Math.abs(e.getX(i) - startX), dy = e.getY(i) - startY;
        if (dy > slop && dy > dx * 1.5f) {
            dragging = true;
            startY += slop;
        }
    }

    private void cancel() {
        dragging = false;
        circle.setVisibility(GONE);
    }
}
