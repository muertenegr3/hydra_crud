# hydra_Crud

API REST CRUD para el proyecto Hydra. Spring Boot 4.0.4 con Java 17, JPA y PostgreSQL (Supabase).

## Recursos

- `/api/empleados` — CRUD empleados
- `/api/pacientes` — CRUD pacientes
- `/api/pais` — CRUD países
- `/api/roles` — GET/POST roles
- `/api/bpm` — datos BPM

## Pagos y webhook PayPal (Render)

- `GET /api/pagos/config` — configuración pública de pasarelas
- `POST /api/suscripciones/webpay/iniciar` — inicia inscripción Oneclick Mall (requiere `email`)
- `POST /api/suscripciones/webpay/finalizar` — confirma inscripción (≤60 s) y cobra el primer período
- `POST /api/suscripciones/webpay/{id}/cobrar` — reintenta/cobra un período para el dueño
- `POST /api/admin/suscripciones/{id}/cobrar` — reintento manual admin (Webpay)
- `POST /api/paypal/webhook` — webhook de PayPal (público; verifica firma e idempotencia)
- `GET /api/paypal/webhook` — salud/estado sin secretos (`webhookConfigured`, `paypalEnabled`, `environment`)

URL para el Dashboard de PayPal:

```text
https://hydra-crud.onrender.com/api/paypal/webhook
```

Variables de entorno en Render (solo nombres; los valores van en el Dashboard): `PAYPAL_ENV`, `PAYPAL_CLIENT_ID`, `PAYPAL_CLIENT_SECRET`, `PAYPAL_WEBHOOK_ID`, `PAYPAL_CURRENCY=USD`, `JWT_SECRET`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`.

Eventos a suscribir: `BILLING.SUBSCRIPTION.CREATED`, `BILLING.SUBSCRIPTION.ACTIVATED`, `BILLING.SUBSCRIPTION.UPDATED`, `BILLING.SUBSCRIPTION.RE-ACTIVATED`, `BILLING.SUBSCRIPTION.SUSPENDED`, `BILLING.SUBSCRIPTION.CANCELLED`, `BILLING.SUBSCRIPTION.EXPIRED`, `BILLING.SUBSCRIPTION.PAYMENT.FAILED`, `PAYMENT.SALE.COMPLETED`, `PAYMENT.SALE.DENIED`, `PAYMENT.SALE.PENDING`, `PAYMENT.SALE.REFUNDED`, `PAYMENT.SALE.REVERSED`.

## Ejecución

```bash
./mvnw spring-boot:run
```