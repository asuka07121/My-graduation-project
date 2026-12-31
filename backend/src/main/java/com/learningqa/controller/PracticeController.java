package com.learningqa.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.service.QuestionGenerator;
import com.learningqa.service.QuestionGenerator.Item;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.*;
import static com.learningqa.controller.AdminController.*;

@RestController
@RequestMapping("/api/study")
public class PracticeController {
    private final JdbcTemplate db;
    private final QuestionGenerator generator;
    private final ObjectMapper json;
    private final TransactionTemplate tx;

    PracticeController(JdbcTemplate db, QuestionGenerator generator, ObjectMapper json, TransactionTemplate tx) {
        this.db=db; this.generator=generator; this.json=json; this.tx=tx;
    }
    record Summary(String id,String title,String course,boolean retry,int requested,int total,Integer correct,String createdAt) {}
    record Attempt(Summary info,List<Item> items,Map<String,List<Integer>> responses) {}
    record Mistake(String title,String course,Item question,boolean mastered) {}
    record Mastery(boolean mastered) {}
    record Submission(Map<String,List<Integer>> answers) {}
    record PublicItem(String id,String type,String stem,List<String> options) {}

    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch(JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    private <T> T decode(String value,Class<T> type) {
        try { return json.readValue(value,type); }
        catch(JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    private Summary summary(java.sql.ResultSet r) throws java.sql.SQLException {
        return new Summary(r.getString("id"),r.getString("title"),r.getString("course_code"),
                r.getBoolean("retry"),r.getInt("requested"),r.getInt("total"),
                r.getObject("correct_count",Integer.class),r.getString("created_at"));
    }
    private Attempt read(long uid,String id,boolean lock) {
        return db.query("SELECT * FROM study_attempt WHERE id=? AND user_id=?"+(lock?" FOR UPDATE":""),(r,i)->{
            var raw=r.getString("responses");
            return new Attempt(summary(r),Arrays.asList(decode(r.getString("questions"),Item[].class)),
                    raw==null?null:decode(raw,Submission.class).answers());
        },id,uid).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"练习不存在"));
    }
    private Object view(Attempt attempt) {
        if(attempt.responses()!=null) return attempt;
        // 未交卷的接口不返回解析、答案和引文。
        return Map.of("info",attempt.info(),"items",attempt.items().stream()
                .map(q->new PublicItem(q.id(),q.type(),q.stem(),q.options())).toList());
    }
    private Object insert(long uid,String course,String title,boolean retry,int requested,List<Item> items) {
        String id=UUID.randomUUID().toString();
        db.update("""
            INSERT INTO study_attempt(id,user_id,course_code,title,retry,requested,questions,total)
            VALUES(?,?,?,?,?,?,?,?)
            """,id,uid,course,title,retry,requested,encode(items),items.size());
        return view(read(uid,id,false));
    }

    @PostMapping("/attempts")
    public Object generate(Principal user,@RequestBody QuestionGenerator.Request input) {
        long uid=Long.parseLong(user.getName());
        var paper=generator.generate(uid,input);
        // 模型调用在事务外，保存前锁定资料并核对生成时引用的片段仍属于此版本。
        return tx.execute(status->{
            found(!db.queryForList("SELECT id FROM learning_document WHERE id=? AND (user_id=? OR shared=TRUE) FOR UPDATE",
                    input.documentId(),uid).isEmpty());
            for(Item item:paper.items()) {
                var texts=db.queryForList("SELECT content FROM document_chunk WHERE id=? AND document_id=?",
                        String.class,item.chunkId(),input.documentId());
                if(texts.isEmpty()||!texts.get(0).contains(item.quote()))
                    throw new ResponseStatusException(HttpStatus.CONFLICT,"资料已变化，请重新生成");
            }
            return insert(uid,paper.course(),paper.filename(),false,input.count(),paper.items());
        });
    }

    @GetMapping("/attempts")
    public List<Summary> list(Principal user,@RequestParam(defaultValue="1") int page) {
        require(page>0 && page<1000000,"页码无效");
        return db.query("""
            SELECT id,title,course_code,retry,requested,total,correct_count,created_at
            FROM study_attempt WHERE user_id=? ORDER BY created_at DESC,id LIMIT 21 OFFSET ?
            """,(r,i)->summary(r),Long.parseLong(user.getName()),(page-1)*20);
    }
    @GetMapping("/attempts/{id}")
    public Object detail(Principal user,@PathVariable String id) {
        return view(read(Long.parseLong(user.getName()),id,false));
    }

    static boolean correct(Item question,List<Integer> answer) {
        require(answer!=null && answer.size()<=question.options().size() && new HashSet<>(answer).size()==answer.size()
                && answer.stream().allMatch(n->n!=null && n>0 && n<=question.options().size())
                && ("多选题".equals(question.type()) || answer.size()<=1),"选项无效");
        return answer.size()==question.answer().size() && answer.containsAll(question.answer());
    }

    @PostMapping("/attempts/{id}/submit")
    @Transactional
    public Attempt submit(Principal user,@PathVariable String id,@RequestBody Submission input) {
        long uid=Long.parseLong(user.getName());
        Attempt attempt=read(uid,id,true);
        if(attempt.responses()!=null) return attempt;
        var answers=input.answers();
        require(answers!=null && attempt.items().stream().map(Item::id).toList().containsAll(answers.keySet()),"题号无效");
        int count=0;
        for(Item q:attempt.items()) {
            if(correct(q,answers.getOrDefault(q.id(),List.of()))) { count++; continue; }
            int exists=db.update("""
                UPDATE study_mistake SET mastered=FALSE,updated_at=CURRENT_TIMESTAMP
                WHERE question_id=? AND user_id=?
                """,q.id(),uid);
            if(exists==0) db.update("""
                INSERT INTO study_mistake(question_id,user_id,course_code,title,snapshot) VALUES(?,?,?,?,?)
                """,q.id(),uid,attempt.info().course(),attempt.info().title(),encode(q));
        }
        db.update("""
            UPDATE study_attempt SET submitted_at=CURRENT_TIMESTAMP,responses=?,correct_count=? WHERE id=? AND user_id=?
            """,encode(input),count,id,uid);
        return read(uid,id,false);
    }

    @DeleteMapping("/attempts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(Principal user,@PathVariable String id) {
        found(db.update("DELETE FROM study_attempt WHERE user_id=? AND id=?",Long.parseLong(user.getName()),id)==1);
    }

    private Mistake mistake(java.sql.ResultSet r,int i) throws java.sql.SQLException {
        return new Mistake(r.getString("title"),r.getString("course_code"),
                decode(r.getString("snapshot"),Item.class),r.getBoolean("mastered"));
    }
    @GetMapping("/mistakes")
    public List<Mistake> mistakes(Principal user,@RequestParam(required=false) Boolean mastered,
                                  @RequestParam(defaultValue="1") int page) {
        require(page>0 && page<1000000,"页码无效");
        return db.query("""
            SELECT * FROM study_mistake WHERE user_id=? AND (? IS NULL OR mastered=?)
            ORDER BY updated_at DESC,question_id LIMIT 21 OFFSET ?
            """,this::mistake,Long.parseLong(user.getName()),mastered,mastered,(page-1)*20);
    }
    @PostMapping("/mistakes/{id}/retry")
    @Transactional
    public Object retry(Principal user,@PathVariable String id) {
        long uid=Long.parseLong(user.getName());
        var rows=db.query("SELECT * FROM study_mistake WHERE user_id=? AND question_id=? FOR UPDATE",this::mistake,uid,id);
        found(!rows.isEmpty());
        var m=rows.get(0);
        return insert(uid,m.course(),m.title(),true,1,List.of(m.question()));
    }
    @PatchMapping("/mistakes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void mark(Principal user,@PathVariable String id,@RequestBody Mastery input) {
        found(db.update("UPDATE study_mistake SET mastered=? WHERE user_id=? AND question_id=?",
                input.mastered(),Long.parseLong(user.getName()),id)==1);
    }
    @DeleteMapping("/mistakes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(Principal user,@PathVariable String id) {
        found(db.update("DELETE FROM study_mistake WHERE user_id=? AND question_id=?",Long.parseLong(user.getName()),id)==1);
    }
}
