package com.learningqa.controller;

import java.security.Principal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AdminController {
    private final JdbcTemplate db;
    AdminController(JdbcTemplate db) { this.db=db; }

    record Course(String code,String name) {}
    record CourseState(String code,String name,boolean enabled) {}
    record Change(String role,Boolean enabled) {}
    record Person(long id,String username,String role,boolean enabled,String createdAt) {}

    @GetMapping("/courses")
    public List<Course> active() {
        return db.query("SELECT code,name FROM study_course WHERE enabled=TRUE ORDER BY id",
                (r,i)->new Course(r.getString(1),r.getString(2)));
    }
    @GetMapping({"/admin/courses","/study/courses"})
    public List<CourseState> catalog() {
        return db.query("SELECT code,name,enabled FROM study_course ORDER BY id",
                (r,i)->new CourseState(r.getString(1),r.getString(2),r.getBoolean(3)));
    }

    static void require(boolean valid,String message) {
        if (!valid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message);
    }
    static void found(boolean present) {
        if (!present) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"记录不存在或无权访问");
    }
    private String name(CourseState c) {
        require(c.name()!=null && !c.name().isBlank() && c.name().length()<=50,"科目名称需为 1 至 50 个字符");
        return c.name().strip();
    }
    @PostMapping("/admin/courses")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void create(@RequestBody CourseState c) {
        require(c.code()!=null && c.code().matches("[A-Z][A-Z0-9_]{0,9}"),"代码需以大写字母开头，最多 10 位");
        db.update("INSERT INTO study_course(code,name,enabled) VALUES (?,?,?)",c.code(),name(c),c.enabled());
    }
    @PutMapping("/admin/courses/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable String code,@RequestBody CourseState c) {
        found(db.update("UPDATE study_course SET name=?,enabled=? WHERE code=?",name(c),c.enabled(),code)==1);
    }
    @DeleteMapping("/admin/courses/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@PathVariable String code) {
        found(!db.queryForList("SELECT id FROM study_course WHERE code=? FOR UPDATE",code).isEmpty());
        for (String table:List.of("learning_document","study_attempt","study_mistake","qa_topic")) {
            if (db.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE course_code=?",Integer.class,code)>0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"该科目已有关联记录，请改为停用");
        }
        db.update("DELETE FROM study_course WHERE code=?",code);
    }

    @GetMapping("/admin/users")
    public Map<String,Object> users(@RequestParam(defaultValue="") String q,
                                    @RequestParam(defaultValue="1") int page) {
        require(page>0 && page<=1000000 && q.length()<=64,"搜索词或页码无效");
        String filter = " FROM app_user WHERE LOCATE(?,username)>0";
        String keyword = q.strip().toLowerCase(Locale.ROOT);
        var rows=db.query("SELECT id,username,role_code,enabled,created_at"+filter+" ORDER BY id DESC LIMIT 10 OFFSET ?",
                (r,i)->new Person(r.getLong(1),r.getString(2),r.getString(3),r.getBoolean(4),r.getString(5)),
                keyword,(page-1)*10);
        return Map.of("items",rows,"total",db.queryForObject("SELECT COUNT(*)"+filter,Long.class,keyword));
    }

    @PatchMapping("/admin/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void change(Principal caller,@PathVariable long id,@RequestBody Change c) {
        long actor=Long.parseLong(caller.getName());
        require(actor!=id,"不能修改自己的角色或状态");
        require((c.role()==null)!=(c.enabled()==null),"每次只修改角色或状态中的一项");
        require(c.role()==null || Set.of("ADMIN","STUDENT").contains(c.role()),"角色无效");
        // 所有管理操作按同一顺序加锁。排队期间发起人也可能刚被撤权。
        List<Long> admins=db.queryForList("""
            SELECT id FROM app_user WHERE role_code='ADMIN' AND enabled=TRUE ORDER BY id FOR UPDATE
            """,Long.class);
        if (!admins.contains(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"管理权限已变更");
        if (admins.contains(id) && admins.size()==1) throw new ResponseStatusException(HttpStatus.CONFLICT,"至少保留一个管理员");
        found(db.update("""
            UPDATE app_user SET role_code=COALESCE(?,role_code),enabled=COALESCE(?,enabled),
            auth_version=auth_version+1 WHERE id=?
            """,c.role(),c.enabled(),id)==1);
    }
}
