package eu.toldi.infinityforlemmy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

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
    public void everyTopSortKnowsItsPeriod() {
        for (SortType.Type type : SortType.Type.values()) {
            SortType.Time time = new SortType(type).getTime();
            if (type.name().startsWith("TOP_")) {
                assertEquals(type.name(), "TOP_" + time.name());
            } else {
                assertNull(type.name(), time);
            }
        }
    }
}
