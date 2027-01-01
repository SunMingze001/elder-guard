package cn.anjia.guard;

import static org.junit.jupiter.api.Assertions.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.utils.Secrets;
import org.junit.jupiter.api.Test;

class ContractTest {

  @Test
  void encoding() {
    assertEquals("900150983cd24fb0d6963f7d28e17f72", Secrets.md5("abc"));
    assertEquals(64, Secrets.random().length());
  }

  @Test
  void apiTypes() {
    assertEquals("123", Row.of("elder_id", 123).get("elderId"));
    assertEquals("0", Row.of("id", 0).get("id"));
  }

  @Test
  void validation() {
    Input d = new Input();
    d.put("mobile", "abc");
    assertThrows(RuntimeException.class, d::phone);
    d.put("mobile", "13900000000");
    assertEquals("13900000000", d.phone());
  }
}
