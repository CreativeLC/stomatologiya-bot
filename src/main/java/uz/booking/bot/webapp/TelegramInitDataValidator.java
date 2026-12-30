package uz.booking.bot.webapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uz.booking.bot.config.BotProperties;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class TelegramInitDataValidator {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final long MAX_AGE_SECONDS = 86_400; // 24 soat

    private final BotProperties botProperties;
    private final ObjectMapper objectMapper;

    public TelegramWebAppUser validateAndExtractUser(String initData) {
        if (initData == null || initData.isBlank()) {
            throw new WebAppAuthException("Telegram initData topilmadi. Ilovani Telegram bot ichidan oching.");
        }

        Map<String, String> params = parseQueryString(initData);
        String providedHash = params.remove("hash");
        if (providedHash == null || providedHash.isBlank()) {
            throw new WebAppAuthException("Telegram imzosi (hash) topilmadi.");
        }

        String dataCheckString = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("\n"));

        byte[] secretKey = hmacSha256(
                "WebAppData".getBytes(StandardCharsets.UTF_8),
                botProperties.token().getBytes(StandardCharsets.UTF_8)
        );
        byte[] computed = hmacSha256(secretKey, dataCheckString.getBytes(StandardCharsets.UTF_8));
        String computedHex = HexFormat.of().formatHex(computed);

        boolean valid = MessageDigest.isEqual(
                computedHex.getBytes(StandardCharsets.UTF_8),
                providedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            throw new WebAppAuthException("Telegram ma'lumotlari tasdiqlanmadi.");
        }

        String authDateStr = params.get("auth_date");
        if (authDateStr == null) {
            throw new WebAppAuthException("auth_date topilmadi.");
        }
        try {
            long authDate = Long.parseLong(authDateStr);
            long now = Instant.now().getEpochSecond();
            if (now - authDate > MAX_AGE_SECONDS || authDate - now > 300) {
                throw new WebAppAuthException("Sessiya muddati tugadi. Mini App ni qaytadan oching.");
            }
        } catch (NumberFormatException e) {
            throw new WebAppAuthException("auth_date noto'g'ri formatda.");
        }

        String userJson = params.get("user");
        if (userJson == null || userJson.isBlank()) {
            throw new WebAppAuthException("Foydalanuvchi ma'lumotlari topilmadi.");
        }
        try {
            JsonNode node = objectMapper.readTree(userJson);
            if (!node.hasNonNull("id")) {
                throw new WebAppAuthException("Foydalanuvchi ID topilmadi.");
            }
            long id = node.get("id").asLong();
            String first = node.hasNonNull("first_name") ? node.get("first_name").asText("").trim() : "";
            String last = node.hasNonNull("last_name") ? node.get("last_name").asText("").trim() : "";
            String fullName = (first + " " + last).trim();
            if (fullName.isEmpty()) {
                fullName = "Foydalanuvchi";
            }
            return new TelegramWebAppUser(id, fullName);
        } catch (WebAppAuthException e) {
            throw e;
        } catch (Exception e) {
            throw new WebAppAuthException("Foydalanuvchi ma'lumotlarini o'qib bo'lmadi.");
        }
    }

    private Map<String, String> parseQueryString(String query) {
        Map<String, String> map = new TreeMap<>();
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int idx = pair.indexOf('=');
            if (idx <= 0) {
                continue;
            }
            String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
            map.put(key, value);
        }
        return map;
    }

    private byte[] hmacSha256(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(key, HMAC_SHA256));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 hisoblashda xatolik", e);
        }
    }
}
