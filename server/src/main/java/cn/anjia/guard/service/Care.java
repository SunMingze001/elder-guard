package cn.anjia.guard.service;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Care {

  @Autowired
  Store db;

  @Autowired
  Alerts alerts;

  @Autowired
  Reminders reminders;

  @Autowired
  ObjectMapper mapper;

  boolean outside(JsonNode range, double v) {
    return v < range.path("min").asDouble() || v > range.path("max").asDouble();
  }

  double positive(Input d, String field) {
    require(d.need(field).matches("[0-9]{1,5}(\\.[0-9]{1,2})?"), "请填写正确读数");
    double v = Double.parseDouble(d.s(field));
    require(v > 0, "读数应为正数");
    return v;
  }

  Object measure(Input d, long e) {
    String type = d.choice("metric", "BP", "GLUCOSE", "TEMP"),
      key = "health:" + d.uid + ":" + d.req(),
      digest = hash(d.payload());
    db.one("select id from elder where id=? for update", e);
    Row prior = db.find("select * from health_record where request_key=? for update", key);
    if (prior != null) {
      check(prior.n("elderId") == e && prior.is("payloadHash", digest));
      return prior;
    }
    double main = positive(d, "valueMain");
    boolean bp = type.equals("BP");
    Double aux = bp ? positive(d, "valueAux") : null;
    require(bp ? main > aux : d.s("valueAux").isBlank(), "请核对血压或单项读数");
    var time = d.time("measuredAt");
    require(!time.isAfter(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(1)), "测量日期不能在未来");
    long rule = db.rule().id();
    JsonNode settings = alerts.settings(rule);
    boolean abnormal =
      outside(settings.path(bp ? "bpMain" : type.equals("TEMP") ? "temp" : "glucose"), main) ||
      (bp && outside(settings.path("bpAux"), aux));
    Object alert = null;
    if (abnormal && settings.path("healthAlertEnabled").asBoolean()) alert = alerts
      .open(e, d.uid, "HEALTH", key, digest, "L3", "健康记录超出演示区间", null, false)
      .id();
    long id = db.add(
      "insert into health_record(elder_id,recorder_id,metric,value_main,value_aux,measured_at,abnormal,rule_id,alert_id,request_key,payload_hash) values(?,?,?,?,?,?,?,?,?,?,?)",
      e,
      d.uid,
      type,
      main,
      aux,
      time,
      abnormal,
      rule,
      alert,
      key,
      digest
    );
    return db.one("select * from health_record where id=?", id);
  }

  @Transactional
  public Object handle(String op, Input d, long id) {
    long u = d.uid;
    LocalDate today = LocalDate.now(Reminders.CN);
    if (List.of("rules", "stats", "configure").contains(op)) {
      allow(d.admin());
      if (op.equals("stats")) return stats(d);
      Row rule = db.rule();
      if (op.equals("configure")) {
        check(rule.n("revisionNo") == d.num("revisionNo"));
        JsonNode input = mapper.valueToTree(d.get("settings"));
        require(
          input.isObject() && input.size() == 8 && input.path("healthAlertEnabled").isBoolean(),
          "请核对规则字段"
        );
        int a = 0,
          b = 0;
        for (String k : List.of("L1", "L2", "L3")) {
          var j = input.path(k);
          int x = j.path("acceptMinutes").asInt(),
            y = j.path("resolveMinutes").asInt();
          require(
            j.size() == 2 &&
              j.path("acceptMinutes").isInt() &&
              j.path("resolveMinutes").isInt() &&
              x > a &&
              y > b &&
              y > x &&
              y <= 43200,
            "等级时限须依次递增"
          );
          a = x;
          b = y;
        }
        for (String k : List.of("bpMain", "bpAux", "temp", "glucose")) {
          var j = input.path(k);
          require(
            j.size() == 2 &&
              j.path("min").isNumber() &&
              j.path("max").isNumber() &&
              j.path("max").asDouble() > j.path("min").asDouble(),
            "阈值错误"
          );
        }
        db.run(
          "insert into rule_version(revision_no,settings,operator_id,reason) values(?,?,?,?)",
          rule.n("revisionNo") + 1,
          input.toString(),
          u,
          d.text("reason", 300)
        );
        rule = db.rule();
      }
      rule.put("settings", alerts.settings(rule.id()));
      return rule;
    }
    switch (op) {
      case "visits": {
        String filter = d.admin()
          ? "(status in ('UNASSIGNED','CANCELLED') or (status='PLANNED' and scheduled_at<now()-interval 30 minute))"
          : d.worker()
            ? "worker_id=" + u
            : "elder_id in (select id from elder where owner_id=" +
            u +
            " union select elder_id from care_link where user_id=" +
            u +
            " and status='ACTIVE')";
        return db.page(
          d,
          "select * from visit where " +
            filter +
            " and (?='' or elder_id=?) and (?='' or status=?) and (?='' or date(scheduled_at+interval 8 hour)=nullif(?,'')) order by scheduled_at desc",
          d.s("elderId"),
          d.s("elderId"),
          d.s("status"),
          d.s("status"),
          d.s("day"),
          d.s("day")
        );
      }
      case "visit": {
        allow(d.worker());
        long e = d.num("elderId");
        db.care(d, e);
        long v = db.add(
          "insert into visit(elder_id,worker_id,scheduled_at,status) values(?,?,?,'PLANNED')",
          e,
          u,
          d.time("scheduledAt")
        );
        return db.one("select * from visit where id=?", v);
      }
      case "done":
      case "reassign":
      case "cancel": {
        Row v = db.one(
          "select *,scheduled_at<now()-interval 30 minute late from visit where id=? for update",
          id
        );
        d.version(v);
        long e = v.n("elderId");
        check(v.is("status", "PLANNED") || v.is("status", "UNASSIGNED"));
        if (op.equals("done")) {
          allow(d.worker() && u == v.n("workerId"));
          db.care(d, e);
          int abnormal = d.flag("abnormal");
          Object aid = null;
          if (abnormal == 1) aid = alerts
            .open(
              e,
              u,
              "VISIT",
              "visit:" + id,
              hash(d.payload()),
              "L2",
              "探访发现异常",
              d.opt("location", 200),
              false
            )
            .id();
          db.run(
            "update visit set status='DONE',checked_at=now(3),conclusion=?,abnormal=?,alert_id=?,location=?,version=version+1 where id=?",
            d.text("conclusion", 500),
            abnormal,
            aid,
            d.opt("location", 200),
            id
          );
        } else {
          allow(d.admin() && (v.is("status", "UNASSIGNED") || v.yes("late")));
          if (op.equals("cancel")) db.run(
            "update visit set status='CANCELLED',change_reason=?,version=version+1 where id=?",
            d.text("reason", 300),
            id
          );
          else {
            long w = d.num("workerId");
            db.one(
              "select id from care_link where user_id=? and elder_id=? and kind='WORKER' and status='ACTIVE'",
              w,
              e
            );
            db.run(
              "update visit set status='PLANNED',change_reason=?,worker_id=?,version=version+1 where id=?",
              d.text("reason", 300),
              w,
              id
            );
          }
        }
        db.notifyAllFor(e, "VISIT", id, "探访记录已更新", random());
        return db.one("select * from visit where id=?", id);
      }
      case "disable": {
        allow(d.user());
        Row p = db.one("select * from med_plan where id=? for update", id);
        db.care(d, p.n("elderId"));
        d.version(p);
        db.run("update med_plan set enabled=0,next_day=null,version=version+1 where id=?", id);
        db.run(
          "update med_task set status='CANCELLED',version=version+1 where plan_id=? and due_at>now(3) and status='PENDING'",
          id
        );
        return of("enabled", 0);
      }
      case "confirm": {
        allow(d.user());
        Row t = db.one(
          "select t.*,p.elder_id from med_task t join med_plan p on p.id=t.plan_id where t.id=? for update",
          id
        );
        db.care(d, t.n("elderId"));
        d.version(t);
        check(
          db.run(
              "update med_task set status=?,confirmed_by=?,confirmed_at=now(3),note=?,version=version+1 where id=? and status='NOTIFIED' and due_at>now(3)-interval 2 hour",
              d.choice("status", "TAKEN", "SKIPPED"),
              u,
              d.opt("note", 200),
              id
            ) ==
            1
        );
        return of("status", d.s("status"));
      }
    }
    db.care(d, id);
    switch (op) {
      case "checkin":
        allow(db.scope(d, id).n("ownerId") == u);
        db.run(
          "insert into checkin(elder_id,user_id,day_local,note,location) values(?,?,?,?,?) on duplicate key update id=id",
          id,
          u,
          today,
          d.opt("note", 200),
          d.opt("location", 200)
        );
        return db.one("select * from checkin where elder_id=? and day_local=?", id, today);
      case "checkins":
        return db.page(
          d,
          "select * from checkin where elder_id=? and (?='' or day_local=nullif(?,'')) order by day_local desc",
          id,
          d.s("day"),
          d.s("day")
        );
      case "plans":
        return db.page(d, "select * from med_plan where elder_id=? order by id desc", id);
      case "plan": {
        allow(d.user());
        LocalDate start = LocalDate.parse(d.need("startDay")),
          end = d.s("endDay").isBlank() ? null : LocalDate.parse(d.s("endDay"));
        require(end == null || !end.isBefore(start), "结束日期过早");
        long pid = db.add(
          "insert into med_plan(elder_id,creator_id,drug_name,dose_text,local_time,start_day,end_day,next_day) values(?,?,?,?,?,?,?,?)",
          id,
          u,
          d.text("drugName", 80),
          d.text("doseText", 80),
          LocalTime.parse(d.need("localTime")),
          start,
          end,
          start.isAfter(today) ? start : today
        );
        Row p = db.one("select * from med_plan where id=?", pid);
        reminders.generate(p);
        return p;
      }
      case "doses":
        allow(d.user());
        return db.page(
          d,
          "select t.*,p.drug_name,p.dose_text from med_task t join med_plan p on p.id=t.plan_id where p.elder_id=? and (?='' or day_local=nullif(?,'')) order by due_at desc",
          id,
          d.s("day"),
          d.s("day")
        );
      case "health":
        return measure(d, id);
      case "records":
        return db.page(
          d,
          "select id,metric,value_main,value_aux,abnormal,measured_at,alert_id from health_record where elder_id=? and (?='' or metric=?) order by measured_at desc",
          id,
          d.s("metric"),
          d.s("metric")
        );
      case "trend": {
        String metric = d.choice("metric", "BP", "GLUCOSE", "TEMP");
        int days = Integer.parseInt(d.choice("days", "7", "30"));
        return of(
          "unit",
          metric.equals("BP") ? "mmHg" : metric.equals("TEMP") ? "℃" : "mmol/L",
          "points",
          db.list(
            "select measured_at,value_main,value_aux,abnormal from health_record where elder_id=? and metric=? and measured_at>=? order by measured_at",
            id,
            metric,
            today.minusDays(days - 1).atStartOfDay().minusHours(8)
          )
        );
      }
    }
    throw new Problem(404, "无此操作");
  }

  // 按主单分桶，避免多行派单或处置动作放大分母。
  Object stats(Input d) {
    boolean day = d.choice("granularity", "DAY", "MONTH").equals("DAY");
    LocalDate from = LocalDate.parse(d.need("from")),
      to = LocalDate.parse(d.need("to"));
    require(
      to.isAfter(from) &&
        !to.isAfter(day ? from.plusDays(31) : from.plusMonths(12)) &&
        (day || (from.getDayOfMonth() == 1 && to.getDayOfMonth() == 1)),
      "检查统计日期，结束日不含当天"
    );
    List<Row> buckets = new ArrayList<>();
    for (
      LocalDate cursor = from;
      cursor.isBefore(to);
      cursor = day ? cursor.plusDays(1) : cursor.plusMonths(1)
    ) {
      var start = cursor.atStartOfDay().minusHours(8);
      var end = day ? start.plusDays(1) : start.plusMonths(1);
      Row r = db.one(
        "select count(*) total,count(if(status<>'FALSE_ALARM',1,null)) valid,count(if(status in ('RESOLVED','CLOSED'),1,null)) handled,count(if(status<>'FALSE_ALARM' and " +
          Alerts.LATE +
          ",1,null)) late from alert where created_at>=? and created_at<? and (? or simulated=0)",
        start,
        end,
        !d.containsKey("includeSimulated") || d.yes("includeSimulated")
      );
      r.putAll(
        db.one(
          "select count(*) samples,count(if(abnormal=1,1,null)) abnormal from health_record where measured_at>=? and measured_at<?",
          start,
          end
        )
      );
      r.put("period", cursor.toString());
      r.put("falseAlarms", r.n("total") - r.n("valid"));
      for (String name : List.of("handled", "late", "abnormal")) {
        long base = r.n(name.equals("abnormal") ? "samples" : "valid");
        r.put(name + "Rate", base == 0 ? null : Math.round((10000.0 * r.n(name)) / base) / 100.0);
      }
      buckets.add(r);
    }
    return of("buckets", buckets, "asOf", Instant.now());
  }
}
