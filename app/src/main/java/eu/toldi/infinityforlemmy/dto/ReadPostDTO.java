package eu.toldi.infinityforlemmy.dto;

import java.util.List;

public class ReadPostDTO {

    /** The only post that instances older than Lemmy 0.19 know about. */
    private final int post_id;
    private final List<Integer> post_ids;
    private final boolean read;
    private final String auth;

    /** @param post_ids at least one */
    public ReadPostDTO(List<Integer> post_ids, boolean read, String auth) {
        this.post_id = post_ids.get(0);
        this.post_ids = post_ids;
        this.read = read;
        this.auth = auth;
    }
}
