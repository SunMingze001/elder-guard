package cn.anjia.guard.vo;

public record Result(int code, String message, Object data) {
  public static Result ok(Object o) {
    return new Result(0, "成功", o);
  }
}
