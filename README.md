# API Gateway

API Gateway — единая внешняя точка входа для клиентских запросов к микросервисной системе. Сервис принимает HTTP-запросы и маршрутизирует их к соответствующим backend-сервисам.

В текущей реализации Gateway обеспечивает проксирование запросов к **FlowManager**, используя Eureka для обнаружения сервисов и Spring Cloud LoadBalancer для выбора экземпляра.

## Архитектура

```text
                  Client
                    |
                    | HTTP :8081
                    v
             +-------------+
             | API Gateway |
             +-------------+
                    |
                    | Service Discovery
                    v
             +-------------+
             |    Eureka   |
             |    :8761    |
             +-------------+
                    |
                    | lb://flow-manager
                    v
             +-------------+
             | FlowManager |
             |    :8080    |
             +-------------+
                    |
                    v
             PDF Toolkit
```

Gateway не содержит бизнес-логики обработки файлов. Его ответственность ограничена маршрутизацией и HTTP-проксированием запросов.

## Технологический стек

- Java 21
- Spring Boot 3.5.7
- Spring Cloud 2025.0.3
- Spring Cloud Gateway WebFlux
- Spring Cloud Netflix Eureka Client
- Spring Cloud LoadBalancer
- Spring Boot Actuator
- Maven
- Docker
- JUnit 5
- MockWebServer

## Маршрутизация

В Gateway настроен явный маршрут:

| Параметр | Значение |
|---|---|
| Route ID | `flow-manager-files` |
| Predicate | `Path=/api/v1/files/**` |
| URI | `lb://flow-manager` |
| Backend | FlowManager |

Использование `lb://flow-manager` позволяет находить экземпляры FlowManager через Eureka без привязки к конкретному IP-адресу или порту.

Автоматическая публикация маршрутов для всех обнаруженных Eureka-сервисов отключена.

Исходный HTTP path и query parameters сохраняются при проксировании.

## API

Gateway проксирует следующие API FlowManager:

| Метод | Endpoint | Назначение |
|---|---|---|
| POST | `/api/v1/files` | Загрузка файла |
| GET | `/api/v1/files/{fileId}/status` | Получение статуса обработки |
| GET | `/api/v1/files/{fileId}/download` | Скачивание результата |

### Загрузка файла

```http
POST /api/v1/files
Content-Type: multipart/form-data
```

Multipart-поле: `file`.

Успешный ответ — `202 Accepted`.

### Получение статуса

```http
GET /api/v1/files/{fileId}/status
```

### Скачивание результата

```http
GET /api/v1/files/{fileId}/download
```

Gateway передаёт HTTP-ответ backend-сервиса клиенту, включая бинарное содержимое и HTTP-заголовки.

## Требования

Для локального запуска необходимы:

- JDK 21
- Maven 3.9+
- Доступный Eureka Server
- Доступный FlowManager

Для Docker-развёртывания дополнительно необходимы:

- Docker Engine или Docker Desktop
- Существующая Docker network `shared-services`
- Eureka Server и FlowManager, подключённые к общей сети.

## Локальный запуск

Склонировать репозиторий:

```bash
git clone https://github.com/Igor070900/api-gateway.git
cd api-gateway
```

Собрать проект:

```bash
mvn clean package
```

Запустить приложение:

```bash
mvn spring-boot:run
```

По умолчанию приложение запускается на порту `8081`.

Адрес Eureka Server задаётся через переменную окружения:

```text
EUREKA_SERVER_URL=http://localhost:8761/eureka/
```

Если переменная не задана, используется значение по умолчанию из `application.yml`.

## Docker-развёртывание

Проект использует многоэтапную Docker-сборку.

На первом этапе Maven собирает приложение с использованием JDK 21. На втором этапе приложение запускается в облегчённом образе JRE 21.

Итоговый runtime-образ не содержит Maven и исходный код приложения.

### Сборка образа

```bash
docker compose -f compose.yml build
```

### Запуск

```bash
docker compose -f compose.yml up -d
```

### Проверка состояния

```bash
docker compose -f compose.yml ps
```

### Просмотр логов

```bash
docker compose -f compose.yml logs -f api-gateway
```

### Остановка

```bash
docker compose -f compose.yml down
```

Gateway подключается к существующей внешней Docker-сети `shared-services`.

Внутри Docker используется адрес Eureka Server:

```text
http://eureka-server:8761/eureka/
```

Compose-файл не разворачивает Eureka, FlowManager или инфраструктурные зависимости повторно.

## Health Check

Для проверки состояния приложения доступен Spring Boot Actuator:

```http
GET /actuator/health
```

Локальный запрос:

```bash
curl http://localhost:8081/actuator/health
```

Ожидаемый ответ:

```json
{
  "status": "UP"
}
```

## Тестирование

Проект содержит:

- Тест загрузки Spring Application Context.
- Тесты конфигурации маршрута FlowManager.
- Интеграционные тесты HTTP-проксирования с MockWebServer.

Интеграционные тесты проверяют:

- Проксирование GET-запросов.
- Сохранение HTTP-заголовков.
- Сохранение query parameters.
- Передачу multipart-запросов.
- Проксирование бинарных ответов.

Запуск всех тестов:

```bash
mvn clean test
```

## Конфигурация

Основные параметры приложения находятся в:

```text
src/main/resources/application.yml
```

| Параметр | Значение по умолчанию |
|---|---|
| `spring.application.name` | `api-gateway` |
| `server.port` | `8081` |
| `EUREKA_SERVER_URL` | `http://localhost:8761/eureka/` |
| Route URI | `lb://flow-manager` |
| Discovery Locator | `false` |

## Принципы реализации

- Gateway является единой внешней точкой входа для клиентских запросов.
- Обнаружение backend-сервисов осуществляется через Eureka.
- Балансировка запросов выполняется Spring Cloud LoadBalancer.
- Маршруты задаются явно.
- Gateway не содержит бизнес-логики FlowManager.
- Gateway не зависит от конкретных IP-адресов backend-сервисов.
- Приложение использует Spring WebFlux и Netty.
- Docker-контейнер запускается от непривилегированного пользователя.

## Структура проекта

```text
api-gateway/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/iedev/apigateway/
│   │   │       └── ApiGatewayApplication.java
│   │   └── resources/
│   │       └── application.yml
│   └── test/
│       └── java/
│           └── com/iedev/apigateway/
│               ├── ApiGatewayApplicationTests.java
│               ├── FlowManagerRouteTests.java
│               └── FlowManagerProxyIntegrationTests.java
├── .dockerignore
├── .gitignore
├── compose.yml
├── Dockerfile
├── pom.xml
└── README.md
```

## License

This project is developed as part of a microservices architecture practice.