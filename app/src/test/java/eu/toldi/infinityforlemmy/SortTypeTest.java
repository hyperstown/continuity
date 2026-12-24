package eu.toldi.infinityforlemmy;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SortTypeTest {
    @Test
    public void readsWhatOlderVersionsStored() {
        assertEquals(SortType.Type.TOP_SIX_HOURS, SortType.Type.read("TopSixHour", SortType.Type.HOT));
        assertEquals(SortType.Type.TOP_SIX_HOURS, SortType.Type.read("TOP_SIX_HOURS", SortType.Type.HOT));
        assertEquals(SortType.Type.HOT, SortType.Type.read("Best", SortType.Type.HOT));
        assertEquals(SortType.Type.HOT, SortType.Type.read(null, SortType.Type.HOT));
    }

    @Test
    public void onlyTheTopOfAPeriodNamesThePeriod() {
        for (SortType.Type type : SortType.Type.values()) {
            assertEquals(type.name(), type.name().startsWith("TOP_"), type.isTopOfPeriod());
        }
    }
}
