package uz.booking.bot.bot;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class MessageFormatterTest {

    @Test
    void formatPrice_formatsWithSpacesAndSom() {
        assertThat(MessageFormatter.formatPrice(new BigDecimal("250000.00"))).isEqualTo("250 000 so'm");
        assertThat(MessageFormatter.formatPrice(new BigDecimal("50000"))).isEqualTo("50 000 so'm");
    }

    @Test
    void formatDate_formatsInUzbekLatin() {
        LocalDate date = LocalDate.of(2026, 12, 29); // Seshanba
        assertThat(MessageFormatter.formatDate(date)).isEqualTo("29-dekabr, Seshanba");
    }

    @Test
    void escapeHtml_escapesSpecialCharacters() {
        assertThat(MessageFormatter.escapeHtml("<script>&\"test\""))
                .isEqualTo("&lt;script&gt;&amp;\"test\"");
    }
}
