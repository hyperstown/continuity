package eu.toldi.infinityforlemmy;

import android.content.Context;

import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.apis.LoadFailure;

public class NetworkState {
    public static final NetworkState LOADED = new NetworkState(Status.SUCCESS, null);
    public static final NetworkState LOADING = new NetworkState(Status.LOADING, null);

    private final Status status;
    @Nullable
    private final LoadFailure failure;

    private NetworkState(Status status, @Nullable LoadFailure failure) {
        this.status = status;
        this.failure = failure;
    }

    public static NetworkState failed(LoadFailure failure) {
        return new NetworkState(Status.FAILED, failure);
    }

    public Status getStatus() {
        return status;
    }

    /** The reason, followed by what failed, given as a text resource such as "Error loading comments. Tap to retry." */
    public String describe(Context context, int whatFailed) {
        String what = context.getString(whatFailed);
        return failure == null ? what : failure.describe(context) + "\n" + what;
    }

    public enum Status {
        LOADING,
        SUCCESS,
        FAILED
    }
}
