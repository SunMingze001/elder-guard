package cn.anjia.guard;

import static cn.anjia.guard.entity.Row.of;
import static org.junit.jupiter.api.Assertions.*;

import cn.anjia.guard.entity.Row;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

/** 直接调用真实 HTTP 服务。每轮使用不同标识，禁止对业务库运行。 */
class SmokeIT {

  final String root = System.getenv("API_BASE_URL");
  // 每个用例新建的用户使用单独随机值，预置账号从隔离测试内存卷逐个取值。
  final String pwd = "A1" + UUID.randomUUID();

  String fixture(String account) {
    if (!Set.of("elder01","family01","worker01","admin01","admin02","family02","worker02","outside1")
        .contains(account)) return pwd;
    try {
      return java.nio.file.Files.readString(java.nio.file.Path.of("/run/guard-tests", account));
    } catch (java.io.IOException e) {
      throw new IllegalStateException("请先在隔离测试项目执行 credentials fixtures", e);
    }
  }
  final ObjectMapper json = new ObjectMapper();
  final HttpClient http = HttpClient.newHttpClient();

  String key() {
    return UUID.randomUUID().toString();
  }

  JsonNode call(String token, String method, String path, Object data, int expected) {
    try {
      var req = HttpRequest.newBuilder(URI.create(root + path)).timeout(Duration.ofSeconds(15));
      if (token.startsWith("device:")) {
        String[] parts = token.split(":");
        req.header("X-Device-Serial", parts[1]).header("X-Device-Key", parts[2]);
      } else if (!token.isEmpty()) req.header("Authorization", "Bearer " + token);
      byte[] bytes;
      if (data instanceof byte[] file) {
        req.header("Content-Type", "multipart/form-data; boundary=smoke");
        var buf = new java.io.ByteArrayOutputStream();
        buf.write(
          "--smoke\r\nContent-Disposition: form-data; name=\"file\"; filename=\"t.png\"\r\nContent-Type: image/png\r\n\r\n".getBytes()
        );
        buf.write(file);
        buf.write("\r\n--smoke--\r\n".getBytes());
        bytes = buf.toByteArray();
      } else {
        req.header("Content-Type", "application/json");
        bytes = data == null ? new byte[0] : json.writeValueAsBytes(data);
      }
      var res = http.send(
        req.method(method, HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),
        HttpResponse.BodyHandlers.ofString()
      );
      var body = json.readTree(res.body());
      if (expected == 0) return json.valueToTree(res.statusCode());
      assertEquals(expected, res.statusCode(), path + " " + body.path("message"));
      assertEquals(expected == 200, body.path("code").asInt() == 0);
      return body.path("data");
    } catch (Exception e) {
      throw new IllegalStateException(path, e);
    }
  }

  JsonNode post(String u, String path, Object... args) {
    return call(u, "POST", path, of(args), 200);
  }

  JsonNode get(String u, String path) {
    return call(u, "GET", path, null, 200);
  }

  String login(String name) {
    return post("", "/auth/login", "identifier", name, "password", fixture(name)).get("token").asText();
  }

  @Test
  void separateCredentials() {
    assertNotEquals(fixture("elder01"),fixture("family01"));
    call("", "POST", "/auth/login", of("identifier","elder01","password",fixture("family01")),401);
    var me=post("", "/auth/login","identifier","13900000001","password",fixture("elder01"));
    assertEquals("elder01", me.get("account").asText());
    assertFalse(me.has("passwordMd5"));
    assertFalse(get(me.get("token").asText(), "/me").has("passwordMd5"));
    post(me.get("token").asText(),"/auth/logout");
  }

