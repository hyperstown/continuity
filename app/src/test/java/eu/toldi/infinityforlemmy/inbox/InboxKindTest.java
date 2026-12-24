package eu.toldi.infinityforlemmy.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import retrofit2.Call;

public class InboxKindTest {
    private static final String ALICE = "alice@home.test";
    private static final String BOB = "bob@other.test";

    private final List<Request> requests = new ArrayList<>();
    private final LemmyAPI api = new RetrofitHolder(new OkHttpClient.Builder().addInterceptor(chain -> {
        requests.add(chain.request());
        return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ResponseBody.create(MediaType.get("application/json"), "{}")).build();
    }).build()).forAccount("https://home.test/", "token").create(LemmyAPI.class);

    private static String comment(String path) {
        return "\"comment\":{\"id\":9,\"content\":\"Hi\",\"published\":\"2023-06-01T10:00:00Z\",\"path\":\"" + path + "\","
                + "\"ap_id\":\"https://other.test/comment/9\"},"
                + "\"creator\":{\"id\":7,\"name\":\"bob\",\"actor_id\":\"https://other.test/u/bob\"},"
                + "\"post\":{\"id\":5,\"name\":\"Tea\",\"creator_id\":1},"
                + "\"community\":{\"id\":3,\"name\":\"tea\",\"actor_id\":\"https://home.test/c/tea\"},"
                + "\"counts\":{\"upvotes\":3,\"downvotes\":1,\"child_count\":2}";
    }

    private static InboxItem.Notice readReply(String path) throws Exception {
        InboxKind.Page page = InboxKind.REPLY.read("{\"replies\":[{\"comment_reply\":{\"id\":70,\"read\":false,"
                + "\"published\":\"2023-06-01T11:00:00Z\"}," + comment(path) + "}]}", ALICE);
        assertFalse(page.getHasMore());
        assertEquals(1, page.getItems().size());
        return (InboxItem.Notice) page.getItems().get(0);
    }

    @Test
    public void readsReplies() throws Exception {
        InboxItem.Notice reply = readReply("0.4.9");
        assertEquals(70, reply.getId());
        assertEquals(9, reply.getComment().getId());
        // It can come later than the comment was written.
        assertEquals(1685617200000L, reply.getTime());
        assertFalse(reply.isRead());
        assertEquals(R.string.inbox_reply_to_comment, reply.getReason());
        assertEquals(R.string.inbox_reply_to_post, readReply("0.9").getReason());
    }

    @Test
    public void readsMentions() throws Exception {
        InboxItem.Notice mention = (InboxItem.Notice) InboxKind.MENTION.read("{\"mentions\":[{\"person_mention\":{\"id\":80,"
                + "\"read\":true,\"published\":\"2023-06-01T11:00:00Z\"}," + comment("0.9") + "}]}", ALICE).getItems().get(0);
        assertEquals(80, mention.getId());
        assertTrue(mention.isRead());
        assertEquals(R.string.inbox_mention, mention.getReason());
    }

    @Test
    public void leavesOutWhatTheUserHasSent() throws Exception {
        String answer = "{\"private_messages\":[" + PrivateMessageTest.view("") + "]}";
        assertEquals(Collections.emptyList(), InboxKind.MESSAGE.read(answer, ALICE).getItems());
        InboxItem.Message message = (InboxItem.Message) InboxKind.MESSAGE.read(answer, BOB).getItems().get(0);
        assertEquals(19, message.getId());
        assertEquals("hi", message.getMessage().getText());
        assertTrue(message.isRead());
    }

    @Test
    public void knowsThatAFullPageIsNotTheLast() throws Exception {
        String views = String.join(",", Collections.nCopies(InboxKind.PAGE_SIZE, PrivateMessageTest.view("")));
        InboxKind.Page page = InboxKind.MESSAGE.read("{\"private_messages\":[" + views + "]}", ALICE);
        assertEquals(0, page.getItems().size());
        assertTrue(page.getHasMore());
    }

    private Request send(Call<String> call) throws Exception {
        assertEquals("{}", call.execute().body());
        return requests.get(requests.size() - 1);
    }

    @Test
    public void asksForTheListOfItsKind() throws Exception {
        String[] paths = {"/api/v3/user/replies", "/api/v3/user/mention", "/api/v3/private_message/list"};
        for (InboxKind kind : InboxKind.values()) {
            Request request = send(kind.request(api, 2, true, "token"));
            assertEquals(paths[kind.ordinal()], request.url().encodedPath());
            assertEquals("2", request.url().queryParameter("page"));
            assertEquals("25", request.url().queryParameter("limit"));
            assertEquals("true", request.url().queryParameter("unread_only"));
            assertEquals(kind == InboxKind.MESSAGE ? null : "New", request.url().queryParameter("sort"));
            assertEquals("token", request.url().queryParameter("auth"));
        }
    }

    @Test
    public void marksWhatWasRead() throws Exception {
        String[] paths = {"/api/v3/comment/mark_as_read", "/api/v3/user/mention/mark_as_read", "/api/v3/private_message/mark_as_read"};
        String[] keys = {"comment_reply_id", "person_mention_id", "private_message_id"};
        for (InboxKind kind : InboxKind.values()) {
            Request request = send(kind.mark(api, 12, true, "token"));
            assertEquals("POST", request.method());
            assertEquals(paths[kind.ordinal()], request.url().encodedPath());
            Buffer body = new Buffer();
            request.body().writeTo(body);
            JSONObject form = new JSONObject(body.readUtf8());
            assertEquals(12, form.getInt(keys[kind.ordinal()]));
            assertTrue(form.getBoolean("read"));
        }
    }

    @Test
    public void addsUpTheUnreadThings() throws Exception {
        assertEquals(6, InboxCount.read("{\"replies\":1,\"mentions\":2,\"private_messages\":3}"));
    }
}
