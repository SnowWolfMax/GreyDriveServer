package com.greydrive.tag;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FileTagRepository extends JpaRepository<FileTag, Long> {

    List<FileTag> findByFileId(Long fileId);

    boolean existsByFileIdAndTagId(Long fileId, Long tagId);

    @Modifying(flushAutomatically = true)
    @Query("delete from FileTag ft where ft.fileId = :fileId")
    void deleteByFileId(@Param("fileId") Long fileId);

    @Modifying(flushAutomatically = true)
    @Query("delete from FileTag ft where ft.tagId = :tagId")
    void deleteByTagId(@Param("tagId") Long tagId);

    @Query("select ft.fileId from FileTag ft where ft.tagId = :tagId")
    List<Long> findFileIdsByTagId(@Param("tagId") Long tagId);
}
