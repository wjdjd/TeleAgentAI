# TeleAgent AI

Telefondagi **barcha ilovalarga** ulanadigan, vazifalarni avtomatik bajaradigan va Telegram orqali boshqariladigan universal Android AI Agent ilovasi.

## Arxitektura ilhomi
- **[FoundationAgents/OpenManus](https://github.com/FoundationAgents/OpenManus)** — ReAct (`Reja → Harakat → Kuzatish`) agent sikli va modulli tool registry.
- **[elie222/rakazo](https://github.com/elie222/rakazo)** — Ko'p agentli tizim, doimiy xotira (`Memory Vault`), avtomatik rejalar (`Routines`) va BYOM (ixtiyoriy AI model).
- **[TelegramMessenger/Dictator](https://github.com/TelegramMessenger/Dictator)** — Telegram uslubidagi zamonaviy UI, ovozli buyruq (`uz-UZ`), xavfsizlik tasdig'i (`Safety Gate`) va OTP/maxfiy kodlar himoyasi.

## Yuklab olish
Tayyor **APK** faylini [Releases](https://github.com/wjdjd/TeleAgentAI/releases/latest) bo'limidan yuklab oling (`TeleAgentAI-v1.0.0.apk`).

## Asosiy imkoniyatlar
1. **Agent (Chat)** — ovozli va matnli buyruqlar, jonli bosqich kartalari, tasdiqlash darvozasi.
2. **Ilovalar** — telefondagi barcha o'rnatilgan ilovalarni ulash va har biri uchun ruxsat darajasini belgilash (`Faqat o'qish`, `Tasdiqlash bilan`, `To'liq ruxsat`, `Bloklangan`).
3. **Rejalar** — 4 ta AI agent (`TeleAgent Core`, `Telegram Manager`, `Research Analyst`, `Device Operator`) va avtomatik rejalar.
4. **Xotira** — doimiy xotira bazasi va bajarilgan harakatlar jurnali.
5. **Sozlamalar** — Gemini, OpenAI, OpenRouter, Anthropic, Custom server yoki bepul Mahalliy Smart Engine + **Telegram Bot Bridge** (`@BotFather`).
