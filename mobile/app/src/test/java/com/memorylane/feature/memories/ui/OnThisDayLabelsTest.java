package com.memorylane.feature.memories.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.memorylane.feature.memories.data.MemoryFixtures;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

public class OnThisDayLabelsTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-11-29");

    @Test
    public void yearsAgoIsTheDifferenceOfTheYears() {
        assertEquals(1, OnThisDayLabels.yearsAgo(TODAY, LocalDate.parse("2025-11-29")));
        assertEquals(2, OnThisDayLabels.yearsAgo(TODAY, LocalDate.parse("2024-11-29")));
        assertEquals(6, OnThisDayLabels.yearsAgo(TODAY, LocalDate.parse("2020-11-29")));
    }

    @Test
    public void leapDayCountsWholeYearsBetweenLeapYears() {
        assertEquals(4, OnThisDayLabels.yearsAgo(LocalDate.parse("2028-02-29"), LocalDate.parse("2024-02-29")));
    }

    @Test
    public void dateUsesTurkishMonthNames() {
        assertEquals("29 Kasım 2024", OnThisDayLabels.date(LocalDate.parse("2024-11-29")));
        assertEquals("1 Şubat 2020", OnThisDayLabels.date(LocalDate.parse("2020-02-01")));
        assertEquals("15 Ağustos 2019", OnThisDayLabels.date(LocalDate.parse("2019-08-15")));
    }

    @Test
    public void pillsGoButterLavenderPeachAndRepeat() {
        assertEquals(OnThisDayLabels.Pill.BUTTER, OnThisDayLabels.pill(0));
        assertEquals(OnThisDayLabels.Pill.LAVENDER, OnThisDayLabels.pill(1));
        assertEquals(OnThisDayLabels.Pill.PEACH, OnThisDayLabels.pill(2));
        assertEquals(OnThisDayLabels.Pill.BUTTER, OnThisDayLabels.pill(3));
        assertEquals(OnThisDayLabels.Pill.PEACH, OnThisDayLabels.pill(5));
    }

    @Test
    public void counterShowsTwentyPlusOnlyForATruncatedAnswer() {
        assertEquals(OnThisDayLabels.Count.MORE, OnThisDayLabels.count(true));
        assertEquals(OnThisDayLabels.Count.EXACT, OnThisDayLabels.count(false));
    }

    @Test
    public void cardIsShownWithMemoriesAndNoFilter() {
        assertTrue(OnThisDayLabels.isShown(card(), list(null, null)));
    }

    @Test
    public void cardIsHiddenWhileASearchOrCategoryNarrowsTheList() {
        assertFalse(OnThisDayLabels.isShown(card(), list("sahil", null)));
        assertFalse(OnThisDayLabels.isShown(card(), list(null, "TRAVEL")));
        assertFalse(OnThisDayLabels.isShown(card(), list("sahil", "TRAVEL")));
    }

    @Test
    public void cardComesBackWhenTheFiltersAreCleared() {
        OnThisDayUiState card = card();
        MemoryListUiState filtered = list("sahil", "TRAVEL");
        assertFalse(OnThisDayLabels.isShown(card, filtered));

        assertTrue(OnThisDayLabels.isShown(card, filtered.withFilters(null, null)));
    }

    @Test
    public void hiddenCardStaysHiddenWithoutFilters() {
        assertFalse(OnThisDayLabels.isShown(OnThisDayUiState.hidden(), list(null, null)));
    }

    private static OnThisDayUiState card() {
        return OnThisDayUiState.content(TODAY,
                List.of(MemoryFixtures.memory("m1", "Doğum günü kahvaltısı", "", "2024-11-29")), false);
    }

    private static MemoryListUiState list(String query, String category) {
        // Only the filters matter to the rule; the list's own status is drawn by the list itself.
        return MemoryListUiState.loading().withFilters(query, category);
    }
}
