package eu.toldi.infinityforlemmy.privatemessage;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

public class PrivateMessageTest {
    private static final String ME = "alice@home.test";
    private static final String PEER = "bob@remote.test";

    private PrivateMessage row(int id, boolean outgoing, boolean read) {
        return new PrivateMessage(id, outgoing ? 1 : 7, outgoing ? 7 : 1, "message", false, read, id, null,
                outgoing ? "alice" : "bob", "", outgoing ? ME : PEER,
                outgoing ? "bob" : "alice", "", outgoing ? PEER : ME);
    }

    @Test public void sentAndReceivedMessagesShareOneThreadAndUseTheRemoteRecipient() {
        PrivateMessage sent = row(10, true, false);
        PrivateMessage incoming = row(9, false, false);
        assertEquals(7, sent.peerId(ME));
        assertEquals(7, incoming.peerId(ME));
        assertEquals(PEER, sent.peerName(ME));
        assertFalse(sent.belongsTo("alice@other.test"));
        List<PrivateMessage> threads = PrivateMessageViewModel.Companion.conversationPreviews(
                Arrays.asList(sent, incoming), ME);
        assertEquals(1, threads.size());
        assertEquals(10, threads.get(0).getId());
        assertFalse(threads.get(0).getRead());
        incoming.setRead(true);
        assertTrue(PrivateMessageViewModel.Companion.conversationPreviews(Arrays.asList(sent, incoming), ME).get(0).getRead());
    }

    private static class Result<T> implements LemmyPrivateMessageAPI.Result<T> {
        final CompletableFuture<T> value = new CompletableFuture<>();
        public void success(T result) { value.complete(result); }
        public void failure() { value.completeExceptionally(new IllegalArgumentException("Invalid response")); }
        T get() throws Exception { return value.get(10, TimeUnit.SECONDS); }
    }

    @Test public void fetchSendAndReadUseTheOriginalAccountAndInstanceLocalPersonId() throws Exception {
        AtomicReference<Request> last = new AtomicReference<>();
        AtomicReference<String> json = new AtomicReference<>();
        okhttp3.Interceptor server = chain -> {
            last.set(chain.request());
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(MediaType.get("application/json"), json.get())).build();
        };
        // Inspect the request after the account interceptor has run.
        RetrofitHolder holder = new RetrofitHolder(new OkHttpClient());
        var scoped = holder.forAccount("https://home.test:8443/", "alice-token");
        OkHttpClient transport = ((OkHttpClient) scoped.callFactory()).newBuilder().addInterceptor(server).build();
        var api = new LemmyPrivateMessageAPI(ME, scoped.newBuilder().client(transport)
                .callbackExecutor(Runnable::run).build(), null);
        holder.setAccount("https://other.test/", "different-account");

        json.set("{\"person_view\":{\"person\":{\"id\":7}}}");
        Result<Integer> resolved = new Result<>();
        api.resolveRecipient("@bob@remote.test", resolved);
        assertEquals(Integer.valueOf(7), resolved.get());
        assertEquals(PEER, last.get().url().queryParameter("username"));
        assertEquals("home.test", last.get().url().host());
        assertEquals(8443, last.get().url().port());
        assertEquals("Bearer alice-token", last.get().header("Authorization"));

        String view = "{\"private_message\":{\"id\":19,\"creator_id\":1,\"recipient_id\":7,\"content\":\"hi\","
                + "\"deleted\":false,\"read\":false,\"published\":\"2026-01-01T00:00:00Z\",\"updated\":null},"
                + "\"creator\":{\"name\":\"alice\",\"actor_id\":\"https://home.test/u/alice\"},"
                + "\"recipient\":{\"name\":\"bob\",\"actor_id\":\"https://remote.test/u/bob\"}}";
        json.set("{\"private_message_view\":" + view + "}");
        Result<PrivateMessage> sent = new Result<>();
        api.send(resolved.get(), "hi", sent);
        assertEquals(PEER, sent.get().peerName(ME));
        assertNull(sent.get().getUpdated());
        Buffer bytes = new Buffer();
        last.get().body().writeTo(bytes);
        JSONObject body = new JSONObject(bytes.readUtf8());
        assertEquals(7, body.getInt("recipient_id"));
        assertFalse(body.has("auth"));

        json.set("{\"private_messages\":[" + view + "]}");
        Result<List<PrivateMessage>> history = new Result<>();
        api.fetch(2, 7, false, history);
        assertEquals(19, history.get().get(0).getId());
        assertEquals("2", last.get().url().queryParameter("page"));
        assertEquals("7", last.get().url().queryParameter("creator_id"));
        assertNull(last.get().url().queryParameter("auth"));

        json.set("{\"private_message_view\":{\"private_message\":{\"read\":true}}}");
        Result<Boolean> read = new Result<>();
        api.markRead(12, read);
        assertTrue(read.get());
        assertEquals("/api/v3/private_message/mark_as_read", last.get().url().encodedPath());
        last.get().body().writeTo(bytes);
        assertEquals(12, new JSONObject(bytes.readUtf8()).getInt("private_message_id"));

        json.set("{\"private_message_report_view\":{\"private_message_report\":{\"private_message_id\":12}}}");
        Result<Boolean> report = new Result<>();
        api.report(12, "Unwanted message", report);
        assertTrue(report.get());
        assertEquals("/api/v3/private_message/report", last.get().url().encodedPath());
        last.get().body().writeTo(bytes);
        JSONObject reportForm = new JSONObject(bytes.readUtf8());
        assertEquals(12, reportForm.getInt("private_message_id"));
        assertEquals("Unwanted message", reportForm.getString("reason"));
        assertFalse(reportForm.has("auth"));

        json.set("{\"person_view\":{\"person\":{\"id\":7}},\"blocked\":true}");
        Result<Boolean> block = new Result<>();
        api.block(7, block);
        assertTrue(block.get());
        assertEquals("/api/v3/user/block", last.get().url().encodedPath());
        last.get().body().writeTo(bytes);
        JSONObject blockForm = new JSONObject(bytes.readUtf8());
        assertEquals(7, blockForm.getInt("person_id"));
        assertTrue(blockForm.getBoolean("block"));
        assertFalse(blockForm.has("auth"));

        json.set("{\"unexpected\":true}");
        Result<List<PrivateMessage>> invalid = new Result<>();
        api.fetch(1, null, false, invalid);
        assertThrows(java.util.concurrent.ExecutionException.class, invalid::get);
    }
}
