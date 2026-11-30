package com.memorylane.feature.memories.ui;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Horizontal row of the "Tarihte Bugün" card (ML-26). Each item is 82% of the row so the next
 * memory peeks in (Stitch w-[82%]); a single memory takes the whole row. The width is set here,
 * when the row's own width is already known, rather than when an item is bound.
 */
final class OnThisDayLayoutManager extends LinearLayoutManager {
    /** Share of the row one item takes when there is more than one. */
    static final float ITEM_SHARE = 0.82f;

    OnThisDayLayoutManager(@NonNull Context context) {
        super(context, HORIZONTAL, false);
    }

    @Override
    public boolean checkLayoutParams(RecyclerView.LayoutParams params) {
        int row = getWidth() - getPaddingLeft() - getPaddingRight();
        if (row > 0) {
            params.width = getItemCount() == 1 ? row : Math.round(row * ITEM_SHARE);
        }
        return super.checkLayoutParams(params);
    }
}
