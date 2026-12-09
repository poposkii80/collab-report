package com.collab.dto;

import com.collab.entity.Company;
import com.collab.entity.User;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginResponse {
    private String token;
    private Long id;
    private String username;
    private String name;
    private String role;
    private Company company;

    public static LoginResponse of(User user, String token) {
        LoginResponse r = new LoginResponse();
        r.token = token;
        r.id = user.getId();
        r.username = user.getUsername();
        r.name = user.getName();
        r.role = user.getRole().name();
        r.company = user.getCompany();
        return r;
    }
}
