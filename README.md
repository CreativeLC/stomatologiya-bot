# 🦷 Stomatologiya — Telegram Navbat / Bron qilish boti

Java 21, Spring Boot 3, PostgreSQL, Flyway va TelegramBots (Long Polling) yordamida yaratilgan xizmat ko'rsatish sohalari uchun Telegram Booking Bot.

## 🚀 Texnologik stek
- **Java 21** + **Spring Boot 3.4.3**
- **TelegramBots 6.9.7.1** (Long Polling)
- **PostgreSQL 16** + **Spring Data JPA** + **Flyway**
- **Docker & Docker Compose**

## 📁 Loyiha strukturasi
```text
src/main/java/uz/booking/bot/
├── BookingBotApplication.java
├── config/          # AppProperties, BotProperties, BotConfig
├── entity/          # User, Role, ServiceEntity, Booking, BookingStatus, WorkingHours
├── repository/      # Spring Data JPA repositorylar + advisory lock
├── service/         # BookingService, UserService, ServiceCatalogService, WorkingHoursService
│   └── state/       # UserState enum, UserSession, UserStateService (ConcurrentHashMap + TTL)
└── bot/             # BookingTelegramBot, TelegramSender, MessageFormatter
    ├── handler/     # UpdateHandler, ClientHandler, BookingFlowHandler, AdminHandler
    └── keyboard/    # ReplyKeyboardFactory, InlineKeyboardFactory

src/main/resources/
├── application.yml
└── db/migration/
    └── V1__init.sql # Jadvallar, constraintlar va stomatologiya seed ma'lumotlari
```

## 🗄 Ma'lumotlar bazasi va dublikat bronlashdan himoya
- `users`, `services`, `working_hours`, `bookings` jadvallari `V1__init.sql` orqali yaratiladi.
- `bookings` jadvalida PostgreSQL `btree_gist` + `EXCLUDE USING gist` cheklovi o'rnatilgan: faol (`PENDING`, `CONFIRMED`) navbatlar uchun bir kunda vaqt oraliqlari **hech qachon kesishmaydi**.
- `BookingService.createBooking()` metodi `@Transactional` va `pg_advisory_xact_lock` yordamida parallel so'rovlarni ketma-ketlashtiradi hamda DB constraint xatosini `BookingConflictException` ga o'giradi.

## ⚙️ Sozlash (.env)
`.env.example` dan `.env` nusxa oling va qiymatlarni to'ldiring:
```env
BOT_TOKEN=123456789:ABCDEF_your_token
BOT_USERNAME=your_stomatologiya_bot
ADMIN_ID=123456789
DB_URL=jdbc:postgresql://localhost:5432/booking_bot
DB_USERNAME=postgres
DB_PASSWORD=strong_password
```

## ▶️ Ishga tushirish

### Docker Compose orqali
```bash
docker compose up --build -d
```

### Mahalliy (Maven)
1. PostgreSQL bazasini yarating (`booking_bot`).
2. `.env` faylini to'ldiring.
3. Ishga tushiring:
```bash
mvn spring-boot:run
```

## 🧪 Testlarni ishga tushirish
```bash
mvn test
```

## 📱 Funksionallik
### Mijoz qismi
- `/start` — foydalanuvchini saqlash va `Contact` tugmasi orqali telefon raqamini olish.
- `📅 Navbat olish` — 4 qadamli Inline oqim: xizmat → sana (7 kun) → bo'sh vaqtlar → tasdiqlash.
- `📋 Mening navbatlarim` — faol navbatlar ro'yxati va bekor qilish imkoniyati.
- `ℹ️ Xizmatlar va narxlar` — faol xizmatlar, davomiyligi va narxlari.
- `📞 Aloqa / Manzil` — klinika manzili, telefon, xarita havolasi va bazadan olinadigan jonli ish vaqti.

### Admin paneli (`/admin`, faqat `ADMIN_ID`)
- **Bugungi va ertangi navbatlar** — tasdiqlash, yakunlash va bekor qilish inline tugmalari bilan (mijozga avtomatik bildirishnoma boradi).
- **Xizmatlar boshqaruvi** — qo'shish, nom/vaqt/narxni o'zgartirish, faollashtirish/faolsizlantirish va o'chirish.
- **Ish vaqti / Dam olish kuni** — har bir kun uchun ish vaqtini (`HH:mm-HH:mm`) o'zgartirish yoki dam olish kuni qilish.
