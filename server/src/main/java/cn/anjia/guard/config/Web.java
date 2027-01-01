package cn.anjia.guard.config;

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
import org.springframework.boot.actuate.health.*;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class Web implements WebMvcConfigurer {

  @Autowired
  cn.anjia.guard.interceptor.Auth auth;

  public void addInterceptors(InterceptorRegistry r) {
    r.addInterceptor(auth).addPathPatterns("/api/v1/**");
  }

  @Bean
  HealthIndicator seed(Store db) {
    return () ->
      db.find("select id from rule_version where revision_no=1") != null
        ? Health.up().build()
        : Health.down().build();
  }
}
