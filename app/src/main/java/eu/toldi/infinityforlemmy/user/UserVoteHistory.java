package eu.toldi.infinityforlemmy.user;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;

import androidx.preference.PreferenceManager;

import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;
import org.json.JSONObject;

/** Votes cast on this device while the account has enabled tracking. */
public final class UserVoteHistory extends SQLiteOpenHelper {
    private static final ExecutorService queue = Executors.newSingleThreadExecutor();
    private static UserVoteHistory instance;

    private UserVoteHistory(Context context) { super(context, "continuity_user_votes.db", null, 1); }

    private static synchronized UserVoteHistory db(Context context) {
        if (instance == null) instance = new UserVoteHistory(context.getApplicationContext());
        return instance;
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE votes (owner TEXT NOT NULL, kind TEXT NOT NULL, item INTEGER NOT NULL, "
                + "handle TEXT NOT NULL, score INTEGER NOT NULL, PRIMARY KEY(owner, kind, item))");
        db.execSQL("CREATE INDEX votes_by_author ON votes(owner, handle)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {}

    public static boolean enabled(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean("track_person_votes", false);
    }

    public static void record(Context context, String owner, String kind, int item, String response) {
        if (owner.isEmpty() || response == null || !enabled(context)) return;
        Context app = context.getApplicationContext();
        queue.execute(() -> {
            try {
                JSONObject view = new JSONObject(response).getJSONObject(kind + "_view");
                if (view.getJSONObject(kind).getInt("id") != item) return;
                String handle = LemmyUtils.actorID2FullName(view.getJSONObject("creator").getString("actor_id"));
                int score = view.optInt("my_vote", 0);
                SQLiteDatabase db = db(app).getWritableDatabase();
                if (score == 0) {
                    db.delete("votes", "owner=? AND kind=? AND item=?", new String[]{owner, kind, Integer.toString(item)});
                } else {
                    ContentValues row = new ContentValues();
                    row.put("owner", owner);
                    row.put("kind", kind);
                    row.put("item", item);
                    row.put("handle", handle.toLowerCase(Locale.ROOT));
                    row.put("score", score);
                    db.insertWithOnConflict("votes", null, row, SQLiteDatabase.CONFLICT_REPLACE);
                }
            } catch (JSONException | android.database.SQLException ignored) {
                // A local history failure must not change the result of the server vote.
            }
        });
    }

    public interface Counts { void loaded(int up, int down); }

    public static void count(Context context, String owner, String handle, Counts result) {
        Context app = context.getApplicationContext();
        queue.execute(() -> {
            try (Cursor counts = db(app).getReadableDatabase().rawQuery(
                    "SELECT SUM(score=1), SUM(score=-1) FROM votes WHERE owner=? AND handle=?",
                    new String[]{owner, handle.toLowerCase(Locale.ROOT)})) {
                if (!counts.moveToFirst()) return;
                int up = counts.getInt(0), down = counts.getInt(1);
                new Handler(Looper.getMainLooper()).post(() -> result.loaded(up, down));
            } catch (android.database.SQLException ignored) { }
        });
    }
}
