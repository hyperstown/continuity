package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONObject;
import org.junit.Test;

public class JSONUtilsTest {
    @Test
    public void aFieldWithoutTextIsNotTheWordNull() throws Exception {
        JSONObject person = new JSONObject("{\"name\":\"ann\",\"avatar\":null,\"bio\":\"\"}");
        assertEquals("ann", JSONUtils.text(person, "name"));
        assertEquals("", JSONUtils.text(person, "avatar"));
        assertEquals("", JSONUtils.text(person, "banner"));
        assertEquals("nobody", JSONUtils.text(person, "avatar", "nobody"));
        assertEquals("nobody", JSONUtils.text(person, "bio", "nobody"));
        assertNull(JSONUtils.text(person, "avatar", null));
    }
}
