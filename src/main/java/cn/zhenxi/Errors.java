package cn.zhenxi;

import java.util.Map;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
class Errors {

  @ExceptionHandler(SecurityException.class)
  ResponseEntity<?> denied(SecurityException e) {
    return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
  }

  @ExceptionHandler(
    {
      IllegalArgumentException.class,
      DataIntegrityViolationException.class,
      MultipartException.class,
      HttpMessageNotReadableException.class,
      java.io.IOException.class,
    }
  )
  ResponseEntity<?> bad(Exception e) {
    String msg = "请求或文件格式无效";
    if (e instanceof IllegalArgumentException) msg = e.getMessage();
    if (e instanceof DataIntegrityViolationException) msg =
      "存在关联记录或字段不符合数据库要求";
    if (e instanceof DuplicateKeyException) msg = "该名称已存在";
    if (e instanceof MultipartException) msg = "上传文件过大或格式错误";
    return ResponseEntity.badRequest().body(
      Map.of("error", msg == null ? "参数无效" : msg)
    );
  }
}
