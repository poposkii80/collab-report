package com.collab.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@Entity
@Table(name = "sys_user")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 登录用户名 */
    @Column(nullable = false, unique = true)
    private String username;

    /** 密码（BCrypt 加密） */
    @JsonIgnore
    @Column(nullable = false)
    private String password;

    /** 姓名 */
    private String name;

    /** 角色：HQ 总公司 / BRANCH 分公司 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** 所属分公司（总公司用户为空） */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "company_id")
    private Company company;
}
