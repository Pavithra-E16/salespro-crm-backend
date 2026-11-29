package com.salespro.crm.dto.response;

/**
 * What a successful login returns.
 *
 * tokenType and expiresIn are included so the React app can build the
 * Authorization header and know when to ask the user to log in again,
 * without having to decode the token itself.
 */
public record LoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        UserResponse user
) {

    public static LoginResponse of(String token, long expiresInMs, UserResponse user) {
        return new LoginResponse(token, "Bearer", expiresInMs, user);
    }
}
