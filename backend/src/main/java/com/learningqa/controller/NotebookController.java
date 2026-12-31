package com.learningqa.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;
import static com.learningqa.controller.AdminController.*;

@RestController
@RequestMapping("/api/study")
public class NotebookController {
    private final JdbcTemplate db;
    NotebookController(JdbcTemplate db) { this.db=db; }
    record Folder(long id,String name) {}
    record Entry(long id,String kind,Long folderId,String title,String body,String snapshot,String updatedAt) {}

    @GetMapping("/folders")
    public List<Folder> folders(Principal user) {
        return db.query("SELECT id,name FROM study_folder WHERE user_id=? ORDER BY id",
                (r,i)->new Folder(r.getLong(1),r.getString(2)), Long.parseLong(user.getName()));
    }

    @PostMapping("/folders")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void folder(Principal user,@RequestBody Folder input) {
        require(input.name()!=null && !input.name().isBlank() && input.name().length()<=50,"请输入 1 至 50 字的收藏夹名称");
        long uid=Long.parseLong(user.getName());
        if(input.id()==0) db.update("INSERT INTO study_folder(user_id,name) VALUES(?,?)",uid,input.name().strip());
        else found(db.update("UPDATE study_folder SET name=? WHERE user_id=? AND id=?",input.name().strip(),uid,input.id())==1);
    }

    @DeleteMapping("/folders/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFolder(Principal user,@PathVariable long id) {
        found(db.update("DELETE FROM study_folder WHERE user_id=? AND id=?",Long.parseLong(user.getName()),id)==1);
    }

    @GetMapping("/entries")
    public List<Entry> list(Principal user,@RequestParam String kind,@RequestParam(defaultValue="") String q,
                             @RequestParam(required=false) Long folderId,@RequestParam(defaultValue="1") int page) {
        require(q.length()<=200 && page>0 && page<1000000,"查询参数无效");
        return db.query("""
                SELECT * FROM study_entry WHERE user_id=? AND kind=?
                AND LOCATE(LOWER(?),LOWER(CONCAT(title,' ',body,' ',snapshot)))>0
                AND (? IS NULL OR COALESCE(folder_id,0)=?)
                ORDER BY updated_at DESC,id DESC LIMIT 21 OFFSET ?
                """,(r,i)->new Entry(r.getLong("id"),r.getString("kind"),r.getObject("folder_id",Long.class),
                r.getString("title"),r.getString("body"),r.getString("snapshot"),r.getString("updated_at")),
                Long.parseLong(user.getName()),kind,q.strip(),folderId,folderId,(page-1)*20);
    }

    // 收藏保存当前所见的文字副本，不根据客户端给定的文档 ID 跨表取内容。
    @PostMapping("/entries")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(Principal user,@RequestBody Entry input) {
        long uid=Long.parseLong(user.getName());
        require("NOTE".equals(input.kind()) || "STAR".equals(input.kind()),"类型无效");
        require(input.title()!=null && !input.title().isBlank() && input.title().length()<=200,"标题限 1 至 200 字");
        require(input.body()!=null && !input.body().isBlank() && input.body().length()<=15000,"正文限 1 至 15000 字");
        require(input.snapshot()!=null && input.snapshot().length()<=30000,"摘录内容过长");
        if(input.folderId()!=null) {
            require("STAR".equals(input.kind()),"笔记不使用收藏夹");
            found(!db.queryForList("SELECT id FROM study_folder WHERE user_id=? AND id=? FOR UPDATE",uid,input.folderId()).isEmpty());
        }
        if(input.id()==0) {
            db.update("INSERT INTO study_entry(user_id,kind,folder_id,title,body,snapshot) VALUES(?,?,?,?,?,?)",
                    uid,input.kind(),input.folderId(),input.title().strip(),input.body(),input.snapshot());
        } else {
            found(db.update("""
                    UPDATE study_entry SET title=?,body=?,folder_id=?,updated_at=CURRENT_TIMESTAMP
                    WHERE user_id=? AND id=? AND kind=?
                    """,input.title().strip(),input.body(),input.folderId(),uid,input.id(),input.kind())==1);
        }
    }

    @DeleteMapping("/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal user,@PathVariable long id) {
        found(db.update("DELETE FROM study_entry WHERE user_id=? AND id=?",Long.parseLong(user.getName()),id)==1);
    }
}
