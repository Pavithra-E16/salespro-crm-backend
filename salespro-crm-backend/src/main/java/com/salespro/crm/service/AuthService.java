package com.salespro.crm.service;

import com.salespro.crm.dto.request.LoginRequest;
import com.salespro.crm.dto.response.LoginResponse;
import com.salespro.crm.dto.response.UserResponse;

/** Authentication use cases. */
public interface AuthService {

    /** Verifies the credentials and issues a JWT. */
    LoginResponse login(LoginRequest request);

    /** The user identified by the token on the current request. */
    UserResponse getCurrentUser();
}
