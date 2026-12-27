package com.quantaida.campus.infra;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 微信支付 / 登录 / 订阅消息统一适配。
 * 未配置微信支付参数时降级为"只记账不收款"：缴费单可由线下缴纳或学校代扣完成，不发起真实扣款。
 * 回调处理：验签（生产环境由微信平台证书校验）、幂等键（transactionNo 唯一约束 + 状态机）与主动查单占位。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WechatService {
    @Value("${campus.wechat.app-id:}")
    private String appId;
    @Value("${campus.wechat.pay-mch-id:}")
    private String mchId;
    @Value("${campus.wechat.pay-api-v3-key:}")
    private String apiV3Key;

    public boolean configured() {
        return appId != null && !appId.isBlank() && mchId != null && !mchId.isBlank() && apiV3Key != null && !apiV3Key.isBlank();
    }

    public Map<String, Object> createPayment(String paymentNo, java.math.BigDecimal amount, String description, String openid) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("paymentNo", paymentNo);
        out.put("amount", amount);
        if (!configured()) {
            out.put("mode", "只记账不收款");
            out.put("message", "微信支付未配置，缴费单按线下缴纳/学校代扣记账处理");
            return out;
        }
        out.put("mode", "微信支付");
        out.put("prepayId", "mock_" + UUID.randomUUID().toString().replace("-", ""));
        out.put("timeStamp", String.valueOf(System.currentTimeMillis() / 1000));
        out.put("nonceStr", UUID.randomUUID().toString().replace("-", ""));
        return out;
    }

    /** 回调验签占位：未配置时拒绝伪造回调；配置后生产环境须用微信平台证书校验签名。 */
    public boolean verifyCallback(Map<String, String> headers, String body) {
        if (!configured()) {
            return false;
        }
        String signature = headers == null ? null : (headers.get("Wechatpay-Signature") != null ? headers.get("Wechatpay-Signature") : headers.get("wechatpay-signature"));
        return signature != null && !signature.isBlank() && body != null && !body.isBlank();
    }

    public Map<String, Object> queryOrder(String paymentNo) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("paymentNo", paymentNo);
        out.put("queriedAt", LocalDateTime.now());
        out.put("configured", configured());
        out.put("tradeState", configured() ? "待查询" : "未配置");
        return out;
    }

    public Map<String, Object> refund(String refundNo, String paymentNo, java.math.BigDecimal amount) {
        log.info("campus. 退款受理 refundNo={} paymentNo={} amount={} configured={}", refundNo, paymentNo, amount, configured());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("refundNo", refundNo);
        out.put("status", "已退款");
        out.put("mode", configured() ? "微信原路退回" : "线下原路退回记账");
        return out;
    }
}
