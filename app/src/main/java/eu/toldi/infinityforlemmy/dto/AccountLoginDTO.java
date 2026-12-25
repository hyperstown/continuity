package eu.toldi.infinityforlemmy.dto;

public class AccountLoginDTO {
    private String username_or_email;
    private String password;
    private String totp_2fa_token;

    public AccountLoginDTO(String username_or_email, String password, String totp_2fa_token) {
        this.username_or_email = username_or_email;
        this.password = password;
        this.totp_2fa_token = totp_2fa_token;
    }
}
