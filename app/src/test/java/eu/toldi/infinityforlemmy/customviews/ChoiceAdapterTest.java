package eu.toldi.infinityforlemmy.customviews;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ChoiceAdapterTest {

    @Test
    public void choicesAreFoundByAnyPartOfThem() {
        List<String> instances = Arrays.asList("lemmy.world", "sh.itjust.works", "beehaw.org", "world.example");
        assertEquals(instances, ChoiceAdapter.find(instances, ""));
        assertEquals(Collections.singletonList("sh.itjust.works"), ChoiceAdapter.find(instances, "ITJUST "));
        assertEquals(Arrays.asList("world.example", "lemmy.world"), ChoiceAdapter.find(instances, "world"));
        assertEquals(Collections.emptyList(), ChoiceAdapter.find(instances, "https://lemmy.world"));
    }
}
