package cn.anjia.guard.controller;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import jakarta.servlet.http.HttpServletRequest;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class AccountsController {

  @Autowired
  Accounts service;

  // C01 公开
  @PostMapping("/auth/register")
  public Result register0(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("register", d, 0));
  }

  // C02 公开
  @PostMapping("/auth/login")
  public Result login1(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("login", d, 0));
  }

  // C02 本人
  @GetMapping("/auth/session")
  public Result me2(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("me", d, 0));
  }

  // C02 本人
  @PostMapping("/auth/logout")
  public Result logout3(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("logout", d, 0));
  }

  // C03 本人
  @GetMapping("/me")
  public Result me4(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("me", d, 0));
  }

  // C03 本人
  @PutMapping("/me")
  public Result profile5(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("profile", d, 0));
  }

  // C03 本人
  @PutMapping("/me/password")
  public Result password6(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("password", d, 0));
  }

  // C05 本人
  @PutMapping("/me/preferences")
  public Result preferences7(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("preferences", d, 0));
  }

  // C04 本人
  @GetMapping("/messages")
  public Result messages8(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("messages", d, 0));
  }

  // C04 本人
  @GetMapping("/messages/unread-count")
  public Result unread9(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("unread", d, 0));
  }

  // C04 本人
  @PutMapping("/messages/{id}/read")
  public Result read10(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("read", d, id));
  }

  // A01 管理员
  @GetMapping("/admin/users")
  public Result users11(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("users", d, 0));
  }

  // A01 管理员
  @PostMapping("/admin/users")
  public Result create12(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("create", d, 0));
  }

  // A01 管理员
  @PutMapping("/admin/users/{id}/status")
  public Result status13(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("status", d, id));
  }

  // A06 管理员
  @GetMapping("/admin/logs")
  public Result logs14(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("logs", d, 0));
  }
}
