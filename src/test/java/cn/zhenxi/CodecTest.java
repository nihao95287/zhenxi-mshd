package cn.zhenxi;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class CodecTest {

  private final Codec codec;
  private final String code = "632626200206202105220204001010302001";

  CodecTest() throws Exception {
    codec = new Codec(new ObjectMapper(), null);
  }

  @Test
  void sample() {
    var row = codec.fields(code, "果洛新村");
    assertEquals("2021-05-22 02:04:00", row.get("date"));
    assertEquals("后方地震应急指挥部", row.get("source"));
    assertEquals("一般损坏面积", row.get("indicator"));
  }

  @Test
  void leapDay() {
    assertThrows(IllegalArgumentException.class, () ->
      codec.fields(code.replace("0522", "0229"), "测试")
    );
    assertDoesNotThrow(() ->
      codec.fields(code.replace("20210522", "20240229"), "测试")
    );
  }

  @Test
  void invalidCodes() {
    for (String invalid : new String[] {
      code + "0",
      code.substring(1),
      code.substring(0, 30) + "599001",
      code.substring(0, 30) + "201003",
    })
      assertThrows(IllegalArgumentException.class, () ->
        codec.fields(invalid, "测试")
      );
  }

  @Test
  void secondaryHazard() {
    var row = codec.fields(code.substring(0, 30) + "504002", "测试");
    assertEquals("岩溶塌陷", row.get("category"));
    assertEquals("灾害范围", row.get("indicator"));
  }
}
