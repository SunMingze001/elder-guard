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
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class Alerts {

  @Autowired
  Store db;

  @Autowired
  ObjectMapper json;

  @Autowired
  Photos photos;

  static final String LATE =
    "(overdue_at is not null or (status='PENDING' and round_due_at<now(3)) or (status in ('PENDING','PROCESSING') and resolve_due_at<now(3)))";

  JsonNode settings(long rule) {
    try {
      return json.readTree(db.one("select settings from rule_version where id=?", rule).s("settings"));
    } catch (Exception ex) {
      throw new IllegalArgumentException(ex);
    }
  }

  void push(Row a, String title, String key) {
    if (a.n("elderId") > 0) db.notifyAllFor(a.n("elderId"), "ALERT", a.id(), title, key);
    else db.msg(a.n("reporterId"), "ALERT", a.id(), title, key);
    if (a.n("ownerId") > 0) db.msg(a.n("ownerId"), "ALERT", a.id(), title, key);
  }

  // 四种来源只通过同一个事务入口建单，快照不随之后的规则变更而改写。
  public Row open(
    long elder,
    long uid,
    String source,
    String key,
    String digest,
    String level,
    String summary,
    String location,
    boolean simulated
  ) {
    Object revision = elder == 0
      ? null
      : db.one("select active_revision_id from elder where id=? for update", elder).get("activeRevisionId");
    Row existing = db.find("select * from alert where dedup_key=? for update", key);
    if (existing != null) {
      check(existing.is("payloadHash", digest));
      return existing;
    }
    long rule = db.rule().id();
    JsonNode limits = settings(rule).get(level);
    int accept = limits.get("acceptMinutes").asInt();
    long id = db.add(
      "insert into alert(number,elder_id,reporter_id,source,dedup_key,level,initial_level,status,snapshot_revision_id,round_due_at,simulated,payload_hash,rule_id,summary,location,accept_due_at,resolve_due_at) values(?,?,?,?,?,?,?,'PENDING',?,timestampadd(minute,?,now(3)),?,?,?,?,?,timestampadd(minute,?,now(3)),timestampadd(minute,?,now(3)))",
      "A" + random().substring(0, 16),
      elder == 0 ? null : elder,
      uid == 0 ? null : uid,
      source,
      key,
      level,
      level,
      revision,
      accept,
      simulated,
      digest,
      rule,
      summary,
      location,
      accept,
      limits.get("resolveMinutes").asInt()
    );
    db.run(
      "insert into alert_action(alert_id,actor_id,action,after_status,round_no,note,request_key,payload_hash) values(?,?,'CREATE','PENDING',1,?,?,?)",
      id,
      uid == 0 ? null : uid,
      summary,
      key,
      digest
    );
    var carers = db.carers(elder);
    for (Row c : carers)
      db.run("insert into dispatch(alert_id,round_no,candidate_id,status) values(?,1,?,'OFFERED')", id, c.id());
    Row a = db.one("select * from alert where id=?", id);
    push(a, level + " 新告警，请及时查看", "new:" + id);
    if (carers.isEmpty()) db.admins("ALERT", id, "无人可接，请立即接管", "fallback:" + id);
    return a;
  }

  Object device(String op, Input d, long id) {
    if (!op.equals("report")) allow(d.admin());
    String key = random();
    switch (op) {
      case "devices":
        return db.page(
          d,
          "select id,name,serial,elder_id,enabled,last_seen_at,version from device order by id desc"
        );
      case "events":
        return db.page(d, "select * from device_event order by id desc");
      case "device": {
        long e = d.num("elderId");
        require(db.scope(d, e).n("activeRevisionId") > 0, "需通过审核");
        return of(
          "id",
          db.add(
            "insert into device(serial,elder_id,name,key_hash) values(?,?,?,?)",
            d.key("serial"),
            e,
            d.text("name", 60),
            hash(key)
          ),
          "deviceKey",
          key
        );
      }
    }
    Row dev = op.equals("report")
      ? db.one("select * from device where serial=? for update", d.key("serial"))
      : db.one("select * from device where id=? for update", id);
    if (op.equals("toggle") || op.equals("rotate")) {
      d.version(dev);
      if (op.equals("toggle")) {
        db.run("update device set enabled=?,version=version+1 where id=?", d.flag("enabled"), id);
        return of("enabled", d.flag("enabled"));
      }
      db.run("update device set key_hash=?,version=version+1 where id=?", hash(key), id);
      return of("deviceKey", key);
    }
    boolean mock = op.equals("simulate");
    allow(dev.yes("enabled") && (mock || equal(dev.s("keyHash"), hash(d.need("deviceKey")))));
    String no = d.key("eventNo"),
      type = d.choice("eventType", "FALL", "ABNORMAL");
    var time = d.time("occurredAt");
    Object payload = d.getOrDefault("payload", Map.of());
    require(
      payload instanceof Map<?, ?> p &&
        Set.of("value", "battery", "unit").containsAll(p.keySet()) &&
        Input.json(p).length() <= 300,
      "设备读数不合法"
    );
    Row prev = db.find("select id from device_event where device_id=? and event_no=?", dev.id(), no);
    Row a = open(
      dev.n("elderId"),
      0,
      "DEVICE",
      "device:" + dev.id() + ":" + no,
      hash(type + time + mock + Input.json(payload)),
      type.equals("FALL") ? "L1" : "L2",
      type.equals("FALL") ? "设备报告跌倒" : "设备异常",
      null,
      mock
    );
    long eid = prev == null
      ? db.add(
        "insert into device_event(device_id,event_no,event_type,occurred_at,payload,simulated,alert_id) values(?,?,?,?,?,?,?)",
        dev.id(),
        no,
        type,
        time,
        Input.json(payload),
        mock,
        a.id()
      )
      : prev.id();
    db.run("update device set last_seen_at=now(3) where id=?", dev.id());
    return of("eventId", eid, "alertNumber", a.s("number"), "alertId", a.id(), "duplicate", prev != null);
  }

  Row access(Input d, long id, boolean lock) {
    Row a = db.one("select *,(" + LATE + ") late from alert where id=?" + (lock ? " for update" : ""), id);
    if (!d.admin()) {
      if (a.n("elderId") == 0) allow(d.uid == a.n("reporterId"));
      else db.scope(d, a.n("elderId"));
    }
    return a;
  }

  Row detail(Input d, Row a) {
    long id = a.id();
    a.put(
      "actions",
      db.list(
        "select id,actor_id,action,after_status,note,created_at from alert_action where alert_id=? order by id",
        id
      )
    );
    a.put("feedback", db.list("select * from feedback where alert_id=?", id));
    a.put("files", db.list("select id,action_id from media_file where alert_id=? and status='BOUND'", id));
    a.put(
      "canAccept",
      d.admin() ||
        db.find(
          "select id from dispatch where alert_id=? and round_no=? and candidate_id=? and status='OFFERED'",
          id,
          a.n("roundNo"),
          d.uid
        ) !=
        null
    );
    Row last = db.find(
      "select id from alert_action where alert_id=? and action='RESOLVE' order by id desc limit 1",
      id
    );
    if (last != null) a.put("resolutionActionId", last.id());
    Row transfer = db.find(
      "select id,action from alert_action where alert_id=? and action in ('TRANSFER','REJECT','DISPATCH','RESOLVE') order by id desc limit 1",
      id
    );
    if (transfer != null && transfer.is("action", "TRANSFER")) a.put("transferActionId", transfer.id());
    if (d.admin() || a.n("ownerId") == d.uid) {
      a.put(
        "contact",
        a.n("snapshotRevisionId") > 0
          ? db.find(
            "select r.address,c.name,c.mobile from elder_revision r join emergency_contact c on c.revision_id=r.id and c.is_primary=1 where r.id=?",
            a.n("snapshotRevisionId")
          )
          : db.find("select nickname name,mobile from sys_user where id=?", a.n("reporterId"))
      );
    }
    a.remove("dedupKey");
    a.remove("payloadHash");
    return a;
  }

  @Transactional
  public Object handle(String op, Input d, long id) {
    long u = d.uid;
    switch (op) {
      case "devices":
      case "events":
      case "device":
      case "toggle":
      case "rotate":
      case "report":
      case "simulate":
        return device(op, d, id);
      case "sos":
      case "lookup": {
        allow(d.user());
        String key = "sos:" + u + ":" + d.req();
        if (op.equals("lookup")) return detail(
          d,
          access(d, db.one("select id from alert where dedup_key=?", key).id(), false)
        );
        long e = d.n("elderId");
        if (e > 0) {
          Row r = db.scope(d, e);
          if (r.n("activeRevisionId") == 0) e = 0;
        }
        if (e == 0) db.one("select id from sys_user where id=? for update", u);
        String note = d.opt("note", 300);
        return detail(
          d,
          open(
            e,
            u,
            "SOS",
            key,
            hash(d.payload()),
            "L1",
            note == null ? "一键求助" : note,
            d.opt("location", 200),
            false
          )
        );
      }
      case "alerts": {
        String scope = d.admin()
          ? "1=1"
          : "((elder_id is null and reporter_id=" +
          u +
          ") or elder_id in (select id from elder where owner_id=" +
          u +
          " union select elder_id from care_link where user_id=" +
          u +
          " and status='ACTIVE'))";
        if (d.yes("overdue")) scope += " and " + LATE;
        if (d.yes("unassigned")) scope +=
          " and status='PENDING' and not exists(select 1 from dispatch p where p.alert_id=alert.id and p.status='OFFERED')";
        if (d.is("scope", "mine")) scope += " and owner_id=" + u;
        if (d.is("scope", "offers")) scope +=
          " and id in(select alert_id from dispatch where candidate_id=" + u + " and status='OFFERED')";
        if (d.containsKey("includeSimulated") && !d.yes("includeSimulated")) scope += " and simulated=0";
        return db.page(
          d,
          "select id,elder_id,owner_id,number,summary,source,level,status,created_at,round_no,version," +
            LATE +
            " late from alert where " +
            scope +
            " and (?='' or status=?) and (?='' or elder_id=?) and created_at>=? and created_at<? order by status in ('PENDING','PROCESSING') desc,late desc,id desc",
          d.s("status"),
          d.s("status"),
          d.s("elderId"),
          d.s("elderId"),
          d.containsKey("from") ? d.time("from") : "2000-01-01",
          d.containsKey("to") ? d.time("to") : "9999-01-01"
        );
      }
      case "content": {
        Row f = db.one("select * from media_file where id=?", id);
        Row parent = access(d, f.n("alertId"), false);
        allow(
          f.is("status", "TEMP")
            ? f.n("uploaderId") == u
            : f.is("status", "BOUND") && (!d.worker() || parent.n("ownerId") == u)
        );
        return photos.read(f);
      }
      case "detail":
        return detail(d, access(d, id, false));
      case "candidates": {
        allow(d.admin());
        var options = db.carers(access(d, id, false).n("elderId"));
        options.addAll(db.list("select id,nickname,role from sys_user where role='ADMIN' and enabled=1"));
        return options;
      }
    }
    Row a = access(d, id, true);
    boolean owner = a.n("ownerId") == u,
      processing = a.is("status", "PROCESSING"),
      pending = a.is("status", "PENDING");
    if (op.equals("upload")) {
      allow(owner && processing);
      return photos.upload(d, id);
    }
    String key = "action:" + u + ":" + d.req(),
      digest = hash(op + id + d.payload());
    Row prev = db.find("select payload_hash from alert_action where request_key=?", key);
    if (prev != null) {
      check(prev.is("payloadHash", digest));
      return detail(d, a);
    }
    d.version(a);
    // 使用锁定读再检查写请求身份，避免停用后仍沿用过期候选权限。
    allow(db.find("select id from sys_user where id=? and enabled=1 for share", u) != null);
    if (!d.admin() && a.n("elderId") > 0) {
      Row subject = db.one("select owner_id from elder where id=?", a.n("elderId"));
      if (subject.n("ownerId") != u) allow(
        db.find(
            "select id from care_link where elder_id=? and user_id=? and status='ACTIVE' for share",
            a.n("elderId"),
            u
          ) !=
          null
      );
    }
    String before = a.s("status"),
      after = before,
      note = null,
      title = "告警处理进展";
    long round = a.n("roundNo");
    // 加锁后再次核对状态、关系和派单轮次，迟接不能因定时扫描间隔而漏记。
    if (a.yes("late")) db.run("update alert set overdue_at=coalesce(overdue_at,now(3)) where id=?", id);
    switch (op) {
      case "supplement":
        allow(d.user());
        check(pending || processing);
        note = d.text("note", 1000);
        break;
      case "accept": {
        check(pending && round == d.num("roundNo"));
        int changed = db.run(
          "update dispatch set status='TAKEN',responded_at=now(3) where alert_id=? and round_no=? and candidate_id=? and status='OFFERED'",
          id,
          round,
          u
        );
        if (changed == 0) {
          allow(d.admin());
          db.run(
            "insert into dispatch(alert_id,round_no,candidate_id,status,responded_at) values(?,?,?,'TAKEN',now(3)) on duplicate key update status='TAKEN',responded_at=now(3)",
            id,
            round,
            u
          );
        }
        db.run("update dispatch set status='VOID' where alert_id=? and status='OFFERED'", id);
        db.run("update alert set owner_id=?,accepted_at=coalesce(accepted_at,now(3)) where id=?", u, id);
        after = "PROCESSING";
        title = "已有人接单";
        break;
      }
      case "progress":
      case "transfer":
      case "reject": {
        check(processing);
        if (op.equals("reject")) {
          allow(d.admin());
          check(detail(d, a).n("transferActionId") == d.num("transferActionId") && d.n("transferActionId") > 0);
        } else allow(owner);
        note = d.text(op.equals("progress") ? "note" : "reason", 1000);
        if (op.equals("transfer")) db.admins("ALERT", id, "收到转派请求", key);
        break;
      }
      case "dispatch": {
        allow(d.admin());
        check(pending || processing);
        long candidate = d.num("candidateId");
        Row person = db.one("select role from sys_user where id=? and enabled=1", candidate);
        allow(person.is("role", "ADMIN") || db.linked(a.n("elderId"), candidate));
        note = d.text("reason", 300);
        round++;
        int minutes = settings(a.n("ruleId")).get(a.s("level")).get("acceptMinutes").asInt();
        db.run("update dispatch set status='VOID' where alert_id=? and status='OFFERED'", id);
        db.run(
          "insert into dispatch(alert_id,round_no,candidate_id,assigned_by,status) values(?,?,?,?,'OFFERED')",
          id,
          round,
          candidate,
          u
        );
        db.run(
          "update alert set owner_id=null,round_no=?,round_due_at=timestampadd(minute,?,now(3)) where id=?",
          round,
          minutes,
          id
        );
        after = "PENDING";
        title = "告警已转派";
        db.msg(candidate, "ALERT", id, title, key);
        break;
      }
      case "level": {
        allow(d.admin());
        check(pending || processing);
        String level = d.choice("level", "L1", "L2");
        require(level.compareTo(a.s("level")) < 0, "只可升级");
        var cfg = settings(a.n("ruleId")).get(level);
        int accept = cfg.get("acceptMinutes").asInt();
        db.run(
          "update alert set level=?,round_due_at=least(round_due_at,timestampadd(minute,?,if(round_no=1,created_at,now(3)))),accept_due_at=least(accept_due_at,timestampadd(minute,?,created_at)),resolve_due_at=least(resolve_due_at,timestampadd(minute,?,created_at)) where id=?",
          level,
          accept,
          accept,
          cfg.get("resolveMinutes").asInt(),
          id
        );
        note = level + " " + d.text("reason", 300);
        break;
      }
      case "resolve": {
        allow(owner);
        check(processing);
        note = d.text("resultText", 1000);
        db.run(
          "update alert set outcome=?,result_text=?,resolved_at=now(3) where id=?",
          d.choice("outcome", "NORMAL", "FALSE_REQUEST"),
          note,
          id
        );
        after = "RESOLVED";
        title = "已处置，请反馈";
        break;
      }
      case "feedback":
      case "review": {
        check(a.is("status", "RESOLVED"));
        allow(!owner);
        long action = d.num("resolutionActionId");
        check(detail(d, a).n("resolutionActionId") == action);
        boolean reopen;
        if (op.equals("feedback")) {
          allow(d.user());
          String dec = d.choice("decision", "CONFIRM", "DISPUTE");
          reopen = dec.equals("DISPUTE");
          note = reopen ? d.text("comment", 500) : d.opt("comment", 500);
          db.run(
            "insert into feedback(alert_id,resolution_action_id,user_id,decision,rating,comment) values(?,?,?,?,?,?)",
            id,
            action,
            u,
            dec,
            d.get("rating"),
            note
          );
        } else {
          allow(d.admin());
          String dec = d.choice("decision", "CLOSE", "FALSE_ALARM", "RETURN");
          note = d.text("reason", 300);
          reopen = dec.equals("RETURN");
          if (!reopen) {
            check(
              db.find(
                  "select id from alert where id=? and (resolved_at<=now(3)-interval 24 hour or exists(select 1 from feedback where resolution_action_id=? and decision='CONFIRM'))",
                  id,
                  action
                ) !=
                null
            );
            check(dec.equals("FALSE_ALARM") == a.is("outcome", "FALSE_REQUEST"));
            after = dec.equals("CLOSE") ? "CLOSED" : "FALSE_ALARM";
            db.run("update alert set closed_at=now(3) where id=?", id);
            title = "告警已归档";
          }
        }
        if (reopen) {
          long old = a.n("ownerId");
          Row person = db.find("select role from sys_user where id=? and enabled=1", old);
          boolean valid = person != null && (person.is("role", "ADMIN") || db.linked(a.n("elderId"), old));
          after = valid ? "PROCESSING" : "PENDING";
          if (!valid) round++;
          db.run(
            "update alert set outcome=null,result_text=null,resolved_at=null,owner_id=?,round_no=? where id=?",
            valid ? old : null,
            round,
            id
          );
          title = "告警需重新处理";
        }
        db.admins("ALERT", id, title, key);
        break;
      }
      default:
        throw new Problem(404, "无此操作");
    }
    db.run("update alert set status=?,version=version+1 where id=?", after, id);
    long action = db.add(
      "insert into alert_action(alert_id,actor_id,action,before_status,after_status,round_no,note,request_key,payload_hash) values(?,?,?,?,?,?,?,?,?)",
      id,
      u,
      op.toUpperCase(Locale.ROOT),
      before,
      after,
      round,
      note,
      key,
      digest
    );
    if (op.equals("resolve") && d.get("fileIds") instanceof List<?> files) {
      require(files.size() <= 3, "最多三张图片");
      for (Object f : files)
        check(
          db.run(
              "update media_file set action_id=?,status='BOUND',expires_at=null where alert_id=? and id=? and uploader_id=? and status='TEMP' and expires_at>now(3)",
              action,
              id,
              f,
              u
            ) ==
            1
        );
    }
    Row result = access(d, id, false);
    if (result.yes("late") && result.get("overdueAt") == null) db.run(
      "update alert set overdue_at=now(3) where id=?",
      id
    );
    push(result, title, key);
    if (op.equals("resolve")) db.admins("ALERT", id, "已有处置结果，待反馈复核", key);
    return detail(d, result);
  }
}
