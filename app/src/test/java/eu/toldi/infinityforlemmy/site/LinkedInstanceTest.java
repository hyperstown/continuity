package eu.toldi.infinityforlemmy.site;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class LinkedInstanceTest {
    private static final LinkedInstance TEA = new LinkedInstance(3, "tea.test", "lemmy 0.19.21", false);
    private static final LinkedInstance ART = new LinkedInstance(4, "art.test", null, false);
    private static final LinkedInstance LOUD = new LinkedInstance(5, "loud.test", "mastodon", true);

    @Test
    public void theInstancesAreInTheOrderOfTheirNames() {
        assertEquals(Arrays.asList(ART, LOUD, TEA), LinkedInstance.read("{\"federated_instances\": {"
                + "\"linked\": [{\"id\": 3, \"domain\": \"tea.test\", \"published\": \"2023-06-01T00:00:00Z\", \"software\": \"lemmy\","
                + " \"version\": \"0.19.21\"}, {\"id\": 4, \"domain\": \"art.test\", \"software\": null}],"
                + "\"allowed\": [{\"id\": 3, \"domain\": \"tea.test\"}],"
                + "\"blocked\": [{\"id\": 5, \"domain\": \"loud.test\", \"software\": \"mastodon\"}]}}"));
    }

    @Test
    public void anInstanceCanKeepToItself() {
        assertTrue(LinkedInstance.read("{}").isEmpty());
        assertTrue(LinkedInstance.read("{\"federated_instances\": null}").isEmpty());
    }

    @Test
    public void instancesAreFoundByAPartOfTheName() {
        List<LinkedInstance> all = Arrays.asList(ART, LOUD, TEA);
        assertEquals(Arrays.asList(ART, TEA), LinkedInstance.find(all, "", false));
        assertEquals(Collections.singletonList(TEA), LinkedInstance.find(all, " EA", false));
        assertEquals(Collections.singletonList(LOUD), LinkedInstance.find(all, "test", true));
    }
}
