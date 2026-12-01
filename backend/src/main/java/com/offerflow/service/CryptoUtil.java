package com.offerflow.service;

import com.offerflow.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 投递凭证字段级加密：AES-256-GCM。
 * 密文格式 = Base64(12 字节 IV + GCM 密文含 16 字节认证 tag)。
 * 密钥来自环境变量 CRED_ENCRYPTION_KEY（Base64 的 32 字节），绝不进仓库。
 */
@Component
public class CryptoUtil {

    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public CryptoUtil(@Value("${app.credential-key:}") String base64Key) {
        this.key = (base64Key == null || base64Key.isBlank())
                ? null
                : new SecretKeySpec(Base64.getDecoder().decode(base64Key), "AES");
    }

    public String encrypt(String plain) {
        requireKey();
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ByteBuffer buf = ByteBuffer.allocate(iv.length + ct.length);
            buf.put(iv).put(ct);
            return Base64.getEncoder().encodeToString(buf.array());
        } catch (Exception e) {
            throw new BusinessException(500, "凭证加密失败");
        }
    }

    public String decrypt(String cipherText) {
        requireKey();
        try {
            byte[] raw = Base64.getDecoder().decode(cipherText);
            ByteBuffer buf = ByteBuffer.wrap(raw);
            byte[] iv = new byte[IV_LENGTH];
            buf.get(iv);
            byte[] ct = new byte[buf.remaining()];
            buf.get(ct);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(ct), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new BusinessException(500, "凭证解密失败（密钥不匹配或数据损坏）");
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new BusinessException(500, "未配置 CRED_ENCRYPTION_KEY，凭证功能不可用");
        }
    }
}
