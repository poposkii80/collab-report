package com.collab.config;

import com.collab.entity.Company;
import com.collab.entity.Role;
import com.collab.entity.User;
import com.collab.repository.CompanyRepository;
import com.collab.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 初始化种子数据：默认账号与示例分公司
 */
@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner initData(CompanyRepository companyRepository,
                               UserRepository userRepository,
                               PasswordEncoder passwordEncoder) {
        return args -> {
            // 分公司
            Company beijing = createCompany(companyRepository, "北京分公司", "BJ");
            Company shanghai = createCompany(companyRepository, "上海分公司", "SH");
            Company guangzhou = createCompany(companyRepository, "广州分公司", "GZ");

            // 总公司管理员
            if (!userRepository.existsByUsername("admin")) {
                User admin = new User();
                admin.setUsername("admin");
                admin.setPassword(passwordEncoder.encode("admin123"));
                admin.setName("总公司管理员");
                admin.setRole(Role.HQ);
                userRepository.save(admin);
            }

            // 分公司填报人员
            createBranchUser(userRepository, passwordEncoder, "bj01", "北京填报员A", beijing);
            createBranchUser(userRepository, passwordEncoder, "bj02", "北京填报员B", beijing);
            createBranchUser(userRepository, passwordEncoder, "sh01", "上海填报员A", shanghai);
            createBranchUser(userRepository, passwordEncoder, "gz01", "广州填报员A", guangzhou);
        };
    }

    private Company createCompany(CompanyRepository repo, String name, String code) {
        return repo.findAll().stream()
                .filter(c -> name.equals(c.getName()))
                .findFirst()
                .orElseGet(() -> {
                    Company c = new Company();
                    c.setName(name);
                    c.setCode(code);
                    return repo.save(c);
                });
    }

    private void createBranchUser(UserRepository repo, PasswordEncoder encoder,
                                  String username, String name, Company company) {
        if (!repo.existsByUsername(username)) {
            User u = new User();
            u.setUsername(username);
            u.setPassword(encoder.encode("123456"));
            u.setName(name);
            u.setRole(Role.BRANCH);
            u.setCompany(company);
            repo.save(u);
        }
    }
}
