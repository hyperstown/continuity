package eu.toldi.infinityforlemmy.apis;

import androidx.annotation.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;

/**
 * Changes something that the instance keeps, such as the vote on a post. A change shows at once. Requests for the same
 * thing are sent one after the other, so their answers cannot overtake each other, and only what the instance refuses is
 * taken back.
 *
 * <p>All methods belong to the main thread.
 */
public final class Changes<T> {
    /** What can be changed. */
    public interface Kind<T> {
        int idOf(T thing);

        /** Makes every screen show the thing like this. */
        void show(T thing);
    }

    public interface Effect<T> {
        /** The thing with the change. The given one has to stay as it is. */
        T applyTo(T thing);
    }

    public interface Request<T> {
        /** @param listener takes the thing as the instance has it now, or null if its answer does not say */
        void send(ApiCall.Listener<T> listener);
    }

    private static final class Change<T> {
        final Effect<T> effect;
        final Request<T> request;
        final ApiCall.Listener<T> listener;

        Change(Effect<T> effect, Request<T> request, ApiCall.Listener<T> listener) {
            this.effect = effect;
            this.request = request;
            this.listener = listener;
        }
    }

    private static final class State<T> {
        /** The thing without the changes that are still on their way. */
        T confirmed;
        /** The first one has been sent. */
        final Queue<Change<T>> changes = new ArrayDeque<>();

        State(T confirmed) {
            this.confirmed = confirmed;
        }
    }

    private final Kind<T> kind;
    private final Map<Integer, State<T>> states = new HashMap<>();

    public Changes(Kind<T> kind) {
        this.kind = kind;
    }

    /**
     * @param thing    as it is shown now; it must not change any more
     * @param listener is told how it went, after every screen shows it
     */
    public void make(T thing, Effect<T> effect, Request<T> request, ApiCall.Listener<T> listener) {
        int id = kind.idOf(thing);
        State<T> state = states.get(id);
        boolean isIdle = state == null;
        if (isIdle) {
            state = new State<>(thing);
            states.put(id, state);
        }
        state.changes.add(new Change<>(effect, request, listener));
        show(state);
        if (isIdle) {
            sendNext(id, state);
        }
    }

    /** Shows the thing as the instance has just sent it, with the changes that it does not know yet. */
    public void renew(T thing) {
        State<T> state = states.get(kind.idOf(thing));
        if (state == null) {
            kind.show(thing);
        } else {
            state.confirmed = thing;
            show(state);
        }
    }

    private void show(State<T> state) {
        T thing = state.confirmed;
        for (Change<T> change : state.changes) {
            thing = change.effect.applyTo(thing);
        }
        kind.show(thing);
    }

    private void sendNext(int id, State<T> state) {
        Change<T> change = state.changes.peek();
        if (change == null) {
            states.remove(id);
            return;
        }
        change.request.send(new ApiCall.Listener<>() {
            @Override
            public void onSuccess(@Nullable T answer) {
                state.confirmed = answer == null ? change.effect.applyTo(state.confirmed) : answer;
                goOn();
                change.listener.onSuccess(answer);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                goOn();
                change.listener.onFailure(failure);
            }

            private void goOn() {
                state.changes.remove();
                show(state);
                sendNext(id, state);
            }
        });
    }
}
