package com.learningqa.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.time.LocalDate;
import java.util.*;

import static com.learningqa.controller.AdminController.*;

@RestController
@RequestMapping("/api")
public class OperationsController {
    private final JdbcTemplate db;
    private final TopicService topics;
    private final RagService rag;
    private final ObjectMapper json;
    public OperationsController(JdbcTemplate db,TopicService topics,RagService rag,ObjectMapper json) {
        this.db=db; this.topics=topics; this.rag=rag; this.json=json;
    }
    record Vote(int rating,String reason) {}
    record Report(String label) {}
    record Action(String state,long revision) {}
    record Check(long documentId,long revision) {}
    private static final Set<String> REASONS=Set.of("回答错误","回答不完整","没有理解问题","引用不准确","资料缺少相关知识","其他");

    @PutMapping("/study/answers/{id}/rating")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rate(Principal caller,@PathVariable long id,@RequestBody Vote vote) {
        require(vote.rating()>=-1 && vote.rating()<=1,"评价无效");
        String reason=vote.rating()==-1?vote.reason():null;
        require(reason==null || REASONS.contains(reason),"请选择有效的评价原因");
        found(db.update("""
            UPDATE qa_event SET rating=?,reason=? WHERE history_id=?
            AND EXISTS(SELECT id FROM qa_history WHERE id=? AND user_id=?)
            """,vote.rating(),reason,id,id,Long.parseLong(caller.getName()))==1);
    }

    // 个人资料只允许主动反馈自行填写的知识点。禁止从私有快照复制问题或原文到后台。
    @PostMapping("/study/answers/{id}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void report(Principal caller,@PathVariable long id,@RequestBody Report report) {
        var rows=db.queryForList("""
            SELECT e.course_code FROM qa_event e JOIN qa_history h ON e.history_id=h.id
            WHERE h.user_id=? AND e.history_id=? AND e.topic_id IS NULL
            AND e.insufficient=TRUE AND e.course_code IS NOT NULL FOR UPDATE
            """,String.class,Long.parseLong(caller.getName()),id);
        found(!rows.isEmpty());
        long topic=topics.group(rows.get(0),topics.voluntary(report.label()),true);
        found(db.update("UPDATE qa_event SET topic_id=? WHERE history_id=? AND topic_id IS NULL",topic,id)==1);
    }

    record Count(String label,long amount) {}
    record Hot(String course,String label,long amount) {}
    record Day(String date,long questions,long rated,long positive) {}
    record Gap(long id,String course,String label,String state,long revision,long amount,String updatedAt,String verification) {}

    @GetMapping("/admin/insights")
    public Map<String,Object> summary() {
        var result=new LinkedHashMap<String,Object>();
        LocalDate today=LocalDate.now();
        var start=today.minusDays(29);
        result.put("newUsers",db.queryForObject("SELECT COUNT(*) FROM app_user WHERE created_at>=?",Long.class,java.sql.Date.valueOf(today)));
        db.query("""
            SELECT COUNT(*),COUNT(CASE WHEN rating<>0 THEN 1 END),COUNT(CASE WHEN rating=1 THEN 1 END),
                   COUNT(CASE WHEN insufficient=TRUE THEN 1 END)
            FROM qa_event
            """,r->{result.put("total",r.getLong(1));result.put("rated",r.getLong(2));
            result.put("positive",r.getLong(3));result.put("insufficient",r.getLong(4));});
        var days=new HashMap<String,Day>();
        db.query("""
            SELECT CAST(created_at AS DATE),COUNT(*),COUNT(CASE WHEN rating<>0 THEN 1 END),
                   COUNT(CASE WHEN rating=1 THEN 1 END)
            FROM qa_event WHERE created_at>=? GROUP BY 1
            """,r->{String date=r.getDate(1).toString(); days.put(date,new Day(date,r.getLong(2),r.getLong(3),r.getLong(4)));},
            java.sql.Date.valueOf(start));
        result.put("days",start.datesUntil(today.plusDays(1)).map(d->days.getOrDefault(d.toString(),new Day(d.toString(),0,0,0))).toList());
        result.put("courses",db.query("""
            SELECT COALESCE(course_code,'未分类'),COUNT(*) FROM qa_event GROUP BY 1 ORDER BY 2 DESC
            """,(r,i)->new Count(r.getString(1),r.getLong(2))));
        result.put("reasons",db.query("""
            SELECT COALESCE(reason,'未选择'),COUNT(*) FROM qa_event WHERE rating=-1 GROUP BY 1 ORDER BY 2 DESC
            """,(r,i)->new Count(r.getString(1),r.getLong(2))));
        result.put("hot",db.query("""
            SELECT t.course_code,t.label,COUNT(*) FROM qa_event e JOIN qa_topic t ON e.topic_id=t.id
            WHERE e.public_source=TRUE GROUP BY t.id,t.course_code,t.label ORDER BY 3 DESC,t.id DESC LIMIT 10
            """,(r,i)->new Hot(r.getString(1),r.getString(2),r.getLong(3))));
        result.put("states",db.query("SELECT state,COUNT(*) FROM qa_topic WHERE state<>'NONE' GROUP BY state",
            (r,i)->new Count(r.getString(1),r.getLong(2))));
        return result;
    }

