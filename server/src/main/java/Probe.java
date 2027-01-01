import java.net.*;

public class Probe {

  public static void main(String[] args) throws Exception {
    var conn = (HttpURLConnection) new URI("http://127.0.0.1:9090/internal/health/ready")
      .toURL()
      .openConnection();
    conn.setConnectTimeout(2500);
    conn.setReadTimeout(3000);
    if (conn.getResponseCode() != 200) System.exit(1);
  }
}
