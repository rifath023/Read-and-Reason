package bd.readreason;

import android.content.Context;
import android.view.*;
import android.widget.FrameLayout;

/**
 * One story at a time, swiped up and down (no support library needed).
 * A story taller than the screen scrolls first; the page turns only from its top or bottom edge.
 */
final class Pager extends FrameLayout {
    interface Pages {
        int count();
        View create(int position);    // its "scroll" tag marks the part that scrolls
        void shown(int position);
    }

    private final Pages pages;
    private final int slop, fling;
    private View current, next;
    private int position, nextPosition, pointer;
    private float startX, startY, offset;
    private boolean dragging, settling, ignore, atTop, atBottom;
    private VelocityTracker velocity;

    Pager(Context c, Pages pages, int start) {
        super(c);
        this.pages = pages;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        fling = ViewConfiguration.get(c).getScaledMinimumFlingVelocity() * 8;
        position = Math.max(0, Math.min(start, pages.count() - 1));
        current = pages.create(position);
        addView(current, new LayoutParams(-1, -1));
        pages.shown(position);
    }

    void first() {
        if (settling) return;
        cancelDrag();
        position = 0;
        removeAllViews();
        current = pages.create(0);
        addView(current, new LayoutParams(-1, -1));
        pages.shown(0);
    }

    /** Lets pull-to-refresh know that only the top of the first story can refresh. */
    @Override public boolean canScrollVertically(int direction) {
        if (direction > 0) return position < pages.count() - 1 || scrolls(direction);
        return position > 0 || scrolls(direction);
    }

    /** A story that fits the screen must not claim the swipe for its own scrolling. */
    @Override public void requestDisallowInterceptTouchEvent(boolean disallow) {
        if (disallow && !dragging && !scrolls(1) && !scrolls(-1)) return;
        super.requestDisallowInterceptTouchEvent(disallow);
    }

    private boolean scrolls(int direction) {
        View s = current.findViewWithTag("scroll");
        return s != null && s.canScrollVertically(direction);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) ignore = settling;
        if (ignore) return true;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) start(e);
        else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) check(e);
        else if (e.getActionMasked() == MotionEvent.ACTION_UP) release();
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (ignore) return true;
        if (velocity != null) velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:      // the touch began on something that ignores it
                start(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) check(e);
                int i = e.findPointerIndex(pointer);
                if (dragging && i >= 0) drag(e.getY(i) - startY);
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) settle(); else release();
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelDrag();
                return true;
            default:
                return true;
        }
    }

    private void start(MotionEvent e) {
        cancelDrag();
        pointer = e.getPointerId(0);
        startX = e.getX();
        startY = e.getY();
        atTop = !scrolls(-1);
        atBottom = !scrolls(1);
        velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
    }

    private void check(MotionEvent e) {
        int i = e.findPointerIndex(pointer);
        if (i < 0) return;
        if (velocity != null && !dragging) velocity.addMovement(e);
        float dx = Math.abs(e.getX(i) - startX), dy = e.getY(i) - startY;
        if (Math.abs(dy) <= slop || Math.abs(dy) < dx * 1.3f) return;
        boolean forward = dy < 0 && atBottom && position < pages.count() - 1;
        boolean back = dy > 0 && atTop && position > 0;
        if (forward || back) {
            dragging = true;
            startY += dy > 0 ? slop : -slop;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
    }

    private void drag(float dy) {
        int want = dy < 0 ? position + 1 : position - 1;
        if (want < 0 || want >= pages.count()) { want = position; dy = 0; }
        if (next != null && nextPosition != want) { removeView(next); next = null; }
        if (next == null && want != position) {
            nextPosition = want;
            next = pages.create(want);
            addView(next, new LayoutParams(-1, -1));
        }
        offset = dy;
        current.setTranslationY(dy);
        if (next != null) next.setTranslationY(dy + (want > position ? getHeight() : -getHeight()));
    }

    private void settle() {
        float speed = 0;
        if (velocity != null) {
            velocity.computeCurrentVelocity(1000);
            speed = velocity.getYVelocity(pointer);
        }
        release();
        dragging = false;
        if (next == null) { current.setTranslationY(0); return; }
        final boolean forward = nextPosition > position;
        final boolean turn = forward ? offset < -getHeight() * 0.2f || speed < -fling
                : offset > getHeight() * 0.2f || speed > fling;
        final float height = getHeight();
        settling = true;
        next.animate().translationY(turn ? 0 : (forward ? height : -height)).setDuration(220);
        current.animate().translationY(turn ? (forward ? -height : height) : 0).setDuration(220)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (turn) {
                            removeView(current);
                            current = next;
                            position = nextPosition;
                            pages.shown(position);
                        } else {
                            removeView(next);
                        }
                        next = null;
                        settling = false;
                    }
                });
    }

    private void release() {
        if (velocity != null) { velocity.recycle(); velocity = null; }
    }

    private void cancelDrag() {
        release();
        dragging = false;
        if (next != null) { removeView(next); next = null; }
        if (current != null) current.setTranslationY(0);
    }
}
