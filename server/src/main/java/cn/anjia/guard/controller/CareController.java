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
public class CareController {

  @Autowired
  Care service;

  // U05 本人
  @PostMapping("/elders/{id}/checkins")
  public Result checkin0(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("checkin", d, id));
  }

  // U05 范围内
  @GetMapping("/elders/{id}/checkins")
  public Result checkins1(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("checkins", d, id));
  }

  // W01 范围内
  @GetMapping("/visits")
  public Result visits2(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("visits", d, 0));
  }

  // W01 网格员
  @PostMapping("/visits")
  public Result visit3(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("visit", d, 0));
  }

  // W01 网格员
  @PostMapping("/visits/{id}/checkin")
  public Result done4(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("done", d, id));
  }

  // W01 管理员
  @PostMapping("/visits/{id}/reassign")
  public Result reassign5(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("reassign", d, id));
  }

  // W01 管理员
  @PostMapping("/visits/{id}/cancel")
  public Result cancel6(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("cancel", d, id));
  }

  // U06 用户或网格员
  @GetMapping("/elders/{id}/plans")
  public Result plans7(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("plans", d, id));
  }

  // U06 用户
  @PostMapping("/elders/{id}/plans")
  public Result plan8(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("plan", d, id));
  }

  // U06 用户
  @PutMapping("/plans/{id}/disable")
  public Result disable9(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("disable", d, id));
  }

  // U06 用户
  @GetMapping("/elders/{id}/doses")
  public Result doses10(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("doses", d, id));
  }

  // U06 用户
  @PostMapping("/doses/{id}/confirm")
  public Result confirm11(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("confirm", d, id));
  }

  // U07 用户或网格员
  @PostMapping("/elders/{id}/health")
  public Result health12(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("health", d, id));
  }

  // U07 用户或网格员
  @GetMapping("/elders/{id}/health")
  public Result records13(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("records", d, id));
  }

  // U07 用户或网格员
  @GetMapping("/elders/{id}/trend")
  public Result trend14(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("trend", d, id));
  }

  // A06 管理员
  @GetMapping("/admin/rules")
  public Result rules15(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("rules", d, 0));
  }

  // A06 管理员
  @PostMapping("/admin/rules")
  public Result configure16(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("configure", d, 0));
  }

  // A05 管理员
  @GetMapping("/admin/stats")
  public Result stats17(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("stats", d, 0));
  }
}
