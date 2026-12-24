package eu.toldi.infinityforlemmy.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.json.JSONException;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectOutputStream;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import eu.toldi.infinityforlemmy.utils.FakePreferences;

public class SettingsFileTest {

    private static Map<String, Object> settings() {
        Map<String, Object> settings = new HashMap<>();
        settings.put("theme", "2");
        settings.put("empty", "");
        settings.put("tabs", 3);
        settings.put("time", 1_734_900_000_123L);
        settings.put("speed", 1.35f);
        settings.put("nsfw", true);
        settings.put("hidden", new HashSet<>(Arrays.asList("12", "7")));
        return settings;
    }

    private static InputStream javaObject(Object object) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(object);
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }

    @Test
    public void everyKindOfSettingSurvives() throws Exception {
        Map<String, Object> read = SettingsFile.read(SettingsFile.write(settings()));
        assertEquals(settings(), read);

        FakePreferences preferences = new FakePreferences();
        preferences.values.put("other", "stays");
        SettingsFile.apply(read, preferences);
        Map<String, Object> expected = settings();
        expected.put("other", "stays");
        assertEquals(expected, preferences.values);
    }

    @Test
    public void backupsOfEternityCanBeRead() throws Exception {
        assertEquals(settings(), SettingsFile.readObject(javaObject(settings())));
    }

    @Test
    public void aBackupCannotCreateOtherObjects() throws Exception {
        for (Object foreign : new Object[]{new Date(), new File("/"), new Object[0]}) {
            Map<String, Object> settings = settings();
            settings.put("foreign", foreign);
            assertThrows(IOException.class, () -> SettingsFile.readObject(javaObject(settings)));
            assertThrows(IOException.class, () -> SettingsFile.readObject(javaObject(foreign)));
        }
        assertThrows(IOException.class, () -> SettingsFile.readObject(javaObject("no settings")));
        assertThrows(IOException.class, () -> SettingsFile.readObject(new ByteArrayInputStream(new byte[]{1, 2, 3})));
    }

    @Test
    public void damagedFilesAreRefused() {
        for (String damaged : new String[]{"", "[]", "{\"theme\": 2}", "{\"theme\": {\"date\": 2}}", "{\"tabs\": {\"int\": \"three\"}}"}) {
            assertThrows(damaged, JSONException.class, () -> SettingsFile.read(damaged));
        }
    }
}
