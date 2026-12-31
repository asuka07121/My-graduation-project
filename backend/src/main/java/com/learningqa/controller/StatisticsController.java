package com.learningqa.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api")
public class StatisticsController {
    private final JdbcTemplate db;
    StatisticsController(JdbcTemplate db) { this.db=db; }
    record Score(boolean retry,int sessions,long total,long correct) {}
    record Distribution(String code,int count,int mastered) {}
    record Day(String day,int questions,int items) {}

    @GetMapping("/study/stats")
    public Map<String,Object> mine(Principal user) {
        return summary(Long.parseLong(user.getName()),true);
    }
    @GetMapping("/admin/stats")
    public Map<String,Object> admin(@RequestParam(required=false) Long userId) {
        if(userId!=null) AdminController.found(db.queryForObject(
                "SELECT COUNT(*) FROM app_user WHERE id=? AND role_code='STUDENT'",Integer.class,userId)==1);
        return summary(userId,false);
    }

    private Map<String,Object> summary(Long uid,boolean personal) {
        Map<String,Object> out=new LinkedHashMap<>();
        String scope=uid==null?" WHERE 1=1 ":" WHERE user_id=? ";
        Object[] values=uid==null?new Object[0]:new Object[]{uid};
        if(uid==null) out.put("users",db.queryForObject("SELECT COUNT(*) FROM app_user",Long.class));
        out.put("documents",db.queryForObject("SELECT COUNT(*) FROM learning_document"+scope,Long.class,values));
        out.put("questions",db.queryForObject("SELECT COUNT(*) FROM qa_history"+scope,Long.class,values));
        out.put("scores",db.query("SELECT retry,COUNT(*),SUM(total),SUM(correct_count) FROM study_attempt"+
                scope+" AND submitted_at IS NOT NULL GROUP BY retry",
                (r,i)->new Score(r.getBoolean(1),r.getInt(2),r.getLong(3),r.getLong(4)),values));
        if(personal) out.put("mistakes",db.query("SELECT course_code,COUNT(*),SUM(CASE WHEN mastered THEN 1 ELSE 0 END)"+
                " FROM study_mistake WHERE user_id=? GROUP BY course_code",
                (r,i)->new Distribution(r.getString(1),r.getInt(2),r.getInt(3)),uid));
        if(personal || uid==null) {
            LocalDate start=LocalDate.now().minusDays(13);
            Map<String,Integer> qa=new HashMap<>(),items=new HashMap<>();
            var args=new ArrayList<>(Arrays.asList(values));
            args.add(java.sql.Date.valueOf(start));
            db.query("SELECT CAST(created_at AS DATE),COUNT(*) FROM qa_history"+scope+" AND created_at>=? GROUP BY 1",
                    r->{qa.put(r.getDate(1).toString(),r.getInt(2));},args.toArray());
            db.query("SELECT CAST(submitted_at AS DATE),SUM(total) FROM study_attempt"+scope+" AND submitted_at>=? GROUP BY 1",
                    r->{items.put(r.getDate(1).toString(),r.getInt(2));},args.toArray());
            out.put("trend",start.datesUntil(start.plusDays(14)).map(LocalDate::toString)
                    .map(d->new Day(d,qa.getOrDefault(d,0),items.getOrDefault(d,0))).toList());
        }
        return out;
    }
}
