package eu.toldi.infinityforlemmy.apis;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;

import java.util.concurrent.Executor;

/** One thing for a screen and its fragments: first the copy on this device, then what the instance answers. */
public final class LoadingViewModel<T> extends ViewModel {

    /** Must not hold an activity: it lives on when the screen turns. */
    public interface Source<T> {
        /** The copy on this device, if there is one. */
        @Nullable
        @WorkerThread
        default T stored() {
            return null;
        }

        /** Whether to ask the instance without waiting for the user to refresh. */
        default boolean isDue() {
            return true;
        }

        void load(ApiCall.Listener<T> listener);
    }

    private final Source<T> source;
    private final MutableLiveData<T> data = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading;
    private final MutableLiveData<LoadFailure> failure = new MutableLiveData<>();

    private LoadingViewModel(Executor executor, Source<T> source) {
        this.source = source;
        boolean isDue = source.isDue();
        loading = new MutableLiveData<>(isDue);
        Handler main = new Handler(Looper.getMainLooper());
        executor.execute(() -> {
            T stored = source.stored();
            main.post(() -> {
                if (stored != null) {
                    data.setValue(stored);
                }
                if (isDue) {
                    load();
                }
            });
        });
    }

    /** The owner's view model; the source is used only the first time. */
    @SuppressWarnings("unchecked")
    public static <T> LoadingViewModel<T> of(ViewModelStoreOwner owner, Executor executor, Source<T> source) {
        return new ViewModelProvider(owner, new ViewModelProvider.NewInstanceFactory() {
            @NonNull
            @Override
            public <V extends ViewModel> V create(@NonNull Class<V> type) {
                return (V) new LoadingViewModel<>(executor, source);
            }
        }).get(LoadingViewModel.class);
    }

    public LiveData<T> getData() {
        return data;
    }

    public LiveData<Boolean> isLoading() {
        return loading;
    }

    /** Why the last request failed, or null. */
    public LiveData<LoadFailure> getFailure() {
        return failure;
    }

    /** Shows a change that the instance has accepted. */
    public void show(T changed) {
        data.setValue(changed);
    }

    public void refresh() {
        if (!Boolean.TRUE.equals(loading.getValue())) {
            load();
        }
    }

    private void load() {
        loading.setValue(true);
        failure.setValue(null);
        source.load(new ApiCall.Listener<>() {
            @Override
            public void onSuccess(T result) {
                data.setValue(result);
                loading.setValue(false);
            }

            @Override
            public void onFailure(LoadFailure reason) {
                failure.setValue(reason);
                loading.setValue(false);
            }
        });
    }
}
