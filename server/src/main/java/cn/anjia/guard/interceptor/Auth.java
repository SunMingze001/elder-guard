package cn.anjia.guard.interceptor;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.*;

@Service
public class Auth implements HandlerInterceptor {

  @Autowired
  Store db;

  public boolean preHandle(HttpServletRequest r, HttpServletResponse res, Object h) {
    Input d = new Input();
    r.setAttribute("input", d);
    d.ip = r.getRemoteAddr();
    res.setHeader("X-Trace-Id", UUID.randomUUID().toString());
    res.setHeader("Cache-Control", "no-store");
    r.setAttribute("started",System.nanoTime());
    // 以框架匹配后的路径模板判权，不依赖请求中的编码形式。
    String path = Objects.toString(r.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),r.getRequestURI()).substring(7);
    if (Set.of("/auth/login", "/auth/register", "/device/events").contains(path)) return true;
    String header = Objects.toString(r.getHeader("Authorization"), "");
    d.token = hash(header.startsWith("Bearer ") ? header.substring(7) : "");
    Row u = db.find(
      "select u.id,u.role,c.must_change,s.id session_id from auth_session s join sys_user u on u.id=s.user_id join sys_user_credential c on c.user_id=u.id where c.state<>'PENDING' and s.token_hash=? and u.enabled=1 and s.revoked_at is null and expires_at>now(3) and last_seen_at>now(3)-interval 1 day",
      d.token
    );
    if (u == null) {
      res.setStatus(401);
      afterCompletion(r,res,h,null);
      throw new Problem(401, "请重新登录");
    }
    d.uid = u.id();
    d.role = u.s("role");
    if ((path.startsWith("/admin/") && !d.admin()) ||
      (u.yes("mustChange") && !Set.of("/me/password", "/auth/session", "/auth/logout").contains(path))) {
      res.setStatus(403);
      afterCompletion(r,res,h,null);
      throw new Problem(403,"没有操作权限或需要先修改密码");
    }
    db.run("update auth_session set last_seen_at=now(3) where id=?", u.n("sessionId"));
    return true;
  }

  public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object h, Exception e) {
    Input d = (Input) req.getAttribute("input");
    if (d == null) return;
    String p = Objects.toString(req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE), "unknown");
    if (p.contains("/messages/unread-count") || p.contains("/admin/logs")) return;
    String trace = res.getHeader("X-Trace-Id");
    String method = req.getMethod() + " " + p.substring(Math.min(7, p.length()));
    String match = req.getRequestURI().replaceFirst("^.*?/([0-9]{1,18})(/.*)?$", "$1");
    db.run(
      "insert into audit_log(actor_id,action,target_type,target_id,trace_id,result,summary) values(?,?,?,?,?,?,?)",
      d.uid == 0 ? null : d.uid,
      method.substring(0, Math.min(48, method.length())),
      "HTTP",
      match.matches("[0-9]{1,18}") ? match : null,
      trace,
      res.getStatus() < 400 ? "SUCCESS" : res.getStatus() == 403 ? "DENIED" : "FAILED",
      method+" "+((System.nanoTime()-(long)req.getAttribute("started"))/1000000)+"ms"
    );
  }
}
