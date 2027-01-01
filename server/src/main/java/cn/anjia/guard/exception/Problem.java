package cn.anjia.guard.exception;

public class Problem extends RuntimeException {

  public final int status;

  public Problem(int s, String message) {
    super(message);
    status = s;
  }

  public static void require(boolean b, String msg) {
    if (!b) throw new Problem(400, msg);
  }

  public static void allow(boolean b) {
    if (!b) throw new Problem(403, "没有操作权限");
  }

  public static void check(boolean b) {
    if (!b) throw new Problem(409, "状态已变化，请刷新后再试");
  }
}
