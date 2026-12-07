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
- Recurrencia: `CobroScheduler` diario 08:00 America/Santiago reconcilia suscripciones PayPal vencidas (los cobros recurrentes llegan por webhook). El producto opera solo con PayPal; Webpay/Transbank fue retirado por decisión del usuario.
