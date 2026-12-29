package uz.booking.bot.bot;

import uz.booking.bot.config.AppProperties;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.entity.WorkingHours;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class MessageFormatter {

    public static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private static final String[] MONTHS_UZ = {
            "yanvar", "fevral", "mart", "aprel", "may", "iyun",
            "iyul", "avgust", "sentabr", "oktabr", "noyabr", "dekabr"
    };

    private static final String[] DAYS_UZ = {
            "Dushanba", "Seshanba", "Chorshanba", "Payshanba", "Juma", "Shanba", "Yakshanba"
    };

    private static final String[] DAYS_SHORT_UZ = {
            "Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya"
    };

    private MessageFormatter() {
    }

    public static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    public static String dayName(int dayOfWeek) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            return String.valueOf(dayOfWeek);
        }
        return DAYS_UZ[dayOfWeek - 1];
    }

    public static String dayShortName(DayOfWeek dayOfWeek) {
        return DAYS_SHORT_UZ[dayOfWeek.getValue() - 1];
    }

    public static String formatDate(LocalDate date) {
        String month = MONTHS_UZ[date.getMonthValue() - 1];
        String day = dayName(date.getDayOfWeek().getValue());
        return date.getDayOfMonth() + "-" + month + ", " + day;
    }

    public static String formatShortDateButton(LocalDate date, LocalDate today) {
        String prefix;
        if (date.equals(today)) {
            prefix = "Bugun ";
        } else if (date.equals(today.plusDays(1))) {
            prefix = "Ertaga ";
        } else {
            prefix = dayShortName(date.getDayOfWeek()) + " ";
        }
        return prefix + String.format("%02d.%02d", date.getDayOfMonth(), date.getMonthValue());
    }

    public static String formatTime(LocalTime time) {
        return time.format(TIME_FMT);
    }

    public static String formatPrice(BigDecimal price) {
        if (price == null) {
            return "0 so'm";
        }
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(' ');
        DecimalFormat df = new DecimalFormat("#,##0", symbols);
        BigDecimal rounded = price.setScale(0, RoundingMode.HALF_UP);
        return df.format(rounded) + " so'm";
    }

    public static String servicesListMessage(String clinicName, List<ServiceEntity> services) {
        StringBuilder sb = new StringBuilder();
        sb.append("🦷 <b>").append(escapeHtml(clinicName)).append(" — Xizmatlar va narxlar</b>\n\n");
        if (services.isEmpty()) {
            sb.append("Hozircha faol xizmatlar mavjud emas.");
            return sb.toString();
        }
        int idx = 1;
        for (ServiceEntity s : services) {
            sb.append(idx++).append(". <b>").append(escapeHtml(s.getName())).append("</b>\n");
            sb.append("   ⏱ Davomiyligi: ").append(s.getDurationMinutes()).append(" daqiqa\n");
            sb.append("   💰 Narxi: ").append(formatPrice(s.getPrice())).append("\n\n");
        }
        sb.append("Navbat olish uchun quyidagi tugmani bosing 👇");
        return sb.toString();
    }

    public static String contactMessage(AppProperties.ClinicProperties clinic, List<WorkingHours> hours) {
        StringBuilder sb = new StringBuilder();
        sb.append("🏥 <b>").append(escapeHtml(clinic.name())).append("</b>\n\n");
        sb.append("📍 <b>Manzil:</b> ").append(escapeHtml(clinic.address())).append("\n");
        sb.append("📞 <b>Telefon:</b> ").append(escapeHtml(clinic.phone())).append("\n");
        if (clinic.telegram() != null && !clinic.telegram().isBlank()) {
            sb.append("✈️ <b>Telegram:</b> ").append(escapeHtml(clinic.telegram())).append("\n");
        }
        if (clinic.mapUrl() != null && !clinic.mapUrl().isBlank()) {
            sb.append("🗺 <a href=\"").append(escapeHtml(clinic.mapUrl())).append("\">Xaritada ko'rish</a>\n");
        }
        sb.append("\n🕐 <b>Ish vaqti:</b>\n");
        for (WorkingHours wh : hours) {
            sb.append("• ").append(dayName(wh.getDayOfWeek())).append(": ");
            if (wh.isDayOff()) {
                sb.append("Dam olish kuni\n");
            } else {
                sb.append(formatTime(wh.getOpenTime())).append(" – ").append(formatTime(wh.getCloseTime())).append("\n");
            }
        }
        return sb.toString();
    }

    public static String bookingConfirmPreview(ServiceEntity service, LocalDate date, LocalTime startTime) {
        LocalTime endTime = startTime.plusMinutes(service.getDurationMinutes());
        return "📝 <b>Navbatni tasdiqlang</b>\n\n"
                + "🦷 <b>Xizmat:</b> " + escapeHtml(service.getName()) + "\n"
                + "📅 <b>Sana:</b> " + formatDate(date) + "\n"
                + "🕐 <b>Vaqt:</b> " + formatTime(startTime) + " – " + formatTime(endTime)
                + " (" + service.getDurationMinutes() + " daq)\n"
                + "💰 <b>Narxi:</b> " + formatPrice(service.getPrice()) + "\n\n"
                + "Barcha ma'lumotlar to'g'rimi?";
    }

    public static String bookingCreatedClientMessage(Booking booking) {
        return "🎉 <b>Navbatingiz muvaffaqiyatli qabul qilindi!</b>\n\n"
                + "🎫 <b>Navbat raqami:</b> #" + booking.getId() + "\n"
                + "🦷 <b>Xizmat:</b> " + escapeHtml(booking.getService().getName()) + "\n"
                + "📅 <b>Sana:</b> " + formatDate(booking.getBookingDate()) + "\n"
                + "🕐 <b>Vaqt:</b> " + formatTime(booking.getStartTime()) + " – " + formatTime(booking.getEndTime()) + "\n"
                + "💰 <b>Narxi:</b> " + formatPrice(booking.getService().getPrice()) + "\n"
                + "📌 <b>Holati:</b> " + booking.getStatus().getLabel() + "\n\n"
                + "Admin tasdiqlagach, sizga xabar yuboramiz. Iltimos, belgilangan vaqtdan 10 daqiqa oldin kelishingizni so'raymiz!";
    }

    public static String newBookingAdminNotification(Booking booking) {
        String phone = booking.getUser().hasPhoneNumber() ? booking.getUser().getPhoneNumber() : "ko'rsatilmagan";
        return "🔔 <b>Yangi navbat tushdi!</b>\n\n"
                + "🎫 <b>Raqam:</b> #" + booking.getId() + "\n"
                + "👤 <b>Mijoz:</b> " + escapeHtml(booking.getUser().getFullName()) + "\n"
                + "📞 <b>Telefon:</b> " + escapeHtml(phone) + "\n"
                + "🦷 <b>Xizmat:</b> " + escapeHtml(booking.getService().getName()) + "\n"
                + "📅 <b>Sana:</b> " + formatDate(booking.getBookingDate()) + "\n"
                + "🕐 <b>Vaqt:</b> " + formatTime(booking.getStartTime()) + " – " + formatTime(booking.getEndTime()) + "\n"
                + "💰 <b>Narxi:</b> " + formatPrice(booking.getService().getPrice()) + "\n"
                + "📌 <b>Holati:</b> " + booking.getStatus().getLabel();
    }

    public static String clientBookingCard(Booking booking) {
        return "🎫 <b>Navbat #" + booking.getId() + "</b> — " + booking.getStatus().getLabel() + "\n"
                + "🦷 " + escapeHtml(booking.getService().getName()) + "\n"
                + "📅 " + formatDate(booking.getBookingDate()) + "\n"
                + "🕐 " + formatTime(booking.getStartTime()) + " – " + formatTime(booking.getEndTime()) + "\n"
                + "💰 " + formatPrice(booking.getService().getPrice());
    }

    public static String adminBookingCard(Booking booking) {
        String phone = booking.getUser().hasPhoneNumber() ? booking.getUser().getPhoneNumber() : "yo'q";
        return "🎫 <b>#" + booking.getId() + "</b> | "
                + "🕐 <b>" + formatTime(booking.getStartTime()) + "–" + formatTime(booking.getEndTime()) + "</b>\n"
                + "👤 " + escapeHtml(booking.getUser().getFullName()) + " (" + escapeHtml(phone) + ")\n"
                + "🦷 " + escapeHtml(booking.getService().getName()) + " — " + formatPrice(booking.getService().getPrice()) + "\n"
                + "📌 Holati: " + booking.getStatus().getLabel();
    }

    public static String serviceDetailsAdmin(ServiceEntity s) {
        return "🦷 <b>Xizmat #" + s.getId() + "</b>\n\n"
                + "📌 <b>Nomi:</b> " + escapeHtml(s.getName()) + "\n"
                + "⏱ <b>Davomiyligi:</b> " + s.getDurationMinutes() + " daqiqa\n"
                + "💰 <b>Narxi:</b> " + formatPrice(s.getPrice()) + "\n"
                + "🔘 <b>Holati:</b> " + (s.isActive() ? "🟢 Faol" : "🔴 Nofaol");
    }

    public static String workingHoursOverview(List<WorkingHours> hours) {
        StringBuilder sb = new StringBuilder();
        sb.append("🕐 <b>Haftalik ish vaqti</b>\n\n");
        for (WorkingHours wh : hours) {
            sb.append("• <b>").append(dayName(wh.getDayOfWeek())).append(":</b> ");
            if (wh.isDayOff()) {
                sb.append("🔴 Dam olish kuni\n");
            } else {
                sb.append("🟢 ").append(formatTime(wh.getOpenTime())).append(" – ").append(formatTime(wh.getCloseTime())).append("\n");
            }
        }
        sb.append("\nO'zgartirish uchun kunni tanlang:");
        return sb.toString();
    }
}
