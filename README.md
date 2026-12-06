# Binance Price Service

REST-сервис для периодического сбора средней цены торговой пары Binance, хранения истории в PostgreSQL и получения аналитики по заданному интервалу. По умолчанию используется BNBUSDT.

## Стек

Java 17, Spring Boot 3.5, Spring MVC, Spring Data JPA, RestClient, PostgreSQL 16, Liquibase, Maven, JUnit 5, Mockito, Testcontainers, Docker Compose.

## Быстрый запуск

Требуются Docker и Docker Compose v2.

```bash
docker compose up --build -d
docker compose logs -f app
```

Сервис доступен на `http://localhost:8080`. Liquibase автоматически создаёт таблицу при старте. Первый запрос к Binance выполняется после запуска контекста; затем опрос повторяется по расписанию. Если Binance недоступен, приложение продолжает работать, а до первой успешной записи `/latest` возвращает 404.

```bash
curl http://localhost:8080/api/v1/prices/latest
docker compose down
```

Данные сохраняются в именованном томе `postgres-data`. Команда `docker compose down -v` **удаляет всю локальную историю**.

### Запуск без контейнера приложения

Понадобятся JDK 17+ и Maven 3.6.3+.

```bash
docker compose up -d db
mvn spring-boot:run
```

При использовании собственного PostgreSQL создайте пустую БД и передайте параметры `DB_URL`, `DB_USER`, `DB_PASSWORD`.

## REST API

Все даты задаются в ISO-8601 с точностью до секунды, например `2026-09-01T00:00:00Z`. В ответах время представлено в UTC. Границы интервала включительные (`from <= fetchedAt <= to`). Все операции выполняются для настроенного `BINANCE_SYMBOL`.

| Метод | URL | Описание |
|---|---|---|
| GET | `/api/v1/prices/latest` | Последняя сохранённая цена |
| GET | `/api/v1/prices/average?from=...&to=...` | Среднее арифметическое сохранённых цен |
| GET | `/api/v1/prices?from=...&to=...&page=0&size=20` | История от новых записей к старым |
| GET | `/api/v1/prices/trend?from=...&to=...` | Направление изменения цены между первой и последней записью |

Примеры команд используют широкий интервал, чтобы включить накопленные после запуска данные. Значения в примерах ответов условные.

### Последняя запись

```bash
curl 'http://localhost:8080/api/v1/prices/latest'
```

```json
{"symbol":"BNBUSDT","price":"10.3","fetchedAt":"2026-09-01T00:01:00Z"}
```

Цена отдельной записи передаётся строкой, как в Binance API и примере задания, без потери точности.

### Средняя цена

```bash
curl 'http://localhost:8080/api/v1/prices/average?from=2020-01-01T00:00:00Z&to=2099-12-31T23:59:59Z'
```

```json
{"averagePrice":10.2}
```

PostgreSQL выполняет `AVG(price)` над NUMERIC. Java получает BigDecimal; результат округляется до 18 знаков после запятой методом HALF_UP. Это среднее по сохранённым наблюдениям, а не средневзвешенная по сделкам или времени цена.

### История

```bash
curl 'http://localhost:8080/api/v1/prices?from=2020-01-01T00:00:00Z&to=2099-12-31T23:59:59Z&page=0&size=1'
```

```json
{
  "items":[{"symbol":"BNBUSDT","price":"10.3","fetchedAt":"2026-09-01T00:01:00Z"}],
  "page":0,
  "size":1,
  "totalElements":2,
  "hasNext":true
}
```

Нумерация страниц с нуля, по умолчанию `size=20`, допустимо 1–100. Пустая страница — 200 с пустым `items`.

### Тренд

```bash
curl 'http://localhost:8080/api/v1/prices/trend?from=2020-01-01T00:00:00Z&to=2099-12-31T23:59:59Z'
```

```json
{"symbol":"BNBUSDT","start_date":"2020-01-01T00:00:00Z","end_date":"2099-12-31T23:59:59Z","trend":"UPWARD"}
```

Сравниваются последняя и первая цены в интервале через `BigDecimal.compareTo`: больше — UPWARD, меньше — DOWNWARD, равны — FLAT. Это чистое изменение между концами интервала, а не прогноз и не линейная регрессия. Для тренда нужны как минимум две записи.

### Ошибки REST

Ошибки возвращаются в формате Problem Details (`application/problem+json`).

| HTTP | Причина |
|---|---|
| 400 | Неверная дата, отсутствующий параметр, обратный интервал, неверная пагинация |
| 404 | Нет наблюдений для latest, average или trend |
| 422 | Для тренда имеется только одна запись |
| 503 | Ошибка доступа к БД |

## Конфигурация

