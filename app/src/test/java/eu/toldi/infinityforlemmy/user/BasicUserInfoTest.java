package eu.toldi.infinityforlemmy.user;

import static org.junit.Assert.assertEquals;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.TimeZone;

public class BasicUserInfoTest {
    private static String dayOfJoining(String published, String zone) throws JSONException {
        TimeZone before = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        try {
            return BasicUserInfo.read(new JSONObject().put("id", 1).put("name", "tea").put("actor_id", "https://lemmy.test/u/tea")
                    .putOpt("published", published)).getJoined();
        } finally {
            TimeZone.setDefault(before);
        }
    }

    @Test
    public void theDayOfJoiningIsTheOneWhereTheUserIs() throws JSONException {
        assertEquals("2023-06-30", dayOfJoining("2023-07-01T05:30:00.123456Z", "America/Los_Angeles"));
        assertEquals("2023-07-01", dayOfJoining("2023-06-30T22:30:00.123456Z", "Europe/Warsaw"));
        assertEquals("2023-06-30", dayOfJoining("2023-06-30T21:30:00Z", "Europe/Warsaw"));
        // Lemmy 0.18 leaves out that its times are in UTC.
        assertEquals("2023-07-01", dayOfJoining("2023-06-30T22:30:00.123456", "Europe/Warsaw"));
    }

    @Test
    public void theDayOfJoiningCanBeMissing() throws JSONException {
        assertEquals("", dayOfJoining(null, "Europe/Warsaw"));
        assertEquals("", dayOfJoining("?", "Europe/Warsaw"));
    }
}
