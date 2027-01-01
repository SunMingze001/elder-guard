package cn.anjia.guard.service;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.mapper.DataMapper;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Store {

  @Autowired
  DataMapper mapper;

  // SQL 模板由服务层固定，用户值全部以 MyBatis 参数绑定，禁止传入外部表达式。
  private String bind(String sql, int size) {
    StringBuilder out = new StringBuilder();
    int n = 0;
    for (char c : sql.toCharArray())
      if (c == '?') out.append("#{values[").append(n++).append("]}");
      else out.append(c);
    if (n != size) throw new IllegalStateException("SQL参数数目不一致");
    return out.toString();
  }

  public List<Row> list(String sql, Object... args) {
    return mapper.select(bind(sql, args.length), args);
  }

  public Row find(String sql, Object... args) {
    var rows = list(sql, args);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public Row one(String sql, Object... args) {
    var row = find(sql, args);
    if (row == null) throw new Problem(404, "记录不存在或已无查看权限");
    return row;
  }

  public int run(String sql, Object... args) {
    return mapper.change(bind(sql, args.length), args);
  }

  public long add(String sql, Object... args) {
    run(sql, args);
    return mapper.lastId();
  }

  public Row page(Input d, String sql, Object... args) {
    long p = d.containsKey("page") ? d.num("page") : 1,
      size = d.containsKey("size") ? d.num("size") : 20;
    require(p >= 1 && p <= 1000000 && size >= 1 && size <= 100, "分页范围错误");
    var total = one("select count(*) total from (" + sql + ") hits", args).n("total");
    return of(
      "items",
      list(sql + " limit " + size + " offset " + (p - 1) * size, args),
      "total",
      total,
      "page",
      p,
      "size",
      size
    );
  }

  public void msg(long uid, String type, long id, String title, String key) {
    run(
      "insert into inbox(recipient_id,topic,biz_type,biz_id,title,body,dedup_key) select id,?,?,?,?,?,? from sys_user where id=? and enabled=1 on duplicate key update id=inbox.id",
      type,
      type,
      id,
      title,
      "请进入详情查看进展",
      key,
      uid
    );
  }

  public void admins(String type, long id, String title, String key) {
    for (Row u : list("select id from sys_user where enabled=1 and role='ADMIN'"))
      msg(u.id(), type, id, title, key);
  }

  public List<Row> carers(long e) {
    return list(
      "select u.id,u.nickname,u.role,l.kind from care_link l join sys_user u on u.id=l.user_id where l.elder_id=? and l.status='ACTIVE' and u.enabled=1",
      e
    );
  }

  public void notifyAllFor(long e, String type, long id, String title, String key) {
    msg(one("select owner_id from elder where id=?", e).n("ownerId"), type, id, title, key);
    for (Row u : carers(e)) msg(u.id(), type, id, title, key);
  }

  public boolean linked(long e, long uid) {
    return find("select id from care_link where elder_id=? and user_id=? and status='ACTIVE'", e, uid) != null;
  }

  public Row scope(Input d, long e) {
    Row r = one("select * from elder where id=?", e);
    if (!d.admin() && d.uid != r.n("ownerId") && !linked(e, d.uid)) throw new Problem(404, "档案不可见");
    return r;
  }

  public void care(Input d, long e) {
    allow(!d.admin());
    require(scope(d, e).n("activeRevisionId") > 0, "需审核通过后使用");
  }

  public Row rule() {
    return one("select * from rule_version order by revision_no desc limit 1");
  }

  public void revoke(long e, long uid) {
    run(
      "update dispatch p join alert a on a.id=p.alert_id set p.status='VOID' where a.elder_id=? and p.candidate_id=? and p.status='OFFERED'",
      e,
      uid
    );
    for (Row a : list(
      "select * from alert where elder_id=? and status in ('PENDING','PROCESSING') for update",
      e
    )) {
      if (a.n("ownerId") == uid) {
        run(
          "update alert set owner_id=null,status='PENDING',round_no=round_no+1,round_due_at=utc_timestamp(3),version=version+1 where id=?",
          a.id()
        );
        run(
          "insert into alert_action(alert_id,action,before_status,after_status,round_no,note,request_key,payload_hash) values(?,'REVOKE','PROCESSING','PENDING',?,'原负责人权限已撤销',?,?)",
          a.id(),
          a.n("roundNo") + 1,
          random(),
          hash("revoke")
        );
      }
      if (
        (a.is("status", "PENDING") || a.n("ownerId") == uid) &&
        find("select id from dispatch where alert_id=? and status='OFFERED'", a.id()) == null
      ) admins("ALERT", a.id(), "人员变更，请接管", random());
    }
    for (Row v : list(
      "select id from visit where elder_id=? and worker_id=? and status='PLANNED' for update",
      e,
      uid
    )) {
      run("update visit set worker_id=null,status='UNASSIGNED',version=version+1 where id=?", v.id());
      admins("VISIT", v.id(), "探访需改派", random());
    }
  }
}
