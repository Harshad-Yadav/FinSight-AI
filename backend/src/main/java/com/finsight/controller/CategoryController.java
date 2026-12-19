package com.finsight.controller;

import com.finsight.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {
    private final JdbcTemplate jdbc;
    public CategoryController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping List<CategoryView> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal){
        return jdbc.query("SELECT id,name,kind,is_system FROM categories WHERE user_id=? ORDER BY name",(rs,row)->new CategoryView(rs.getObject("id",UUID.class),rs.getString("name"),rs.getString("kind"),rs.getBoolean("is_system")),CurrentUser.id(principal));
    }
    public record CategoryView(UUID id,String name,String kind,boolean system){}
}
