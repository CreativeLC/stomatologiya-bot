package uz.booking.bot.bot.keyboard;

import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import uz.booking.bot.bot.MessageFormatter;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.BookingStatus;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.entity.WorkingHours;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class InlineKeyboardFactory {

    public static final DateTimeFormatter CB_TIME_FMT = DateTimeFormatter.ofPattern("HHmm");

    private InlineKeyboardFactory() {
    }

    public static InlineKeyboardMarkup serviceSelection(List<ServiceEntity> services) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (ServiceEntity s : services) {
            String text = s.getName() + " • " + s.getDurationMinutes() + " daq • " + MessageFormatter.formatPrice(s.getPrice());
            rows.add(List.of(btn(text, "bk:svc:" + s.getId())));
        }
        rows.add(List.of(btn("❌ Bekor qilish", "bk:cancel")));
        return new InlineKeyboardMarkup(rows);
    }

    public static InlineKeyboardMarkup dateSelection(
            LocalDate today,
            int daysAhead,
            Map<Integer, WorkingHours> hoursByDay
    ) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        List<InlineKeyboardButton> currentRow = new ArrayList<>();

        for (int i = 0; i < daysAhead; i++) {
            LocalDate date = today.plusDays(i);
            WorkingHours wh = hoursByDay.get(date.getDayOfWeek().getValue());
            boolean isDayOff = wh == null || wh.isDayOff();
            String label = MessageFormatter.formatShortDateButton(date, today) + (isDayOff ? " (dam)" : "");
            String cb = (isDayOff ? "bk:off:" : "bk:date:") + date;
            currentRow.add(btn(label, cb));
            if (currentRow.size() == 2) {
                rows.add(currentRow);
                currentRow = new ArrayList<>();
            }
        }
        if (!currentRow.isEmpty()) {
            rows.add(currentRow);
        }
        rows.add(List.of(
                btn("⬅️ Xizmat tanlash", "bk:back:svc"),
                btn("❌ Bekor qilish", "bk:cancel")
        ));
        return new InlineKeyboardMarkup(rows);
    }

    public static InlineKeyboardMarkup timeSlots(List<LocalTime> slots) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        List<InlineKeyboardButton> currentRow = new ArrayList<>();

        for (LocalTime slot : slots) {
            currentRow.add(btn("🕐 " + MessageFormatter.formatTime(slot), "bk:time:" + slot.format(CB_TIME_FMT)));
            if (currentRow.size() == 3) {
                rows.add(currentRow);
                currentRow = new ArrayList<>();
            }
        }
        if (!currentRow.isEmpty()) {
            rows.add(currentRow);
        }
        rows.add(List.of(
                btn("⬅️ Sana tanlash", "bk:back:date"),
                btn("❌ Bekor qilish", "bk:cancel")
        ));
        return new InlineKeyboardMarkup(rows);
    }

    public static InlineKeyboardMarkup confirmBooking() {
        return new InlineKeyboardMarkup(List.of(
                List.of(
                        btn("✅ Tasdiqlash", "bk:confirm"),
                        btn("❌ Bekor qilish", "bk:cancel")
                ),
                List.of(btn("⬅️ Boshqa vaqt tanlash", "bk:back:time"))
        ));
    }

    public static InlineKeyboardMarkup startBookingShortcut() {
        return startBookingShortcut(null);
    }

    public static InlineKeyboardMarkup startBookingShortcut(String webappUrl) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        if (webappUrl != null && webappUrl.startsWith("https://")) {
            rows.add(List.of(InlineKeyboardButton.builder()
                    .text("🌐 Mini App da ochish")
                    .webApp(new WebAppInfo(webappUrl))
                    .build()));
        }
        rows.add(List.of(btn("📅 Navbat olish", "bk:start")));
        return new InlineKeyboardMarkup(rows);
    }

    public static InlineKeyboardMarkup cancelMyBooking(Long bookingId) {
        return new InlineKeyboardMarkup(List.of(
                List.of(btn("❌ Bekor qilish (#" + bookingId + ")", "my:cancel:" + bookingId))
        ));
    }

    public static InlineKeyboardMarkup adminMenu() {
        return new InlineKeyboardMarkup(List.of(
                List.of(
                        btn("📅 Bugungi navbatlar", "adm:today"),
                        btn("📆 Ertangi navbatlar", "adm:tomorrow")
                ),
                List.of(btn("🦷 Xizmatlar boshqaruvi", "adm:services")),
                List.of(btn("🕐 Ish vaqti / Dam olish", "adm:hours")),
                List.of(btn("✖️ Yopish", "adm:close"))
        ));
    }

    public static InlineKeyboardMarkup adminBookingActions(Booking booking) {
        BookingStatus status = booking.getStatus();
        if (!status.isActive()) {
            return null;
        }
        List<InlineKeyboardButton> row = new ArrayList<>();
        if (status == BookingStatus.PENDING) {
            row.add(btn("✅ Tasdiqlash", "adm:bk:CONFIRMED:" + booking.getId()));
        }
        row.add(btn("🏁 Yakunlash", "adm:bk:COMPLETED:" + booking.getId()));
        row.add(btn("❌ Bekor qilish", "adm:bk:CANCELLED:" + booking.getId()));
        return new InlineKeyboardMarkup(List.of(row));
    }

    public static InlineKeyboardMarkup adminServicesList(List<ServiceEntity> services) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (ServiceEntity s : services) {
            String dot = s.isActive() ? "🟢 " : "🔴 ";
            String label = dot + s.getName() + " (" + MessageFormatter.formatPrice(s.getPrice()) + ")";
            rows.add(List.of(btn(label, "adm:svc:view:" + s.getId())));
        }
        rows.add(List.of(btn("➕ Yangi xizmat qo'shish", "adm:svc:add")));
        rows.add(List.of(btn("⬅️ Admin menyu", "adm:menu")));
        return new InlineKeyboardMarkup(rows);
    }

    public static InlineKeyboardMarkup adminServiceManage(ServiceEntity service) {
        String toggleLabel = service.isActive() ? "🔴 Faolsizlantirish" : "🟢 Faollashtirish";
        return new InlineKeyboardMarkup(List.of(
                List.of(
                        btn("✏️ Nomini o'zgartirish", "adm:svc:name:" + service.getId()),
                        btn("⏱ Vaqtini o'zgartirish", "adm:svc:dur:" + service.getId())
                ),
                List.of(
                        btn("💰 Narxini o'zgartirish", "adm:svc:price:" + service.getId()),
                        btn(toggleLabel, "adm:svc:toggle:" + service.getId())
                ),
                List.of(btn("🗑 O'chirish", "adm:svc:del:" + service.getId())),
                List.of(btn("⬅️ Xizmatlar ro'yxati", "adm:services"))
        ));
    }

    public static InlineKeyboardMarkup adminWorkingHoursList(List<WorkingHours> hours) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (WorkingHours wh : hours) {
            String status = wh.isDayOff()
                    ? "🔴 Dam olish"
                    : "🟢 " + MessageFormatter.formatTime(wh.getOpenTime()) + "–" + MessageFormatter.formatTime(wh.getCloseTime());
            rows.add(List.of(btn(MessageFormatter.dayName(wh.getDayOfWeek()) + " — " + status,
                    "adm:hr:view:" + wh.getDayOfWeek())));
        }
        rows.add(List.of(btn("⬅️ Admin menyu", "adm:menu")));
        return new InlineKeyboardMarkup(rows);
    }

    public static InlineKeyboardMarkup adminWorkingDayManage(WorkingHours wh) {
        String toggleLabel = wh.isDayOff() ? "🟢 Ish kuni qilish" : "🔴 Dam olish kuni qilish";
        return new InlineKeyboardMarkup(List.of(
                List.of(btn(toggleLabel, "adm:hr:toggle:" + wh.getDayOfWeek())),
                List.of(btn("✏️ Vaqtni o'zgartirish", "adm:hr:edit:" + wh.getDayOfWeek())),
                List.of(btn("⬅️ Ish vaqti ro'yxati", "adm:hours"))
        ));
    }

    public static InlineKeyboardMarkup adminCancelInput() {
        return new InlineKeyboardMarkup(List.of(
                List.of(btn("❌ Bekor qilish", "adm:cancel_input"))
        ));
    }

    public static InlineKeyboardMarkup backToAdminMenu() {
        return new InlineKeyboardMarkup(List.of(
                List.of(btn("⬅️ Admin menyu", "adm:menu"))
        ));
    }

    private static InlineKeyboardButton btn(String text, String callbackData) {
        return InlineKeyboardButton.builder()
                .text(text)
                .callbackData(callbackData)
                .build();
    }
}
