package eu.toldi.infinityforlemmy;

import android.os.Handler;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.apis.RedgifsAPI;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import retrofit2.Call;
import retrofit2.Response;
import retrofit2.Retrofit;

public class FetchRedgifsVideoLinks {

    public interface FetchRedgifsVideoLinksListener {
        void success(String webm, String mp4);
        void failed(int errorCode);
    }

    public static void fetchRedgifsVideoLinks(Executor executor, Handler handler, Retrofit redgifsRetrofit,
                                              String redgifsId,
                                              FetchRedgifsVideoLinksListener fetchRedgifsVideoLinksListener) {
        executor.execute(() -> {
            try {
                Response<String> response = redgifsRetrofit.create(RedgifsAPI.class).getRedgifsData(redgifsId).execute();
                if (response.isSuccessful()) {
                    parseRedgifsVideoLinks(handler, response.body(), fetchRedgifsVideoLinksListener);
                } else {
                    handler.post(() -> fetchRedgifsVideoLinksListener.failed(response.code()));
                }
            } catch (IOException e) {
                e.printStackTrace();
                handler.post(() -> fetchRedgifsVideoLinksListener.failed(-1));
            }
        });
    }

    public static void fetchRedgifsVideoLinksInRecyclerViewAdapter(Executor executor, Handler handler,
                                                                   Call<String> redgifsCall,
                                                                   FetchRedgifsVideoLinksListener fetchRedgifsVideoLinksListener) {
        executor.execute(() -> {
            try {
                Response<String> response = redgifsCall.execute();
                if (response.isSuccessful()) {
                    parseRedgifsVideoLinks(handler, response.body(), fetchRedgifsVideoLinksListener);
                } else {
                    handler.post(() -> fetchRedgifsVideoLinksListener.failed(response.code()));
                }
            } catch (IOException e) {
                e.printStackTrace();
                handler.post(() -> fetchRedgifsVideoLinksListener.failed(-1));
            }
        });
    }

    private static void parseRedgifsVideoLinks(Handler handler, String response,
                                              FetchRedgifsVideoLinksListener fetchRedgifsVideoLinksListener) {
        try {
            JSONObject urls = new JSONObject(response).getJSONObject(JSONUtils.GIF_KEY).getJSONObject(JSONUtils.URLS_KEY);
            // Not every clip has an HD version.
            String mp4 = urls.has(JSONUtils.HD_KEY) ? urls.getString(JSONUtils.HD_KEY) : urls.getString("sd");
            // The HD link can be a silent variant; the same name without "-silent" has the sound.
            if (mp4.contains("-silent")) {
                mp4 = mp4.substring(0, mp4.indexOf("-silent")) + ".mp4";
            }
            final String mp4Name = mp4;
            handler.post(() -> fetchRedgifsVideoLinksListener.success(mp4Name, mp4Name));
        } catch (JSONException e) {
            e.printStackTrace();
            handler.post(() -> fetchRedgifsVideoLinksListener.failed(-1));
        }
    }
}
