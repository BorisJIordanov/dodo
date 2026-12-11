# Проект на E/R модел и релационна схема

**Статус:** проект за преглед преди имплементация

**СУБД:** PostgreSQL

Този документ уточнява началната схема от [проектното предложение](../dodo_phase_1.tex). Имената на таблиците и полетата са ориентировъчни; окончателните типове, миграции и бизнес правила се фиксират при имплементацията.

## E/R модел

```mermaid
erDiagram
    PARKING_LOT ||--o{ ZONE : contains
    ZONE ||--o{ PARKING_SPOT : contains
    PARKING_LOT ||--o{ TARIFF : offers
    PARKING_SPOT ||--o{ PARKING_SESSION : hosts
    VEHICLE ||--o{ PARKING_SESSION : has
    TARIFF ||--o{ PARKING_SESSION : applies_to
    PARKING_SESSION ||--o{ PAYMENT : has
    USER_ACCOUNT o|--o{ VEHICLE : owns
    USER_ACCOUNT ||--o{ SUBSCRIPTION : has
    PARKING_LOT ||--o{ SUBSCRIPTION : covers
    TARIFF ||--o{ SUBSCRIPTION : uses
    USER_ACCOUNT ||--o{ RESERVATION : makes
    PARKING_SPOT ||--o{ RESERVATION : reserved_for
    PARKING_SESSION o|--o{ RECOGNITION_EVENT : records

    PARKING_LOT {
        uuid id PK
        string name
        string client_id
        string address
    }
    ZONE {
        uuid id PK
        uuid lot_id FK
        string name
    }
    PARKING_SPOT {
        uuid id PK
        uuid zone_id FK
        string code
        string type
        string state
    }
    VEHICLE {
        uuid id PK
        string plate_number UK
        uuid owner_user_id FK
    }
    PARKING_SESSION {
        uuid id PK
        uuid spot_id FK
        uuid vehicle_id FK
        uuid tariff_id FK
        timestamptz entry_time
        timestamptz exit_time
        numeric total_amount
    }
    TARIFF {
        uuid id PK
        uuid lot_id FK
        string type
        numeric rate
        jsonb config
    }
    PAYMENT {
        uuid id PK
        uuid session_id FK
        numeric amount
        string method
        timestamptz paid_at
    }
    USER_ACCOUNT {
        uuid id PK
        string name
        string email UK
        string role
        string password_hash
    }
    SUBSCRIPTION {
        uuid id PK
        uuid user_id FK
        uuid lot_id FK
        uuid tariff_id FK
        date start_date
        date end_date
    }
    RESERVATION {
        uuid id PK
        uuid user_id FK
        uuid spot_id FK
        timestamptz start_time
        timestamptz end_time
        string status
    }
    RECOGNITION_EVENT {
        uuid id PK
        uuid session_id FK
        string plate_read
        numeric confidence
        timestamptz captured_at
    }
```

Връзката от `RECOGNITION_EVENT` към `PARKING_SESSION` е незадължителна: разпознат кадър може да бъде записан и когато системата не успее да свърже прочетения номер със сесия. Една сесия може да има множество събития за разпознаване, например при повторен опит.

## Таблици и полета

| Таблица | Полета и предназначение |
| --- | --- |
| `parking_lot` | `id` (PK), `name`, `client_id`, `address`. Паркинг обект. `client_id` обозначава клиента на инсталацията; отделен клиентски регистър не се планира, тъй като клиентите са изолирани в отделни инстанции. |
| `zone` | `id` (PK), `lot_id` (FK → `parking_lot.id`), `name`. Зона в паркинг. |
| `parking_spot` | `id` (PK), `zone_id` (FK → `zone.id`), `code`, `type`, `state`. Паркомясто; типовете включват стандартно и EV, състоянията включват свободно, резервирано, заето и извън експлоатация. |
| `vehicle` | `id` (PK), `plate_number`, `owner_user_id` (nullable FK → `user_account.id`). Номерът е уникален; собственикът може да не е регистриран. |
| `parking_session` | `id` (PK), `spot_id` (FK → `parking_spot.id`), `vehicle_id` (FK → `vehicle.id`), `tariff_id` (FK → `tariff.id`), `entry_time`, `exit_time` (nullable), `total_amount` (nullable до приключване). Една сесия от вход до изход. |
| `tariff` | `id` (PK), `lot_id` (FK → `parking_lot.id`), `type`, `rate`, `config` (`jsonb`). Правила за изчисляване на цената. |
| `payment` | `id` (PK), `session_id` (FK → `parking_session.id`), `amount`, `method`, `paid_at`. Плащане по сесия; връзката позволява да се пази история на опитите/плащанията. |
| `user_account` | `id` (PK), `name`, `email`, `role`, `password_hash`. Регистриран потребител и неговата роля. |
| `subscription` | `id` (PK), `user_id` (FK → `user_account.id`), `lot_id` (FK → `parking_lot.id`), `tariff_id` (FK → `tariff.id`), `start_date`, `end_date`. Абонамент за клиент и паркинг. |
| `reservation` | `id` (PK), `user_id` (FK → `user_account.id`), `spot_id` (FK → `parking_spot.id`), `start_time`, `end_time`, `status`. Резервация за времеви интервал. |
| `recognition_event` | `id` (PK), `session_id` (nullable FK → `parking_session.id`), `plate_read`, `confidence`, `captured_at`. Запис от разпознаването на регистрационен номер. |

`PK` означава първичен ключ, `FK` — външен ключ, а `UK` — уникално ограничение. UUID и `timestamptz` са предложени типове PostgreSQL; реалните типове следва да бъдат потвърдени при създаване на миграциите.

## Ограничения за цялостност

- Уникалност на `vehicle.plate_number` и `user_account.email`.
- Уникалност на `zone.name` в рамките на паркинг и на `parking_spot.code` в рамките на зона.
- `exit_time` е `NULL` за активна сесия; ако е зададен, трябва да е след `entry_time`.
- Частичен уникален индекс върху `parking_session.spot_id` за редовете с `exit_time IS NULL`, така че мястото да няма повече от една активна сесия.
- По същия начин се препоръчва частичен уникален индекс върху `parking_session.vehicle_id` за активни сесии, за да не се отвори едновременно втора сесия за същото превозно средство.
- `reservation.end_time` трябва да е след `reservation.start_time`; активни резервации за едно място не трябва да се застъпват. В PostgreSQL това може да се наложи с exclusion constraint върху времеви диапазон.
- `recognition_event.confidence` е в интервала `[0, 1]`; паричните стойности са неотрицателни.
- Външните ключове към сесии, плащания и исторически данни използват `ON DELETE RESTRICT`, за да не се изтриват записи с финансова или оперативна история.

## Решения за потвърждение преди миграциите

1. Дали запазваме тарифата, приложена при началото на сесията, като моментна снимка или чрез неизменяеми версии на тарифите.
2. Дали едно плащане е единствено за цялата сесия или се поддържат частични плащания и възстановявания.
3. Кои точно стойности и преходи са допустими за `state`, `status`, `type`, `method` и `role`.
4. Дали нормализираме регистрационните номера (например главни букви и премахване на интервали) преди проверка на уникалност.
