package cn.anjia.guard.mapper;

import cn.anjia.guard.entity.Row;
import java.util.*;
import org.apache.ibatis.annotations.*;

@Mapper
public interface DataMapper {
  List<Row> select(@Param("statement") String sql, @Param("values") Object[] args);
  int change(@Param("statement") String sql, @Param("values") Object[] args);

  @Select("SELECT LAST_INSERT_ID()")
  long lastId();
}
