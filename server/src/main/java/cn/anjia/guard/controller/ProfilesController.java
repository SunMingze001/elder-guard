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
public class ProfilesController {

  @Autowired
  Profiles service;

  // U01 范围内
  @GetMapping("/elders")
  public Result elders0(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("elders", d, 0));
  }

  // U01 范围内
  @GetMapping("/elders/{id}")
  public Result elder1(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("elder", d, id));
  }

  // U01 本人
  @PostMapping("/elders")
  public Result draft2(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("draft", d, 0));
  }

  // U01 本人
  @PutMapping("/elders/{id}/draft")
  public Result draft3(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("draft", d, id));
  }

  // U01 本人
  @PostMapping("/elders/{id}/submit")
  public Result submit4(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("submit", d, id));
  }

  // A02 管理员
  @GetMapping("/admin/revisions")
  public Result revisions5(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("revisions", d, 0));
  }

  // A02 管理员
  @GetMapping("/admin/revisions/{id}")
  public Result revision6(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("revision", d, id));
  }

  // A02 管理员
  @PostMapping("/admin/revisions/{id}/review")
  public Result review7(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("review", d, id));
  }

  // U02 本人或管理员
  @GetMapping("/links")
  public Result links8(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("links", d, 0));
  }

  // U02 本人
  @PostMapping("/elders/{id}/invitations")
  public Result invite9(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("invite", d, id));
  }

  // A02 管理员
  @PostMapping("/elders/{id}/workers")
  public Result assign10(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("assign", d, id));
  }

  // U02 受邀人
  @PostMapping("/links/{id}/decision")
  public Result decide11(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("decide", d, id));
  }

  // U02 本人或管理员
  @DeleteMapping("/links/{id}")
  public Result revoke12(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("revoke", d, id));
  }
}
