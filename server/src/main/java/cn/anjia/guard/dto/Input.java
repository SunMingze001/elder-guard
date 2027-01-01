package cn.anjia.guard.dto;

import static cn.anjia.guard.exception.Problem.*;

import cn.anjia.guard.entity.Row;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;

public class Input extends Row {

  public long uid;
  public String role = "",
    token = "",
    ip = "";

  public boolean admin() {
    return role.equals("ADMIN");
  }

  public boolean user() {
    return role.equals("USER");
  }

  public boolean worker() {
    return role.equals("WORKER");
  }

  public String need(String key) {
    String v = s(key);
    require(!v.isBlank() && v.length() <= 1000, "请检查字段 " + key);
    return v;
  }

  public String opt(String key, int len) {
    String v = s(key).trim();
    require(v.length() <= len, "内容过长 " + key);
    return v.isBlank() ? null : v;
  }

  public String text(String key, int len) {
    need(key);
    return opt(key, len);
  }

  public String choice(String key, String... options) {
    String v = need(key);
    require(List.of(options).contains(v), "无效选项 " + key);
    return v;
  }

  public int flag(String key) {
    return List.of("true", "1").contains(choice(key, "true", "false", "1", "0")) ? 1 : 0;
  }

  public long num(String key) {
    require(need(key).matches("[0-9]{1,18}"), "请输入数值 " + key);
    return n(key);
  }

  public String req() {
    return key("requestId");
  }

  public String key(String k) {
    String v = need(k);
    require(v.matches("[a-zA-Z0-9_-]{1,64}"), "无效编号");
    return v;
  }

  public void version(Row r) {
    check(num("version") == r.n("version"));
  }

  public String phone() {
    String v = need("mobile");
    require(v.matches("1[3-9][0-9]{9}"), "手机格式错误");
    return v;
  }

  public LocalDateTime time(String k) {
    return LocalDateTime.ofInstant(Instant.parse(need(k)), ZoneOffset.UTC);
  }

  public String payload() {
    return json(new TreeMap<>(this));
  }

  public static String json(Object o) {
    try {
      return new ObjectMapper().writeValueAsString(o);
    } catch (Exception ex) {
      throw new IllegalArgumentException();
    }
  }
}