    @GetMapping("/admin/gaps")
    public List<Gap> gaps(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="") String state) {
        require(page>0 && page<=100000 && Set.of("","OPEN","WORKING","VERIFIED","DONE","DISMISSED").contains(state),"筛选参数无效");
        return db.query("""
            SELECT t.*,(SELECT COUNT(*) FROM qa_event e WHERE e.topic_id=t.id AND e.insufficient=TRUE) AS amount
            FROM qa_topic t WHERE state<>'NONE' AND (?='' OR state=?)
            ORDER BY t.updated_at DESC,t.id DESC LIMIT 21 OFFSET ?
            """,(r,i)->new Gap(r.getLong("id"),r.getString("course_code"),r.getString("label"),
                r.getString("state"),r.getLong("revision"),r.getLong("amount"),r.getString("updated_at"),r.getString("verification")),
                state,state,(page-1)*20);
    }

    @PatchMapping("/admin/gaps/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@PathVariable long id,@RequestBody Action action) {
        String state=action.state();
        require(state!=null && Set.of("WORKING","DONE","DISMISSED","OPEN").contains(state),"未知状态");
        String previous=switch(state) {
            case "WORKING" -> "('OPEN','VERIFIED')";
            case "DONE" -> "('VERIFIED')";
            case "DISMISSED" -> "('OPEN','WORKING')";
            default -> "('DONE','DISMISSED','WORKING')";
        };
        changed(db.update("""
            UPDATE qa_topic SET state=?,revision=revision+1,updated_at=CURRENT_TIMESTAMP,
            solution_document=CASE WHEN ?='DONE' THEN solution_document ELSE NULL END,
            verification=CASE WHEN ?='DONE' THEN verification ELSE NULL END
            WHERE id=? AND revision=? AND state IN
            """+previous+(state.equals("DONE")?" AND solution_document IS NOT NULL":""),state,state,state,id,action.revision()));
    }

    private static void changed(int n) {
        if(n!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"状态已改变或操作不适用，请刷新后重试");
    }
    @PostMapping("/admin/gaps/{id}/verify")
    public RagService.Answer verify(@PathVariable long id,@RequestBody Check check) throws JsonProcessingException {
        var rows=db.queryForList("""
            SELECT t.label,d.original_name,d.user_id FROM qa_topic t
            JOIN learning_document d ON d.course_code=t.course_code
            WHERE t.id=? AND t.revision=? AND t.state='WORKING' AND d.id=? AND d.shared=TRUE AND d.status='READY'
            """,id,check.revision(),check.documentId());
        require(!rows.isEmpty(),"请选择本科目已就绪的公共资料，并确认问题正在处理中");
        var row=rows.get(0);
        var answer=rag.ask(((Number)row.get("user_id")).longValue(),check.documentId(),row.get("label").toString(),5);
        if(answer.citations().isEmpty())
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"新资料仍缺少回答依据，请继续补充");
        String proof=json.writeValueAsString(Map.of("document",row.get("original_name"),"result",answer));
        changed(db.update("""
            UPDATE qa_topic SET state='VERIFIED',verification=?,solution_document=?,revision=revision+1,updated_at=CURRENT_TIMESTAMP
            WHERE id=? AND revision=? AND state='WORKING'
            AND EXISTS (SELECT id FROM learning_document WHERE id=? AND shared=TRUE AND status='READY')
            """,proof,check.documentId(),id,check.revision(),check.documentId()));
        return answer;
    }
}
