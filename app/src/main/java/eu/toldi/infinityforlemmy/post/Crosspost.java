package eu.toldi.infinityforlemmy.post;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/** Another post with the same link, mostly in another community. */
public final class Crosspost implements Parcelable {
    public final int id;
    /** The full name of the community. */
    @NonNull
    public final String community;
    public final int comments;

    Crosspost(int id, @NonNull String community, int comments) {
        this.id = id;
        this.community = community;
        this.comments = comments;
    }

    /** Reads posts as Lemmy sends them. */
    public static List<Crosspost> readAll(@Nullable JSONArray views) throws JSONException {
        List<Crosspost> all = new ArrayList<>();
        for (int i = 0; views != null && i < views.length(); i++) {
            JSONObject view = views.getJSONObject(i);
            String community = LemmyUtils.actorID2FullName(view.getJSONObject("community").getString("actor_id"));
            all.add(new Crosspost(view.getJSONObject("post").getInt("id"), community, view.getJSONObject("counts").getInt("comments")));
        }
        return all;
    }

    private Crosspost(Parcel in) {
        this(in.readInt(), in.readString(), in.readInt());
    }

    @Override
    public void writeToParcel(Parcel parcel, int flags) {
        parcel.writeInt(id);
        parcel.writeString(community);
        parcel.writeInt(comments);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<Crosspost> CREATOR = new Creator<>() {
        @Override
        public Crosspost createFromParcel(Parcel in) {
            return new Crosspost(in);
        }

        @Override
        public Crosspost[] newArray(int size) {
            return new Crosspost[size];
        }
    };
}
