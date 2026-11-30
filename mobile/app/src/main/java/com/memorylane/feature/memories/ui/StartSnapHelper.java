package com.memorylane.feature.memories.ui;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.OrientationHelper;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Snaps a horizontal row so the item nearest the start lines up with the row's start (Stitch
 * snap-start), instead of the centre as {@link LinearSnapHelper} does, one item per fling. Once
 * the last item is fully visible the row is at its end and is left where it is.
 */
final class StartSnapHelper extends LinearSnapHelper {
    @Nullable private OrientationHelper helper;

    @Override
    public int[] calculateDistanceToFinalSnap(@NonNull RecyclerView.LayoutManager layout, @NonNull View target) {
        // The card's own edge, not its decorated start: the gap before it must stay off screen.
        return new int[] {target.getLeft() - layout.getPaddingLeft(), 0};
    }

    /**
     * A fling moves at most one memory: forwards to the next one, backwards to the one partly off
     * screen. Without this the fling's speed decides, and a quick swipe skipped memories.
     */
    @Override
    public int findTargetSnapPosition(RecyclerView.LayoutManager layout, int velocityX, int velocityY) {
        if (!(layout instanceof LinearLayoutManager)) return super.findTargetSnapPosition(layout, velocityX, velocityY);
        int first = ((LinearLayoutManager) layout).findFirstVisibleItemPosition();
        if (first == RecyclerView.NO_POSITION) return RecyclerView.NO_POSITION;
        int target = velocityX > 0 ? first + 1 : first;
        return Math.max(0, Math.min(target, layout.getItemCount() - 1));
    }

    @Nullable
    @Override
    public View findSnapView(RecyclerView.LayoutManager layout) {
        if (!(layout instanceof LinearLayoutManager)) return super.findSnapView(layout);
        LinearLayoutManager linear = (LinearLayoutManager) layout;
        if (linear.findLastCompletelyVisibleItemPosition() == layout.getItemCount() - 1) return null;
        int first = linear.findFirstVisibleItemPosition();
        if (first == RecyclerView.NO_POSITION) return null;
        View firstView = layout.findViewByPosition(first);
        if (firstView == null) return null;
        OrientationHelper orientation = helper(layout);
        // More than half of the first item still shows: go back to it; otherwise on to the next.
        int visible = orientation.getDecoratedEnd(firstView) - orientation.getStartAfterPadding();
        return visible * 2 >= orientation.getDecoratedMeasurement(firstView)
                ? firstView : layout.findViewByPosition(first + 1);
    }

    private OrientationHelper helper(RecyclerView.LayoutManager layout) {
        if (helper == null || helper.getLayoutManager() != layout) {
            helper = OrientationHelper.createHorizontalHelper(layout);
        }
        return helper;
    }
}
