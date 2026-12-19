package eu.toldi.infinityforlemmy.apis;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface RedgifsAPI {
    @GET("/v2/gifs/{id}")
    Call<String> getRedgifsData(@Path("id") String id);

    @GET("/v2/gifs")
    Call<String> getRedgifsMultipleData(@Query("ids") String ids);
}
