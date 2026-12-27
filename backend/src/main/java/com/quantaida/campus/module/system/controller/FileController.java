package com.quantaida.campus.module.system.controller;

import com.quantaida.campus.common.R;
import com.quantaida.campus.infra.storage.StorageService;
import com.quantaida.campus.module.system.entity.SysFile;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 文件上传（租户隔离路径 tenants/{id}/{module}/yyyyMMdd/，平台为 platform/...）。 */
@RestController
@RequestMapping("/api/tenant/files")
@RequiredArgsConstructor
public class FileController {
    private final StorageService storageService;

    @PostMapping("/upload")
    public R<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                         @RequestParam(defaultValue = "common") String module,
                                         @RequestParam(defaultValue = "false") boolean imageOnly) {
        SysFile sf = storageService.upload(file, module, imageOnly);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", sf.getId());
        m.put("fileName", sf.getFileName());
        m.put("originalName", sf.getOriginalName());
        m.put("url", sf.getUrl());
        m.put("path", sf.getPath());
        m.put("sizeBytes", sf.getSizeBytes());
        m.put("contentType", sf.getContentType());
        return R.ok(m);
    }

    @PostMapping("/upload-batch")
    public R<List<Map<String, Object>>> uploadBatch(@RequestParam("files") MultipartFile[] files,
                                                    @RequestParam(defaultValue = "common") String module,
                                                    @RequestParam(defaultValue = "true") boolean imageOnly) {
        if (files == null || files.length == 0) {
            return R.ok(List.of());
        }
        if (files.length > 9) {
            throw com.quantaida.campus.common.BizException.of("单次最多上传 9 个文件");
        }
        java.util.List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (MultipartFile f : files) {
            SysFile sf = storageService.upload(f, module, imageOnly);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", sf.getId());
            m.put("url", sf.getUrl());
            m.put("originalName", sf.getOriginalName());
            m.put("sizeBytes", sf.getSizeBytes());
            out.add(m);
        }
        return R.ok(out);
    }
}
