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
 * snap-start), instead of the centre as {@link LinearSnapHelper} does. Once the last item is
 * fully visible the row is at its end and is left where it is.
 */
final class StartSnapHelper extends LinearSnapHelper {
    @Nullable private OrientationHelper helper;

    @Override
    public int[] calculateDistanceToFinalSnap(@NonNull RecyclerView.LayoutManager layout, @NonNull View target) {
        OrientationHelper orientation = helper(layout);
        return new int[] {orientation.getDecoratedStart(target) - orientation.getStartAfterPadding(), 0};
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
