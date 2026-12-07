# AGENTS.md — hydra_crud

## Trabajo por fases y commits

- Al terminar cada fase: compilar/probar, revisar `git status` y `git diff`, preparar solo los archivos de esa fase y hacer commit con mensaje convencional (`feat(pagos): ...`, `fix(...): ...`).
- No commitear `.env`, secretos, `target/` ni archivos temporales. Revisar que no queden cambios ajenos dentro del commit.
- No hacer push salvo pedido explícito o para desplegar en Render después de configurar las variables de entorno.
- En Windows usar `.\mvnw.cmd test` (no hay Maven global). La app local lee `.env` con springboot4-dotenv.

## Pagos / PayPal

- Webhook: `POST /api/paypal/webhook`; salud/estado sin secretos: `GET /api/paypal/webhook`.
- URL pública para PayPal Dashboard (Render): `https://hydra-crud.onrender.com/api/paypal/webhook`.
- Variables en Render (solo nombres): `PAYPAL_ENV`, `PAYPAL_CLIENT_ID`, `PAYPAL_CLIENT_SECRET`, `PAYPAL_WEBHOOK_ID`, `PAYPAL_CURRENCY=USD`, `JWT_SECRET`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`.
- `PAYPAL_WEBHOOK_ID` es obligatorio para verificar firmas; sin él el webhook responde 503. Sandbox y Live usan IDs distintos.
- Al pasar de Sandbox a Live: limpiar `plan.paypal_*` y volver a ejecutar `POST /api/admin/paypal/sincronizar-planes` con credenciales Live.
- Eventos suscritos: `BILLING.SUBSCRIPTION.CREATED`, `BILLING.SUBSCRIPTION.ACTIVATED`, `BILLING.SUBSCRIPTION.UPDATED`, `BILLING.SUBSCRIPTION.RE-ACTIVATED`, `BILLING.SUBSCRIPTION.SUSPENDED`, `BILLING.SUBSCRIPTION.CANCELLED`, `BILLING.SUBSCRIPTION.EXPIRED`, `BILLING.SUBSCRIPTION.PAYMENT.FAILED`, `PAYMENT.SALE.COMPLETED`, `PAYMENT.SALE.DENIED`, `PAYMENT.SALE.PENDING`, `PAYMENT.SALE.REFUNDED`, `PAYMENT.SALE.REVERSED`.
- Webpay Oneclick Mall (CLP): `POST /api/suscripciones/webpay/iniciar` (con `email`), `POST /api/suscripciones/webpay/finalizar` (confirmar en ≤60 s y primer cobro) y `POST /api/suscripciones/webpay/{id}/cobrar`. Variables: `TBK_ENV` (`integration` usa credenciales públicas de prueba por defecto), `TBK_MALL_COMMERCE_CODE`, `TBK_STORE_COMMERCE_CODE`, `TBK_API_KEY` (obligatorias en producción). Cancelar/sincronizar se derivan por `gateway` en los endpoints existentes.
- Recurrencia: `CobroScheduler` diario 08:00 America/Santiago cobra vencidas Webpay (reintentos +2/+3 días; suspensión al 3er fallo) y reconcilia PayPal. Reintento manual admin: `POST /api/admin/suscripciones/{id}/cobrar`.
