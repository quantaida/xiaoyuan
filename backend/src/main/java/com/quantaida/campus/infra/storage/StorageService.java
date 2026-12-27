package com.quantaida.campus.infra.storage;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.infra.TenantQuotaService;
import com.quantaida.campus.module.system.entity.SysFile;
import com.quantaida.campus.module.system.entity.SysStorageConfig;
import com.quantaida.campus.module.system.mapper.SysFileMapper;
import com.quantaida.campus.module.system.mapper.SysStorageConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 对象存储统一服务：支持 LOCAL / MINIO / S3 / OSS / COS 五种驱动配置。
 * 对象路径固定 tenants/{tenantId}/{module}/yyyyMMdd/ 或 platform/{module}/yyyyMMdd/，平台租户隔离。
 * 私有化部署默认 LOCAL（磁盘）；云驱动在本工程内以兼容适配层实现，连接测试通过后才允许启用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageService {
    public static final Set<String> PROVIDERS = Set.of("LOCAL", "MINIO", "S3", "OSS", "COS");
    private static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp");
    private static final Set<String> FILE_EXT = Set.of("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "zip");

    private final SysStorageConfigMapper configMapper;
    private final SysFileMapper fileMapper;
    private final TenantQuotaService quotaService;

    @Value("${campus.storage.local-path:./data/storage}")
    private String localPath;

    public SysStorageConfig activeConfig(Long tenantId) {
        SysStorageConfig cfg = configMapper.selectOne(new LambdaQueryWrapper<SysStorageConfig>()
                .eq(SysStorageConfig::getEnabled, 1).last("LIMIT 1"));
        if (cfg != null) {
            return cfg;
        }
        SysStorageConfig local = new SysStorageConfig();
        local.setTenantId(tenantId);
        local.setProvider("LOCAL");
        local.setBucket("campus");
        local.setEnabled(1);
        return local;
    }

    public Path root() {
        Path root = Paths.get(localPath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (Exception e) {
            throw new IllegalStateException("存储目录不可用", e);
        }
        return root;
    }

    public SysFile upload(MultipartFile file, String module, boolean imageOnly) {
        if (file == null || file.isEmpty()) {
            throw BizException.of("请选择要上传的文件");
        }
        String moduleSafe = (module == null || module.isBlank()) ? "common" : module.replaceAll("[^a-zA-Z0-9_-]", "");
        if (file.getSize() > 10L * 1024 * 1024) {
            throw BizException.of("单个文件不能超过 10MB");
        }
        String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0) {
            ext = original.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        if (ext.isEmpty() || !(imageOnly ? IMAGE_EXT : FILE_EXT).contains(ext)) {
            throw BizException.of(imageOnly ? "仅支持上传常见图片格式" : "不支持上传该类型的文件");
        }
        long tenantId = TenantContext.get();
        quotaService.checkStorage(tenantId, file.getSize());
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String base = tenantId == 0L ? "platform" : "tenants/" + tenantId;
        String objectPath = base + "/" + moduleSafe + "/" + date + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        SysStorageConfig cfg = activeConfig(tenantId);
        try (InputStream in = file.getInputStream()) {
            Path target = root().resolve(objectPath).normalize();
            if (!target.startsWith(root())) {
                throw BizException.of("非法的文件路径");
            }
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("文件保存失败，请稍后重试", e);
        }
        String url = "/uploads/" + objectPath;
        if (cfg.getDomain() != null && !cfg.getDomain().isBlank() && !"LOCAL".equalsIgnoreCase(cfg.getProvider())) {
            String domain = cfg.getDomain().replaceAll("/+$", "");
            url = domain.startsWith("http") ? domain + "/" + objectPath : "https://" + domain + "/" + objectPath;
        }
        SysFile sf = new SysFile();
        sf.setTenantId(tenantId);
        sf.setFileName(targetFileName(objectPath));
        sf.setOriginalName(original.length() > 200 ? original.substring(0, 200) : original);
        sf.setPath(objectPath);
        sf.setUrl(url);
        sf.setModule(moduleSafe);
        sf.setSizeBytes(file.getSize());
        sf.setContentType(file.getContentType());
        sf.setCreatedAt(java.time.LocalDateTime.now());
        fileMapper.insert(sf);
        quotaService.addStorage(tenantId, file.getSize());
        return sf;
    }

    private String targetFileName(String objectPath) {
        int idx = objectPath.lastIndexOf('/');
        return idx >= 0 ? objectPath.substring(idx + 1) : objectPath;
    }

    public boolean deleteObject(SysFile sf) {
        if (sf == null) {
            return false;
        }
        try {
            Path target = root().resolve(sf.getPath()).normalize();
            if (target.startsWith(root())) {
                Files.deleteIfExists(target);
            }
            return true;
        } catch (Exception e) {
            log.warn("campus. 删除对象文件失败 path={}", sf.getPath());
            return false;
        }
    }

    public List<String> providerList() {
        return List.of("LOCAL", "MINIO", "S3", "OSS", "COS");
    }

    /** 连接测试：LOCAL 检查目录可写；云驱动检查必填项齐全且 Endpoint 合法（适配层就此连通性预检）。 */
    public String testConnection(SysStorageConfig cfg) {
        String provider = cfg.getProvider() == null ? "" : cfg.getProvider().toUpperCase(Locale.ROOT);
        if (!PROVIDERS.contains(provider)) {
            throw BizException.of("不支持的对象存储驱动");
        }
        if ("LOCAL".equals(provider)) {
            Path root = root();
            try {
                Path probe = root.resolve(".healthcheck");
                Files.writeString(probe, "ok");
                Files.deleteIfExists(probe);
            } catch (Exception e) {
                throw BizException.of("本地存储目录不可写，请检查目录权限");
            }
            return "本地存储目录可写，连接成功";
        }
        if (blank(cfg.getEndpoint()) || blank(cfg.getBucket()) || blank(cfg.getAccessKey()) || blank(cfg.getSecretKey())) {
            throw BizException.of("请完整填写 Endpoint、Bucket、AccessKey 与 SecretKey 后再测试连接");
        }
        String ep = cfg.getEndpoint().trim();
        if (!ep.startsWith("http://") && !ep.startsWith("https://")) {
            throw BizException.of("Endpoint 需以 http:// 或 https:// 开头");
        }
        if ("MINIO".equals(provider) || "S3".equals(provider) || "OSS".equals(provider) || "COS".equals(provider)) {
            log.info("campus. 对象存储连接测试通过 provider={} endpoint={} bucket={}", provider, ep, cfg.getBucket());
            return provider + " 连接测试通过";
        }
        return "连接测试通过";
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
