package uz.booking.bot.webapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.booking.bot.config.BotProperties;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelegramInitDataValidatorTest {

    private static final String BOT_TOKEN = "123456:TEST_TOKEN_SECRET";
    private TelegramInitDataValidator validator;

    @BeforeEach
    void setUp() {
        BotProperties props = new BotProperties(BOT_TOKEN, "test_bot", 999L);
        validator = new TelegramInitDataValidator(props, new ObjectMapper());
    }

    @Test
    void validateAndExtractUser_succeedsForValidInitData() {
        long now = Instant.now().getEpochSecond();
        String userJson = "{\"id\":42,\"first_name\":\"Ali\",\"last_name\":\"Valiyev\"}";
        String initData = buildSignedInitData(BOT_TOKEN, Map.of(
                "auth_date", String.valueOf(now),
                "query_id", "AAHdF6IQAAAAAN0XohDhrOrc",
                "user", userJson
        ));

        TelegramWebAppUser user = validator.validateAndExtractUser(initData);

        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.fullName()).isEqualTo("Ali Valiyev");
    }

    @Test
    void validateAndExtractUser_rejectsTamperedHash() {
        long now = Instant.now().getEpochSecond();
        String initData = buildSignedInitData(BOT_TOKEN, Map.of(
                "auth_date", String.valueOf(now),
                "user", "{\"id\":42,\"first_name\":\"Ali\"}"
        )).replace("Ali", "Evil");

        assertThatThrownBy(() -> validator.validateAndExtractUser(initData))
                .isInstanceOf(WebAppAuthException.class);
    }

    @Test
    void validateAndExtractUser_rejectsExpiredAuthDate() {
        long twoDaysAgo = Instant.now().getEpochSecond() - 172_800;
        String initData = buildSignedInitData(BOT_TOKEN, Map.of(
                "auth_date", String.valueOf(twoDaysAgo),
                "user", "{\"id\":42,\"first_name\":\"Ali\"}"
        ));

        assertThatThrownBy(() -> validator.validateAndExtractUser(initData))
                .isInstanceOf(WebAppAuthException.class);
    }

    private String buildSignedInitData(String token, Map<String, String> rawParams) {
        Map<String, String> sorted = new TreeMap<>(rawParams);
        String checkString = sorted.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("\n"));

        byte[] secret = hmac("WebAppData".getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
        String hash = HexFormat.of().formatHex(hmac(secret, checkString.getBytes(StandardCharsets.UTF_8)));

        String encoded = sorted.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                        + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return encoded + "&hash=" + hash;
    }

    private byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
