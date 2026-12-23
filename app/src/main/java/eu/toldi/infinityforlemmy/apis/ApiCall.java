package eu.toldi.infinityforlemmy.apis;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Sends a request and reads its answer off the main thread. The listener is called on the main thread, exactly once. */
public final class ApiCall {

    /** Reads the body of a successful answer. Anything thrown here makes the request fail. */
    public interface Reader<T> {
        T read(String body) throws Exception;
    }

    public interface Listener<T> {
        void onSuccess(T result);

        void onFailure(LoadFailure failure);
    }

    private static final Executor READERS = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ApiCall() {
    }

    public static <T> void start(Call<String> call, Reader<T> reader, Listener<T> listener) {
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                String body = response.body();
                if (!response.isSuccessful() || body == null) {
                    listener.onFailure(LoadFailure.from(response));
                    return;
                }
                READERS.execute(() -> {
                    Runnable report;
                    try {
                        T result = reader.read(body);
                        report = () -> listener.onSuccess(result);
                    } catch (Exception e) {
                        report = () -> listener.onFailure(new LoadFailure(response.code(), null, e));
                    }
                    MAIN.post(report);
                });
            }

            @Override
            public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    listener.onFailure(new LoadFailure(0, null, t));
                }
            }
        });
    }
}
