package uz.booking.bot.entity;

public enum BookingStatus {
    PENDING("⏳ Kutilmoqda"),
    CONFIRMED("✅ Tasdiqlangan"),
    CANCELLED("❌ Bekor qilingan"),
    COMPLETED("🏁 Yakunlangan");

    private final String label;

    BookingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return this == PENDING || this == CONFIRMED;
    }
}
