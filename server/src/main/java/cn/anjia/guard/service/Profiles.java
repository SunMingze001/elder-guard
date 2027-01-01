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
public class Profiles {

  @Autowired
  Store db;

  private Row revision(long id) {
    Row r = db.one("select * from elder_revision where id=?", id);
    r.put(
      "contacts",
      db.list(
        "select name,mobile,relation,is_primary from emergency_contact where revision_id=? order by is_primary desc",
        id
      )
    );
    return r;
  }

  @Transactional
  public Object handle(String op, Input d, long id) {
    long u = d.uid;
    if (Set.of("reviews", "review", "revision", "revisions", "assign").contains(op)) allow(d.admin());
    switch (op) {
      case "elders": {
        String scope = d.admin()
          ? "1=1"
          : "(e.owner_id=" +
          u +
          " or exists(select 1 from care_link l where l.elder_id=e.id and l.user_id=" +
          u +
          " and l.status='ACTIVE'))";
        return db.page(
          d,
          "select e.*,r.full_name,r.status,(select count(*) from care_link l where l.elder_id=e.id and kind='WORKER' and l.status='ACTIVE') workers from elder e join elder_revision r on r.id=if(e.owner_id=?,(select max(id) from elder_revision where elder_id=e.id),e.active_revision_id) where " +
            scope +
            " having (?='' or workers=?) order by e.id desc",
          u,
          d.s("coverage"),
          d.s("coverage")
        );
      }
      case "elder": {
        Row e = db.scope(d, id);
        allow(!d.admin());
        long vid = e.n("ownerId") == u
          ? db.one("select id from elder_revision where elder_id=? order by id desc limit 1", id).id()
          : e.n("activeRevisionId");
        Row r = revision(vid);
        r.put("revisionId", r.id());
        r.put("id", id);
        r.put("version", e.n("version"));
        r.put("ownerId", e.get("ownerId"));
        if (d.worker()) {
          r.remove("history");
          r.remove("reason");
        }
        return r;
      }
      case "draft": {
        allow(d.user());
        long v;
        if (id == 0) {
          id = db.add("insert into elder(owner_id) values(?)", u);
        } else d.version(db.one("select * from elder where owner_id=? and id=? for update", u, id));
        Row prev = db.find("select * from elder_revision where elder_id=? order by id desc limit 1", id);
        check(prev == null || !prev.is("status", "PENDING"));
        LocalDate day = LocalDate.parse(d.need("birthDate"));
        require(!day.isAfter(LocalDate.now()), "出生日期错误");
        String name = d.text("fullName", 50),
          sex = d.choice("sex", "M", "F", "UNKNOWN"),
          address = d.text("address", 200),
          health = d.text("healthStatus", 500);
        if (prev != null && prev.is("status", "DRAFT")) {
          v = prev.id();
          db.run(
            "update elder_revision set full_name=?,sex=?,birth_date=?,address=?,health_status=?,history=?,allergy=? where id=?",
            name,
            sex,
            day,
            address,
            health,
            d.opt("history", 1000),
            d.opt("allergy", 300),
            v
          );
          db.run("delete from emergency_contact where revision_id=?", v);
        } else v = db.add(
          "insert into elder_revision(elder_id,revision_no,full_name,sex,birth_date,address,health_status,history,allergy,status) values(?,?,?,?,?,?,?,?,?,'DRAFT')",
          id,
          prev == null ? 1 : prev.n("revisionNo") + 1,
          name,
          sex,
          day,
          address,
          health,
          d.opt("history", 1000),
          d.opt("allergy", 300)
        );
        require(d.get("contacts") instanceof List<?>, "请填写联系人");
        int first = 0;
        for (Object o : (List<?>) d.get("contacts")) {
          Input c = new com.fasterxml.jackson.databind.ObjectMapper().convertValue(o, Input.class);
          int primary = c.flag("isPrimary");
          first += primary;
          db.run(
            "insert into emergency_contact(revision_id,name,mobile,relation,is_primary) values(?,?,?,?,?)",
            v,
            c.text("name", 50),
            c.phone(),
            c.text("relation", 30),
            primary
          );
        }
        require(first == 1, "请设置一名首选联系人");
        db.run("update elder set version=version+1 where id=?", id);
        return db.one("select * from elder where id=?", id);
      }
      case "submit": {
        d.version(db.one("select * from elder where id=? and owner_id=? for update", id, u));
        check(
          db.run(
              "update elder_revision set status='PENDING',submitted_at=now(3),version=version+1 where elder_id=? and status='DRAFT'",
              id
            ) ==
            1
        );
        db.run("update elder set version=version+1 where id=?", id);
        db.admins("REVISION", id, "有档案待审核", random());
        return of("status", "PENDING");
      }
      case "revisions":
        return db.page(
          d,
          "select id,elder_id,full_name,revision_no,status,version from elder_revision where (?='' or status=?) order by id desc",
          d.s("status"),
          d.s("status")
        );
      case "revision":
        return revision(id);
      case "review": {
        Row r = db.one("select * from elder_revision where id=? for update", id);
        d.version(r);
        check(r.is("status", "PENDING"));
        String status = d.choice("decision", "APPROVED", "REJECTED");
        boolean ok = status.equals("APPROVED");
        db.run(
          "update elder_revision set status=?,reason=?,reviewer_id=?,reviewed_at=now(3),version=version+1 where id=?",
          status,
          ok ? d.opt("reason", 300) : d.text("reason", 300),
          u,
          id
        );
        long e = r.n("elderId");
        db.run(
          "update elder set active_revision_id=if(?,?,active_revision_id),version=version+1 where id=?",
          ok,
          id,
          e
        );
        db.msg(db.scope(d, e).n("ownerId"), "ELDER", e, ok ? "档案已通过" : "档案已退回", random());
        return of("status", status);
      }
      case "links":
        return db.page(
          d,
          "select l.*,u.nickname,o.nickname owner_name from care_link l join sys_user u on u.id=l.user_id join elder e on e.id=l.elder_id join sys_user o on o.id=e.owner_id where (l.user_id=? or e.owner_id=? or ?=1) and (?='' or l.elder_id=?) order by l.id desc",
          u,
          u,
          d.admin(),
          d.s("elderId"),
          d.s("elderId")
        );
      case "invite":
      case "assign": {
        boolean staff = op.equals("assign");
        Row e = db.scope(d, id);
        allow(staff ? d.admin() : e.n("ownerId") == u);
        require(e.n("activeRevisionId") > 0, "档案尚未通过");
        Row target = staff
          ? db.one(
            "select id from sys_user where id=? and role='WORKER' and enabled=1 for update",
            d.num("workerId")
          )
          : db.one(
            "select id from sys_user where account=? and role='USER' and enabled=1 for update",
            d.need("account")
          );
        require(target.id() != u, "不能邀请本人");
        String kind = staff ? "WORKER" : "FAMILY";
        Row prior = db.find(
          "select * from care_link where elder_id=? and user_id=? and kind=? for update",
          id,
          target.id(),
          kind
        );
        check(prior == null || !prior.is("status", "ACTIVE"));
        db.run(
          "insert into care_link(elder_id,user_id,kind,inviter_id,status,expires_at,accepted_at) values(?,?,?,?,?,if(?,null,now(3)+interval 1 day),if(?,now(3),null)) on duplicate key update inviter_id=values(inviter_id),status=values(status),expires_at=values(expires_at),accepted_at=values(accepted_at),version=version+1,ended_at=null",
          id,
          target.id(),
          kind,
          u,
          staff ? "ACTIVE" : "INVITED",
          staff,
          staff
        );
        db.msg(target.id(), "LINK", id, staff ? "收到网格分配" : "收到家属邀请", random());
        return db.one(
          "select * from care_link where elder_id=? and user_id=? and kind=?",
          id,
          target.id(),
          kind
        );
      }
      case "decide":
      case "revoke": {
        Row l = db.one("select *,expires_at>now(3) valid from care_link where id=? for update", id);
        d.version(l);
        long e = l.n("elderId"),
          target = l.n("userId");
        String status = "REVOKED";
        if (op.equals("decide")) {
          allow(target == u);
          check(l.is("status", "INVITED") && l.yes("valid"));
          status = d.choice("decision", "ACTIVE", "REJECTED");
        } else {
          allow(l.is("kind", "WORKER") ? d.admin() : target == u || db.scope(d, e).n("ownerId") == u);
          check(Set.of("ACTIVE", "INVITED").contains(l.s("status")));
          db.revoke(e, target);
        }
        db.run(
          "update care_link set status=?,accepted_at=if(?,now(3),accepted_at),ended_at=if(?,null,now(3)),version=version+1 where id=?",
          status,
          status.equals("ACTIVE"),
          status.equals("ACTIVE"),
          id
        );
        db.msg(l.n("inviterId"), "LINK", id, "监护关系有更新", random());
        return of("status", status);
      }
    }
    throw new Problem(404, "无此操作");
  }
}