Для Compose можно скопировать `.env.example` в `.env` и изменить значения. Для локального запуска Java используйте переменные окружения (Maven сам не загружает `.env`).

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `BINANCE_SYMBOL` | `BNBUSDT` | Торговая пара |
| `BINANCE_BASE_URL` | `https://api.binance.com` | Базовый URL API |
| `BINANCE_POLL_INTERVAL` | `PT30S` | Интервал fixed delay, минимум PT1S |
| `BINANCE_CONNECT_TIMEOUT` | `PT3S` | Таймаут подключения |
| `BINANCE_READ_TIMEOUT` | `PT5S` | Таймаут чтения |
| `BINANCE_SCHEDULING_ENABLED` | `true` | Включение опроса |
| `DB_URL` | `jdbc:postgresql://localhost:5432/prices` | JDBC URL для локального запуска; Compose задаёт адрес автоматически |
| `DB_USER` | `prices` | Пользователь БД |
| `DB_PASSWORD` | `prices` | Пароль БД (только локальный пример) |
| `SERVER_PORT` | `8080` | Порт приложения вне Compose |
| `DB_NAME` | `prices` | Имя БД в Compose |
| `DB_PORT` | `5432` | Внешний порт БД в Compose |
| `APP_PORT` | `8080` | Внешний порт приложения в Compose |

При региональной недоступности основного домена Binance можно проверить официальный публичный market-data endpoint `https://data-api.binance.vision`, если его использование разрешено в вашей юрисдикции. Сервис не требует API-ключа.

## Архитектура и решения

```text
Binance API <- BinanceClient <- PriceScheduler -> PriceWriteService
                                                        |
REST client -> PriceController -> PriceService -> PriceRepository -> PostgreSQL
```

- `client` — HTTP и проверка ответа; `scheduler` — расписание и повторное сохранение; `service` — бизнес-операции и транзакции; `repository` — SQL/JPA; `dto` — внешний контракт; `exception` — обработка ошибок; `config` — настройки и Clock.
- `fixedDelay` запускает новый опрос спустя заданный интервал после завершения предыдущего. HTTP-запрос не выполняется внутри транзакции БД. Clock позволяет тестировать время без ожидания.
- `fetchedAt` определяется после успешного получения и разбора ответа, а не по полю `closeTime` (время последней сделки Binance). Хранение — TIMESTAMP(0) WITH TIME ZONE, сериализация — UTC.
- `NUMERIC(38,18)` хранит до 20 цифр до запятой и 18 после. Некорректные или неподдерживаемые цены отклоняются до БД. BigDecimal используется во всех вычислениях.
- Уникальное ограничение `(symbol, fetched_at)` создаёт составной B-tree индекс для запросов по паре и времени. Запись через `INSERT ... ON CONFLICT DO NOTHING` атомарна; в отличие от `exists` + `save`, нет гонки между проверкой и вставкой. Две одинаковые цены в разные моменты — разные наблюдения.
- Чтение выполняется в read-only транзакции с REPEATABLE READ, чтобы две выборки тренда и выборка страницы с подсчётом записей видели один снимок данных. `AVG` рассчитывается в БД без загрузки всей истории в JVM.
- Liquibase управляет схемой; Hibernate работает в режиме validate, не изменяя её автоматически.

## Обработка сбоев

Запрос `/api/v3/avgPrice` имеет вес 2. При стандартном интервале расход составляет около 4 единиц веса в минуту; лимиты общие для IP. При 429 и 418 сервис учитывает `Retry-After` в секундах и пропускает запуски до истечения задержки. Если заголовок отсутствует или некорректен, используются локальные консервативные задержки: 1 минута для 429 и 3 дня для 418 (документированный максимальный срок блокировки); при 403/451 — 5 минут, если нет валидного Retry-After. При таймауте, 5xx и остальных ошибках запрос логируется и повторяется не раньше следующего запуска планировщика. Неуспешный ответ не записывается в БД. Ошибка Binance не изменяет ранее сохранённую историю.

Если запись в БД не удалась, наблюдение остаётся в памяти и повторно сохраняется при следующем запуске с тем же fetchedAt; до его сохранения новые HTTP-запросы не выполняются. Это обеспечивает идемпотентность повторной записи, в том числе при неопределённом результате commit. Решение рассчитано на один экземпляр приложения. При аварийном завершении процесса несохранённое наблюдение и состояние backoff могут быть потеряны; для более строгих гарантий потребовались бы долговечная очередь/журнал и координация между экземплярами. Пропущенные во время недоступности Binance наблюдения восстановить через avgPrice нельзя. История не очищается автоматически.

Документация: [Current average price](https://developers.binance.com/en/docs/catalog/core-trading-spot-trading/api/rest-api/market#avg-price), [REST API / Rate limits](https://developers.binance.com/en/docs/products/spot/rest-api).

## Тестирование

```bash
mvn -B verify
```

Для интеграционных тестов необходим работающий Docker. Реальное API Binance в тестах не вызывается.

- `PriceServiceTest`: расчёт тренда, округление среднего, отсутствие данных, валидация диапазона, пагинация.
- `BinanceClientTest`: HTTP-запрос и разбор ответа, 429/418, некорректная цена, ошибка 5xx (MockRestServiceServer).
- `PriceSchedulerTest`: восстановление после таймаута, пауза Retry-After, повтор сохранения после сбоя БД (Mockito).
- `PriceApiIntegrationTest`: настоящий PostgreSQL через Testcontainers, миграции Liquibase, идемпотентная вставка, фильтрация по паре, все четыре endpoint, ошибки и пагинация через MockMvc.

Только быстрые тесты без Docker:

```bash
mvn -B test -Dtest=PriceServiceTest,BinanceClientTest,PriceSchedulerTest
```

GitHub Actions запускает `mvn verify` на Java 17 при push и pull request.
# binance-price-service
