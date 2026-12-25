package eu.toldi.infinityforlemmy.customviews;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SwipeActionsTest {
    private static final SwipeAction NONE = SwipeAction.NONE, UPVOTE = SwipeAction.UPVOTE, SAVE = SwipeAction.SAVE;

    private static void expect(SwipeActions.Side side, float end, SwipeAction first, SwipeAction at20, SwipeAction at40, SwipeAction at60) {
        assertEquals(end, side.getEnd(), 0.001f);
        assertEquals(first, side.getFirst());
        assertEquals(at20, side.find(0.2f));
        assertEquals(at40, side.find(0.4f));
        assertEquals(at60, side.find(0.6f));
    }

    @Test
    public void aLongWayHasItsOwnAction() {
        expect(new SwipeActions.Side(UPVOTE, SAVE, 0.3f), 0.525f, UPVOTE, NONE, UPVOTE, SAVE);
    }

    @Test
    public void withoutOneTheShortWaysActionStays() {
        expect(new SwipeActions.Side(UPVOTE, NONE, 0.3f), 0.3f, UPVOTE, NONE, UPVOTE, UPVOTE);
    }

    @Test
    public void onlyALongWayMayDoSomething() {
        expect(new SwipeActions.Side(NONE, SAVE, 0.3f), 0.525f, SAVE, NONE, NONE, SAVE);
    }

    @Test
    public void nothingMovesWithoutActions() {
        expect(new SwipeActions.Side(NONE, NONE, 0.3f), 0, NONE, NONE, NONE, NONE);
    }

    @Test
    public void theLongWayAlwaysEndsWithinTheItem() {
        assertEquals(0.9f, new SwipeActions.Side(UPVOTE, SAVE, 0.8f).getEnd(), 0.001f);
    }

    @Test
    public void theSettingsKeepTheirOldValues() {
        assertEquals(UPVOTE, SwipeAction.Companion.of("0"));
        assertEquals(SwipeAction.DOWNVOTE, SwipeAction.Companion.of("1"));
        assertEquals(SwipeAction.HIDE, SwipeAction.Companion.of("2"));
        assertEquals(NONE, SwipeAction.Companion.of("something else"));
    }
}
