package cn.anjia.guard.service;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.utils.Secrets;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoginStateTest {
  @Test
  void correctPasswordDuringCooldownShowsRemainingTimeWithoutExtendingLock() {
    var service = new Accounts();
    service.redis = mock(StringRedisTemplate.class);
    service.db = mock(Store.class);
    var input = new Input();
    input.put("identifier", "sample01");
    input.put("password", Secrets.random());
    var row = Row.of("id", 1, "enabled", 1, "lockSeconds", 61,
      "passwordMd5", Secrets.md5(input.s("password")));
    when(service.db.find(anyString(),eq("sample01"),eq("sample01"))).thenReturn(row);
    Problem error = assertThrows(Problem.class, () -> service.handle("login",input,0));
    assertEquals(429,error.status);
    assertTrue(error.getMessage().contains("2 分钟"));
    verify(service.db).find(anyString(),eq("sample01"),eq("sample01"));
    verifyNoMoreInteractions(service.db);
  }
}
