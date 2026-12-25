package eu.toldi.infinityforlemmy.dto;

public class ReadMessageDTO {

    private int person_mention_id;
    private boolean read;
    private String auth;

    public ReadMessageDTO(int person_mention_id, boolean read, String auth) {
        this.person_mention_id = person_mention_id;
        this.read = read;
        this.auth = auth;
    }
}
