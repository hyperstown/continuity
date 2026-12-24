package eu.toldi.infinityforlemmy.apis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ChangesTest {
    private static final class Thing {
        final int id;
        int vote;
        boolean saved;

        Thing(int id, int vote, boolean saved) {
            this.id = id;
            this.vote = vote;
            this.saved = saved;
        }

        @Override
        public String toString() {
            return id + ":" + vote + (saved ? " saved" : "");
        }
    }

    private final List<String> shown = new ArrayList<>();
    private final List<String> reports = new ArrayList<>();
    /** The requests that were sent, and what waits for their answers. */
    private final List<String> sent = new ArrayList<>();
    private final List<ApiCall.Listener<Thing>> open = new ArrayList<>();
    private final Changes<Thing> changes = new Changes<>(new Changes.Kind<>() {
        @Override
        public int idOf(Thing thing) {
            return thing.id;
        }

        @Override
        public Thing copyOf(Thing thing) {
            return new Thing(thing.id, thing.vote, thing.saved);
        }

        @Override
        public void show(Thing thing) {
            shown.add(thing.toString());
        }
    });

    private void vote(Thing thing, int vote) {
        change(thing, "vote " + vote, () -> changes.make(thing, copy -> copy.vote = vote, request("vote " + vote), listener("vote " + vote)));
    }

    private void save(Thing thing) {
        change(thing, "save", () -> changes.make(thing, copy -> copy.saved = true, request("save"), listener("save")));
    }

    private void change(Thing thing, String name, Runnable make) {
        String before = thing.toString();
        make.run();
        assertEquals("The caller's own object is left to the screens", before, thing.toString());
    }

    private Changes.Request<Thing> request(String name) {
        return listener -> {
            sent.add(name);
            open.add(listener);
        };
    }

    private ApiCall.Listener<Thing> listener(String name) {
        return new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Thing thing) {
                reports.add(name);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                reports.add(name + " failed");
            }
        };
    }

    private void answer(Thing thing) {
        open.remove(0).onSuccess(thing);
    }

    private void fail() {
        open.remove(0).onFailure(new LoadFailure(500, null, null));
    }

    private void assertShown(String... expected) {
        assertEquals(Arrays.asList(expected), shown);
        shown.clear();
    }

    @Test
    public void aChangeShowsAtOnceAndThenWhatTheInstanceSays() {
        vote(new Thing(1, 0, false), 1);
        assertShown("1:1");
        answer(new Thing(1, 1, true));
        assertShown("1:1 saved");
        assertEquals(List.of("vote 1"), reports);
    }

    @Test
    public void aFailedChangeIsTakenBack() {
        vote(new Thing(1, -1, true), 1);
        assertShown("1:1 saved");
        fail();
        assertShown("1:-1 saved");
        assertEquals(List.of("vote 1 failed"), reports);
    }

    @Test
    public void requestsForTheSameThingWaitForEachOther() {
        vote(new Thing(1, 0, false), 1);
        vote(new Thing(1, 1, false), 0);
        save(new Thing(1, 0, false));
        assertShown("1:1", "1:0", "1:0 saved");
        assertEquals(List.of("vote 1"), sent);
        // An answer does not bring back what the user has changed since.
        answer(new Thing(1, 1, false));
        assertShown("1:0 saved");
        assertEquals(List.of("vote 1", "vote 0"), sent);
        answer(new Thing(1, 0, false));
        answer(new Thing(1, 0, true));
        assertShown("1:0 saved", "1:0 saved");
        assertEquals(List.of("vote 1", "vote 0", "save"), sent);
        assertTrue(open.isEmpty());
    }

    @Test
    public void onlyWhatFailedIsTakenBack() {
        vote(new Thing(1, 0, false), 1);
        save(new Thing(1, 1, false));
        shown.clear();
        fail();
        assertShown("1:0 saved");
        answer(new Thing(1, 0, true));
        assertShown("1:0 saved");
        assertEquals(List.of("vote 1 failed", "save"), reports);
    }

    @Test
    public void anAnswerThatDoesNotShowTheThingConfirmsTheChange() {
        save(new Thing(1, 0, false));
        vote(new Thing(1, 0, true), 1);
        shown.clear();
        answer(null);
        assertShown("1:1 saved");
        fail();
        assertShown("1:0 saved");
    }

    @Test
    public void otherThingsDoNotWait() {
        vote(new Thing(1, 0, false), 1);
        vote(new Thing(2, 0, false), -1);
        assertEquals(List.of("vote 1", "vote -1"), sent);
        assertShown("1:1", "2:-1");
    }

    @Test
    public void aRequestCanBeAnsweredAtOnce() {
        changes.make(new Thing(1, 0, false), copy -> copy.saved = true, listener -> listener.onSuccess(null), listener("save"));
        assertShown("1:0 saved", "1:0 saved");
        vote(new Thing(1, 0, true), 1);
        assertShown("1:1 saved");
        assertEquals(List.of("save"), reports);
    }

    @Test
    public void aNewerCopyKeepsWhatIsStillOnItsWay() {
        changes.renew(new Thing(1, 0, true));
        assertShown("1:0 saved");
        vote(new Thing(1, 0, true), 1);
        shown.clear();
        changes.renew(new Thing(1, 0, false));
        assertShown("1:1");
        fail();
        assertShown("1:0");
    }
}
