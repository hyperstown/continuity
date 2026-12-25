package eu.toldi.infinityforlemmy.dto;

public class ReadCommentDTO {

    private int comment_reply_id;
    private boolean read;
    private String auth;

    public ReadCommentDTO(int comment_reply_id, boolean read, String auth) {
        this.comment_reply_id = comment_reply_id;
        this.read = read;
        this.auth = auth;
    }
}
