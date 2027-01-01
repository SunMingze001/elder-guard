package cn.anjia.guard.entity;

import java.time.*;
import java.util.*;

public class Row extends LinkedHashMap<String, Object> {

  // 统一下划线转驼峰，长主键采用字符串，时间采用 UTC。
  public Object put(String k, Object v) {
    String key = java.util.regex.Pattern.compile("_([a-z])")
      .matcher(k)
      .replaceAll(m -> m.group(1).toUpperCase());
    if (v != null && (key.equals("id") || key.endsWith("Id") || key.endsWith("By"))) v = v.toString();
    if (v instanceof LocalDateTime t) v = t.toInstant(ZoneOffset.UTC).toString();
    if (v instanceof java.sql.Timestamp t) v = t.toInstant().toString();
    if (v instanceof byte[] b) v = new String(b, java.nio.charset.StandardCharsets.UTF_8);
    return super.put(key, v);
  }

  public String s(String key) {
    return Objects.toString(get(key), "");
  }

  public long n(String key) {
    return s(key).isEmpty() ? 0 : Long.parseLong(s(key));
  }

  public long id() {
    return n("id");
  }

  public boolean yes(String key) {
    return Set.of("1", "true").contains(s(key));
  }

  public boolean is(String key, String v) {
    return s(key).equals(v);
  }

  public static Row of(Object... args) {
    Row r = new Row();
    for (int i = 0; i < args.length; i += 2) r.put((String) args[i], args[i + 1]);
    return r;
  }
}
