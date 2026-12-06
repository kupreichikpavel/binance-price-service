# Binance Price Service

REST-сервис для получения и хранения цен BNB/USDT с Binance. По умолчанию запросы к Binance выполняются с интервалом в 30 секунд. Полученные данные сохраняются в PostgreSQL.

## Стек технологий

Java 25, Spring Boot, Spring Data JPA, PostgreSQL, Liquibase, Maven, Docker.

## Запуск проекта

Для запуска необходимо установить Docker и выполнить команду в корне проекта:

```bash
docker compose up --build -d
```

Приложение доступно по адресу `http://localhost:8080`.

## REST API

- `GET /api/v1/prices/latest` — последняя сохранённая цена.
- `GET /api/v1/prices/average?from=...&to=...` — средняя цена за период.
- `GET /api/v1/prices?from=...&to=...&page=0&size=20` — история цен с пагинацией.
- `GET /api/v1/prices/trend?from=...&to=...` — направление изменения цены за период.

Даты передаются в формате ISO-8601 (UTC), например `2026-12-06T12:00:00Z`.

## Настройки

Интервал получения цен можно изменить через переменную окружения `BINANCE_POLL_INTERVAL`. По умолчанию используется `PT30S`. Пример настроек находится в файле `.env.example`.
