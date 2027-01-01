package cn.anjia.guard.service;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Reminders {

  @Autowired
  Store db;

  @Autowired
  Alerts alerts;

  @Autowired
  Photos photos;

  static final ZoneId CN = ZoneId.of("Asia/Shanghai");

  // 游标与任务唯一键共同保证跨日补偿，过期任务不发补服指令。
  void generate(Row p) {
    if (p.s("nextDay").isBlank()) return;
    LocalDate day = LocalDate.parse(p.s("nextDay")),
      today = LocalDate.now(CN);
    LocalDate end = p.s("endDay").isEmpty() ? LocalDate.MAX : LocalDate.parse(p.s("endDay"));
    int batch = 0;
    while (!day.isAfter(today) && !day.isAfter(end) && batch++ < 31) {
      var due = day.atTime(LocalTime.parse(p.s("localTime"))).minusHours(8);
      if (!due.isBefore(LocalDateTime.ofInstant(Instant.parse(p.s("createdAt")), ZoneOffset.UTC))) db.run(
        "insert into med_task(plan_id,day_local,due_at,status) values(?,?,?,'PENDING') on duplicate key update id=id",
        p.id(),
        day,
        due
      );
      day = day.plusDays(1);
    }
    db.run("update med_plan set next_day=? where id=?", day.isAfter(end) ? null : day, p.id());
  }

  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 30000, initialDelay = 3000)
  @Transactional
  public void scan() {
    db.run(
      "update care_link set status='EXPIRED',version=version+1 where status='INVITED' and expires_at<=now()"
    );
    db.run("delete from auth_session where expires_at<now()-interval 1 day");
    photos.expire();
    for (Row p : db.list(
      "select * from med_plan where enabled=1 and next_day<=date(now()+interval 8 hour) limit 100 for update"
    ))
      generate(p);
    for (Row t : db.list(
      "select t.*,p.elder_id,t.due_at<=now()-interval 2 hour missed from med_task t join med_plan p on p.id=t.plan_id where (t.status='PENDING' and t.due_at<=now()) or (t.status='NOTIFIED' and t.due_at<=now()-interval 2 hour) limit 200 for update"
    )) {
      boolean missed = t.yes("missed");
      db.run(
        "update med_task set status=?,version=version+1 where id=?",
        missed ? "MISSED" : "NOTIFIED",
        t.id()
      );
      long e = t.n("elderId");
      String title = missed ? "用药尚未确认，请核实" : "用药计划到时，请查看";
      String key = "dose:" + t.id() + missed;
      db.msg(db.one("select owner_id from elder where id=?", e).n("ownerId"), "DOSE", t.id(), title, key);
      for (Row u : db.carers(e)) if (u.is("kind", "FAMILY")) db.msg(u.id(), "DOSE", t.id(), title, key);
    }
    for (Row v : db.list(
      "select * from visit where status='PLANNED' and scheduled_at<now()-interval 30 minute"
    )) {
      String k = "visit:" + v.id() + ":" + v.n("version");
      db.msg(v.n("workerId"), "VISIT", v.id(), "探访已逾期", k);
      db.admins("VISIT", v.id(), "有探访待跟进", k);
    }
    for (Row a : db.list(
      "select * from alert where (status='PENDING' and round_due_at<now(3)) or (status in ('PENDING','PROCESSING') and resolve_due_at<now(3)) or (status='RESOLVED' and resolved_at<=now()-interval 1 day) for update"
    )) {
      String k = "late:" + a.id() + ":" + a.n("roundNo") + ":" + System.currentTimeMillis() / 600000;
      if (!a.is("status", "RESOLVED")) {
        db.run("update alert set overdue_at=now(3) where id=? and overdue_at is null", a.id());
        alerts.push(a, "告警超时，请跟进", k);
      }
      db.admins("ALERT", a.id(), a.is("status", "RESOLVED") ? "告警需复核" : "告警超时，请跟进", k);
    }
  }
}
