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
public class AlertsController {

  @Autowired
  Alerts service;

  // U03 用户
  @PostMapping("/alerts/sos")
  public Result sos0(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("sos", d, 0));
  }

  // U03 报告人
  @GetMapping("/alerts/by-request/{requestId}")
  public Result lookup1(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @PathVariable String requestId
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    d.put("requestId", requestId);
    return Result.ok(service.handle("lookup", d, 0));
  }

  // U03 用户
  @PostMapping("/alerts/{id}/supplements")
  public Result supplement2(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("supplement", d, id));
  }

  // U04 范围内
  @GetMapping("/alerts")
  public Result alerts3(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("alerts", d, 0));
  }

  // U04 范围内
  @GetMapping("/alerts/{id}")
  public Result detail4(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("detail", d, id));
  }

  // U04 本人或家属
  @PostMapping("/alerts/{id}/feedback")
  public Result feedback5(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("feedback", d, id));
  }

  // W02 候选或管理员
  @PostMapping("/alerts/{id}/accept")
  public Result accept6(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("accept", d, id));
  }

  // W02 负责人
  @PostMapping("/alerts/{id}/progress")
  public Result progress7(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("progress", d, id));
  }

  // W02 负责人
  @PostMapping("/alerts/{id}/resolve")
  public Result resolve8(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("resolve", d, id));
  }

  // W02 负责人
  @PostMapping("/alerts/{id}/files")
  public Result upload9(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestPart("file") MultipartFile file,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    d.put("file", file);
    return Result.ok(service.handle("upload", d, id));
  }

  // W02 范围内
  @GetMapping("/files/{id}/content")
  public Result content10(HttpServletRequest req, @RequestParam Map<String, String> q, @PathVariable long id) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("content", d, id));
  }

  // W03 负责人
  @PostMapping("/alerts/{id}/transfer-requests")
  public Result transfer11(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("transfer", d, id));
  }

  // W03 管理员
  @GetMapping("/alerts/{id}/candidates")
  public Result candidates12(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("candidates", d, id));
  }

  // W03 管理员
  @PostMapping("/alerts/{id}/dispatch")
  public Result dispatch13(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("dispatch", d, id));
  }

  // W03 管理员
  @PostMapping("/alerts/{id}/reject-transfer")
  public Result reject14(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("reject", d, id));
  }

  // A04 管理员
  @PutMapping("/alerts/{id}/level")
  public Result level15(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("level", d, id));
  }

  // A04 管理员
  @PostMapping("/alerts/{id}/review")
  public Result review16(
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

  // A03 管理员
  @GetMapping("/admin/devices")
  public Result devices17(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("devices", d, 0));
  }

  // A03 管理员
  @PostMapping("/admin/devices")
  public Result device18(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("device", d, 0));
  }

  // A03 管理员
  @PutMapping("/admin/devices/{id}/status")
  public Result toggle19(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("toggle", d, id));
  }

  // A03 管理员
  @PostMapping("/admin/devices/{id}/rotate")
  public Result rotate20(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("rotate", d, id));
  }

  // A03 管理员
  @PostMapping("/admin/devices/{id}/simulate")
  public Result simulate21(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body,
    @PathVariable long id
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    return Result.ok(service.handle("simulate", d, id));
  }

  // A03 管理员
  @GetMapping("/admin/device-events")
  public Result events22(HttpServletRequest req, @RequestParam Map<String, String> q) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    return Result.ok(service.handle("events", d, 0));
  }

  // A03 设备
  @PostMapping("/device/events")
  public Result report23(
    HttpServletRequest req,
    @RequestParam Map<String, String> q,
    @RequestBody(required = false) Map<String, Object> body
  ) {
    Input d = (Input) req.getAttribute("input");
    d.putAll(q);
    if (body != null) d.putAll(body);
    d.put("serial", req.getHeader("X-Device-Serial"));
    d.put("deviceKey", req.getHeader("X-Device-Key"));
    return Result.ok(service.handle("report", d, 0));
  }
}
