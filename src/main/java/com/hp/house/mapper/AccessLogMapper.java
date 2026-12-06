package com.hp.house.mapper;

import com.hp.house.entity.AccessLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AccessLogMapper {
    int insert(AccessLog log);

    List<AccessLog> findPage(
        @Param("event") String event, @Param("username") String username,
        @Param("ip") String ip, @Param("keyword") String keyword,
        @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
        @Param("offset") int offset, @Param("size") int size
    );

    long countByConditions(
        @Param("event") String event, @Param("username") String username,
        @Param("ip") String ip, @Param("keyword") String keyword,
        @Param("start") LocalDateTime start, @Param("end") LocalDateTime end
    );

    int deleteBefore(@Param("before") LocalDateTime before);

    /** 导出用：不分页，返回条件内全部（SQL 侧有硬上限兜底） */
    List<AccessLog> findByConditions(
        @Param("event") String event, @Param("username") String username,
        @Param("ip") String ip, @Param("keyword") String keyword,
        @Param("start") LocalDateTime start, @Param("end") LocalDateTime end
    );

}
