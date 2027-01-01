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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Accounts {

  @Autowired
  Store db;

  @Autowired
  StringRedisTemplate redis;

  // 公开资料使用白名单，不把凭据查询结果传给控制器。
  private Row profile(long userId) {
    return db.one(
      "select u.id,u.account,u.nickname,u.mobile,u.role,u.enabled,c.must_change,u.large_text,u.version " +
      "from sys_user u join sys_user_credential c on c.user_id=u.id where u.id=?", userId);
  }

  private void password(String value, String account) {
    require(
      value.length() >= 10 &&
        value.length() <= 64 &&
        value.matches("(?s).*[a-zA-Z].*") &&
        value.matches("(?s).*\\d.*") &&
        !value.equalsIgnoreCase(account),
      "密码需10至64位，包含字母和数字，不能与账号相同"
    );
  }

  private final java.util.concurrent.ConcurrentHashMap<String, Integer> fallback =
    new java.util.concurrent.ConcurrentHashMap<>();

  private void limit(String ip) {
    String key = "login:rate:" + hash(ip) + ":" + System.currentTimeMillis() / 900000;
    long count;
    try {
      count = redis.execute(
        new org.springframework.data.redis.core.script.DefaultRedisScript<Long>(
          "local n=redis.call('incr',KEYS[1]); if n==1 then redis.call('expire',KEYS[1],900) end; return n",
          Long.class
        ),
        List.of(key)
      );
    } catch (Exception ex) {
      if (fallback.size() > 5000) fallback.clear();
      count = fallback.merge(key, 1, Integer::sum);
    }
    if (count > 120) throw new Problem(429, "请求过于频繁");
  }

  // 错误密码也需提交失败计数，仅登录拒绝采用独立异常。
  static class Denied extends Problem {

    Denied() {
      super(401, "账号、密码或账号状态异常");
    }

    Denied(long seconds) {
      super(429, "连续登录失败，账号已暂时锁定。请在 " + Math.max(1, (seconds + 59) / 60) + " 分钟后重试。");
    }
  }

  @Transactional(noRollbackFor = Denied.class)
  public Object handle(String op, Input d, long id) {
    long u = d.uid;
    switch (op) {
      case "login": {
        limit(d.ip);
        String name = d.text("identifier", 32);
        Row row = db.find(
          "select u.id,u.enabled,u.failed_count,c.password_md5,ceil(timestampdiff(microsecond,now(3),u.locked_until)/1000000) lock_seconds " +
          "from sys_user u join sys_user_credential c on c.user_id=u.id " +
          "where (u.account=? or u.mobile=?) and c.state<>'PENDING' for update",
          name,
          name
        );
        if (row == null || !row.yes("enabled")) throw new Denied();
        // 锁定期间不再次计数，也不延长截止时间。计时以数据库当前时间为准。
        if (row.n("lockSeconds") > 0) throw new Denied(row.n("lockSeconds"));
        if (!equal(row.s("passwordMd5"), md5(d.need("password")))) {
          db.run(
            "update sys_user set locked_until=if(failed_count>=4,now(3)+interval 15 minute,null),failed_count=mod(failed_count+1,5) where id=?",
            row.id()
          );
          if (row.n("failedCount") >= 4) throw new Denied(15 * 60);
          throw new Denied();
        }
        db.run("update sys_user set failed_count=0,locked_until=null where id=?", row.id());
        String token = random();
        long sid = db.add(
          "insert into auth_session(user_id,token_hash,last_seen_at,expires_at) values(?,?,now(3),now(3)+interval 7 day)",
          row.id(),
          hash(token)
        );
        Row me = profile(row.id());
        me.put("token", token);
        me.put("expiresAt", db.one("select expires_at from auth_session where id=?", sid).get("expiresAt"));
        return me;
      }
      case "register":
      case "create": {
        boolean pub = op.equals("register");
        if (pub) {
          limit(d.ip);
          allow(!d.containsKey("role"));
        } else allow(d.admin());
        String name = d.need("account").toLowerCase(Locale.ROOT);
        require(name.matches("[a-z][a-z0-9_]{5,31}"), "账号需字母开头的6至32位字母数字或下划线");
        String pass = pub ? d.need("password") : "A1" + random().substring(0, 16);
        password(pass, name);
        long created = db.add(
          "insert into sys_user(account,mobile,nickname,role) values(?,?,?,?)",
          name,
          d.phone(),
          d.text("nickname", 40),
          pub ? "USER" : d.choice("role", "WORKER", "ADMIN")
        );
        // 同一事务内完成建号与凭据写入，失败时一起回滚。
        db.run("insert into sys_user_credential(user_id,password_md5,state) values(?,?,?)",
          created, md5(pass), pub ? "ACTIVE" : "TEMPORARY");
        return of("userId", created, "temporaryPassword", pub ? null : pass);
      }
      case "logout":
        db.run("update auth_session set revoked_at=now(3) where token_hash=?", d.token);
        return null;
      case "password":
      case "profile": {
        Row r = db.one("select u.id,u.account,u.version,c.password_md5 from sys_user u " +
          "join sys_user_credential c on c.user_id=u.id where u.id=? and c.state<>'PENDING' for update", u);
        boolean change = op.equals("password");
        require(
          equal(r.s("passwordMd5"), md5(d.need(change ? "oldPassword" : "currentPassword"))),
          "原密码不正确"
        );
        if (change) {
          String next = d.need("newPassword");
          password(next, r.s("account"));
          require(!next.equals(d.s("oldPassword")), "密码未改变");
          db.run("update sys_user_credential set state='ACTIVE',password_md5=? where user_id=?", md5(next), u);
          db.run("update sys_user set failed_count=0,locked_until=null,version=version+1 where id=?", u);
          db.run("update auth_session set revoked_at=now(3) where user_id=?", u);
          return null;
        }
        d.version(r);
        db.run(
          "update sys_user set nickname=?,mobile=?,version=version+1 where id=?",
          d.text("nickname", 40),
          d.phone(),
          u
        );
        return profile(u);
      }
      case "preferences":
        db.run("update sys_user set large_text=?,version=version+1 where id=?", d.flag("largeText"), u);
      case "me":
        return profile(u);
      case "messages":
        return db.page(
          d,
          "select * from inbox where recipient_id=? and (?='' or (read_at is not null)=?) order by id desc",
          u,
          d.s("read"),
          d.yes("read")
        );
      case "unread":
        return db.one("select count(*) count from inbox where recipient_id=? and read_at is null", u);
      case "read":
        db.run("update inbox set read_at=coalesce(read_at,now(3)) where id=? and recipient_id=?", id, u);
        return db.one("select read_at from inbox where id=? and recipient_id=?", id, u);
    }
    allow(d.admin());
    switch (op) {
      case "users":
        return db.page(
          d,
          "select id,account,nickname,role,enabled,version from sys_user where (?='' or role=?) and concat(account,nickname) like concat('%',?,'%') order by id desc",
          d.s("role"),
          d.s("role"),
          d.s("keyword")
        );
      case "logs":
        return db.page(
          d,
          "select * from audit_log where (?='' or actor_id=?) and action like concat('%',?,'%') and created_at>=? and created_at<? order by id desc",
          d.s("actorId"),
          d.s("actorId"),
          d.s("action"),
          d.containsKey("from") ? d.time("from") : "2000-01-01",
          d.containsKey("to") ? d.time("to") : "9999-01-01"
        );
      case "status": {
        allow(id != u);
        d.text("reason", 300);
        int flag = d.flag("enabled");
        var admins = db.list("select id from sys_user where role='ADMIN' and enabled=1 order by id for update");
        Row r = db.one("select * from sys_user where id=? for update", id);
        d.version(r);
        if (flag == 0) {
          require(!r.is("role", "ADMIN") || admins.size() > 2, "至少保留两名管理员");
          db.run("update auth_session set revoked_at=now(3) where user_id=?", id);
          for (Row l : db.list(
            "select * from care_link where user_id=? and status in ('ACTIVE','INVITED') for update",
            id
          )) {
            db.run(
              "update care_link set status='REVOKED',version=version+1,ended_at=now(3) where id=?",
              l.id()
            );
            db.revoke(l.n("elderId"), id);
          }
          if (r.is("role", "ADMIN")) {
            // 管理员也可能在兜底处理无档案求助，停用时同步收回。
            for (Row a : db.list(
              "select * from alert where owner_id=? and status='PROCESSING' for update",
              id
            )) {
              db.run(
                "update alert set owner_id=null,status='PENDING',round_no=round_no+1,round_due_at=now(3),version=version+1 where id=?",
                a.id()
              );
              db.run(
                "insert into alert_action(alert_id,actor_id,action,before_status,after_status,round_no,note,request_key,payload_hash) values(?,?,'REVOKE','PROCESSING','PENDING',?,'管理员停用',?,?)",
                a.id(),
                u,
                a.n("roundNo") + 1,
                random(),
                hash("revoke")
              );
              db.admins("ALERT", a.id(), "请重新接管告警", random());
            }
            db.run("update dispatch set status='VOID' where candidate_id=? and status='OFFERED'", id);
          }
        }
        db.run("update sys_user set enabled=?,version=version+1 where id=?", flag, id);
        return of("enabled", flag);
      }
    }
    throw new Problem(404, "无此操作");
  }
}
