package com.memorylane.feature.memories.ui;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.memorylane.R;
import com.memorylane.core.image.PhotoImageLoader;
import com.memorylane.databinding.ItemOnThisDayMemoryBinding;
import com.memorylane.feature.memories.data.MemoryApi;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * The memories inside the "Tarihte Bugün" card (ML-26), nearest year first. Item widths come from
 * {@link OnThisDayLayoutManager}: 82% of the row so the next one peeks in, or the whole row for a
 * single memory.
 *
 * <p>Covers follow the list's rules ({@link MemoryListAdapter}): the cover view is the owner in
 * {@link PhotoImageLoader}, so a recycled item only shows its latest memory's cover, and
 * {@link #onViewRecycled} cancels the download of an item that leaves the row.
 */
final class OnThisDayMemoryAdapter extends ListAdapter<MemoryApi.Memory, OnThisDayMemoryAdapter.Holder> {
    static final DiffUtil.ItemCallback<MemoryApi.Memory> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull MemoryApi.Memory oldItem, @NonNull MemoryApi.Memory newItem) {
            return Objects.equals(oldItem.id(), newItem.id());
        }

        @Override
        public boolean areContentsTheSame(@NonNull MemoryApi.Memory oldItem, @NonNull MemoryApi.Memory newItem) {
            return oldItem.equals(newItem);
        }
    };

    private final PhotoImageLoader<Bitmap> covers;
    private final int coverSize;
    private final MemoryListAdapter.OnMemoryClick onClick;
    private LocalDate day = LocalDate.MIN;

    /** @param coverSize decode width and height of a cover in pixels, its size on screen */
    OnThisDayMemoryAdapter(@NonNull PhotoImageLoader<Bitmap> covers, int coverSize,
                           @NonNull MemoryListAdapter.OnMemoryClick onClick) {
        super(DIFF);
        this.covers = covers;
        this.coverSize = coverSize;
        this.onClick = onClick;
    }

    /** @param newDay the card's day; "N yıl önce" is counted from it, not from the clock */
    void submit(@NonNull LocalDate newDay, @NonNull List<MemoryApi.Memory> memories) {
        boolean dayChanged = !newDay.equals(day);
        day = newDay;
        // Item widths depend on how many memories there are, so a change of count redraws all.
        boolean countChanged = memories.size() != getItemCount();
        submitList(memories, () -> {
            if (dayChanged || countChanged) notifyItemRangeChanged(0, getItemCount());
        });
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Holder holder = new Holder(ItemOnThisDayMemoryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
        holder.binding.onThisDayItem.setOnClickListener(card -> {
            int position = holder.getBindingAdapterPosition();
            if (position == RecyclerView.NO_POSITION) return;
            String id = getItem(position).id();
            if (id != null) onClick.open(id);
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ItemOnThisDayMemoryBinding binding = holder.binding;
        MemoryApi.Memory memory = getItem(position);
        Resources resources = binding.getRoot().getResources();
        LocalDate memoryDate = LocalDate.parse(memory.memoryDate());
        int years = OnThisDayLabels.yearsAgo(day, memoryDate);
        String yearsText = resources.getQuantityString(R.plurals.on_this_day_years_ago, years, years);
        String dateText = OnThisDayLabels.date(memoryDate);
        binding.onThisDayYears.setText(yearsText);
        binding.onThisDayYears.setBackgroundResource(pillBackground(OnThisDayLabels.pill(position)));
        binding.onThisDayDate.setText(dateText);
        binding.onThisDayMemoryTitle.setText(memory.title());
        binding.onThisDayItem.setContentDescription(resources.getString(
                R.string.on_this_day_item_description, yearsText, dateText, memory.title()));

        String cover = memory.coverPhotoId();
        boolean hasCover = cover != null;
        binding.onThisDayCover.setVisibility(hasCover ? View.VISIBLE : View.GONE);
        binding.onThisDayCoverIcon.setVisibility(hasCover ? View.GONE : View.VISIBLE);
        if (hasCover) {
            binding.onThisDayCover.setImageResource(R.color.memory_pink_soft);
            covers.load(binding.onThisDayCover, Objects.requireNonNull(memory.id()), cover, coverSize, coverSize,
                    bitmap -> {
                        // A cover that cannot be loaded shows the fallback; the item still opens.
                        if (bitmap != null) binding.onThisDayCover.setImageBitmap(bitmap);
                        else binding.onThisDayCover.setImageResource(R.drawable.memory_photo_missing);
                    });
        } else {
            covers.cancel(binding.onThisDayCover);
        }
    }

    @Override
    public void onViewRecycled(@NonNull Holder holder) {
        super.onViewRecycled(holder);
        covers.cancel(holder.binding.onThisDayCover);
        holder.binding.onThisDayCover.setImageResource(R.color.memory_pink_soft);
    }

    private static int pillBackground(OnThisDayLabels.Pill pill) {
        switch (pill) {
            case LAVENDER:
                return R.drawable.memory_pill_lavender;
            case PEACH:
                return R.drawable.memory_pill_peach;
            case BUTTER:
            default:
                return R.drawable.memory_pill_butter;
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemOnThisDayMemoryBinding binding;

        Holder(ItemOnThisDayMemoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