  @Test
  void loop() throws Exception {
    String elder = login("elder01"),
      worker = login("worker01"),
      worker2 = login("worker02"),
      family = login("family01"),
      admin = login("admin01"),
      other = login("outside1");
    var body = of("elderId", "1", "requestId", key());
    String base = "/alerts/" + call(elder, "POST", "/alerts/sos", body, 200).get("id").asText();
    assertEquals(base, "/alerts/" + call(elder, "POST", "/alerts/sos", body, 200).get("id").asText());
    call(other, "GET", base, null, 404);
    call(worker, "GET", "/admin/users", null, 403);
    for (String t : List.of(worker, family))
      assertTrue(get(t, "/messages/unread-count").get("count").asInt() > 0);
    var first = CompletableFuture.supplyAsync(() ->
      call(worker, "POST", base + "/accept", of("roundNo", 1, "version", 0, "requestId", key()), 0).asInt()
    );
    var second = CompletableFuture.supplyAsync(() ->
      call(worker2, "POST", base + "/accept", of("roundNo", 1, "version", 0, "requestId", key()), 0).asInt()
    );
    assertEquals(Set.of(200, 409), Set.of(first.get(), second.get()));
    String winner = first.get() == 200 ? worker : worker2;
    post(winner, base + "/progress", "requestId", key(), "version", 1, "note", "已联系");
    var pic = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 8, 1), "png", pic);
    var file = call(winner, "POST", base + "/files", pic.toByteArray(), 200).get("fileId").asText();
    var result = post(
      winner,
      base + "/resolve",
      "requestId",
      key(),
      "version",
      2,
      "outcome",
      "NORMAL",
      "resultText",
      "已确认安全",
      "fileIds",
      List.of(file)
    );
    assertFalse(get(elder, "/files/" + file + "/content").get("base64").asText().isBlank());
    call(other, "GET", "/files/" + file + "/content", null, 404);
    String action = result.get("resolutionActionId").asText();
    post(
      family,
      base + "/feedback",
      "requestId",
      key(),
      "version",
      3,
      "resolutionActionId",
      action,
      "decision",
      "CONFIRM",
      "rating",
      5
    );
    assertEquals(
      "CLOSED",
      post(
        admin,
        base + "/review",
        "requestId",
        key(),
        "version",
        4,
        "resolutionActionId",
        action,
        "decision",
        "CLOSE",
        "reason",
        "已回访"
      )
        .get("status")
        .asText()
    );
    var today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
    assertTrue(
      get(admin, "/admin/stats?granularity=DAY&from=" + today + "&to=" + today.plusDays(1))
          .get("buckets")
          .get(0)
          .get("handled")
          .asInt() >
        0
    );
    System.out.println("已关闭 " + base + " 附件 " + file);
  }

  @Test
  void archive() {
    String a = login("admin01");
    String name = "t" + key().replace("-", "").substring(0, 12);
    String phone = "13" + ThreadLocalRandom.current().nextInt(100000000, 999999999);
    post("", "/auth/register", "account", name, "mobile", phone, "password", pwd, "nickname", "测试本人");
    String u = login(name);
    var emergency = post(u, "/alerts/sos", "requestId", key());
    assertTrue(emergency.path("elderId").isNull());
    var e = post(
      u,
      "/elders",
      "fullName",
      "测试本人",
      "sex",
      "UNKNOWN",
      "birthDate",
      "1950-01-01",
      "address",
      "模拟地址",
      "healthStatus",
      "稳定",
      "contacts",
      List.of(of("mobile", phone, "name", "测试", "relation", "子女", "isPrimary", 1))
    );
    String id = e.get("id").asText();
    post(u, "/elders/" + id + "/submit", "version", 1);
    var r = get(a, "/admin/revisions?status=PENDING").get("items").get(0);
    post(a, "/admin/revisions/" + r.get("id").asText() + "/review", "decision", "APPROVED", "version", 1);
    post(a, "/elders/" + id + "/workers", "workerId", 3);
    var link = post(u, "/elders/" + id + "/invitations", "account", "family02");
    String f = login("family02"),
      path = "/links/" + link.get("id").asText();
    post(f, path + "/decision", "version", 0, "decision", "ACTIVE");
    get(f, "/elders/" + id);
    call(u, "DELETE", path, of("version", 1), 200);
    call(f, "GET", "/elders/" + id, null, 404);
    call(u, "PUT", "/me/password", of("oldPassword", pwd, "newPassword", "Z2" + name), 200);
    call(u, "GET", "/me", null, 401);
  }

  @Test
  void governance() {
    String a = login("admin01"),
      e = login("elder01"),
      w = login("worker01"),
      f = login("family01");
    String name = "w" + key().replace("-", "").substring(0, 12);
    String mobile = "18" + ThreadLocalRandom.current().nextInt(100000000, 999999999);
    var user = post(
      a,
      "/admin/users",
      "account",
      name,
      "role",
      "WORKER",
      "mobile",
      mobile,
      "nickname",
      "新网格员"
    );
    String tmp = user.get("temporaryPassword").asText();
    String staff = post("", "/auth/login", "identifier", name, "password", tmp).get("token").asText();
    call(staff, "GET", "/elders", null, 403);
    call(staff, "PUT", "/me/password", of("oldPassword", tmp, "newPassword", pwd), 200);
    String token = login(name);
    call(
      a,
      "PUT",
      "/admin/users/" + user.get("userId").asText() + "/status",
      of("enabled", 0, "reason", "测试停用", "version", 1),
      200
    );
    call(token, "GET", "/me", null, 401);
    var me = get(e, "/me");
    call(
      e,
      "PUT",
      "/me",
      of(
        "mobile",
        me.get("mobile").asText(),
        "nickname",
        me.get("nickname").asText(),
        "version",
        me.get("version").asInt(),
        "currentPassword",
        fixture("elder01")
      ),
      200
    );
    call(e, "PUT", "/me/preferences", of("largeText", 0), 200);
    var m = get(e, "/messages").get("items").get(0);
    call(e, "PUT", "/messages/" + m.get("id").asText() + "/read", of(), 200);
    var r = get(a, "/admin/rules");
    post(
      a,
      "/admin/rules",
      "revisionNo",
      r.get("revisionNo").asInt(),
      "settings",
      r.get("settings"),
      "reason",
      "验证版本化更新"
    );
    String req = key();
    String base = "/alerts/" + post(e, "/alerts/sos", "elderId", 1, "requestId", req).get("id").asText();
    get(e, "/alerts/by-request/" + req);
    post(e, base + "/supplements", "note", "补充地址", "version", 0, "requestId", key());
    post(w, base + "/accept", "roundNo", 1, "version", 1, "requestId", key());
    var trans = post(w, base + "/transfer-requests", "version", 2, "reason", "人员调度", "requestId", key());
    post(
      a,
      base + "/reject-transfer",
      "version",
      3,
      "reason",
      "继续处理",
      "transferActionId",
      trans.get("transferActionId").asText(),
      "requestId",
      key()
    );
    get(a, base + "/candidates");
    post(a, base + "/dispatch", "candidateId", 2, "reason", "家庭接管", "version", 4, "requestId", key());
    call(w, "POST", base + "/accept", of("roundNo", 1, "version", 5, "requestId", key()), 409);
    post(f, base + "/accept", "roundNo", 2, "version", 5, "requestId", key());
    var done = post(
      f,
      base + "/resolve",
      "outcome",
      "NORMAL",
      "resultText",
      "已联系",
      "version",
      6,
      "requestId",
      key()
    );
    post(
      e,
      base + "/feedback",
      "resolutionActionId",
      done.get("resolutionActionId").asText(),
      "decision",
      "DISPUTE",
      "comment",
      "请复核",
      "version",
      7,
      "requestId",
      key()
    );
    var again = post(
      f,
      base + "/resolve",
      "outcome",
      "FALSE_REQUEST",
      "resultText",
      "误触",
      "version",
      8,
      "requestId",
      key()
    );
    String action = again.get("resolutionActionId").asText();
    post(
      e,
      base + "/feedback",
      "resolutionActionId",
      action,
      "decision",
      "CONFIRM",
      "version",
      9,
      "requestId",
      key()
    );
    assertEquals(
      "FALSE_ALARM",
      post(
        a,
        base + "/review",
        "resolutionActionId",
        action,
        "decision",
        "FALSE_ALARM",
        "reason",
        "误报核实",
        "version",
        10,
        "requestId",
        key()
      )
        .get("status")
        .asText()
    );
    var dev = post(a, "/admin/devices", "serial", key(), "elderId", 1, "name", "模拟上报验证");
    String path = "/admin/devices/" + dev.get("id").asText();
    var event = post(
      a,
      path + "/simulate",
      "eventType",
      "ABNORMAL",
      "eventNo",
      key(),
      "occurredAt",
      Instant.now().toString()
    );
    call(
      a,
      "PUT",
      "/alerts/" + event.get("alertId").asText() + "/level",
      of("level", "L1", "version", 0, "requestId", key(), "reason", "升级测试"),
      200
    );
    post(a, path + "/rotate", "version", 0);
    call(a, "PUT", path + "/status", of("enabled", 0, "version", 1), 200);
    get(a, "/admin/device-events");
    get(a, "/admin/devices");
    var visit = post(w, "/visits", "elderId", 1, "scheduledAt", Instant.now().minusSeconds(7200).toString());
    String v = "/visits/" + visit.get("id").asText();
    post(a, v + "/reassign", "workerId", 7, "version", 0, "reason", "超时");
    post(a, v + "/cancel", "reason", "测试取消", "version", 1);
    for (String suffix : List.of("health", "checkins", "plans", "doses")) get(e, "/elders/1/" + suffix);
    get(a, "/admin/revisions/1");
    get(a, "/links");
    get(a, "/auth/session");
  }

  @Test
  void medication() {
    String e = login("elder01");
    var tasks = get(e, "/elders/1/doses").get("items");
    for (var task : tasks)
      if (task.path("status").asText().equals("NOTIFIED")) {
        post(
          e,
          "/doses/" + task.path("id").asText() + "/confirm",
          "version",
          task.get("version").asInt(),
          "status",
          "TAKEN"
        );
        return;
      }
    assertTrue(tasks.size() > 0);
  }

  @Test
  void timedReminder() throws Exception {
    // 使用过去的预约测试扫描任务，避免更改数据库时钟或直接伪造通知。
    String w=login("worker01"),a=login("admin01");
    String visit=post(w,"/visits","elderId","1","scheduledAt",Instant.now().minusSeconds(3600).toString()).get("id").asText();
    for(int retry=0;retry<21;retry++){
      JsonNode rows=get(a,"/messages?size=100").get("items");
      for(var m:rows){
        if("VISIT".equals(m.path("bizType").asText())&&visit.equals(m.path("bizId").asText())){
          post(a,"/visits/"+visit+"/cancel","version",0,"reason","已验证超时催办");
          return;
        }
      }
      Thread.sleep(2000);
    }
    fail("未在扫描窗口内收到探访逾期提醒");
  }

  @Test
  void care() {
    String a = login("admin01"),
      w = login("worker01"),
      e = login("elder01");
    String serial = key();
    var dev = post(a, "/admin/devices", "elderId", 1, "serial", serial, "name", "模拟设备");
    String auth = "device:" + serial + ":" + dev.path("deviceKey").asText();
    var event = of("eventNo", key(), "occurredAt", Instant.now().toString(), "eventType", "FALL");
    call(auth, "POST", "/device/events", event, 200);
    assertTrue(call(auth, "POST", "/device/events", event, 200).get("duplicate").asBoolean());
    event.put("eventType", "ABNORMAL");
    call(auth, "POST", "/device/events", event, 409);
    var visit = post(w, "/visits", "elderId", 1, "scheduledAt", Instant.now().toString());
    assertNotNull(
      post(
        w,
        "/visits/" + visit.get("id").asText() + "/checkin",
        "version",
        0,
        "abnormal",
        1,
        "conclusion",
        "发现异常"
      ).get("alertId")
    );
    assertEquals(post(e, "/elders/1/checkins"), post(e, "/elders/1/checkins"));
    var plan = post(
      e,
      "/elders/1/plans",
      "startDay",
      LocalDate.now().toString(),
      "localTime",
      "23:58",
      "drugName",
      "演示",
      "doseText",
      "示例"
    );
    call(e, "PUT", "/plans/" + plan.get("id").asText() + "/disable", of("version", 0), 200);
    post(
      e,
      "/elders/1/health",
      "metric",
      "TEMP",
      "valueMain",
      39,
      "measuredAt",
      Instant.now().toString(),
      "requestId",
      key()
    );
    assertFalse(get(w, "/elders/1/trend?metric=TEMP&days=7").get("points").isEmpty());
    get(a, "/admin/rules");
    get(a, "/admin/logs");
    get(e, "/elders");
    get(w, "/visits");
    get(e, "/alerts");
    get(a, "/admin/users");
    get(e, "/messages");
    post(e, "/auth/logout");
    call(e, "GET", "/me", null, 401);
  }
}
