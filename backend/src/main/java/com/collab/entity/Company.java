package com.collab.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@Entity
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 分公司名称 */
    @Column(nullable = false, unique = true)
    private String name;

    /** 分公司编码 */
    @Column(unique = true)
    private String code;

    private String remark;
}
