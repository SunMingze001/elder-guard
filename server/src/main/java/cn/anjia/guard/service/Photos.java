package cn.anjia.guard.service;

import static cn.anjia.guard.entity.Row.of;
import static cn.anjia.guard.exception.Problem.*;
import static cn.anjia.guard.utils.Secrets.*;

import cn.anjia.guard.dto.Input;
import cn.anjia.guard.entity.Row;
import cn.anjia.guard.exception.Problem;
import cn.anjia.guard.service.*;
import cn.anjia.guard.vo.Result;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.imageio.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class Photos {

  @Autowired
  Store db;

  final Path dir = Path.of("/srv/uploads");

  public Row upload(Input d, long id) {
    MultipartFile file = (MultipartFile) d.get("file");
    require(!file.isEmpty() && file.getSize() <= 5242880, "图片过大或为空");
    try (var stream = ImageIO.createImageInputStream(file.getInputStream())) {
      var readers = ImageIO.getImageReaders(stream);
      require(readers.hasNext(), "图片格式不支持");
      var reader = readers.next();
      try {
        reader.setInput(stream);
        require(
          Set.of("JPEG", "PNG").contains(reader.getFormatName().toUpperCase(Locale.ROOT)),
          "仅允许 JPEG 或 PNG"
        );
        int w = reader.getWidth(0),
          h = reader.getHeight(0);
        require((long) w * h <= 12000000, "像素过大");
        var src = reader.read(0);
        double scale = Math.min(1, 1000.0 / Math.max(w, h));
        var pic = new BufferedImage(
          Math.max(1, (int) (w * scale)),
          Math.max(1, (int) (h * scale)),
          BufferedImage.TYPE_INT_RGB
        );
        var g = pic.createGraphics();
        g.drawImage(src, 0, 0, pic.getWidth(), pic.getHeight(), null);
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(pic, "jpeg", out);
        require(out.size() <= 1048576, "请压缩图片");
        String key = random() + ".jpg";
        Files.write(dir.resolve(key), out.toByteArray(), StandardOpenOption.CREATE_NEW);
        long fid = db.add(
          "insert into media_file(alert_id,uploader_id,storage_key,mime,bytes,status,expires_at) values(?,?,?,'image/jpeg',?,'TEMP',now()+interval 1 day)",
          id,
          d.uid,
          key,
          out.size()
        );
        return of("fileId", fid);
      } finally {
        reader.dispose();
      }
    } catch (IOException e) {
      throw new Problem(400, "图片处理失败");
    }
  }

  public Row read(Row f) {
    try {
      return of(
        "mime",
        f.s("mime"),
        "base64",
        Base64.getEncoder().encodeToString(Files.readAllBytes(dir.resolve(f.s("storageKey"))))
      );
    } catch (IOException e) {
      throw new Problem(404, "图片不可用");
    }
  }

  public void expire() {
    for (Row f : db.list(
      "select * from media_file where status='TEMP' and expires_at<now() limit 50 for update"
    )) {
      try {
        Files.deleteIfExists(dir.resolve(f.s("storageKey")));
        db.run("update media_file set status='EXPIRED' where id=?", f.id());
      } catch (IOException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
