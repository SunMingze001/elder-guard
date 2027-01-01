package cn.anjia.guard;

import org.springframework.boot.*;

@org.springframework.boot.autoconfigure.SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class GuardApplication {

  public static void main(String[] args) {
    SpringApplication.run(GuardApplication.class, args);
  }
}
