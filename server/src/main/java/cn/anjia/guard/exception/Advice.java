package cn.anjia.guard.exception;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class Advice {

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Result> handle(Exception e, jakarta.servlet.http.HttpServletResponse res) {
    int c = 500;
    String m = "系统繁忙，请稍后重试";
    if (e instanceof Problem p) {
      c = p.status;
      m = p.getMessage();
    } else if (e instanceof DuplicateKeyException || e instanceof ConcurrencyFailureException) {
      c = 409;
      m = "记录重复或已被其他人处理";
    } else if (
      e instanceof IllegalArgumentException ||
      e instanceof DateTimeException ||
      e instanceof DataIntegrityViolationException ||
      e instanceof org.springframework.web.ErrorResponse ||
      e instanceof org.springframework.http.converter.HttpMessageNotReadableException ||
      e instanceof org.springframework.web.multipart.MultipartException
    ) {
      c = 400;
      m = "参数格式、范围或文件大小不正确";
    }
    if (c == 500) org.slf4j.LoggerFactory.getLogger(getClass()).error(
      "trace={} 异常 {} 位置 {}",
      res.getHeader("X-Trace-Id"),
      e.getClass(),
      Arrays.stream(e.getStackTrace())
        .filter(x -> x.getClassName().startsWith("cn.anjia"))
        .findFirst()
    );
    return ResponseEntity.status(c).body(new Result(c * 100 + 1, m, null));
  }
}
