package com.memorylane.feature.memories.ui;

import android.content.res.Resources;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.memorylane.R;
import com.memorylane.databinding.ItemOnThisDayBinding;
import com.memorylane.feature.memories.data.MemoryApi;

import java.time.LocalDate;
import java.util.List;

/**
 * Zero or one row above the memory list: the "Tarihte Bugün" card (ML-26). The fragment decides
 * whether it is shown; this adapter only draws it. The memories inside are a horizontal row
 * with its own adapter, attached only while the card is bound so it never serves two rows.
 */
final class OnThisDayAdapter extends RecyclerView.Adapter<OnThisDayAdapter.Holder> {
    private final OnThisDayMemoryAdapter memories;
    @Nullable private LocalDate day;
    private int count;
    private boolean truncated;

    OnThisDayAdapter(@NonNull OnThisDayMemoryAdapter memories) {
        this.memories = memories;
    }

    /**
     * Shows the card for {@code newDay} with these memories (nearest year first);
     * {@code moreMatched} is the answer's {@code truncated} and turns the counter into "20+ Anı".
     */
    void show(@NonNull LocalDate newDay, @NonNull List<MemoryApi.Memory> shown, boolean moreMatched) {
        boolean wasShown = day != null;
        boolean counterChanged = count != shown.size() || truncated != moreMatched;
        day = newDay;
        count = shown.size();
        truncated = moreMatched;
        memories.submit(newDay, shown);
        if (!wasShown) {
            notifyItemInserted(0);
        } else if (counterChanged) {
            notifyItemChanged(0);
        }
    }

    /** Removes the card; the list below moves up and leaves no gap. */
    void hide() {
        if (day == null) return;
        day = null;
        count = 0;
        truncated = false;
        notifyItemRemoved(0);
    }

    @Override
    public int getItemCount() {
        return day == null ? 0 : 1;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOnThisDayBinding binding = ItemOnThisDayBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        RecyclerView row = binding.onThisDayMemories;
        row.setLayoutManager(new OnThisDayLayoutManager(parent.getContext()));
        row.addItemDecoration(new ItemGap(parent.getResources().getDimensionPixelSize(R.dimen.on_this_day_item_gap)));
        new StartSnapHelper().attachToRecyclerView(row);
        ViewCompat.setAccessibilityHeading(binding.onThisDayTitle, true);
        return new Holder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        // The memories adapter is shared, so only the card on screen holds it (see onViewRecycled).
        RecyclerView row = holder.binding.onThisDayMemories;
        if (row.getAdapter() == null) row.setAdapter(memories);
        Resources resources = holder.binding.getRoot().getResources();
        holder.binding.onThisDayCount.setText(OnThisDayLabels.count(truncated) == OnThisDayLabels.Count.MORE
                ? resources.getString(R.string.on_this_day_count_more)
                : resources.getQuantityString(R.plurals.on_this_day_count, count, count));
    }

    /**
     * A hidden card's view may wait in the pool while a new one is shown; it lets go of the shared
     * memories adapter so that adapter is never attached to two rows. Detaching also recycles its
     * items, which cancels their cover downloads.
     */
    @Override
    public void onViewRecycled(@NonNull Holder holder) {
        super.onViewRecycled(holder);
        holder.binding.onThisDayMemories.setAdapter(null);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemOnThisDayBinding binding;

        Holder(ItemOnThisDayBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    /** Space between neighbouring memories only, so the row ends flush with the card's padding. */
    private static final class ItemGap extends RecyclerView.ItemDecoration {
        private final int gap;

        ItemGap(int gap) {
            this.gap = gap;
        }

        @Override
        public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
                                   @NonNull RecyclerView.State state) {
            outRect.left = parent.getChildAdapterPosition(view) > 0 ? gap : 0;
        }
    }
}
