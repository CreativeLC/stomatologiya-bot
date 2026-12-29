package uz.booking.bot.service.state;

public enum UserState {
    NONE,
    AWAITING_PHONE,

    // Mijoz: navbat olish oqimi
    BOOKING_SELECT_SERVICE,
    BOOKING_SELECT_DATE,
    BOOKING_SELECT_TIME,
    BOOKING_CONFIRM,

    // Admin: yangi xizmat qo'shish
    ADMIN_ADD_SERVICE_NAME,
    ADMIN_ADD_SERVICE_DURATION,
    ADMIN_ADD_SERVICE_PRICE,

    // Admin: mavjud xizmatni tahrirlash
    ADMIN_EDIT_SERVICE_NAME,
    ADMIN_EDIT_SERVICE_DURATION,
    ADMIN_EDIT_SERVICE_PRICE,

    // Admin: ish vaqtini tahrirlash
    ADMIN_EDIT_WORKING_HOURS
}
