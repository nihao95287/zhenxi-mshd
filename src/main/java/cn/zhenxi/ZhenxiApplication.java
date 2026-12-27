package cn.zhenxi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ZhenxiApplication {

  public static void main(String[] args) {
    SpringApplication.run(ZhenxiApplication.class, args);
  }
}
