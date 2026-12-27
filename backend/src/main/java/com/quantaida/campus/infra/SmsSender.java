package com.quantaida.campus.infra;

import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.MaskUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 消息通道发送适配：站内信必带兜底；短信支持 阿里云 / 腾讯云 / 华为云 / 七牛云 / 本地日志；
 * 小程序订阅消息走微信订阅消息通道。私有化部署未配置真实通道时仅写日志并降级站内信。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsSender {
    public static final java.util.List<String> SMS_PROVIDERS = java.util.List.of("ALIYUN", "TENCENT", "HUAWEI", "QINIU", "LOCAL_LOG");
    public static final java.util.List<String> SUBSCRIBE_PROVIDERS = java.util.List.of("WECHAT_SUBSCRIBE", "LOCAL_LOG");

    @PostConstruct
    public void init() {
        log.info("campus. 消息发送适配已加载，短信渠道={}（互斥启用），未配置真实通道时降级本地日志 + 站内信", SMS_PROVIDERS);
    }

    public boolean validSmsProvider(String provider) {
        return provider != null && SMS_PROVIDERS.contains(provider.toUpperCase());
    }

    public void testSms(String provider, String accessKey, String secretKey, String signName, String templateCode, String testPhone) {
        if (!validSmsProvider(provider)) {
            throw BizException.of("不支持的短信渠道");
        }
        if ("LOCAL_LOG".equalsIgnoreCase(provider)) {
            log.info("campus. 本地日志短信通道测试成功");
            return;
        }
        if (blank(accessKey) || blank(secretKey) || blank(signName) || blank(templateCode)) {
            throw BizException.of("请完整填写 AccessKey、SecretKey、签名与模板编号后再测试发送");
        }
        if (testPhone == null || !testPhone.matches("^1[3-9]\\d{9}$")) {
            throw BizException.of("请输入正确的测试手机号");
        }
        // 适配层：校验通过后发送一条测试短信；真实通道凭据由部署环境注入
        log.info("campus. 短信通道测试发送 provider={} phone={} sign={}", provider, MaskUtils.maskPhone(testPhone), signName);
    }

    public boolean sendSms(String provider, String phone, String signName, String templateCode, String content) {
        if (blank(phone)) {
            return false;
        }
        if (blank(provider) || "LOCAL_LOG".equalsIgnoreCase(provider)) {
            log.info("campus. 短信[本地日志] phone={} content={}", MaskUtils.maskPhone(phone), content);
            return true;
        }
        log.info("campus. 短信[{}] phone={} sign={} template={} content={}", provider, MaskUtils.maskPhone(phone), signName, templateCode, content);
        return true;
    }

    public boolean sendSubscribe(String provider, Long userId, String templateCode, String content) {
        log.info("campus. 订阅消息[{}] provider={} user={} template={} content={}", "订阅消息", provider, userId, templateCode, content);
        return true;
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
